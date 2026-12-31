package cz.absolutno.sifry.zapisnik;

import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * One checkpoint of the logbook: a title, a code, the time of arrival and departure, the solution, a specification
 * and a remark, plus the GPS position as a text. It replaces the old {@link Stanoviste}, which was only a bag of
 * fields saved by Java serialization. The {@link #id} never changes: the files that belong to the checkpoint and the
 * archive refer to it.
 *
 * <p>The fields are plain; {@link ZapisnikModel} is the one that keeps the saved copy in step, always by replacing a
 * checkpoint with a changed {@link #copy()}.
 */
public final class Checkpoint {

    /** The two times of a checkpoint. */
    public enum Time {
        ARRIVAL, DEPARTURE
    }

    public final String id;
    public String nazev = "";
    public String heslo = "";
    /** Milliseconds since 1970, or null when the checkpoint has no time of arrival. */
    public Long prichod;
    /** Milliseconds since 1970, or null when the checkpoint has no time of departure. */
    public Long odchod;
    public String reseni = "";
    public String upres = "";
    public String pozn = "";
    /** The coordinates as the person wrote them or as the app filled them in ({@link GPSCoordinate} reads them). */
    public String gps = "";

    public Checkpoint() {
        this(Wire.newId());
    }

    public Checkpoint(String id) {
        this.id = Wire.normalId(id);
    }

    public Checkpoint copy() {
        Checkpoint c = new Checkpoint(id);
        c.nazev = nazev;
        c.heslo = heslo;
        c.prichod = prichod;
        c.odchod = odchod;
        c.reseni = reseni;
        c.upres = upres;
        c.pozn = pozn;
        c.gps = gps;
        return c;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Checkpoint))
            return false;
        Checkpoint c = (Checkpoint) o;
        return id.equals(c.id) && nazev.equals(c.nazev) && heslo.equals(c.heslo) && same(prichod, c.prichod)
                && same(odchod, c.odchod) && reseni.equals(c.reseni) && upres.equals(c.upres) && pozn.equals(c.pozn)
                && gps.equals(c.gps);
    }

    private static boolean same(Long a, Long b) {
        return a == null ? b == null : a.equals(b);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    /** The list shows "…" for a checkpoint with a specification or a remark. */
    public boolean hasNote() {
        return !pozn.isEmpty() || !upres.isEmpty();
    }

    /**
     * The list shows a pin for a checkpoint with coordinates written down (any, even those the app does not
     * understand: the field is there for people to note down what the game told them).
     */
    public boolean hasGPS() {
        return !gps.trim().isEmpty();
    }

    // ---------------------------------------------------------------- times

    public Long time(Time which) {
        return which == Time.ARRIVAL ? prichod : odchod;
    }

    private void assign(Time which, Long value) {
        if (which == Time.ARRIVAL)
            prichod = value;
        else
            odchod = value;
    }

    /**
     * Turns a time on or off. Turning on fills in the current time (turning on a time that is on does not change it);
     * a time that is off stays empty, and the record is saved without it.
     */
    public void setTime(Time which, boolean on, long now, TimeZone tz) {
        Long current = time(which);
        assign(which, on ? (current != null ? current : Long.valueOf(minute(now, tz))) : null);
    }

    /** Sets a time to what was picked (the date and time pickers). */
    public void setTime(Time which, long when, TimeZone tz) {
        assign(which, minute(when, tz));
    }

    /** Takes the blanks and line breaks around the position away; done once the field is finished, not while typing. */
    public void trimGPS() {
        gps = gps.trim();
    }

    /** The date and time rounded down to whole minutes (the seconds are not shown anywhere). */
    public static long minute(long ms, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(ms);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static DateFormat formatter(boolean withDate, Locale locale, TimeZone tz) {
        DateFormat df = withDate
                ? DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
                : DateFormat.getTimeInstance(DateFormat.SHORT, locale);
        df.setTimeZone(tz);
        return df;
    }

    private static boolean sameDay(long a, long b, TimeZone tz) {
        Calendar ca = Calendar.getInstance(tz);
        Calendar cb = Calendar.getInstance(tz);
        ca.setTimeInMillis(a);
        cb.setTimeInMillis(b);
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR);
    }

    /**
     * The time "arrival – departure". A time without the date is used only when the event falls on the same day as the
     * previous one (the arrival: today); otherwise a short date is added. A missing time is "?". The original compared
     * only the day of the year, so events a year later were shown without the date; here the whole date is compared.
     */
    public String fmtCas(long now, Locale locale, TimeZone tz) {
        if (prichod == null && odchod == null)
            return "";
        DateFormat timeOnly = formatter(false, locale, tz);
        DateFormat dateTime = formatter(true, locale, tz);
        StringBuilder sb = new StringBuilder();
        long reference = now;
        if (prichod != null) {
            sb.append((sameDay(prichod, reference, tz) ? timeOnly : dateTime).format(new Date(prichod)));
            reference = prichod;
        } else {
            sb.append('?');
        }
        sb.append(" – ");
        if (odchod != null)
            sb.append((sameDay(odchod, reference, tz) ? timeOnly : dateTime).format(new Date(odchod)));
        else
            sb.append('?');
        return sb.toString();
    }

    /** The text of a time on the button in the detail: today only the hours and minutes, another day the date too. */
    public static String fmtTime(long when, long now, Locale locale, TimeZone tz) {
        return formatter(!sameDay(when, now, tz), locale, tz).format(new Date(when));
    }

    // ---------------------------------------------------------------- the older format

    Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("nazev", nazev);
        m.put("heslo", heslo);
        m.put("prichod", prichod);
        m.put("odchod", odchod);
        m.put("reseni", reseni);
        m.put("upres", upres);
        m.put("pozn", pozn);
        m.put("gps", gps);
        return m;
    }

    /**
     * Reads a checkpoint of the older format (before the synchronization; see {@link LogbookDocument#migrated}). A missing
     * field gets its default.
     */
    static Checkpoint fromJson(Map<?, ?> m) {
        String id = Json.string(m, "id", null);
        if (id == null || id.isEmpty())
            id = Wire.newId();
        Checkpoint c = new Checkpoint(id);
        c.nazev = Json.string(m, "nazev", "");
        c.heslo = Json.string(m, "heslo", "");
        c.prichod = Json.number(m, "prichod");
        c.odchod = Json.number(m, "odchod");
        c.reseni = Json.string(m, "reseni", "");
        c.upres = Json.string(m, "upres", "");
        c.pozn = Json.string(m, "pozn", "");
        c.gps = Json.string(m, "gps", "");
        return c;
    }
}
