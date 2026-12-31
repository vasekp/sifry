package cz.absolutno.sifry.vlajky;

import android.content.res.AssetManager;

import com.larvalabs.svgandroid.SVG;
import com.larvalabs.svgandroid.SVGBuilder;
import com.larvalabs.svgandroid.SVGParseException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;

public class VlajkySVGs {

    private static SoftReference<VlajkySVGs> soft = null;

    public static VlajkySVGs getInstance() {
        VlajkySVGs ref;
        if (soft == null || soft.get() == null) {
            ref = new VlajkySVGs();
            soft = new SoftReference<>(ref);
        } else {
            ref = soft.get();
        }
        return ref;
    }


    private static SVG[] pismena, cislaICS, cislaNATO;

    private VlajkySVGs() {
        AssetManager assets = App.getContext().getAssets();

        pismena = new SVG[26];
        for (char c = 'a'; c <= 'z'; c++) {
            try {
                pismena[c - 'a'] = new SVGBuilder().readFromAsset(assets, "vlajky/pismena/" + c + ".svg").build();
            } catch (SVGParseException | IOException e) {
                e.printStackTrace();
            }
        }

        cislaICS = new SVG[10];
        cislaNATO = new SVG[10];
        for (char c = '0'; c <= '9'; c++) {
            try {
                cislaICS[c - '0'] = new SVGBuilder().readFromAsset(assets, "vlajky/cisla1/" + c + ".svg").build();
                cislaNATO[c - '0'] = new SVGBuilder().readFromAsset(assets, "vlajky/cisla2/" + c + ".svg").build();
            } catch (SVGParseException | IOException e) {
                e.printStackTrace();
            }
        }
    }

    public SVG getChar(char c) {
        if (c >= 'A' && c <= 'Z')
            return pismena[c - 'A'];
        else if (c >= '0' && c <= '9')
            return cislaICS[c - '0'];
        else
            return null;
    }

    /** The file of the flag that {@link #getChar} shows. */
    static FlagSource source(char c) {
        String file = c >= 'A' && c <= 'Z' ? "pismena/" + (char) (c - 'A' + 'a') : "cisla1/" + c;
        try (InputStream in = App.getContext().getAssets().open("vlajky/" + file + ".svg")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            for (int n = in.read(buffer); n > 0; n = in.read(buffer))
                out.write(buffer, 0, n);
            return new FlagSource(out.toString("UTF-8"));
        } catch (IOException e) {
            throw new IllegalStateException(file, e);
        }
    }

    public SVG get(int set, int ix) {
        if (set == R.id.idVRPismena)
            return pismena[ix];
        else if (set == R.id.idVRCislaICS)
            return cislaICS[ix];
        else if (set == R.id.idVRCislaNATO)
            return cislaNATO[ix];
        else
            throw new IllegalArgumentException();
    }

}
