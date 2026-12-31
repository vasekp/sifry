package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

public class CheckpointTest {

    private static final TimeZone TZ = TimeZone.getTimeZone("Europe/Prague");
    private static final Locale CS = new Locale("cs", "CZ");

    static long date(int y, int mo, int d, int h, int mi, int s) {
        GregorianCalendar c = new GregorianCalendar(TZ, CS);
        c.clear();
        c.set(y, mo - 1, d, h, mi, s);
        return c.getTimeInMillis();
    }

    static long date(int y, int mo, int d, int h, int mi) {
        return date(y, mo, d, h, mi, 0);
    }

    static long date(int y, int mo, int d) {
        return date(y, mo, d, 0, 0, 0);
    }

    private static Checkpoint cp(String name) {
        Checkpoint c = new Checkpoint();
        c.nazev = name;
        return c;
    }

    private static String text(Checkpoint c, long now) {
        return c.fmtCas(now, CS, TZ);
    }

    // ---------------------------------------------------------------- time in the list

    @Test
    public void timeTextEmptyWithoutTimes() {
        assertEquals("", text(cp("A"), date(2026, 12, 5, 12, 0)));
    }

    @Test
    public void timeTextTodayShowsOnlyTimes() {
        Checkpoint c = cp("A");
        c.prichod = date(2026, 12, 5, 10, 30);
        c.odchod = date(2026, 12, 5, 11, 45);
        assertEquals("10:30 – 11:45", text(c, date(2026, 12, 5, 12, 0)));
    }

    @Test
    public void timeTextMissingDepartureOrArrival() {
        Checkpoint arrival = cp("A");
        arrival.prichod = date(2026, 12, 5, 10, 30);
        assertEquals("10:30 – ?", text(arrival, date(2026, 12, 5, 12, 0)));
        Checkpoint departure = cp("A");
        departure.odchod = date(2026, 12, 5, 11, 45);
        assertEquals("? – 11:45", text(departure, date(2026, 12, 5, 12, 0)));
    }

    @Test
    public void timeTextOtherDayAddsDate() {
        Checkpoint c = cp("A");
        c.prichod = date(2026, 12, 4, 23, 10);
        c.odchod = date(2026, 12, 5, 0, 20);
        String[] parts = text(c, date(2026, 12, 5, 12, 0)).split(" – ");
        assertEquals(2, parts.length);
        // The date is added to both: the arrival is not today, the departure not on the day of the arrival.
        assertTrue(parts[0], parts[0].endsWith("23:10") && parts[0].length() > "23:10".length());
        assertTrue(parts[1], parts[1].endsWith("0:20") && parts[1].length() > "0:20".length());
    }

    /** A departure on the same day as a past arrival is shown by the time only. */
    @Test
    public void timeTextDepartureSameDayAsPastArrival() {
        Checkpoint c = cp("A");
        c.prichod = date(2026, 11, 20, 10, 0);
        c.odchod = date(2026, 11, 20, 12, 0);
        String[] parts = text(c, date(2026, 12, 5, 12, 0)).split(" – ");
        assertEquals(2, parts.length);
        assertTrue(parts[0], parts[0].length() > "10:00".length());
        assertEquals("12:00", parts[1]);
    }

    /** The same day of the year a year earlier has to show the date (the original compared only the day of the year). */
    @Test
    public void timeTextSameDayOfYearInPreviousYearShowsDate() {
        Checkpoint c = cp("A");
        c.prichod = date(2025, 12, 5, 10, 30);
        String t = text(c, date(2026, 12, 5, 12, 0));
        assertNotEquals("10:30 – ?", t);
        assertTrue(t, t.length() > "10:30 – ?".length());
    }

    @Test
    public void noteMarker() {
        assertFalse(cp("A").hasNote());
        Checkpoint upres = cp("A");
        upres.upres = "x";
        assertTrue(upres.hasNote());
        Checkpoint pozn = cp("A");
        pozn.pozn = "x";
        assertTrue(pozn.hasNote());
        Checkpoint other = cp("A");
        other.heslo = "h";
        other.reseni = "r";
        assertFalse(other.hasNote());
    }

    // ---------------------------------------------------------------- times set in the detail

    /** Turning a time on fills in the time of switching on (without seconds). */
    @Test
    public void switchingDepartureOnFillsCurrentTime() {
        Checkpoint c = cp("A");
        c.prichod = date(2026, 12, 5, 10, 30);
        assertNull(c.time(Checkpoint.Time.DEPARTURE));
        c.setTime(Checkpoint.Time.DEPARTURE, true, date(2026, 12, 5, 11, 20, 40), TZ);
        assertEquals(Long.valueOf(date(2026, 12, 5, 11, 20)), c.odchod);
        assertEquals(Long.valueOf(date(2026, 12, 5, 10, 30)), c.prichod);
    }

    @Test
    public void switchingAgainRefreshesTimeButRepeatedOnKeepsIt() {
        Checkpoint c = cp("A");
        c.prichod = date(2026, 12, 5, 10, 30);
        c.setTime(Checkpoint.Time.DEPARTURE, true, date(2026, 12, 5, 11, 5), TZ);
        c.setTime(Checkpoint.Time.DEPARTURE, true, date(2026, 12, 5, 11, 40), TZ);
        assertEquals(Long.valueOf(date(2026, 12, 5, 11, 5)), c.odchod);
        c.setTime(Checkpoint.Time.DEPARTURE, false, date(2026, 12, 5, 11, 50), TZ);
        assertNull(c.odchod);
        c.setTime(Checkpoint.Time.DEPARTURE, true, date(2026, 12, 5, 12, 0), TZ);
        assertEquals(Long.valueOf(date(2026, 12, 5, 12, 0)), c.odchod);
    }

    @Test
    public void switchingArrivalOnFillsCurrentTime() {
        Checkpoint c = cp("A");
        c.odchod = date(2026, 12, 5, 11, 0);
        assertNull(c.time(Checkpoint.Time.ARRIVAL));
        c.setTime(Checkpoint.Time.ARRIVAL, true, date(2026, 12, 5, 11, 33, 10), TZ);
        assertEquals(Long.valueOf(date(2026, 12, 5, 11, 33)), c.prichod);
        c.setTime(Checkpoint.Time.ARRIVAL, false, 0, TZ);
        assertNull(c.prichod);
        assertEquals(Long.valueOf(date(2026, 12, 5, 11, 0)), c.odchod);
    }

    @Test
    public void pickedTimeHasNoSeconds() {
        Checkpoint c = cp("A");
        c.setTime(Checkpoint.Time.DEPARTURE, true, date(2026, 12, 5, 11, 20), TZ);
        c.setTime(Checkpoint.Time.DEPARTURE, date(2026, 12, 5, 11, 15, 59), TZ);
        assertEquals(Long.valueOf(date(2026, 12, 5, 11, 15)), c.odchod);
        c.setTime(Checkpoint.Time.ARRIVAL, date(2026, 12, 24, 18, 5, 30), TZ);
        assertEquals(Long.valueOf(date(2026, 12, 24, 18, 5)), c.prichod);
    }

    @Test
    public void storedTimeIsKeptWhenSwitchedOnAgain() {
        Checkpoint c = cp("A");
        c.prichod = date(2026, 12, 5, 10, 0);
        c.odchod = date(2026, 12, 5, 11, 25);
        c.setTime(Checkpoint.Time.DEPARTURE, true, date(2026, 12, 6, 9, 5), TZ);
        assertEquals(Long.valueOf(date(2026, 12, 5, 11, 25)), c.odchod);
    }

    @Test
    public void newCheckpointHasNoTimes() {
        Checkpoint c = cp("A");
        assertNull(c.time(Checkpoint.Time.ARRIVAL));
        assertNull(c.time(Checkpoint.Time.DEPARTURE));
    }

    /** The coordinates are tidied after the field is finished: the blanks and line breaks around go, those inside stay. */
    @Test
    public void trimGpsKeepsInnerSpaces() {
        Checkpoint c = cp("A");
        c.gps = "  50.1N, 14.2E \n";
        c.trimGPS();
        assertEquals("50.1N, 14.2E", c.gps);
        c.gps = "   ";
        c.trimGPS();
        assertEquals("", c.gps);
        c.gps = "N 50° 05.282′ E 014° 25.246′";
        c.trimGPS();
        assertEquals("N 50° 05.282′ E 014° 25.246′", c.gps);
    }

    @Test
    public void gpsMarker() {
        assertFalse(cp("A").hasGPS());
        Checkpoint blank = cp("A");
        blank.gps = "  \n";
        assertFalse(blank.hasGPS());
        Checkpoint real = cp("A");
        real.gps = "50.1N, 14.4E";
        assertTrue(real.hasGPS());
        Checkpoint text = cp("A");
        text.gps = "u křižovatky";
        assertTrue("even unreadable coordinates are a note", text.hasGPS());
    }

    // ---------------------------------------------------------------- time on the button

    @Test
    public void buttonTimeTodayShowsOnlyTime() {
        assertEquals("10:04", Checkpoint.fmtTime(date(2026, 12, 5, 10, 4), date(2026, 12, 5, 12, 0), CS, TZ));
    }

    @Test
    public void buttonTimeOtherDayAddsDate() {
        String t = Checkpoint.fmtTime(date(2026, 12, 4, 22, 15), date(2026, 12, 5, 12, 0), CS, TZ);
        assertTrue(t, t.endsWith("22:15") && t.length() > "22:15".length());
    }

    @Test
    public void buttonTimeSameDayOfPreviousYearAddsDate() {
        String t = Checkpoint.fmtTime(date(2025, 12, 5, 10, 4), date(2026, 12, 5, 12, 0), CS, TZ);
        assertTrue(t, t.length() > "10:04".length());
    }

    // ---------------------------------------------------------------- copy, equality, JSON

    @Test
    public void copyIsEqualButIndependent() {
        Checkpoint c = cp("A");
        c.heslo = "h";
        c.prichod = 5L;
        c.gps = "g";
        Checkpoint copy = c.copy();
        assertEquals(c, copy);
        copy.nazev = "B";
        assertEquals("A", c.nazev);
        assertNotEquals(c, copy);
        assertEquals(c.id, copy.id);
    }

    @Test
    public void jsonRoundTripKeepsEverything() throws IOException {
        Checkpoint c = cp("Stanoviště 1");
        c.heslo = "kód";
        c.prichod = date(2026, 12, 5, 10, 30);
        c.odchod = date(2026, 12, 5, 11, 15);
        c.reseni = "ŘEŠENÍ";
        c.upres = "u\nř";
        c.pozn = "p \"q\"";
        c.gps = "50.08804N, 14.42076E";
        Object back = Json.parse(Json.write(c.toJson()));
        assertEquals(c, Checkpoint.fromJson((Map<?, ?>) back));
    }

    /** A record saved without a field (an older version of the file) still loads, the field gets its default. */
    @Test
    public void missingFieldsGetDefaults() throws IOException {
        Map<?, ?> m = (Map<?, ?>) Json.parse("{\"id\":\"i1\",\"nazev\":\"A\",\"prichod\":1000}");
        Checkpoint c = Checkpoint.fromJson(m);
        assertEquals("i1", c.id);
        assertEquals("A", c.nazev);
        assertEquals(Long.valueOf(1000), c.prichod);
        assertNull(c.odchod);
        assertEquals("", c.heslo);
        assertEquals("", c.reseni);
        assertEquals("", c.upres);
        assertEquals("", c.pozn);
        assertEquals("", c.gps);
    }

    @Test
    public void missingIdGetsNewOne() throws IOException {
        Checkpoint c = Checkpoint.fromJson((Map<?, ?>) Json.parse("{\"nazev\":\"A\"}"));
        assertFalse(c.id.isEmpty());
        assertNotEquals(c.id, Checkpoint.fromJson((Map<?, ?>) Json.parse("{\"nazev\":\"A\"}")).id);
    }
}
