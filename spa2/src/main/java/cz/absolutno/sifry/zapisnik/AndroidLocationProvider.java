package cz.absolutno.sifry.zapisnik;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * The position of the device from the location service of the system. A fix of the satellites (the GPS provider) is
 * taken at once; the position from the network is only a fallback: when it comes first, the search waits a little for
 * the satellites and then settles for it (a position of an accuracy of tens of meters is better than none, and under a
 * roof the satellites are never found). After {@link #TIMEOUT_MS} the best of what has come, or the last known position
 * if it is recent, is taken; otherwise the search fails.
 *
 * <p>The permission of the location is asked for by the screen before the search; without any of the two permissions
 * the search fails with {@link LocationProvider.Failure#DENIED} at once.
 */
public final class AndroidLocationProvider implements LocationProvider {

    static final long TIMEOUT_MS = 30_000;
    /** How long the position from the network waits for the satellites. */
    static final long NETWORK_GRACE_MS = 8_000;
    /** The last known position older than this is not taken. */
    static final long LAST_KNOWN_MAX_AGE_MS = 10 * 60_000;

    private final Context context;

    public AndroidLocationProvider(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Whether the app may use the position at all (the precise or the approximate permission). */
    public static boolean isPermitted(Context context) {
        return granted(context, Manifest.permission.ACCESS_FINE_LOCATION)
                || granted(context, Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    private static boolean granted(Context context, String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public Search locate(final Callback callback) {
        final LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        final boolean fine = granted(context, Manifest.permission.ACCESS_FINE_LOCATION);
        final boolean coarse = granted(context, Manifest.permission.ACCESS_COARSE_LOCATION);
        if (manager == null || (!fine && !coarse)) {
            callback.onFailure(Failure.DENIED);
            return new Finished();
        }
        final List<String> providers = new ArrayList<>();
        try {
            if (fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                providers.add(LocationManager.GPS_PROVIDER);
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                providers.add(LocationManager.NETWORK_PROVIDER);
        } catch (SecurityException e) {
            callback.onFailure(Failure.DENIED);
            return new Finished();
        }
        if (providers.isEmpty()) {
            callback.onFailure(Failure.UNAVAILABLE);
            return new Finished();
        }
        Running running = new Running(manager, providers, callback);
        running.start();
        return running;
    }

    private static final class Finished implements Search {
        public void cancel() {
        }
    }

    private static final class Running implements Search, LocationListener {
        private final LocationManager manager;
        private final List<String> providers;
        private final Callback callback;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private boolean done;
        private Location best;
        private boolean graceStarted;

        private final Runnable timeout = new Runnable() {
            public void run() {
                finishWithBest();
            }
        };
        private final Runnable grace = new Runnable() {
            public void run() {
                if (best != null)
                    deliver(best);
            }
        };

        Running(LocationManager manager, List<String> providers, Callback callback) {
            this.manager = manager;
            this.providers = providers;
            this.callback = callback;
        }

        void start() {
            try {
                for (String p : providers)
                    manager.requestLocationUpdates(p, 0L, 0f, this, Looper.getMainLooper());
            } catch (SecurityException e) {
                stop();
                done = true;
                callback.onFailure(Failure.DENIED);
                return;
            } catch (RuntimeException e) {
                stop();
                done = true;
                callback.onFailure(Failure.UNAVAILABLE);
                return;
            }
            handler.postDelayed(timeout, TIMEOUT_MS);
        }

        // removeUpdates needs no permission of its own (lint asks for one only below API 23); it is reached only after the updates were requested with it
        @SuppressLint("MissingPermission")
        private void stop() {
            handler.removeCallbacks(timeout);
            handler.removeCallbacks(grace);
            try {
                manager.removeUpdates(this);
            } catch (RuntimeException e) {
                // nothing to remove
            }
        }

        private void deliver(Location location) {
            if (done)
                return;
            done = true;
            stop();
            callback.onLocation(new GPSCoordinate(location.getLatitude(), location.getLongitude()));
        }

        private void finishWithBest() {
            if (done)
                return;
            Location result = best;
            if (result == null)
                result = lastKnown();
            if (result != null) {
                deliver(result);
            } else {
                done = true;
                stop();
                callback.onFailure(Failure.UNAVAILABLE);
            }
        }

        private Location lastKnown() {
            Location newest = null;
            long now = System.currentTimeMillis();
            for (String p : providers) {
                try {
                    Location l = manager.getLastKnownLocation(p);
                    if (l != null && now - l.getTime() <= LAST_KNOWN_MAX_AGE_MS && (newest == null || l.getTime() > newest.getTime()))
                        newest = l;
                } catch (RuntimeException e) {
                    // not allowed or not available: skip
                }
            }
            return newest;
        }

        public void cancel() {
            done = true;
            stop();
        }

        // LocationListener

        public void onLocationChanged(Location location) {
            if (done || location == null)
                return;
            if (LocationManager.GPS_PROVIDER.equals(location.getProvider())) {
                deliver(location);
                return;
            }
            if (best == null || (location.hasAccuracy() && (!best.hasAccuracy() || location.getAccuracy() < best.getAccuracy())))
                best = location;
            if (!providers.contains(LocationManager.GPS_PROVIDER)) {
                deliver(best);
            } else if (!graceStarted) {
                graceStarted = true;
                handler.postDelayed(grace, NETWORK_GRACE_MS);
            }
        }

        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        public void onProviderEnabled(String provider) {
        }

        public void onProviderDisabled(String provider) {
        }
    }
}
