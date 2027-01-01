package cz.absolutno.sifry.common.activity;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.core.content.FileProvider;
import androidx.fragment.app.FragmentActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.zapisnik.SaveToStationFragment;

/** A picture that was tapped; it is in a PNG file, and in an SVG file as well when the component can make one. */
public final class BitmapFragment extends SolutionFragment {

    /** The picture in the clipboard has a file of its own: the next picture to be shown must not replace it there. */
    private static final String COPIED = "copied.png";
    private static final String VECTOR = "export.svg";

    /** @param vector the same picture as a vector, offered for sharing; may be null */
    public static void show(FragmentActivity activity, Bitmap picture, VectorPicture vector) {
        if (activity.getSupportFragmentManager().isStateSaved())
            return;
        File file = export(activity, picture);
        if (file == null)
            return;
        Bundle args = new Bundle();
        args.putString(App.VSTUP, file.toString());
        args.putInt(App.VSTUP1, picture.getWidth());
        args.putInt(App.VSTUP2, picture.getHeight());
        if (vector != null && export(activity, vector))
            args.putString(App.VSTUP3, vector.name);
        BitmapFragment dialog = new BitmapFragment();
        dialog.setArguments(args);
        dialog.show(activity.getSupportFragmentManager(), "copy");
    }

    private static File export(Context context, Bitmap picture) {
        File file = context.getFileStreamPath(context.getString(R.string.tmpBitmapName));
        try (OutputStream out = new FileOutputStream(file)) {
            return picture.compress(Bitmap.CompressFormat.PNG, 100, out) ? file : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static boolean export(Context context, VectorPicture picture) {
        try (OutputStream out = new FileOutputStream(context.getFileStreamPath(VECTOR))) {
            out.write(picture.svg.getBytes("UTF-8"));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean copy(Context context, File file) {
        File copied = context.getFileStreamPath(COPIED);
        try (InputStream in = new FileInputStream(file); OutputStream out = new FileOutputStream(copied)) {
            byte[] buffer = new byte[16 * 1024];
            for (int n = in.read(buffer); n > 0; n = in.read(buffer))
                out.write(buffer, 0, n);
        } catch (IOException e) {
            return false;
        }
        //noinspection ConstantConditions
        ((ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(
                ClipData.newUri(context.getContentResolver(), file.getName(), uri(context, copied)));
        return true;
    }

    private static Intent shareVector(Context context, String name) {
        return share(FileProvider.getUriForFile(context, App.fileProviderAuthority(context), context.getFileStreamPath(VECTOR),
                name + ".svg"), "image/svg+xml");
    }

    private static Intent share(Context context, File file) {
        return share(uri(context, file), "image/png");
    }

    private static Intent share(Uri uri, String type) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.setType(type);
        // Without the grant (and the clip data, for the chooser's preview) other apps
        // cannot read the file from the FileProvider.
        intent.setClipData(ClipData.newRawUri("", uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return intent;
    }

    /** Asks at the button in which format the picture is to be shared. */
    private static void chooseFormat(View button, Runnable picture, Runnable vector) {
        PopupMenu popup = new PopupMenu(button.getContext(), button);
        popup.getMenu().add(0, 0, 0, R.string.tSharePNG);
        popup.getMenu().add(0, 1, 1, R.string.tShareSVG);
        popup.setOnMenuItemClickListener(item -> {
            (item.getItemId() == 0 ? picture : vector).run();
            return true;
        });
        popup.show();
    }

    private static Uri uri(Context context, File file) {
        return FileProvider.getUriForFile(context, App.fileProviderAuthority(context), file);
    }

    private File file() {
        return new File(requireArguments().getString(App.VSTUP));
    }

    @Override
    protected void describe(View content, TextView message) {
        int w = requireArguments().getInt(App.VSTUP1), h = requireArguments().getInt(App.VSTUP2);
        message.setText(getString(R.string.patBitmapCap, w, h, file().length()));
        ImageView picture = content.findViewById(R.id.sdPicture);
        picture.setImageBitmap(BitmapFactory.decodeFile(file().toString()));
        picture.setVisibility(View.VISIBLE);
    }

    @Override
    protected void copy(Context context) {
        if (!copy(context, file()))
            Utils.toast(R.string.tErrCopyPicture);
    }

    @Override
    protected void share(View button) {
        String vector = requireArguments().getString(App.VSTUP3);
        if (vector == null)
            super.share(button);
        else
            chooseFormat(button, () -> super.share(button), () -> send(shareVector(requireContext(), vector)));
    }

    @Override
    protected Intent share(Context context) {
        return share(context, file());
    }

    @Override
    protected void save() {
        SaveToStationFragment.show(getChildFragmentManager(), null, file().toString());
    }

}
