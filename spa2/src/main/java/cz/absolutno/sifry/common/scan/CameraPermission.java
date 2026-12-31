package cz.absolutno.sifry.common.scan;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

import cz.absolutno.sifry.R;

/** The permission to use the camera: for the scanners of codes, and (since the app declares it) for the camera app too. */
public final class CameraPermission {

    private CameraPermission() {
    }

    public static boolean hasCamera(Context c) {
        return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
    }

    public static boolean isGranted(Context c) {
        return ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    /** After a refusal the system may not ask any more: the only way is through its settings. */
    public static void showDenied(Activity a) {
        new AlertDialog.Builder(a)
                .setMessage(R.string.tScanDenied)
                .setPositiveButton(R.string.tZGpsSettings, (d, which) -> openAppSettings(a))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void openAppSettings(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.getPackageName(), null)));
        } catch (ActivityNotFoundException e) {
            // no settings screen to open: the message stays
        }
    }
}
