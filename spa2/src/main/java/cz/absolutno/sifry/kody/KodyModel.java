package cz.absolutno.sifry.kody;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import cz.absolutno.sifry.common.activity.VectorPicture;

/** What the component QR and barcodes knows: the codes that were read, and the one being created. It lives while the component is open. */
public final class KodyModel extends ViewModel {

    interface Listener {
        /** The codes have changed, or the reading of a picture has started or ended. */
        void onCodesChanged();

        /** Nothing came out of a picture: {@code picture} tells whether it was one at all. */
        void onNothing(boolean picture);
    }

    private static final String STATE = "kody", TEXT = "text", TYPE = "type", CORRECTION = "correction", CODES = "codes";
    /** So many codes are kept when the system closes the app in the background. */
    private static final int KEPT = 30;

    /** {@code fragment} is a tab of the component. */
    static KodyModel of(Fragment fragment) {
        return new ViewModelProvider(fragment.requireParentFragment()).get(KodyModel.class);
    }

    private Listener listener;
    private boolean touched;

    void setListener(Listener listener) {
        this.listener = listener;
    }

    // ---------------------------------------------------------------- reading

    private final List<ReadCode> codes = new ArrayList<>();
    private int reading;
    private ExecutorService worker;

    /** From the newest one. */
    List<ReadCode> codes() {
        return Collections.unmodifiableList(codes);
    }

    boolean isReading() {
        return reading > 0;
    }

    /** New codes come to the top; one that is in the list already only moves there. */
    void add(List<ReadCode> found) {
        touched = true;
        for (int i = codes.size() - 1; i >= 0; i--)
            for (ReadCode n : found)
                if (n.isSame(codes.get(i))) {
                    codes.remove(i);
                    break;
                }
        codes.addAll(0, found);
        changed();
    }

    void remove(ReadCode code) {
        codes.remove(code);
        changed();
    }

    void clearCodes() {
        codes.clear();
        changed();
    }

    private void changed() {
        if (listener != null)
            listener.onCodesChanged();
    }

    void read(Context context, final Uri picture) {
        final Context app = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        if (worker == null)
            worker = Executors.newSingleThreadExecutor();
        reading++;
        changed();
        worker.execute(() -> {
            final List<ReadCode> found = PictureLoader.read(app, picture);
            main.post(() -> {
                reading--;
                if (found != null && !found.isEmpty()) {
                    add(found);
                    return;
                }
                changed();
                if (listener != null)
                    listener.onNothing(found != null);
            });
        });
    }

    @Override
    protected void onCleared() {
        if (worker != null)
            worker.shutdown();
    }

    // ---------------------------------------------------------------- creating

    private String text = "";
    private CodeType type = CodeType.QR;
    private QrCorrection correction = QrCorrection.M;
    /** The longer side of the picture that is copied or shared (px). */
    static final int PICTURE_SIDE = 1000;

    private CodeDrawing drawing;
    private CodeException error;

    String text() {
        return text;
    }

    CodeType type() {
        return type;
    }

    QrCorrection correction() {
        return correction;
    }

    /** Null when there is no text, or when it cannot be written so ({@link #error()}). */
    CodeDrawing drawing() {
        return drawing;
    }

    /** The code as an SVG file named after its type; null when there is none. */
    VectorPicture vector() {
        return drawing == null ? null : new VectorPicture(type.title, drawing.svg(drawing.scale(PICTURE_SIDE)));
    }

    CodeException error() {
        return error;
    }

    /** What is in the code when it is not exactly the text (an added digit, capital letters); null otherwise. */
    String differentContent() {
        return drawing == null || drawing.content.equals(text) ? null : drawing.content;
    }

    /** False when it is so already. */
    boolean set(String text, CodeType type, QrCorrection correction) {
        if (text.equals(this.text) && type == this.type && correction == this.correction)
            return false;
        touched = true;
        this.text = text;
        this.type = type;
        this.correction = correction;
        drawing = null;
        error = null;
        if (!text.isEmpty())
            try {
                drawing = CodeEncoder.encode(text, type, correction);
            } catch (CodeException e) {
                error = e;
            }
        return true;
    }

    /** To try a kind from the Reference. A text of the person stays, the example comes only into an empty field or over another one. */
    void tryOut(CodeSample sample) {
        set(text.isEmpty() || CodeSample.isSample(text) ? sample.text : text, sample.type, correction);
    }

    // ---------------------------------------------------------------- when the system closes the app in the background

    void save(Bundle out) {
        Bundle state = new Bundle();
        state.putString(TEXT, text);
        state.putString(TYPE, type.name());
        state.putString(CORRECTION, correction.name());
        state.putSerializable(CODES, new ArrayList<>(codes.subList(0, Math.min(codes.size(), KEPT))));
        out.putBundle(STATE, state);
    }

    @SuppressWarnings("unchecked")
    void restore(Bundle saved) {
        Bundle state = saved == null || touched ? null : saved.getBundle(STATE);
        if (state == null)
            return;
        set(state.getString(TEXT, ""), CodeType.valueOf(state.getString(TYPE)), QrCorrection.valueOf(state.getString(CORRECTION)));
        List<ReadCode> kept = (List<ReadCode>) state.getSerializable(CODES);
        if (kept != null)
            add(kept);
    }
}
