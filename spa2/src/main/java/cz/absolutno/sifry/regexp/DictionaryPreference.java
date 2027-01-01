package cz.absolutno.sifry.regexp;

import android.app.AlertDialog;
import android.content.Context;
import android.preference.Preference;
import android.util.AttributeSet;

import cz.absolutno.sifry.R;

/**
 * Row of the Dictionary Search settings for the downloaded Czech dictionary: its state, and a click downloads it,
 * cancels the download, retries after a failure or (after a confirmation) deletes the dictionary from the device.
 * It is not a stored setting; the settings screen calls {@link #attach()} and {@link #detach()} while it is shown.
 */
@SuppressWarnings("deprecation")
public final class DictionaryPreference extends Preference implements DictionaryLibrary.Listener {

    private final DownloadableDictionary dictionary = DownloadableDictionary.CZECH;

    public DictionaryPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        setPersistent(false);
    }

    /** The settings screen is shown: follow the state of the dictionary. */
    public void attach() {
        DictionaryLibrary library = Dictionaries.library();
        library.addListener(this);
        refresh(library.state(dictionary));
    }

    public void detach() {
        Dictionaries.library().removeListener(this);
    }

    @Override
    public void onDictionaryStateChanged(DownloadableDictionary changed, DictionaryLibrary.State state) {
        if (changed.equals(dictionary))
            refresh(state);
    }

    @Override
    protected void onClick() {
        final DictionaryLibrary library = Dictionaries.library();
        switch (library.state(dictionary).kind) {
            case NOT_INSTALLED:
            case FAILED:
                library.start(dictionary);
                break;
            case DOWNLOADING:
                library.cancel(dictionary);
                break;
            case INSTALLED:
                Context context = getContext();
                new AlertDialog.Builder(context)
                        .setTitle(R.string.tDictDeleteQ)
                        .setMessage(context.getString(R.string.tDictDeleteInfo,
                                DictionaryText.size(context, dictionary.size)))
                        .setPositiveButton(R.string.tDictDelete, (d, which) -> library.remove(dictionary))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
                break;
            default:
                break; // being verified: it takes a fraction of a second
        }
    }

    /** The first line says what the state is, the second what a click does. */
    private void refresh(DictionaryLibrary.State state) {
        Context context = getContext();
        String size = DictionaryText.size(context, dictionary.size);
        String text;
        switch (state.kind) {
            case INSTALLED:
                text = context.getString(R.string.tDictInstalled, size) + "\n" + context.getString(R.string.tDictDelete);
                break;
            case DOWNLOADING:
                text = DictionaryText.progress(context, state) + "\n" + context.getString(R.string.tDictCancel);
                break;
            case VERIFYING:
                text = context.getString(R.string.tDictVerifying);
                break;
            case FAILED:
                text = (state.failure != null ? DictionaryText.message(context, state.failure) : "")
                        + "\n" + context.getString(R.string.tDictRetry);
                break;
            default:
                text = context.getString(R.string.tDictNotInstalled) + "\n" + context.getString(R.string.tDictDownload, size);
                break;
        }
        setSummary(text);
    }

}
