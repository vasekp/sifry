package cz.absolutno.sifry.zapisnik;

import static cz.absolutno.sifry.zapisnik.CheckpointTest.date;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

/** The logbook: records, saving, the position, the archive and the safety of the data. */
public class ZapisnikModelTest {

    private static final TimeZone TZ = TimeZone.getTimeZone("Europe/Prague");
    private static final long NOW = 1_800_000_000_000L;

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File dir;

    @Before
    public void setUp() throws IOException {
        dir = temp.newFolder();
    }

    private ZapisnikModel open() {
        return new ZapisnikModel(dir);
    }

    private static Checkpoint cp(String name) {
        Checkpoint c = new Checkpoint();
        c.nazev = name;
        return c;
    }

    private static List<String> names(List<Checkpoint> list) {
        List<String> r = new ArrayList<>();
        for (Checkpoint c : list)
            r.add(c.nazev);
        return r;
    }

    private static Set<String> ids(Checkpoint... list) {
        Set<String> r = new HashSet<>();
        for (Checkpoint c : list)
            r.add(c.id);
        return r;
    }

    private static String read(File f) throws IOException {
        return new String(Files.readAllBytes(f.toPath()), Charset.forName("UTF-8"));
    }

    private static void write(File f, String text) throws IOException {
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes(Charset.forName("UTF-8")));
        }
    }

    private static Attachment addFile(ZapisnikModel model, String station, String name, long now) throws IOException {
        AttachmentStore.Pending p = model.files().prepare(station, name, "soubor", now);
        AttachmentStore.copy(new ByteArrayInputStream(new byte[]{1, 2, 3}), p);
        return model.files().commit(p);
    }

    private File[] listing(final String prefix) {
        File[] f = dir.listFiles();
        List<File> r = new ArrayList<>();
        if (f != null)
            for (File x : f)
                if (x.getName().startsWith(prefix))
                    r.add(x);
        return r.toArray(new File[0]);
    }

    // ---------------------------------------------------------------- list and saving

    @Test
    public void addModifyRemoveClear() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        model.add(a);
        model.add(b);
        assertEquals(Arrays.asList("A", "B"), names(model.items()));

        assertTrue(model.modify(a.id, c -> c.reseni = "řešení"));
        assertEquals("řešení", model.items().get(0).reseni);

        assertFalse("unknown id is ignored", model.modify("neznamy", c -> c.nazev = "x"));
        assertEquals(2, model.items().size());

        model.remove(a.id);
        assertEquals(Arrays.asList("B"), names(model.items()));
        model.clear();
        assertTrue(model.items().isEmpty());
    }

    @Test
    public void persistenceRoundTrip() {
        ZapisnikModel first = open();
        assertTrue(first.items().isEmpty());
        Checkpoint one = cp("Stanoviště 1");
        one.heslo = "kód";
        one.prichod = date(2026, 12, 5, 10, 30);
        one.odchod = date(2026, 12, 5, 11, 15);
        one.reseni = "ŘEŠENÍ";
        one.upres = "u";
        one.pozn = "p";
        one.gps = "50.08804N, 14.42076E";
        first.add(one);
        first.add(cp("Stanoviště 2"));

        ZapisnikModel second = open();
        assertEquals(first.items(), second.items());

        Checkpoint two = second.items().get(1);
        second.modify(two.id, c -> c.reseni = "nové");
        assertEquals("nové", open().items().get(1).reseni);

        second.clear();
        assertTrue(open().items().isEmpty());
    }

    @Test
    public void missingFileGivesEmptyList() {
        ZapisnikModel model = open();
        assertTrue(model.items().isEmpty());
        assertTrue(model.games().isEmpty());
        assertEquals(0, listing("zapisnik").length);
    }

    @Test
    public void savingLeavesNoTemporaryFile() {
        ZapisnikModel model = open();
        model.add(cp("A"));
        assertEquals(1, listing("zapisnik.json").length);
        assertFalse(new File(dir, "zapisnik.json.tmp").exists());
    }

    /** A damaged file is not overwritten with an empty list: it is put aside so that the records can be rescued. */
    @Test
    public void corruptFileIsMovedAsideInsteadOfBeingOverwritten() throws IOException {
        write(new File(dir, "zapisnik.json"), "tohle není JSON");
        ZapisnikModel model = open();
        assertTrue(model.items().isEmpty());
        assertFalse(new File(dir, "zapisnik.json").exists());
        File[] aside = listing("zapisnik-damaged-");
        assertEquals(1, aside.length);
        assertTrue(aside[0].getName().endsWith(".json"));
        assertEquals("tohle není JSON", read(aside[0]));

        model.add(cp("A"));
        assertEquals(Arrays.asList("A"), names(open().items()));
        assertEquals("the aside file stays", 1, listing("zapisnik-damaged-").length);
    }

    /** A file saved before a field was added loads completely (the field gets its default); the person would lose records otherwise. */
    @Test
    public void fileWithoutNewerFieldsStillLoadsEverything() throws IOException {
        write(new File(dir, "zapisnik.json"),
                "{\"version\":1,\"items\":[{\"id\":\"11111111\",\"nazev\":\"Stanoviště 1\",\"heslo\":\"kód\","
                        + "\"prichod\":786283800000,\"odchod\":786287100000,\"reseni\":\"ŘEŠENÍ\",\"upres\":\"u\",\"pozn\":\"p\"},"
                        + "{\"id\":\"66666666\",\"nazev\":\"Stanoviště 2\"}]}");
        ZapisnikModel model = open();
        assertEquals(Arrays.asList("Stanoviště 1", "Stanoviště 2"), names(model.items()));
        Checkpoint first = model.items().get(0);
        assertEquals("11111111", first.id);
        assertEquals(Arrays.asList("kód", "ŘEŠENÍ", "u", "p"), Arrays.asList(first.heslo, first.reseni, first.upres, first.pozn));
        assertEquals(Long.valueOf(786283800000L), first.prichod);
        assertEquals(Long.valueOf(786287100000L), first.odchod);
        assertEquals("", first.gps);
        assertNull(model.items().get(1).prichod);
        model.modify("66666666", c -> c.gps = "50.1N, 14.4E");
        ZapisnikModel again = open();
        assertEquals("", again.items().get(0).gps);
        assertEquals("50.1N, 14.4E", again.items().get(1).gps);
        assertEquals("ŘEŠENÍ", again.items().get(0).reseni);
    }

    /** The iOS version writes the list as a bare array; it is read as well. */
    @Test
    public void bareListIsReadToo() throws IOException {
        write(new File(dir, "zapisnik.json"), "[{\"id\":\"a\",\"nazev\":\"A\"},{\"id\":\"b\",\"nazev\":\"B\"}]");
        assertEquals(Arrays.asList("A", "B"), names(open().items()));
    }

    @Test
    public void modifyChangesOnlyTheEntryAndPersistsAtOnce() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        b.reseni = "BÉ";
        model.add(a);
        model.add(b);

        assertTrue(model.modify(a.id, c -> {
            c.nazev = "Stanoviště 9";
            c.heslo = "kód";
            c.reseni = "ŘEŠENÍ";
            c.upres = "upřesnění";
            c.pozn = "poznámka";
            c.gps = "50.08804N, 14.42076E";
        }));
        Checkpoint r = model.items().get(0);
        assertEquals(a.id, r.id);
        assertEquals(Arrays.asList("Stanoviště 9", "kód", "ŘEŠENÍ", "upřesnění", "poznámka", "50.08804N, 14.42076E"),
                Arrays.asList(r.nazev, r.heslo, r.reseni, r.upres, r.pozn, r.gps));
        assertEquals("the other record stays", b, model.items().get(1));
        assertEquals(model.items(), open().items());
    }

    /** The record that was handed to the model is not changed behind its back. */
    @Test
    public void modifyDoesNotTouchTheObjectGivenToAdd() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        model.add(a);
        model.modify(a.id, c -> c.nazev = "B");
        assertEquals("B", model.items().get(0).nazev);
    }

    @Test
    public void modifyIgnoresUnchangedValueAndWritesNothing() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        model.add(a);
        File file = new File(dir, "zapisnik.json");
        assertTrue(file.delete());
        assertFalse("the same value is not a change", model.modify(a.id, c -> c.nazev = "A"));
        assertFalse("nothing is written without a change", file.exists());
    }

    @Test
    public void modifyCanSwitchTimesAndKeepsSolutionOfUnfinishedEntry() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        s.prichod = date(2026, 12, 5, 10, 30);
        model.add(s);
        model.modify(s.id, c -> c.reseni = "TAJENKA");
        assertEquals("TAJENKA", model.items().get(0).reseni);
        assertNull("a solution does not write the departure", model.items().get(0).odchod);
        model.modify(s.id, c -> c.setTime(Checkpoint.Time.DEPARTURE, true, date(2026, 12, 5, 11, 20, 40), TZ));
        assertEquals(Long.valueOf(date(2026, 12, 5, 11, 20)), model.items().get(0).odchod);
    }

    @Test
    public void listenersAreToldAboutChanges() {
        ZapisnikModel model = open();
        final int[] count = {0};
        ZapisnikModel.Listener l = () -> count[0]++;
        model.addListener(l);
        model.addListener(l);
        Checkpoint a = cp("A");
        model.add(a);
        assertEquals(1, count[0]);
        model.modify(a.id, c -> c.nazev = "B");
        assertEquals(2, count[0]);
        model.modify(a.id, c -> c.nazev = "B");
        assertEquals("no change, no news", 2, count[0]);
        model.removeListener(l);
        model.remove(a.id);
        assertEquals(2, count[0]);
    }

    // ---------------------------------------------------------------- new checkpoint

    /** The new checkpoint is created at once: the default name, the arrival "now" without seconds, no departure, saved. */
    @Test
    public void addNewCreatesAndSavesEntryWithArrivalNow() {
        ZapisnikModel model = open();
        model.add(cp("Stanoviště 4"));
        String id = model.addNew(null, date(2026, 12, 9, 14, 7, 42), TZ, true, "Stanoviště %d", null);

        assertEquals(2, model.items().size());
        Checkpoint s = model.items().get(1);
        assertEquals(id, s.id);
        assertEquals("Stanoviště 5", s.nazev);
        assertEquals(Long.valueOf(date(2026, 12, 9, 14, 7)), s.prichod);
        assertNull(s.odchod);
        assertEquals("", s.gps);
        assertNull("without the automatic position nothing is looked up", model.lookup(id));
        assertEquals(names(model.items()), names(open().items()));
    }

    @Test
    public void addNewWithoutAutoNumberingHasEmptyName() {
        ZapisnikModel model = open();
        model.addNew(null, NOW, TZ, false, "Stanoviště %d", null);
        assertEquals(Arrays.asList(""), names(model.items()));
    }

    // ---------------------------------------------------------------- leaving

    @Test
    public void checkOutWritesCurrentTimeWithoutSecondsAndPersists() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        s.prichod = date(2026, 12, 9, 10, 0);
        s.reseni = "ŘEŠ";
        s.pozn = "p";
        model.add(s);
        assertTrue(model.checkOut(s.id, date(2026, 12, 9, 11, 20, 40), TZ));
        Checkpoint c = model.items().get(0);
        assertEquals(Long.valueOf(date(2026, 12, 9, 11, 20)), c.odchod);
        assertEquals(Long.valueOf(date(2026, 12, 9, 10, 0)), c.prichod);
        assertEquals(Arrays.asList("ŘEŠ", "p"), Arrays.asList(c.reseni, c.pozn));
        assertEquals(Long.valueOf(date(2026, 12, 9, 11, 20)), open().items().get(0).odchod);
    }

    @Test
    public void checkOutWorksForEntryWithoutArrival() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        model.add(s);
        assertTrue(model.checkOut(s.id, date(2026, 12, 9, 11, 20), TZ));
        assertNull(model.items().get(0).prichod);
        assertEquals(Long.valueOf(date(2026, 12, 9, 11, 20)), model.items().get(0).odchod);
    }

    /** A repeated tap does not overwrite the real time of departure. */
    @Test
    public void checkOutKeepsExistingDeparture() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        s.odchod = date(2026, 12, 9, 10, 30);
        model.add(s);
        assertFalse(model.checkOut(s.id, date(2026, 12, 9, 12, 0), TZ));
        assertEquals(Long.valueOf(date(2026, 12, 9, 10, 30)), model.items().get(0).odchod);
    }

    @Test
    public void checkOutOfUnknownEntryChangesNothing() {
        ZapisnikModel model = open();
        model.add(cp("A"));
        assertFalse(model.checkOut("neznamy", NOW, TZ));
        assertNull(model.items().get(0).odchod);
    }

    // ---------------------------------------------------------------- position written by the model

    @Test
    public void setGpsIfEmptyNeverOverwrites() {
        ZapisnikModel model = open();
        Checkpoint empty = cp("A");
        Checkpoint spaces = cp("B");
        spaces.gps = "   ";
        Checkpoint filled = cp("C");
        filled.gps = "ručně";
        model.add(empty);
        model.add(spaces);
        model.add(filled);
        assertTrue(model.setGPSIfEmpty(empty.id, "50.1N, 14.4E"));
        assertTrue(model.setGPSIfEmpty(spaces.id, "50.2N, 14.5E"));
        assertFalse(model.setGPSIfEmpty(filled.id, "50.3N, 14.6E"));
        assertFalse(model.setGPSIfEmpty("neznamy", "50.4N, 14.7E"));
        assertEquals(Arrays.asList("50.1N, 14.4E", "50.2N, 14.5E", "ručně"),
                Arrays.asList(model.items().get(0).gps, model.items().get(1).gps, model.items().get(2).gps));
    }

    private static final class FakeLocation implements LocationProvider {
        Callback callback;
        boolean cancelled;
        int calls;

        public Search locate(Callback cb) {
            calls++;
            callback = cb;
            return () -> cancelled = true;
        }

        void found(double latitude, double longitude) {
            callback.onLocation(new GPSCoordinate(latitude, longitude));
        }

        void fail(Failure failure) {
            callback.onFailure(failure);
        }
    }

    /** The position goes into the record and is saved even when the detail was closed meanwhile (the model keeps the search). */
    @Test
    public void lookupFillsEmptyEntryAndSavesIt() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        model.add(s);
        FakeLocation location = new FakeLocation();
        model.lookupGps(s.id, true, location);
        assertEquals(ZapisnikModel.GpsLookup.LOCATING, model.lookup(s.id));
        location.found(50.08804, 14.42076);
        assertEquals("50.08804N, 14.42076E", model.items().get(0).gps);
        assertNull("done, nothing is reported", model.lookup(s.id));
        assertEquals("50.08804N, 14.42076E", open().items().get(0).gps);
    }

    /** A failure leaves the field alone and remembers why; editing the text cancels the message. */
    @Test
    public void lookupFailureLeavesEntryAloneAndReportsWhy() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        model.add(s);
        FakeLocation denied = new FakeLocation();
        model.lookupGps(s.id, true, denied);
        denied.fail(LocationProvider.Failure.DENIED);
        assertEquals("", model.items().get(0).gps);
        assertEquals(ZapisnikModel.GpsLookup.DENIED, model.lookup(s.id));
        model.clearGpsFailure(s.id);
        assertNull(model.lookup(s.id));

        FakeLocation unavailable = new FakeLocation();
        model.lookupGps(s.id, true, unavailable);
        unavailable.fail(LocationProvider.Failure.UNAVAILABLE);
        assertEquals(ZapisnikModel.GpsLookup.FAILED, model.lookup(s.id));
        model.clearGpsFailure(s.id);
        assertNull(model.lookup(s.id));
    }

    @Test
    public void clearingFailureNeverStopsARunningLookup() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        model.add(s);
        FakeLocation location = new FakeLocation();
        model.lookupGps(s.id, true, location);
        model.clearGpsFailure(s.id);
        assertEquals(ZapisnikModel.GpsLookup.LOCATING, model.lookup(s.id));
        location.found(50, 14);
        assertEquals("50.00000N, 14.00000E", model.items().get(0).gps);
    }

    /** What the person has written meanwhile is not overwritten by the automatic search; the "overwrite" of the button does overwrite it. */
    @Test
    public void lookupOnlyIfEmptyKeepsTypedTextButOverwriteReplacesIt() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        s.gps = "ručně";
        model.add(s);
        FakeLocation auto = new FakeLocation();
        model.lookupGps(s.id, true, auto);
        auto.found(50, 14);
        assertEquals("ručně", model.items().get(0).gps);
        assertNull(model.lookup(s.id));
        FakeLocation forced = new FakeLocation();
        model.lookupGps(s.id, false, forced);
        forced.found(50, 14);
        assertEquals("50.00000N, 14.00000E", model.items().get(0).gps);
    }

    /** A checkpoint deleted before the position arrived does not come back and leaves no state behind. */
    @Test
    public void lookupIgnoresDeletedEntry() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        model.add(s);
        FakeLocation location = new FakeLocation();
        model.lookupGps(s.id, true, location);
        model.remove(s.id);
        assertTrue("the search was stopped", location.cancelled);
        location.found(50, 14);
        location.fail(LocationProvider.Failure.UNAVAILABLE);
        assertTrue(model.items().isEmpty());
        assertNull(model.lookup(s.id));
    }

    /** A new search replaces the running one; the old one changes nothing. */
    @Test
    public void newLookupReplacesRunningOne() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        model.add(s);
        FakeLocation first = new FakeLocation();
        FakeLocation second = new FakeLocation();
        model.lookupGps(s.id, true, first);
        model.lookupGps(s.id, true, second);
        assertTrue(first.cancelled);
        assertFalse(second.cancelled);
        second.found(50, 14);
        first.fail(LocationProvider.Failure.UNAVAILABLE);
        first.found(10, 10);
        assertEquals("50.00000N, 14.00000E", model.items().get(0).gps);
        assertNull("a cancelled search must not overwrite the state", model.lookup(s.id));
    }

    @Test
    public void removingEntryStopsItsRunningLookupOnly() {
        ZapisnikModel model = open();
        Checkpoint keep = cp("A");
        Checkpoint gone = cp("B");
        model.add(keep);
        model.add(gone);
        FakeLocation kept = new FakeLocation();
        FakeLocation dropped = new FakeLocation();
        model.lookupGps(keep.id, true, kept);
        model.lookupGps(gone.id, true, dropped);
        model.remove(gone.id);
        assertTrue(dropped.cancelled);
        assertFalse(kept.cancelled);
        assertEquals(ZapisnikModel.GpsLookup.LOCATING, model.lookup(keep.id));
        assertNull(model.lookup(gone.id));
        model.clear();
        assertTrue("clearing stops the rest of the searches too", kept.cancelled);
        assertNull(model.lookup(keep.id));
    }

    /** A new checkpoint with "Fill in GPS automatically" looks up its position itself, even if its detail is closed. */
    @Test
    public void addNewWithAutoGpsFillsLocationLater() {
        ZapisnikModel model = open();
        FakeLocation location = new FakeLocation();
        String id = model.addNew(null, NOW, TZ, true, "Stanoviště %d", location);
        assertEquals(ZapisnikModel.GpsLookup.LOCATING, model.lookup(id));
        location.found(50.08804, 14.42076);
        assertEquals("50.08804N, 14.42076E", model.station(id).gps);
        assertNull(model.lookup(id));
    }

    @Test
    public void providerMayAnswerBeforeItReturns() {
        ZapisnikModel model = open();
        Checkpoint s = cp("A");
        model.add(s);
        model.lookupGps(s.id, true, cb -> {
            cb.onLocation(new GPSCoordinate(1, 2));
            return () -> {
            };
        });
        assertEquals("1.00000N, 2.00000E", model.items().get(0).gps);
        assertNull(model.lookup(s.id));
    }

    // ---------------------------------------------------------------- name of the next checkpoint

    @Test
    public void nextNameWithoutAutoNumberingIsEmpty() {
        assertEquals("", open().nextName(null, false, "Stanoviště %d"));
    }

    @Test
    public void nextNameWithoutPlaceholderUsesPatternAsIs() {
        ZapisnikModel model = open();
        model.add(cp("Start"));
        assertEquals("Start", model.nextName(null, true, "Start"));
    }

    @Test
    public void nextNameContinuesFromLargestNumber() {
        ZapisnikModel model = open();
        assertEquals("Stanoviště 1", model.nextName(null, true, "Stanoviště %d"));
        for (String n : new String[]{"Stanoviště 1", "Stanoviště 7", "Stanoviště 03", "Něco jiného", "Stanoviště 12x",
                "stanoviště 99", "Stanoviště  5", "Stanoviště"})
            model.add(cp(n));
        assertEquals("Stanoviště 8", model.nextName(null, true, "Stanoviště %d"));
    }

    @Test
    public void nextNameTreatsPatternLiterally() {
        ZapisnikModel model = open();
        model.add(cp("Stanoviště (4)"));
        model.add(cp("Stanoviště (x)"));
        assertEquals("Stanoviště (5)", model.nextName(null, true, "Stanoviště (%d)"));
        ZapisnikModel dots = new ZapisnikModel(new File(dir, "jina"));
        dots.add(cp("cp. 1.4"));
        dots.add(cp("cpx 1y9"));    // would match if the dots of the pattern were wildcards
        assertEquals("cp. 1.5", dots.nextName(null, true, "cp. 1.%d"));
    }

    @Test
    public void nextNameIgnoresHugeNumbers() {
        ZapisnikModel model = open();
        model.add(cp("Stanoviště 99999999999999999999999"));
        model.add(cp("Stanoviště 2"));
        assertEquals("Stanoviště 3", model.nextName(null, true, "Stanoviště %d"));
    }

    @Test
    public void nextNameWorksWithNumberInTheMiddleAndTwice() {
        ZapisnikModel model = open();
        model.add(cp("Post 4 of day"));
        assertEquals("Post 5 of day", model.nextName(null, true, "Post %d of day"));
        assertEquals("1/1", open().nextName(null, true, "%d/%d"));
    }

    // ---------------------------------------------------------------- old file of the previous versions

    private void writeLegacy(List<Stanoviste> list) throws IOException {
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(new File(dir, "zapisnik")))) {
            out.writeObject(new ArrayList<>(list));
        }
    }

    @Test
    public void legacyFileIsImportedOnceAndPutAside() throws IOException {
        Stanoviste a = new Stanoviste("Stanoviště 1");
        a.heslo = "kód";
        a.prichod = new Date(date(2026, 12, 5, 10, 30));
        a.odchod = new Date(date(2026, 12, 5, 11, 15));
        a.reseni = "ŘEŠENÍ";
        a.upres = null;      // the oldest versions saved null for an empty field
        a.pozn = "p";
        Stanoviste b = new Stanoviste("Stanoviště 2");
        writeLegacy(Arrays.asList(a, b));

        ZapisnikModel model = open();

        assertEquals(Arrays.asList("Stanoviště 1", "Stanoviště 2"), names(model.items()));
        Checkpoint first = model.items().get(0);
        assertEquals(Arrays.asList("kód", "ŘEŠENÍ", "", "p", ""),
                Arrays.asList(first.heslo, first.reseni, first.upres, first.pozn, first.gps));
        assertEquals(Long.valueOf(date(2026, 12, 5, 10, 30)), first.prichod);
        assertEquals(Long.valueOf(date(2026, 12, 5, 11, 15)), first.odchod);
        assertNull(model.items().get(1).prichod);
        assertNotEquals(first.id, model.items().get(1).id);
        assertTrue(new File(dir, "zapisnik.json").isFile());
        assertFalse("the old file is put aside", new File(dir, "zapisnik").exists());
        assertTrue(new File(dir, "zapisnik.legacy").isFile());

        assertEquals("the second start reads the new file", model.items(), open().items());
    }

    private static void assertNotEquals(Object a, Object b) {
        assertFalse(a.equals(b));
    }

    @Test
    public void legacyFileIsIgnoredWhenTheNewOneExists() throws IOException {
        ZapisnikModel first = open();
        first.add(cp("Nové"));
        writeLegacy(Arrays.asList(new Stanoviste("Staré")));
        assertEquals(Arrays.asList("Nové"), names(open().items()));
        assertTrue("the old file is left alone", new File(dir, "zapisnik").isFile());
    }

    @Test
    public void unreadableLegacyFileLeavesAnEmptyLogbookAndStaysInPlace() throws IOException {
        write(new File(dir, "zapisnik"), "to není serializace");
        ZapisnikModel model = open();
        assertTrue(model.items().isEmpty());
        assertTrue(new File(dir, "zapisnik").isFile());
        assertFalse(new File(dir, "zapisnik.json").exists());
    }

    @Test
    public void emptyLegacyListIsImportedAsEmpty() throws IOException {
        writeLegacy(new ArrayList<Stanoviste>());
        ZapisnikModel model = open();
        assertTrue(model.items().isEmpty());
        assertTrue(new File(dir, "zapisnik.json").isFile());
    }

    // ---------------------------------------------------------------- archive: moving checkpoints

    @Test
    public void archiveAllMovesEveryStationIntoANewGameAndPersistsIt() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        model.add(a);
        model.add(b);

        String id = model.archive(null, "  Šifrovačka Praha ", NOW);

        assertNotNull(id);
        assertTrue(model.items().isEmpty());
        ArchivedGame game = model.game(id);
        assertEquals("the blanks around are trimmed", "Šifrovačka Praha", game.name);
        assertEquals(Arrays.asList("A", "B"), names(game.stations));
        assertEquals(NOW, game.archivedAt);
        assertFalse("the archive is a part of the one file", new File(dir, "zapisnik-archiv.json").exists());

        ZapisnikModel again = open();
        assertTrue(again.items().isEmpty());
        assertEquals(1, again.games().size());
        assertEquals("Šifrovačka Praha", again.games().get(0).name);
        assertEquals(Arrays.asList(a.id, b.id), Arrays.asList(again.games().get(0).stations.get(0).id,
                again.games().get(0).stations.get(1).id));
    }

    @Test
    public void archiveSelectedMovesOnlyThoseAndKeepsListOrder() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        Checkpoint c = cp("C");
        model.add(a);
        model.add(b);
        model.add(c);

        String id = model.archive(ids(c, a), "Hra", NOW);

        assertEquals(Arrays.asList("B"), names(model.items()));
        assertEquals("the order of the list, not of the selection", Arrays.asList("A", "C"), names(model.game(id).stations));
        assertEquals(Arrays.asList("B"), names(open().items()));
    }

    @Test
    public void archiveIntoExistingGameByNameAddsToItAndRefreshesItsDate() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        model.add(a);
        model.add(b);
        String first = model.archive(ids(a), "Hra", date(2026, 12, 1));

        String second = model.archive(ids(b), "  hRA ", date(2026, 12, 5));

        assertEquals("the same name, whatever the case and blanks, is the same game", first, second);
        assertEquals(1, model.games().size());
        assertEquals("the name stays as it was created", "Hra", model.games().get(0).name);
        assertEquals(Arrays.asList("A", "B"), names(model.games().get(0).stations));
        assertEquals(date(2026, 12, 5), model.games().get(0).archivedAt);
    }

    @Test
    public void archiveWithEmptyNameOrNothingToMoveChangesNothing() {
        ZapisnikModel model = open();
        model.add(cp("A"));
        assertNull(model.archive(null, "   ", NOW));
        assertNull(model.archive(ids(cp("neznámé")), "Hra", NOW));
        assertNull(model.archive(new HashSet<String>(), "Hra", NOW));
        assertEquals(1, model.items().size());
        assertTrue(model.games().isEmpty());
        ZapisnikModel empty = new ZapisnikModel(new File(dir, "jina"));
        assertNull("an empty list does not make an empty game", empty.archive(null, "Hra", NOW));
        assertTrue(empty.games().isEmpty());
    }

    @Test
    public void gamesAreListedNewestFirst() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        Checkpoint c = cp("C");
        model.add(a);
        model.add(b);
        model.add(c);
        model.archive(ids(a), "Stará", date(2026, 1, 1));
        model.archive(ids(b), "Nová", date(2026, 6, 1));
        model.archive(ids(c), "Stejně nová", date(2026, 6, 1));
        assertEquals(Arrays.asList("Stejně nová", "Nová", "Stará"), gameNames(model.gamesNewestFirst()));
        // Adding to the old game brings it to the top.
        Checkpoint d = cp("D");
        model.add(d);
        model.archive(ids(d), "stará", date(2026, 7, 1));
        assertEquals("Stará", gameNames(model.gamesNewestFirst()).get(0));
    }

    private static List<String> gameNames(List<ArchivedGame> games) {
        List<String> r = new ArrayList<>();
        for (ArchivedGame g : games)
            r.add(g.name);
        return r;
    }

    // ---------------------------------------------------------------- archive: the files stay

    @Test
    public void archivingLeavesFilesInPlaceAndClearNeverTouchesThem() throws IOException {
        ZapisnikModel model = open();
        Checkpoint archived = cp("Archivované");
        Checkpoint listed = cp("V seznamu");
        model.add(archived);
        model.add(listed);
        addFile(model, archived.id, "foto.jpg", 1000);
        addFile(model, listed.id, "foto.jpg", 2000);

        model.archive(ids(archived), "Hra", NOW);
        assertEquals("the files stayed with the checkpoint", 1, model.fileCount(archived.id));
        assertEquals("before deleting all, only the files of the list count", 1, model.totalFileCount());

        model.clear();

        assertTrue(model.items().isEmpty());
        assertEquals(0, model.fileCount(listed.id));
        assertEquals("Delete all does not touch the archive", 1, model.fileCount(archived.id));
        assertEquals(1, open().fileCount(archived.id));
        assertEquals(1, open().games().get(0).stations.size());
    }

    @Test
    public void removingAnArchivedStationDeletesItsFilesAndKeepsTheGame() throws IOException {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        model.add(a);
        model.add(b);
        addFile(model, a.id, "a.jpg", 1000);
        addFile(model, b.id, "b.jpg", 2000);
        String id = model.archive(null, "Hra", NOW);

        model.remove(a.id);

        assertEquals(Arrays.asList("B"), names(model.game(id).stations));
        assertEquals(0, model.fileCount(a.id));
        assertEquals(1, model.fileCount(b.id));
        assertNull(model.station(a.id));
        assertEquals(Arrays.asList("B"), names(open().games().get(0).stations));
    }

    @Test
    public void removingAGameDeletesOnlyItsOwnFiles() throws IOException {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        Checkpoint c = cp("C");
        model.add(a);
        model.add(b);
        model.add(c);
        addFile(model, a.id, "a.jpg", 1000);
        addFile(model, b.id, "b.jpg", 2000);
        addFile(model, c.id, "c.jpg", 3000);
        String first = model.archive(ids(a), "První", NOW);
        model.archive(ids(b), "Druhá", NOW);

        model.removeGame(first);

        assertEquals(Arrays.asList("Druhá"), gameNames(model.games()));
        assertEquals(0, model.fileCount(a.id));
        assertEquals("another game stays with its files", 1, model.fileCount(b.id));
        assertEquals("so does the list", 1, model.fileCount(c.id));
        assertEquals(Arrays.asList("Druhá"), gameNames(open().games()));
        assertEquals(1, model.fileCount(model.games().get(0)));
    }

    // ---------------------------------------------------------------- archive: edits inside

    @Test
    public void stationsInTheArchiveCanBeEditedAndTheChangeGoesToTheArchiveFile() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        model.add(a);
        model.archive(null, "Hra", NOW);

        assertTrue(model.modify(a.id, c -> c.reseni = "42"));
        assertFalse("without a change nothing is rewritten", model.modify(a.id, c -> c.reseni = "42"));
        assertFalse(model.modify("neznamy", c -> c.reseni = "x"));

        assertEquals("42", model.station(a.id).reseni);
        ZapisnikModel again = open();
        assertEquals("42", again.games().get(0).stations.get(0).reseni);
        assertTrue("the checkpoint did not return to the list", again.items().isEmpty());
    }

    /** The search for the position may end after the checkpoint was archived: the position is written there. */
    @Test
    public void gpsLookupFinishingAfterArchivingFillsTheArchivedStation() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        model.add(a);
        FakeLocation location = new FakeLocation();
        model.lookupGps(a.id, true, location);
        model.archive(null, "Hra", NOW);
        location.found(50.08804, 14.42076);
        assertEquals("50.08804N, 14.42076E", model.station(a.id).gps);
        assertEquals("50.08804N, 14.42076E", model.games().get(0).stations.get(0).gps);
        assertEquals("50.08804N, 14.42076E", open().games().get(0).stations.get(0).gps);
    }

    // ---------------------------------------------------------------- archive: restoring and renaming

    @Test
    public void restoringAGameAppendsItsStationsToTheListAndRemovesTheGame() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        Checkpoint c = cp("C");
        model.add(a);
        model.add(b);
        model.add(c);
        String id = model.archive(ids(a, b), "Hra", NOW);
        assertEquals(Arrays.asList("C"), names(model.items()));

        model.restoreGame(id);

        assertEquals(Arrays.asList("C", "A", "B"), names(model.items()));
        assertTrue(model.games().isEmpty());
        ZapisnikModel again = open();
        assertEquals(Arrays.asList("C", "A", "B"), names(again.items()));
        assertTrue(again.games().isEmpty());
    }

    @Test
    public void restoringOneStationKeepsTheGameEvenWhenItBecomesEmpty() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        model.add(a);
        model.add(b);
        String id = model.archive(null, "Hra", NOW);

        model.restore(a.id);
        assertEquals(Arrays.asList("A"), names(model.items()));
        assertEquals(Arrays.asList("B"), names(model.game(id).stations));

        model.restore(b.id);
        assertEquals(Arrays.asList("A", "B"), names(model.items()));
        assertEquals("an empty game stays until the person deletes it", 0, model.game(id).stations.size());

        model.restore(a.id);          // already in the list
        model.restore("neznamy");
        assertEquals(Arrays.asList("A", "B"), names(model.items()));
    }

    @Test
    public void renamingAGame() {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        model.add(a);
        model.add(b);
        String first = model.archive(ids(a), "Hra", NOW);
        String second = model.archive(ids(b), "Jiná", NOW);

        assertTrue(model.renameGame(first, "  Nový název "));
        assertEquals("Nový název", model.game(first).name);
        assertFalse("an empty name is refused", model.renameGame(first, "   "));
        assertFalse("the name of another game is refused, games are not merged", model.renameGame(second, "NOVÝ NÁZEV"));
        assertFalse(model.renameGame("neznamy", "Cokoli"));
        assertTrue("changing the case of its own name is fine", model.renameGame(first, "NOVÝ NÁZEV"));
        assertEquals("NOVÝ NÁZEV", open().game(first).name);
        assertEquals("Jiná", model.game(second).name);
    }

    // ---------------------------------------------------------------- archive: the safety of the data

    /** The files of the version before the synchronization: the list and the archive apart, without stamps. */
    private void writeOlderFiles(List<Checkpoint> list, ArchivedGame... games) throws IOException {
        java.util.Map<String, Object> items = new java.util.LinkedHashMap<>();
        items.put("version", 1L);
        List<Object> l = new ArrayList<>();
        for (Checkpoint c : list)
            l.add(c.toJson());
        items.put("items", l);
        write(new File(dir, "zapisnik.json"), Json.write(items));
        if (games.length == 0)
            return;
        java.util.Map<String, Object> archive = new java.util.LinkedHashMap<>();
        archive.put("version", 1L);
        List<Object> g = new ArrayList<>();
        for (ArchivedGame game : games)
            g.add(game.toJson());
        archive.put("games", g);
        write(new File(dir, "zapisnik-archiv.json"), Json.write(archive));
    }

    private static ArchivedGame game(String name, long archivedAt, Checkpoint... stations) {
        ArchivedGame g = new ArchivedGame();
        g.name = name;
        g.archivedAt = archivedAt;
        g.stations.addAll(Arrays.asList(stations));
        return g;
    }

    @Test
    public void filesOfTheOlderFormatAreTakenOverOnceWithTheirOrder() throws IOException {
        Checkpoint a = cp("A");
        a.prichod = date(2026, 12, 5, 10, 30);
        a.gps = "50.1N, 14.4E";
        Checkpoint b = cp("B");
        Checkpoint c = cp("C");
        Checkpoint d = cp("D");
        writeOlderFiles(Arrays.asList(b, a), game("Druhá", date(2026, 6, 1), d), game("První", date(2026, 1, 1), c));

        ZapisnikModel model = open();

        assertEquals("the order of the list stays", Arrays.asList(b, a), model.items());
        assertEquals("so does the order of the games", Arrays.asList("Druhá", "První"), gameNames(model.games()));
        assertEquals(date(2026, 6, 1), model.games().get(0).archivedAt);
        assertEquals(Arrays.asList(d), model.games().get(0).stations);
        assertFalse("the archive is in the new file", new File(dir, "zapisnik-archiv.json").exists());
        assertEquals(0, listing("zapisnik-damaged-").length);

        ZapisnikModel again = open();
        assertEquals(model.items(), again.items());
        assertEquals(gameNames(model.games()), gameNames(again.games()));
        assertEquals("the stamps are given once", model.document.toJson(), again.document.toJson());
    }

    /** The first versions wrote the ids in small letters; the other devices use capital ones, and the ids are compared as texts. */
    @Test
    public void idsInSmallLettersBecomeCapitalAndTheFilesStayWithThem() throws IOException {
        String id = "0a1b2c3d-0000-4000-8000-00000000abcd";
        write(new File(dir, "zapisnik.json"), "{\"version\":1,\"items\":[{\"id\":\"" + id + "\",\"nazev\":\"A\"}]}");
        File folder = new File(dir, "ZapisnikFiles/" + id + "/1000");
        assertTrue(folder.mkdirs());
        write(new File(folder, "IMG 1.JPEG"), "abc");
        File other = new File(dir, "ZapisnikFiles/" + id + "/2000");
        assertTrue(other.mkdirs());
        write(new File(other, "plan.pdf"), "pdf");

        ZapisnikModel model = open();

        String upper = id.toUpperCase(java.util.Locale.ROOT);
        assertEquals(upper, model.items().get(0).id);
        assertEquals(2, model.fileCount(upper));
        Attachment photo = model.files().files(upper).get(0);
        assertEquals("the folder of a photo is marked", "1000p", photo.folder);
        assertEquals("IMG 1.jpeg", photo.name);
        assertEquals("abc", read(model.files().file(photo)));
        assertEquals("2000", model.files().files(upper).get(1).folder);
        assertEquals(Arrays.asList(upper + "/1000.jpeg"), new ArrayList<>(model.document.photos.keySet()));
        assertEquals(Arrays.asList(upper + "/2000"), new ArrayList<>(model.document.files.keySet()));
        assertEquals(2, open().fileCount(upper));
    }

    /**
     * The older version ended after the archive was written and before the list: the checkpoint is in both files. The
     * archive wins, so nothing is lost and the checkpoint is not twice (deleting one copy would delete the files of the other).
     */
    @Test
    public void interruptedMoveLeavesTheStationOnlyInTheArchive() throws IOException {
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        writeOlderFiles(Arrays.asList(a, b), game("Hra", NOW, a));

        ZapisnikModel reopened = open();

        assertEquals(Arrays.asList("B"), names(reopened.items()));
        assertEquals(Arrays.asList("A"), names(reopened.games().get(0).stations));
        assertEquals("the reconciliation was saved", Arrays.asList("B"), names(open().items()));
    }

    /** Records that cannot be understood are put aside like a broken file. */
    @Test
    public void damagedRecordsAreMovedAside() throws IOException {
        ZapisnikModel model = open();
        model.add(cp("A"));
        String text = read(new File(dir, "zapisnik.json"));
        write(new File(dir, "zapisnik.json"), text.replace("\"position\"", "\"pos\""));

        assertTrue(open().items().isEmpty());
        assertEquals(1, listing("zapisnik-damaged-").length);
        assertFalse(new File(dir, "zapisnik.json").exists());
    }

    /** The stamps of deleted records stay: another device would bring the records back otherwise. */
    @Test
    public void deletionLeavesATombstoneThatIsNotShown() throws IOException {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        model.add(a);
        addFile(model, a.id, "foto.jpg", 1000);
        addFile(model, a.id, "plan.pdf", 2000);
        model.remove(a.id);

        ZapisnikModel again = open();
        assertTrue(again.items().isEmpty());
        assertNull(again.station(a.id));
        assertTrue(again.document.stations.get(a.id).isDeleted());
        assertTrue(again.document.photos.get(a.id + "/1000.jpg").isDeleted());
        assertTrue(again.document.files.get(a.id + "/2000").isDeleted());
        assertFalse("a deleted checkpoint cannot be changed", again.modify(a.id, c -> c.nazev = "B"));
    }

    @Test
    public void corruptArchiveFileIsMovedAsideInsteadOfBeingOverwritten() throws IOException {
        write(new File(dir, "zapisnik-archiv.json"), "tohle není json");

        ZapisnikModel model = open();

        assertTrue(model.games().isEmpty());
        assertFalse(new File(dir, "zapisnik-archiv.json").exists());
        File[] aside = listing("zapisnik-archiv-damaged-");
        assertEquals(1, aside.length);
        assertEquals("tohle není json", read(aside[0]));
        model.add(cp("A"));
        model.archive(null, "Hra", NOW);
        assertEquals(Arrays.asList("Hra"), gameNames(open().games()));
    }

    @Test
    public void archiveFileOfOlderOrFutureFormatStillLoads() throws IOException {
        write(new File(dir, "zapisnik-archiv.json"), "{\"games\":[{\"id\":\"g1\",\"name\":\"Hra\"}],\"version\":7}");
        ZapisnikModel model = open();
        assertEquals(Arrays.asList("Hra"), gameNames(model.games()));
        assertEquals("g1", model.games().get(0).id);
        assertEquals("a missing field gets its default", 0, model.games().get(0).stations.size());
    }

    // ---------------------------------------------------------------- archive: names and dates

    @Test
    public void suggestedDateIsTheEarliestArrivalOfTheChosenStations() {
        ZapisnikModel model = open();
        Checkpoint early = cp("Dřív");
        early.prichod = date(2026, 11, 20, 9, 30);
        Checkpoint late = cp("Později");
        late.prichod = date(2026, 12, 2, 14, 0);
        Checkpoint noArrival = cp("Jen odchod");
        noArrival.odchod = date(2026, 11, 25, 10, 0);
        model.add(late);
        model.add(noArrival);
        model.add(early);
        long now = date(2026, 12, 10, 12, 0);

        assertEquals(date(2026, 11, 20, 9, 30), model.suggestedGameDate(null, now));
        assertEquals(date(2026, 12, 2, 14, 0), model.suggestedGameDate(ids(late), now));
        assertEquals("without an arrival the departure counts", date(2026, 11, 25, 10, 0),
                model.suggestedGameDate(ids(noArrival), now));
        assertEquals("without times it is today", now, new ZapisnikModel(new File(dir, "jina")).suggestedGameDate(null, now));
    }

    @Test
    public void gameStartDateIsTheFirstEventOrTheArchivingDate() {
        long archivedAt = date(2026, 12, 10);
        ArchivedGame timed = new ArchivedGame();
        timed.archivedAt = archivedAt;
        Checkpoint x = cp("x");
        x.prichod = date(2026, 12, 3, 8, 0);
        Checkpoint y = cp("y");
        y.prichod = date(2026, 12, 2, 8, 0);
        timed.stations.add(x);
        timed.stations.add(y);
        assertEquals(date(2026, 12, 2, 8, 0), timed.startDate());

        ArchivedGame untimed = new ArchivedGame();
        untimed.archivedAt = archivedAt;
        untimed.stations.add(cp("z"));
        assertEquals(archivedAt, untimed.startDate());

        ArchivedGame empty = new ArchivedGame();
        empty.archivedAt = archivedAt;
        assertEquals(archivedAt, empty.startDate());
    }

    @Test
    public void gameNamesAreComparedIgnoringCaseAndOuterSpaces() {
        assertTrue(ZapisnikModel.sameGameName("Hra", "  hra "));
        assertTrue(ZapisnikModel.sameGameName("ŠIFRA", "šifra"));
        assertFalse(ZapisnikModel.sameGameName("Hra", "Hra 2"));
        assertFalse("the diacritics count", ZapisnikModel.sameGameName("Sifra", "Šifra"));
    }

    @Test
    public void fileCountsCoverTheChosenCheckpoints() throws IOException {
        ZapisnikModel model = open();
        Checkpoint a = cp("A");
        Checkpoint b = cp("B");
        model.add(a);
        model.add(b);
        addFile(model, a.id, "1.jpg", 1000);
        addFile(model, a.id, "2.jpg", 2000);
        addFile(model, b.id, "3.pdf", 3000);
        assertEquals(3, model.totalFileCount());
        assertEquals(2, model.fileCount(ids(a)));
        assertEquals(3, model.fileCount(ids(a, b)));
        assertEquals(0, model.fileCount(a.id.substring(1)));
        model.remove(b.id);
        assertEquals(2, model.totalFileCount());
        assertEquals(0, model.fileCount(b.id));
        assertEquals(2, model.fileCount(a.id));
    }
}
