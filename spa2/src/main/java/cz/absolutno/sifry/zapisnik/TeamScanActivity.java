package cz.absolutno.sifry.zapisnik;

import android.content.Intent;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.scan.ScanActivity;
import cz.absolutno.sifry.common.scan.ScanCamera;

/** Scans the QR code with the link to a team game; any other code is only refused. The result is {@link #EXTRA_TEXT}. */
public final class TeamScanActivity extends ScanActivity<String> {

    static final String EXTRA_TEXT = "text";

    @Override
    protected int title() {
        return R.string.tZTeamScan;
    }

    @Override
    protected int hint() {
        return R.string.tZTeamScanHint;
    }

    @Override
    protected int refusal() {
        return R.string.tZTeamBadLink;
    }

    @Override
    protected ScanCamera.Reader<String> reader() {
        return new ScanCamera.Reader<String>() {
            public int wantedPixels() {
                return QrDecoder.WANTED_PIXELS;
            }

            public String read(byte[] data, int width, int height, int turn, int frameSide) {
                return QrDecoder.decode(data, width, height);
            }
        };
    }

    @Override
    protected boolean accept(String text) {
        if (TeamLink.parse(text) == null)
            return false;
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_TEXT, text));
        return true;
    }
}
