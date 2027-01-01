package cz.absolutno.sifry.regexp;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import cz.absolutno.sifry.R;

/**
 * The card that stands in place of the Dictionary Search component until the Czech dictionary is downloaded: an
 * explanation, the Download button, the progress and a possible error. It only shows {@link DictionaryLibrary}'s
 * state and passes the clicks on to it.
 */
final class DictionaryCard {

    private final Context context;
    private final TextView body;
    private final Button download;
    private final View progressGroup;
    private final ProgressBar progressBar;
    private final TextView progressText;
    private final View verifyGroup;
    private final TextView error;
    private DownloadableDictionary dictionary;

    DictionaryCard(View root) {
        context = root.getContext();
        body = root.findViewById(R.id.tvDictBody);
        download = root.findViewById(R.id.btDictDownload);
        progressGroup = root.findViewById(R.id.llDictProgress);
        progressBar = root.findViewById(R.id.pbDictProgress);
        progressText = root.findViewById(R.id.tvDictProgress);
        verifyGroup = root.findViewById(R.id.llDictVerify);
        error = root.findViewById(R.id.tvDictError);

        download.setOnClickListener(v -> {
            if (dictionary != null)
                Dictionaries.library().start(dictionary);
        });
        root.findViewById(R.id.btDictCancel).setOnClickListener(v -> {
            if (dictionary != null)
                Dictionaries.library().cancel(dictionary);
        });
    }

    /** Shows the state of the dictionary that has to be downloaded. */
    void bind(DownloadableDictionary dictionary, DictionaryLibrary.State state) {
        this.dictionary = dictionary;
        String size = DictionaryText.size(context, dictionary.size);
        body.setText(context.getString(R.string.tDictNeedBody, size));

        boolean idle = state.kind == DictionaryLibrary.Kind.NOT_INSTALLED || state.kind == DictionaryLibrary.Kind.FAILED;
        download.setVisibility(idle ? View.VISIBLE : View.GONE);
        download.setText(state.kind == DictionaryLibrary.Kind.FAILED
                ? context.getString(R.string.tDictRetry)
                : context.getString(R.string.tDictDownload, size));
        progressGroup.setVisibility(state.kind == DictionaryLibrary.Kind.DOWNLOADING ? View.VISIBLE : View.GONE);
        verifyGroup.setVisibility(state.kind == DictionaryLibrary.Kind.VERIFYING ? View.VISIBLE : View.GONE);
        if (state.kind == DictionaryLibrary.Kind.FAILED && state.failure != null) {
            error.setText(DictionaryText.message(context, state.failure));
            error.setVisibility(View.VISIBLE);
        } else {
            error.setVisibility(View.GONE);
        }
        if (state.kind == DictionaryLibrary.Kind.DOWNLOADING) {
            long expected = Math.max(state.expected, 1);
            progressBar.setProgress((int) (Math.min(state.received, expected) * 1000 / expected));
            progressText.setText(DictionaryText.progress(context, state));
        }
    }

}
