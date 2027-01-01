package cz.absolutno.sifry.kody;

import android.content.Intent;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.scan.ScanActivity;
import cz.absolutno.sifry.common.scan.ScanCamera;

/** Scans any code the app can read; the result is {@link #EXTRA_CODE}, a {@link ReadCode}. */
public final class CodeScanActivity extends ScanActivity<ReadCode> {

    static final String EXTRA_CODE = "code";

    @Override
    protected int title() {
        return R.string.cptKody;
    }

    @Override
    protected int hint() {
        return R.string.tKodyScanHint;
    }

    @Override
    protected ScanCamera.Reader<ReadCode> reader() {
        return new CodeAim();
    }

    @Override
    protected boolean accept(ReadCode code) {
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_CODE, code));
        return true;
    }
}
