package cz.absolutno.sifry.common.history;

import androidx.lifecycle.ViewModel;

/** Keeps the history of a component as long as the component is open (also when the screen is turned). */
public final class DecodeHistoryModel extends ViewModel {

    public final DecodeHistory history = new DecodeHistory();

}
