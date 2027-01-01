package cz.absolutno.sifry.panels;

import androidx.fragment.app.Fragment;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.braille.BrailleComponent;
import cz.absolutno.sifry.cisla.CislaComponent;
import cz.absolutno.sifry.common.activity.ComponentFragment;
import cz.absolutno.sifry.frekvence.FrekvComponent;
import cz.absolutno.sifry.kalendar.KalendarComponent;
import cz.absolutno.sifry.kody.KodyComponent;
import cz.absolutno.sifry.morse.MorseComponent;
import cz.absolutno.sifry.regexp.RegExpComponent;
import cz.absolutno.sifry.semafor.SemaforComponent;
import cz.absolutno.sifry.substituce.SubstComponent;
import cz.absolutno.sifry.tabulky.TabulkyComponent;
import cz.absolutno.sifry.transpozice.TransComponent;
import cz.absolutno.sifry.vlajky.VlajkyComponent;
import cz.absolutno.sifry.zapisnik.ZapisnikComponent;

/**
 * The components of the app in the order of the tiles of the main menu. The number of a component
 * ({@link #ordinal()}) is what {@link PanelModel} remembers about the pane in which it is open.
 */
public enum Component {

    MORSE(R.string.cptMorse, R.string.cptMorse, R.raw.ic_morse, MorseComponent.class),
    BRAILLE(R.string.cptBraille, R.string.cptBraille, R.raw.ic_braille, BrailleComponent.class),
    CISLA(R.string.cptCisla, R.string.cptCisla, R.raw.ic_cisla, CislaComponent.class),
    SEMAFOR(R.string.cptSemafor, R.string.cptSemafor, R.raw.ic_semafor, SemaforComponent.class),
    /** The tile says more than the title of the screen. */
    TABULKY(R.string.cptPolskyTabulky, R.string.cptTabulky, R.raw.ic_polsky, TabulkyComponent.class),
    VLAJKY(R.string.cptVlajky, R.string.cptVlajky, R.raw.ic_vlajky, VlajkyComponent.class),
    SUBST(R.string.cptSubst, R.string.cptSubst, R.raw.ic_subst, SubstComponent.class),
    TRANS(R.string.cptTrans, R.string.cptTrans, R.raw.ic_trans, TransComponent.class),
    FREKV(R.string.cptFrekv, R.string.cptFrekv, R.raw.ic_frekv, FrekvComponent.class),
    KALENDAR(R.string.cptKalendar, R.string.cptKalendar, R.raw.ic_kalendar, KalendarComponent.class),
    ZAPISNIK(R.string.cptZapisnik, R.string.cptZapisnik, R.raw.ic_zapisnik, ZapisnikComponent.class),
    REGEXP(R.string.cptRegExp, R.string.cptRegExp, R.raw.ic_regexp, RegExpComponent.class),
    KODY(R.string.cptKody, R.string.cptKody, R.raw.ic_kody, KodyComponent.class);

    /** Caption of the tile in the main menu. */
    public final int caption;
    /** Title in the bar of the pane while the component is open. */
    public final int title;
    /** The icon of the tile (SVG). */
    public final int tileIcon;
    private final Class<? extends ComponentFragment> cls;

    Component(int caption, int title, int tileIcon, Class<? extends ComponentFragment> cls) {
        this.caption = caption;
        this.title = title;
        this.tileIcon = tileIcon;
        this.cls = cls;
    }

    /** A new component to put into a pane. */
    public ComponentFragment newFragment() {
        try {
            return cls.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** The component with this number, or null (the number {@link PanelModel#NONE} included). */
    public static Component at(int index) {
        Component[] all = values();
        return (index >= 0 && index < all.length) ? all[index] : null;
    }

    /** The component that this fragment is, or null for any other fragment. */
    public static Component of(Fragment fragment) {
        if (fragment == null)
            return null;
        for (Component c : values())
            if (c.cls == fragment.getClass())
                return c;
        return null;
    }

}
