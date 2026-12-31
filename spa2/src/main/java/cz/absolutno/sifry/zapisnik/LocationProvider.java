package cz.absolutno.sifry.zapisnik;

/**
 * Finds the current position of the device. The logbook asks for it when a checkpoint is created (if the person
 * wants so) and when the person taps the button next to the empty GPS field. The real provider
 * ({@link AndroidLocationProvider}) uses the location service of the system; the tests of the logbook use a fake one.
 */
public interface LocationProvider {

    /** Why the position could not be found. */
    enum Failure {
        /** The app is not allowed to use the location (the permission, or the location service is off for the app). */
        DENIED,
        /** The position could not be found (no signal, no location service, a timeout). */
        UNAVAILABLE
    }

    interface Callback {
        /** The position was found. Called on the main thread, at most once. */
        void onLocation(GPSCoordinate coordinate);

        /** The search failed. Called on the main thread, at most once. */
        void onFailure(Failure failure);
    }

    /** A search that is running; a cancelled search calls neither of the callbacks. */
    interface Search {
        void cancel();
    }

    /** Starts a search for the current position and returns at once. */
    Search locate(Callback callback);
}
