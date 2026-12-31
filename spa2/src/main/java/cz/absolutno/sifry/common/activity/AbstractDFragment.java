package cz.absolutno.sifry.common.activity;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import androidx.fragment.app.Fragment;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.EditText;

public abstract class AbstractDFragment extends Fragment {

    protected static final int HAS_COPY = 0x1;
    protected static final int HAS_PASTE = 0x2;
    protected static final int HAS_CLEAR = 0x4;

    protected abstract int getMenuCaps();

    protected String onCopy() {
        return null;
    }

    protected void onPaste(String s) {
    }

    protected void onClear() {
    }

    /** The title of the clear command in the overflow of the bar when it is not "Smazat vše" (the logbook detail deletes one checkpoint). */
    protected CharSequence getClearTitle() {
        return null;
    }

    protected void onPreferencesChanged() {
    }

    protected void onResumeFragments() {
    }

    /** The most commands a fragment may add to the overflow of the bar of the component. */
    public static final int MAX_EXTRA_COMMANDS = 4;

    /**
     * Commands of this fragment for the overflow menu of the bar (in addition to copy, paste, clear): their titles, null
     * for none; at most {@link #MAX_EXTRA_COMMANDS}. A fragment whose commands change calls {@link #invalidateMenu()}.
     */
    protected CharSequence[] getExtraCommands() {
        return null;
    }

    /** One of the commands of {@link #getExtraCommands()} was chosen (the index in that array). */
    protected void onExtraCommand(int index) {
    }

    /** What the menu of the bar offers has changed: the pane reads it again. */
    protected final void invalidateMenu() {
        Fragment parent = getParentFragment();
        if (parent instanceof ComponentFragment)
            ((ComponentFragment) parent).invalidateMenu();
    }

    public boolean saveData(Bundle data) {
        return false;
    }

    public void loadData(Bundle data) {
    }

    // ---------------------------------------------------------------- the keyboard

    /** The keyboard comes up a while after the screen opens: at once the system would not show it yet (ms). */
    private static final long FOCUS_DELAY = 200;

    /** The field was already offered to the user when the screen opened (or the screen was only restored). */
    private boolean focusTaken;

    /** The field to write into as soon as the screen opens, with the keyboard up; null when there is none. */
    protected View getFocusField() {
        return null;
    }

    private final Runnable focusRunnable = new Runnable() {
        public void run() {
            View view = getView();
            View field = (view != null && isResumed()) ? getFocusField() : null;
            // A pane that is not visible does not ask for the keyboard: it would come up over the other one.
            if (field == null || !field.isShown() || !field.requestFocus())
                return;
            InputMethodManager imm = (InputMethodManager) field.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null)
                imm.showSoftInput(field, 0);
        }
    };

    private void takeFocus() {
        View view = getView();
        if (view == null)
            return;
        view.removeCallbacks(focusRunnable);
        view.postDelayed(focusRunnable, FOCUS_DELAY);
    }

    /** The user came back to the pane of this screen: the writing goes on where it stopped. */
    protected void onPaneShown() {
        if (isResumed())
            takeFocus();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null)
            focusTaken = true;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (focusTaken)
            return;
        focusTaken = true;
        takeFocus();
    }

    @Override
    public void onPause() {
        super.onPause();
        View view = getView();
        if (view != null)
            view.removeCallbacks(focusRunnable);
        hideKeyboard();
    }

    /**
     * A field with more lines whose Enter does not add another one but processes the input (as the button next to it):
     * the field itself stays multi-line, only the keyboard is told that it is not.
     */
    protected static void submitByEnter(EditText field, int typeFlags) {
        field.setRawInputType(InputType.TYPE_CLASS_TEXT | typeFlags);
        field.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    }

    /** A drag of the results takes the keyboard away, so that all of them can be seen. */
    @SuppressLint("ClickableViewAccessibility") // the touch itself is left to the view
    protected final void hideKeyboardOnDrag(View results) {
        if (results instanceof AbsListView)
            ((AbsListView) results).setOnScrollListener(new AbsListView.OnScrollListener() {
                public void onScrollStateChanged(AbsListView view, int state) {
                    if (state == SCROLL_STATE_TOUCH_SCROLL)
                        hideKeyboard();
                }

                public void onScroll(AbsListView view, int first, int visible, int total) {
                }
            });
        else if (results != null)
            results.setOnTouchListener(new View.OnTouchListener() {
                public boolean onTouch(View v, MotionEvent event) {
                    if (event.getActionMasked() == MotionEvent.ACTION_MOVE)
                        hideKeyboard();
                    return false;
                }
            });
    }

    /** Takes the soft keyboard away (it belongs to the window, not to the fragment, so it must be done by hand). */
    protected final void hideKeyboard() {
        View view = getView();
        Context context = getContext();
        if (view == null || context == null)
            return;
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null)
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

}
