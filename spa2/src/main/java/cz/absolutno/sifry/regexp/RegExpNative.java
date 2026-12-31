package cz.absolutno.sifry.regexp;

import android.content.res.AssetManager;

import cz.absolutno.sifry.App;

public final class RegExpNative {

    static {
        System.loadLibrary("regrep");
    }

    public static final class Progress {
        public static final int RUN = 0;
        public static final int ERR = 1;
        public static final int MATCHES = 2;
        public static final int POS = 3;
        public static final int SIZE = 4;
    }

    @SuppressWarnings("FieldCanBeLocal")
    private final AssetManager mgr; // We need to keep an explicit reference as long as re is running.

    private native void init(AssetManager mgr, String fn);

    private native void swtch(String fn);

    public native void free();

    private native void nativeFinalize();

    public native void startThread(String re[]);

    public native void stopThread();

    public native boolean isRunning();

    public native int[] getProgress();

    public native String getResult(int ix);

    public native String getError();

    /**
     * @param source what to search: the path of an asset ({@code raw/en.canon}) or, when it starts with a slash, the
     *               absolute path of a downloaded dictionary file (gzip); see {@link Dictionaries#sourceFor}
     */
    public RegExpNative(String source) {
        mgr = App.getContext().getAssets();
        init(mgr, source);
    }

    public void switchSource(String source) {
        swtch(source);
    }

    @Override
    public void finalize() throws Throwable {
        super.finalize();
        nativeFinalize();
    }

}
