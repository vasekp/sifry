package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Team games of several devices over a server in the memory (the counterpart of ZapisnikTeamTests of the iOS version). */
public class ZapisnikTeamTest {

    private static final long HOUR = 3_600_000;

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();
    private FakeRelay relay;
    private final List<ScheduledExecutorService> mains = new ArrayList<>();

    @Before
    public void setUp() throws IOException {
        relay = new FakeRelay();
        ZapisnikTeams.setDebugServer(relay.address());
    }

    @After
    public void tearDown() throws IOException {
        ZapisnikTeams.setDebugServer(null);
        for (ScheduledExecutorService m : mains)
            m.shutdownNow();
        relay.close();
    }

    /** Everything on the thread of the test; nothing is done later. */
    private static final class Direct implements ZapisnikTeams.MainThread {
        public <T> T call(Callable<T> work) throws Exception {
            return work.call();
        }

        public void postDelayed(Runnable work, long delay) {
        }

        public void cancel(Runnable work) {
        }
    }

    private final class Device {
        final File dir;
        ZapisnikModel model;
        ZapisnikTeams teams;
        /** The game the tests are about: the last one that was entered. */
        ZapisnikTeam team;
        /** What the preferences remember. */
        String player = "";

        Device() throws IOException {
            dir = folder.newFolder();
            model = new ZapisnikModel(dir);
            restart();
        }

        /** The app was closed and opened again (the logbook stays the same object). */
        void restart() {
            teams = new ZapisnikTeams(model, dir, new ZapisnikTeams.PlayerStore() {
                public String load() {
                    return player;
                }

                public void save(String name) {
                    player = name;
                }
            }, new Direct(), false);
            if (team != null)
                team = teams.team(team.id);
        }

        /** The same with the logbook read from its file again. */
        void reopen() {
            model = new ZapisnikModel(dir);
            restart();
        }

        File state(ZapisnikTeam t) {
            return new File(new File(dir, ZapisnikTeams.STATES), t.id + ".json");
        }

        ZapisnikTeam create(String name, long ends) throws IOException {
            return create(name, ends, ids(model.items()));
        }

        ZapisnikTeam create(String name, long ends, Set<String> adding) throws IOException {
            team = teams.create(relay.address(), name, ends, adding);
            return team;
        }

        ZapisnikTeam join(ZapisnikTeam other, String... adding) throws IOException {
            TeamLink link = TeamLink.parse(other.link().toString());
            team = teams.join(link, teams.preview(link).name, new HashSet<>(Arrays.asList(adding)));
            return team;
        }

        /** The checkpoints of the game, or of the list when the device is in none. */
        List<Checkpoint> stations() {
            return team == null || !team.isJoined() ? model.items() : model.teamGame(team.id).stations;
        }

        /** What the players see in the list. */
        List<String> players() {
            List<String> r = new ArrayList<>();
            for (ZapisnikTeam.Player p : team.players())
                r.add((p.me ? "*" : "") + p.name);
            return r;
        }

        String station(String name) {
            Checkpoint c = new Checkpoint();
            c.nazev = name;
            model.add(c, team == null || !team.isJoined() ? null : team.id);
            return c.id;
        }

        /** Adds a checkpoint into the list. */
        String own(String name) {
            Checkpoint c = new Checkpoint();
            c.nazev = name;
            model.add(c);
            return c.id;
        }

        Attachment file(String station, String name, String content, long now) throws IOException {
            AttachmentStore.Pending p = model.files().prepare(station, name, "soubor", now);
            AttachmentStore.copy(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), p);
            return model.files().commit(p);
        }

        String content(Attachment a) throws IOException {
            return new String(Files.readAllBytes(model.files().file(a).toPath()), StandardCharsets.UTF_8);
        }

        List<String> names() {
            return namesOf(stations());
        }

        Set<String> archived() {
            Set<String> r = new HashSet<>();
            for (ArchivedGame g : model.games())
                for (Checkpoint c : g.stations)
                    r.add(c.nazev);
            return r;
        }
    }

    private static List<String> namesOf(List<Checkpoint> list) {
        List<String> r = new ArrayList<>();
        for (Checkpoint c : list)
            r.add(c.nazev);
        return r;
    }

    private static Set<String> ids(List<Checkpoint> list) {
        Set<String> r = new HashSet<>();
        for (Checkpoint c : list)
            r.add(c.id);
        return r;
    }

    private static List<String> gameNames(List<ArchivedGame> games) {
        List<String> r = new ArrayList<>();
        for (ArchivedGame g : games)
            r.add(g.name);
        return r;
    }

    /** The first device starts a game with all it has in the list and the others join it. */
    private void startGame(Device a, String name, Device... others) throws IOException {
        a.create(name, System.currentTimeMillis() + HOUR);
        a.team.syncOnce();
        for (Device d : others) {
            d.join(a.team);
            d.team.syncOnce();
        }
        settle(a);
    }

    private static void settle(Device... devices) throws IOException {
        for (int i = 0; i < 2; i++)
            for (Device d : devices)
                d.team.syncOnce();
    }

    /** The record as it lies on the server. */
    private Map<?, ?> onServer(TeamKeys keys, String name) throws IOException {
        String sid = keys.recordId(name);
        Object[] r = relay.rooms.get(keys.room).records.get(sid);
        return r == null ? null : (Map<?, ?>) Json.parse(new String(keys.openRecord(Base64Text.decode((String) r[1]), sid), StandardCharsets.UTF_8));
    }

    /** Puts a record into the room as another version of the app would. */
    private void putOnServer(TeamKeys keys, String name, String envelope) {
        String sid = keys.recordId(name);
        FakeRelay.Room room = relay.rooms.get(keys.room);
        room.seq++;
        room.records.put(sid, new Object[]{room.seq, Base64Text.encode(keys.sealRecord(envelope.getBytes(StandardCharsets.UTF_8), sid))});
    }

    private static TeamKeys keys(ZapisnikTeam team) {
        return new TeamKeys(team.link().secret);
    }

    // ---------------------------------------------------------------- the content

    @Test
    public void joiningDeviceGetsCheckpointsPhotosFilesAndTheName() throws IOException {
        Device a = new Device(), b = new Device();
        String id = a.station("Stanoviště 1");
        a.model.modify(id, c -> {
            c.heslo = "kód „ž“";
            c.prichod = 1_798_000_020_000L;
            c.gps = "50.1N, 14.4E";
        });
        a.file(id, "IMG_1.JPG", "fotka", 1000);
        a.file(id, "Plán.pdf", "dokument", 2000);
        for (int i = 2; i < 9; i++)
            a.station("Stanoviště " + i);

        startGame(a, "Bedna", b);

        assertEquals("Bedna", b.team.name());
        assertEquals(a.names(), b.names());
        assertEquals(a.stations(), b.stations());
        assertTrue(a.model.items().isEmpty());
        assertTrue("the game has a row of its own, not in the archive", b.model.games().isEmpty() && b.model.items().isEmpty());
        List<Attachment> files = b.model.files().files(id);
        assertEquals(2, files.size());
        assertTrue(files.get(0).isPhoto());
        assertEquals("1000p", files.get(0).folder);
        assertTrue("a photo gets its name from the time", files.get(0).name.startsWith("Foto 1970-01-01"));
        assertTrue(files.get(0).name.endsWith(".jpg"));
        assertEquals("fotka", b.content(files.get(0)));
        assertEquals("Plán.pdf", files.get(1).name);
        assertEquals("dokument", b.content(files.get(1)));
        assertEquals(0, a.team.pendingCount());
        assertEquals(0, b.team.pendingCount());
        assertEquals("no temporary file is left", 0, new File(b.dir, ZapisnikTeams.TEMPORARY).list().length);
    }

    @Test
    public void nothingMoreIsSentWhenNothingChanged() throws IOException {
        Device a = new Device(), b = new Device();
        String id = a.station("A");
        a.model.modify(id, c -> c.odchod = 1_798_000_021_000L);
        a.file(id, "x.png", "x", 1000);
        startGame(a, "Hra", b);
        int saves = relay.saves;
        for (int i = 0; i < 3; i++) {
            b.team.syncOnce();
            a.team.syncOnce();
        }
        assertEquals("the devices do not go on sending the same to each other", saves, relay.saves);
        assertEquals(1, relay.blobUploads);
    }

    @Test
    public void serverSeesNothingReadable() throws IOException {
        Device a = new Device();
        String id = a.station("TajneStanoviste");
        a.file(id, "TajnySoubor.txt", "TajnyObsah", 1000);
        startGame(a, "TajnaHra");
        String traffic = new String(relay.traffic.toByteArray(), StandardCharsets.ISO_8859_1);
        String secret = a.team.link().toString();
        for (String text : new String[]{"Tajn", id, "station", secret.substring(secret.indexOf('#') + 1)})
            assertFalse(text, traffic.contains(text));
        for (Object[] record : relay.room().records.values())
            assertFalse(new String(Base64Text.decode((String) record[1]), StandardCharsets.ISO_8859_1).contains("Tajn"));
        assertEquals("only a hash-like name of the file", 1, relay.room().blobs.size());
        assertFalse(new String(relay.room().blobs.values().iterator().next(), StandardCharsets.ISO_8859_1).contains("Tajny"));
    }

    @Test
    public void editsOfBothMembersMergeEvenWhenTheyCollideOnTheServer() throws Exception {
        Device a = new Device(), b = new Device();
        String id = a.station("A");
        startGame(a, "Hra", b);
        a.model.modify(id, c -> c.heslo = "od A");
        b.model.modify(id, c -> c.reseni = "od B");
        b.model.modify(id, c -> c.pozn = "starší");
        Thread.sleep(5); // within the same millisecond either of them could win
        a.model.modify(id, c -> c.pozn = "novější");
        a.team.syncOnce();
        b.team.syncOnce();
        a.team.syncOnce();
        for (Device d : new Device[]{a, b}) {
            Checkpoint c = d.model.station(id);
            assertEquals("od A", c.heslo);
            assertEquals("od B", c.reseni);
            assertEquals("novější", c.pozn);
        }
    }

    @Test
    public void deletionsTravelAndAnAdditionSavesTheCheckpoint() throws IOException {
        Device a = new Device(), b = new Device();
        String gone = a.station("Smazané");
        String saved = a.station("Zachráněné");
        a.file(gone, "a.jpg", "1", 1000);
        Attachment photo = a.file(saved, "b.jpg", "2", 2000);
        startGame(a, "Hra", b);

        a.model.remove(gone);
        a.model.remove(saved);
        b.file(saved, "nová.pdf", "3", 3000);   // added at the same time as the other one deleted the checkpoint
        a.team.syncOnce();
        b.team.syncOnce();
        a.team.syncOnce();
        b.team.syncOnce();

        assertEquals(Arrays.asList("Zachráněné"), a.names());
        assertEquals(a.names(), b.names());
        assertEquals(0, b.model.fileCount(gone));
        for (Device d : new Device[]{a, b}) {
            assertEquals(1, d.model.fileCount(saved));
            assertEquals("nová.pdf", d.model.files().files(saved).get(0).name);
        }
        assertNotNull(photo);
    }

    /** What was drawn on an iPad must survive the way through this version, which does not show it. */
    @Test
    public void annotationsFromIosAreKeptAndMerged() throws IOException {
        Device a = new Device(), b = new Device();
        String id = a.station("A");
        Attachment photo = a.file(id, "x.jpg", "x", 1000);
        startGame(a, "Hra", b);
        String key = id + "/1000.jpg";

        // An iPad: the record of the photo with one stroke and one label.
        TeamKeys keys = new TeamKeys(a.team.link().secret);
        String sid = keys.recordId("photo:" + key);
        Map<String, Object> record = a.model.document.photos.get(key).toJson();
        String stroke = "AAAAAAAA-0000-4000-8000-000000000001", label = "AAAAAAAA-0000-4000-8000-000000000002";
        String now = System.currentTimeMillis() + 5000 + "";
        String marks = "{\"" + stroke + "\":{\"c\":\"" + now + ".0.ipad0001\"},\"" + label + "\":{\"c\":\"" + now + ".1.ipad0001\"}}";
        record.put("marks", Json.parse(marks));
        String drawn = "{\"version\":1,\"strokes\":[{\"id\":\"" + stroke + "\",\"kind\":\"pen\",\"color\":1,\"width\":0.0125,"
                + "\"points\":[[0.1,0.25],[1,0.5]]}],\"labels\":[{\"id\":\"" + label + "\",\"text\":\"tady\",\"color\":2,"
                + "\"fontSize\":0.04,\"center\":[0.5,0.5]}]}";
        String envelope = "{\"id\":\"photo:" + key + "\",\"v\":1,\"p\":{\"photo\":{\"record\":" + Json.write(record)
                + ",\"annotations\":" + drawn + "}}}";
        FakeRelay.Room room = relay.room();
        room.seq++;
        room.records.put(sid, new Object[]{room.seq, Base64Text.encode(keys.sealRecord(envelope.getBytes(StandardCharsets.UTF_8), sid))});

        int saves = relay.saves;
        for (Device d : new Device[]{a, b}) {
            d.team.syncOnce();
            assertEquals(Json.parse(drawn), d.model.files().annotations(d.model.files().files(id).get(0)));
        }
        assertEquals("nothing to add, so nothing is sent back", saves, relay.saves);

        // Sent again whole (a new game), the drawing goes with the photo.
        a.model.restoreGame(a.team.leave().id);
        b.team.leave();
        Device c = new Device();
        startGame(a, "Druhá", c);
        assertEquals(Json.parse(drawn), c.model.files().annotations(c.model.files().files(id).get(0)));
        assertEquals("the hidden file is not one of the files", 1, c.model.fileCount(id));
        a.model.files().remove(photo);
        settle(a, c);
        assertEquals(0, c.model.fileCount(id));
    }

    /** The iOS version lets people write into a PDF: the newer content replaces the older one here. */
    @Test
    public void newerContentOfAFileReplacesTheOlder() throws IOException {
        Device a = new Device(), b = new Device();
        String id = a.station("A");
        a.file(id, "plan.pdf", "v1", 1000);
        startGame(a, "Hra", b);

        FileRecord r = a.model.document.files.get(id + "/1000").copy();
        r.revision = a.model.newStamp();
        File newer = folder.newFile();
        Files.write(newer.toPath(), "verze 2".getBytes(StandardCharsets.UTF_8));
        TeamKeys keys = new TeamKeys(a.team.link().secret);
        byte[] content = "verze 2".getBytes(StandardCharsets.UTF_8);
        String blob = keys.blobId(content), sid = keys.recordId("file:" + r.key());
        FakeRelay.Room room = relay.room();
        room.blobs.put(blob, keys.sealBlob(content, blob));
        room.seq++;
        String envelope = "{\"id\":\"file:" + r.key() + "\",\"v\":1,\"p\":{\"file\":" + Json.write(r.toJson()) + "},\"blob\":\"" + blob + "\"}";
        room.records.put(sid, new Object[]{room.seq, Base64Text.encode(keys.sealRecord(envelope.getBytes(StandardCharsets.UTF_8), sid))});

        b.team.syncOnce();
        Attachment file = b.model.files().files(id).get(0);
        assertEquals("verze 2", b.content(file));
        assertEquals("the size in the list too", 7, file.size);
        assertEquals("plan.pdf", file.name);
    }

    /** Records nobody of ours could have made do not get to the logbook, let alone to the disk outside its folders. */
    @Test
    public void recordsThatDoNotFitAreIgnoredAndNotOverwritten() throws IOException {
        Device a = new Device();
        a.station("A");
        startGame(a, "Hra");
        TeamKeys keys = new TeamKeys(a.team.link().secret);
        FakeRelay.Room room = relay.room();
        String at = "5.0.zlo";
        String path = "../../../../venku";
        String[] names = {"file:" + path + "/7", "station:AAAAAAAA-0000-4000-8000-000000000009", "neznámý", "game:x"};
        String[] bodies = {
                "{\"file\":{\"stationID\":\"" + path + "\",\"folder\":\"7\",\"name\":\"x\",\"added\":\"" + at + "\",\"revision\":\"" + at + "\"}}",
                "{\"game\":{\"id\":\"AAAAAAAA-0000-4000-8000-000000000008\",\"name\":{\"s\":\"" + at + "\",\"v\":\"x\"},"
                        + "\"archivedAt\":{\"s\":\"" + at + "\",\"v\":1},\"created\":\"" + at + "\"}}",
                "{\"cosi\":{}}", "[1]"};
        for (int i = 0; i < names.length; i++) {
            String sid = keys.recordId(names[i]);
            room.seq++;
            String envelope = "{\"id\":\"" + names[i] + "\",\"v\":1,\"p\":" + bodies[i] + "}";
            room.records.put(sid, new Object[]{room.seq, Base64Text.encode(keys.sealRecord(envelope.getBytes(StandardCharsets.UTF_8), sid))});
        }
        room.seq++;
        room.records.put("AAAAAAAAAAAAAAAAAAAAAA", new Object[]{room.seq, Base64Text.encode(new byte[40])});
        a.team.syncOnce();
        assertEquals(Arrays.asList("A"), a.names());
        assertTrue(a.model.games().isEmpty());
        assertTrue(a.model.document.files.isEmpty());
        a.station("B");
        a.team.syncOnce();
        assertEquals("the synchronization goes on", 0, a.team.pendingCount());
    }

    @Test
    public void tooLargeFileIsSkippedAndTheRestTravels() throws IOException {
        relay.maxBlob = 100;
        Device a = new Device(), b = new Device();
        String id = a.station("A");
        a.file(id, "velký.pdf", String.join("", Collections.nCopies(50, "velký")), 1000);
        a.file(id, "malý.txt", "malý", 2000);
        startGame(a, "Hra", b);
        assertEquals(Arrays.asList("velký.pdf"), a.team.tooLargeNames());
        assertEquals(0, a.team.pendingCount());
        assertEquals(1, b.model.fileCount(id));
        assertEquals("malý.txt", b.model.files().files(id).get(0).name);
    }

    // ---------------------------------------------------------------- the archive

    @Test
    public void ownCheckpointsStayPrivateUnlessTheyAreAdded() throws IOException {
        Device a = new Device(), b = new Device();
        a.own("Archivované");
        a.model.archive(null, "Moje", System.currentTimeMillis());
        String kept = a.own("Ponechané"), added = a.own("Přidané");
        b.own("Cizí");
        a.create("Hra", System.currentTimeMillis() + HOUR, Collections.singleton(added));
        b.join(a.team);
        settle(a, b);

        assertEquals(Arrays.asList("Přidané"), a.names());
        assertEquals(Arrays.asList("Ponechané"), namesOf(a.model.items()));
        assertEquals(Arrays.asList("Moje"), gameNames(a.model.games()));
        assertEquals(Arrays.asList("Přidané"), b.names());
        assertEquals(Arrays.asList("Cizí"), namesOf(b.model.items()));
        assertTrue(b.model.games().isEmpty());

        // Later changes of what is not in the game stay here too.
        a.model.modify(kept, c -> c.heslo = "tajné");
        a.model.archive(null, "Hra", System.currentTimeMillis());
        assertEquals("the archived game of the same name is another one", 0, a.team.pendingCount());
        settle(a, b);
        assertEquals(Arrays.asList("Přidané"), b.names());
        assertEquals("the data about the game, one checkpoint and two players", 4, relay.room().records.size());
    }

    @Test
    public void severalGamesRunSideBySide() throws IOException {
        Device a = new Device(), b = new Device(), c = new Device();
        ZapisnikTeam first = a.create("První", System.currentTimeMillis() + HOUR);
        a.station("1");
        ZapisnikTeam second = a.create("Druhá", System.currentTimeMillis() + HOUR);
        a.station("2");
        String own = a.own("moje");
        first.syncOnce();
        second.syncOnce();
        b.join(first);
        c.join(second);
        settle(b, c);

        assertEquals("the newest first", Arrays.asList("Druhá", "První"), gameNames(a.model.teamGames()));
        assertEquals(Arrays.asList("1"), b.names());
        assertEquals(Arrays.asList("2"), c.names());
        assertEquals(Arrays.asList("moje"), namesOf(a.model.items()));
        assertEquals(2, new File(a.dir, ZapisnikTeams.STATES).list().length);

        // One of the games ends, the other goes on.
        c.station("3");
        c.team.syncOnce();
        first.endGame(System.currentTimeMillis());
        second.syncOnce();
        assertEquals(Arrays.asList("Druhá"), gameNames(a.model.teamGames()));
        assertEquals(Arrays.asList("První"), gameNames(a.model.games()));
        assertEquals(Arrays.asList("2", "3"), namesOf(a.model.teamGame(second.id).stations));
        assertNull(a.teams.team(first.id));
        assertEquals(second, a.teams.team(second.id));
        a.restart();
        assertNotNull(a.teams.team(second.id));
        assertEquals("the list is not touched by any of it", own, a.model.items().get(0).id);
    }

    @Test
    public void checkpointsAreNumberedSeparatelyInEveryGame() throws IOException {
        Device a = new Device();
        java.util.TimeZone zone = java.util.TimeZone.getTimeZone("Europe/Prague");
        String pattern = "Stanoviště %d";
        a.model.addNew(null, 0, zone, true, pattern, null);
        a.model.addNew(null, 0, zone, true, pattern, null);
        ZapisnikTeam first = a.create("První", System.currentTimeMillis() + HOUR, Collections.<String>emptySet());
        ZapisnikTeam second = a.create("Druhá", System.currentTimeMillis() + HOUR, Collections.<String>emptySet());
        String id = a.model.addNew(first.id, 0, zone, true, pattern, null);
        a.model.addNew(first.id, 0, zone, true, pattern, null);
        a.model.addNew(second.id, 0, zone, true, pattern, null);
        a.model.addNew(null, 0, zone, true, pattern, null);
        assertEquals(Arrays.asList("Stanoviště 1", "Stanoviště 2", "Stanoviště 3"), namesOf(a.model.items()));
        assertEquals(Arrays.asList("Stanoviště 1", "Stanoviště 2"), namesOf(a.model.teamGame(first.id).stations));
        assertEquals(Arrays.asList("Stanoviště 1"), namesOf(a.model.teamGame(second.id).stations));
        assertEquals("the detail finds it", "Stanoviště 1", a.model.station(id).nazev);
        assertTrue("the departure too", a.model.checkOut(id, System.currentTimeMillis(), zone));
    }

    /** The other way round: what is in the archive is the business of this device only, even when the team knew it. */
    @Test
    public void checkpointTheTeamHasComesBackFromTheListIntoTheGame() throws IOException {
        Device a = new Device(), b = new Device();
        String id = a.station("A");
        startGame(a, "Hra", b);
        TeamLink link = b.team.link();
        b.team.leave();
        b.model.restoreGame(b.model.games().get(0).id);
        assertEquals(Arrays.asList("A"), namesOf(b.model.items()));
        b.model.modify(id, c -> c.pozn = "mimo hru");
        a.model.modify(id, c -> c.heslo = "od týmu");
        a.team.syncOnce();

        assertEquals("the person is not asked about it", Collections.singleton(id), b.teams.preview(link).stations);
        b.join(a.team);
        settle(b, a, b);
        assertTrue(b.model.items().isEmpty());
        for (Device d : new Device[]{a, b}) {
            assertEquals(1, d.stations().size());
            assertEquals("od týmu", d.stations().get(0).heslo);
            assertEquals("mimo hru", d.stations().get(0).pozn);
        }
    }

    // ---------------------------------------------------------------- the older version (a single game, the whole list was its)

    @Test
    public void gameOfTheOlderVersionIsTakenOver() throws IOException {
        Device a = new Device(), b = new Device();
        a.own("loňské");
        a.model.archive(null, "Loňská", System.currentTimeMillis());
        String id = a.station("A");
        a.file(id, "x.jpg", "x", 1000);
        startGame(a, "Rozehraná", b);
        String game = a.team.id;
        TeamLink link = a.team.link();

        // Back to the form of the older version: the checkpoints in the list, one queue, the state in a single file.
        File older = new File(a.dir, ZapisnikTeams.OLDER_STATE_FILE), logbook = new File(a.dir, "zapisnik.json");
        Map<String, Object> state = map(Json.parse(Json.readText(a.state(a.team))));
        state.remove("members");
        state.remove("memberPending");
        state.put("blocked", Collections.singletonList(keys(a.team).recordId("member:" + b.model.document.clock.node)));
        Json.writeFile(older, state);
        assertTrue(a.state(a.team).delete());
        a.model.modify(id, c -> c.pozn = "čeká na odeslání");
        Map<String, Object> doc = map(Json.parse(Json.readText(logbook)));
        doc.remove("teams");
        doc.put("teamPending", Collections.singletonList("station:" + id));
        for (Object g : Json.list(doc, "games").toArray())
            if (game.equals(((Map<?, ?>) g).get("id")))
                Json.list(doc, "games").remove(g);
        for (Object o : Json.list(doc, "stations"))
            if (id.equals(((Map<?, ?>) o).get("id")))
                map(((Map<?, ?>) o).get("game")).remove("v");
        Json.writeFile(logbook, doc);
        ZapisnikModel before = new ZapisnikModel(a.dir);
        assertEquals(Arrays.asList("A"), namesOf(before.items()));
        assertNotNull(before.document.olderTeam);

        a.reopen();
        a.team = a.teams.team(game);
        assertNotNull(a.team);
        assertEquals(link, a.team.link());
        assertTrue(a.model.items().isEmpty());
        assertEquals(Arrays.asList("Rozehraná"), gameNames(a.model.teamGames()));
        assertEquals(Arrays.asList("A"), a.names());
        assertEquals("the archive stays", Arrays.asList("Loňská"), gameNames(a.model.games()));
        assertFalse(older.exists());
        assertTrue(a.state(a.team).isFile());
        assertNull(a.model.document.olderTeam);
        assertEquals("the team has the photo", 1, a.team.pendingCount());
        settle(a, b);
        assertEquals("čeká na odeslání", b.stations().get(0).pozn);
        assertEquals(1, relay.blobUploads);
        assertEquals("the players are learned from the server", 2, a.players().size());

        // Another start converts nothing any more.
        a.own("nové");
        a.reopen();
        assertEquals(Arrays.asList("nové"), namesOf(a.model.items()));
        assertEquals(Arrays.asList("A"), a.names());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    /** The logbook came from a backup without the game of the older version (its file is not backed up): the list stays a list. */
    @Test
    public void olderGameWithoutItsStateIsForgotten() throws IOException {
        Device a = new Device();
        a.own("A");
        a.model.document.olderTeam = new java.util.TreeSet<>();
        a.own("B");
        a.reopen();
        assertNull(a.model.document.olderTeam);
        assertEquals(Arrays.asList("A", "B"), namesOf(a.model.items()));
        assertTrue(a.model.teamGames().isEmpty());
    }

    /**
     * A checkpoint is on the server without its game: the older version then shows it in its list, which belongs to the team
     * there. What comes from it (without a game, or moved into some game of its own) belongs to the team game.
     */
    @Test
    public void recordsStayCompatibleWithTheOlderVersion() throws IOException {
        Device a = new Device();
        String id = a.station("A");
        startGame(a, "Smíšená");
        TeamKeys keys = keys(a.team);
        assertEquals("the game is not sent", 3, relay.room().records.size());
        assertNull(onServer(keys, "game:" + a.team.id));
        Map<String, Object> sent = map(((Map<?, ?>) onServer(keys, "station:" + id).get("p")).get("station"));
        Map<String, Object> game = map(sent.get("game"));
        assertFalse(game.containsKey("v"));
        assertEquals(a.model.document.stations.get(id).game.stamp.toString(), game.get("s"));

        SyncClock clock = new SyncClock();
        long now = System.currentTimeMillis();
        Checkpoint c = new Checkpoint();
        c.nazev = "ze starší verze";
        StationRecord added = new StationRecord(c, null, clock.tick(now + 1000));
        putOnServer(keys, "station:" + c.id, Json.write(older("station:" + c.id, new SyncRecord(added, null, null))));
        GameRecord own = new GameRecord(Wire.newId(), "Odložené", now, clock.tick(now + 1001));
        putOnServer(keys, "game:" + own.id, Json.write(older("game:" + own.id, new SyncRecord(own, null, null))));
        StationRecord moved = StationRecord.fromJson(sent);
        moved.move(own.id, clock.tick(now + 1002));
        putOnServer(keys, "station:" + id, Json.write(older("station:" + id, new SyncRecord(moved, null, null))));
        a.team.syncOnce();
        assertEquals(new HashSet<>(Arrays.asList("A", "ze starší verze")), new HashSet<>(a.names()));
        assertTrue(a.model.items().isEmpty());
        assertTrue("the game of the other person is not here", a.model.games().isEmpty());
        assertEquals("nothing is sent back", 0, a.team.pendingCount());
        int saves = relay.saves;
        settle(a);
        assertEquals(saves, relay.saves);
    }

    private static Map<String, Object> older(String name, SyncRecord record) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("id", name);
        m.put("v", 1L);
        m.put("p", record.payload());
        return m;
    }

    // ---------------------------------------------------------------- the end of the game

    @Test
    public void endingTheGameArchivesItAndLeavesOnEveryDevice() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        startGame(a, "Bedna", b);
        b.station("B");
        b.team.syncOnce();
        long now = System.currentTimeMillis();

        ZapisnikTeams.Finished result = a.team.endGame(now);

        assertEquals("Bedna", result.name);
        assertTrue(result.archived);
        assertFalse(a.team.isJoined());
        assertNull("who ended the game needs no message", a.teams.takeFinished());
        assertEquals("the server keeps the room for the others", (now + ZapisnikTeam.GRACE_AFTER_END) / 1000, relay.room().expires);

        b.team.syncOnce();
        assertFalse("the game ends for the others by itself", b.team.isJoined());
        ZapisnikTeams.Finished news = b.teams.takeFinished();
        assertEquals("Bedna", news.name);
        assertEquals(b.model.games().get(0).id, news.id);
        assertNull("it is told only once", b.teams.takeFinished());
        for (Device d : new Device[]{a, b}) {
            assertTrue(d.model.items().isEmpty());
            assertEquals(1, d.model.games().size());
            assertEquals("Bedna", d.model.games().get(0).name);
            assertEquals(new HashSet<>(Arrays.asList("A", "B")), d.archived());
            assertTrue("nothing is noted for the team any more", d.model.document.teams.isEmpty());
            assertTrue(d.model.teamGames().isEmpty());
            assertFalse(d.state(d.team).exists());
            assertNull(d.teams.team(d.team.id));
        }
        assertEquals(a.model.games().get(0).id, b.model.games().get(0).id);

        int records = relay.room().records.size();
        b.station("Nové");
        b.team.syncOnce();
        a.team.syncOnce();
        assertTrue("nothing arrives after the end", a.model.items().isEmpty());
        assertEquals(records, relay.room().records.size());
    }

    @Test
    public void deviceThatWasOfflineArchivesItsOwnCheckpointsToo() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        startGame(a, "Hra", b);
        b.station("B");
        a.team.endGame(System.currentTimeMillis());
        b.team.syncOnce();
        assertFalse(b.team.isJoined());
        assertEquals(new HashSet<>(Arrays.asList("A", "B")), b.archived());
    }

    @Test
    public void endingWithoutConnectionChangesNothing() throws IOException {
        Device a = new Device();
        a.station("A");
        startGame(a, "Hra");
        relay.setOffline(true);
        try {
            a.team.endGame(System.currentTimeMillis());
            fail("impossible without the server");
        } catch (TeamRelayException e) {
            fail("not an answer of the server: " + e);
        } catch (IOException e) {
            // as expected
        }
        assertTrue(a.team.isJoined());
        assertFalse(a.team.isClosing());
        assertEquals(Arrays.asList("A"), a.names());
    }

    @Test
    public void endingFinishesLaterWhenTheConnectionDropsHalfway() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        startGame(a, "Hra", b);
        relay.offlineAfterPutRoom = true;
        assertNull(a.team.endGame(System.currentTimeMillis()));
        assertTrue(a.team.isJoined());
        assertTrue(a.team.isClosing());
        assertFalse("it cannot be renamed any more", a.team.rename("Jiná"));
        assertEquals("the page of the game stays until it is finished", Arrays.asList("A"), a.names());
        relay.setOffline(false);
        a.restart();
        assertTrue("it survives closing the app", a.team.isClosing());
        a.team.syncOnce();
        assertFalse(a.team.isJoined());
        b.team.syncOnce();
        assertFalse(b.team.isJoined());
        for (Device d : new Device[]{a, b})
            assertEquals(Collections.singleton("A"), d.archived());
    }

    @Test
    public void gameWithoutCheckpointsLeavesNoEmptyGameInTheArchive() throws IOException {
        Device a = new Device(), b = new Device();
        startGame(a, "Prázdná", b);
        assertFalse(a.team.endGame(System.currentTimeMillis()).archived);
        b.team.syncOnce();
        ZapisnikTeams.Finished news = b.teams.takeFinished();
        assertEquals("Prázdná", news.name);
        assertFalse(news.archived);
        for (Device d : new Device[]{a, b}) {
            assertTrue(d.model.games().isEmpty());
            assertTrue(d.model.teamGames().isEmpty());
        }
    }

    @Test
    public void roomDeletedAfterTheEndArchivesTheGameButNotDuringIt() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        b.station("B");
        a.create("Dohraná", System.currentTimeMillis() - 60_000);
        a.team.roomIsGone();
        assertFalse(a.team.isJoined());
        assertEquals("Dohraná", a.teams.takeFinished().name);
        assertEquals(Collections.singleton("A"), a.archived());

        b.create("Běžící", System.currentTimeMillis() + HOUR);
        b.team.roomIsGone();
        assertTrue(b.team.isJoined());
        assertEquals(ZapisnikTeam.Status.GONE, b.team.status());
        assertEquals(Arrays.asList("B"), b.names());
    }

    // ---------------------------------------------------------------- entering and leaving

    @Test
    public void previewShowsTheGameWithoutJoining() throws IOException {
        Device a = new Device(), b = new Device();
        String id = a.station("A");
        startGame(a, "Bedna");
        ZapisnikTeams.Preview p = b.teams.preview(a.team.link());
        assertEquals("Bedna", p.name);
        assertEquals(Long.valueOf(a.team.ends()), p.ends);
        assertEquals(Collections.singleton(id), p.stations);
        assertFalse(p.closed);
        assertTrue(b.model.teamGames().isEmpty());
        TeamLink link = a.team.link();
        a.team.endGame(System.currentTimeMillis());
        assertTrue(b.teams.preview(link).closed);
    }

    @Test
    public void leavingArchivesTheGameHereAndTheOthersPlayOn() throws IOException {
        Device a = new Device(), b = new Device();
        String id = a.station("A");
        startGame(a, "Hra", b);
        b.station("B");   // not sent yet
        ZapisnikTeams.Finished how = b.team.leave();
        assertTrue(how.archived);
        assertNull("the person did it", b.teams.takeFinished());
        a.model.modify(id, c -> c.heslo = "nové");
        settle(a, b);
        assertEquals(Arrays.asList("A"), a.names());
        assertTrue(b.model.items().isEmpty() && b.model.teamGames().isEmpty());
        assertEquals(Arrays.asList("Hra"), gameNames(b.model.games()));
        assertEquals(new HashSet<>(Arrays.asList("A", "B")), b.archived());
        assertEquals("", b.model.station(id).heslo);
        assertEquals(ZapisnikTeam.Status.OFF, b.team.status());
        assertFalse(b.state(b.team).exists());

        // The return: the game is taken out of the archive and catches up in both directions.
        b.join(a.team);
        settle(b, a);
        assertTrue(b.model.games().isEmpty());
        assertEquals("nové", b.model.station(id).heslo);
        assertEquals(new HashSet<>(Arrays.asList("A", "B")), new HashSet<>(a.names()));
        b.team.leave();
        b.restart();
        assertNull(b.team);
    }

    @Test
    public void openingTheLinkAgainDoesNotJoinTwice() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        startGame(a, "Hra", b);
        ZapisnikTeam known = b.team;
        assertEquals(known, b.teams.team(TeamLink.parse(a.team.link().toString())));
        String own = b.own("moje");
        assertEquals(known, b.join(a.team, own));
        assertEquals(1, b.model.teamGames().size());
        assertEquals("nothing moves", Arrays.asList("moje"), namesOf(b.model.items()));
    }

    @Test
    public void checkpointsCanBeAddedWhenJoining() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        String id = b.own("B");
        b.file(id, "x.png", "x", 1000);
        b.own("C");
        startGame(a, "Hra");
        b.join(a.team, id);
        assertEquals("the name is known at once", "Hra", b.team.name());
        settle(b, a);
        assertEquals(new HashSet<>(Arrays.asList("A", "B")), new HashSet<>(a.names()));
        assertEquals(1, a.model.fileCount(id));
        assertEquals(Arrays.asList("C"), namesOf(b.model.items()));
    }

    // ---------------------------------------------------------------- the name of the game

    @Test
    public void renamingReachesTheTeamAndTheArchive() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        startGame(a, "Hra", b);
        assertFalse("an empty name", b.team.rename("  "));
        assertTrue(b.team.rename("  Bedna 2026 "));
        assertEquals("Bedna 2026", b.team.name());
        assertEquals(Arrays.asList("Bedna 2026"), gameNames(b.model.teamGames()));
        settle(b, a);
        assertEquals("Bedna 2026", a.team.name());
        assertEquals(Arrays.asList("Bedna 2026"), gameNames(a.model.teamGames()));
        int saves = relay.saves;
        assertTrue(b.team.rename("Bedna 2026"));
        settle(a, b);
        assertEquals("the same name is not sent", saves, relay.saves);
        a.team.endGame(System.currentTimeMillis());
        b.team.syncOnce();
        for (Device d : new Device[]{a, b})
            assertEquals(Arrays.asList("Bedna 2026"), gameNames(d.model.games()));
        assertFalse(a.team.rename("po konci"));
    }

    @Test
    public void renamingSurvivesClosingTheAppBeforeItIsSent() throws Exception {
        Device a = new Device(), b = new Device();
        a.station("A");
        startGame(a, "Hra", b);
        relay.setOffline(true);
        a.team.rename("dřívější");
        Thread.sleep(5);
        b.team.rename("pozdější");
        a.reopen();
        assertEquals("dřívější", a.team.name());
        assertEquals(Arrays.asList("dřívější"), gameNames(a.model.teamGames()));
        relay.setOffline(false);
        settle(a, b, a);
        for (Device d : new Device[]{a, b}) {
            assertEquals("the later one holds", "pozdější", d.team.name());
            assertEquals(Arrays.asList("pozdější"), gameNames(d.model.teamGames()));
        }
    }

    // ---------------------------------------------------------------- the players

    @Test
    public void playersSeeEachOtherAndTheirNewNames() throws IOException {
        Device a = new Device(), b = new Device(), c = new Device();
        a.teams.setPlayerName(" Adam ");
        b.teams.setPlayerName("Žofie");
        startGame(a, "Hra", b, c);
        settle(a, b, c);
        assertEquals("who has no name is the last", Arrays.asList("*Adam", "Žofie", ""), a.players());
        assertEquals(Arrays.asList("*Žofie", "Adam", ""), b.players());
        assertEquals("Android", a.team.players().get(2).device);
        assertEquals("device", "Android", ((Map<?, ?>) onServer(keys(a.team), "member:" + c.model.document.clock.node).get("member")).get("device"));

        c.teams.setPlayerName("Bára");
        settle(c, a);
        assertEquals(Arrays.asList("*Adam", "Bára", "Žofie"), a.players());
        c.teams.setPlayerName("");
        settle(c, a);
        assertEquals(Arrays.asList("*Adam", "Žofie", ""), a.players());
        assertEquals("the checkpoints have nothing to do with it", 0, a.model.items().size() + a.stations().size());
    }

    @Test
    public void playerIsSeenAgainOnlyAfterAWhile() throws IOException {
        Device a = new Device(), b = new Device();
        startGame(a, "Hra", b);
        long first = a.team.players().get(1).seen;
        int saves = relay.saves;
        b.teams.clockShift = ZapisnikTeam.MEMBER_INTERVAL - 60_000;
        settle(b, a);
        assertEquals("the server is not bothered with every round", saves, relay.saves);
        b.teams.clockShift = ZapisnikTeam.MEMBER_INTERVAL + 60_000;
        settle(b, a);
        assertEquals(saves + 1, relay.saves);
        assertTrue(a.team.players().get(1).seen >= first + ZapisnikTeam.MEMBER_INTERVAL + 59_000);
    }

    @Test
    public void playerWhoLeavesDisappearsAndMayComeBack() throws Exception {
        Device a = new Device(), b = new Device();
        a.station("A");
        b.teams.setPlayerName("Eva");
        startGame(a, "Hra", b);
        settle(a);
        assertEquals(Arrays.asList("*", "Eva"), a.players());
        b.team.leave();
        b.team.leaving.join();
        settle(a);
        assertEquals(Arrays.asList("*"), a.players());
        assertEquals("the record stays with the news", Boolean.TRUE,
                ((Map<?, ?>) onServer(keys(a.team), "member:" + b.model.document.clock.node).get("member")).get("left"));

        b.join(a.team);
        settle(b, a);
        assertEquals(Arrays.asList("*Eva", ""), b.players());
        assertEquals(Arrays.asList("*", "Eva"), a.players());

        // Without the connection the others go on seeing the player; the leaving itself succeeds.
        relay.setOffline(true);
        b.team.leave();
        b.team.leaving.join();
        assertTrue(b.model.teamGames().isEmpty());
        relay.setOffline(false);
        settle(a);
        assertEquals(Arrays.asList("*", "Eva"), a.players());
    }

    /** The state was saved by a version that did not know the players and put their records away as unknown. */
    @Test
    public void gameFromAVersionWithoutPlayersPicksThemUp() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        b.teams.setPlayerName("Eva");
        startGame(a, "Hra", b);
        settle(a);
        Map<String, Object> state = map(Json.parse(Json.readText(a.state(a.team))));
        state.remove("members");
        state.remove("memberPending");
        TeamKeys keys = keys(a.team);
        state.put("blocked", Collections.singletonList(keys.recordId("member:" + b.model.document.clock.node)));
        Json.writeFile(a.state(a.team), state);
        a.restart();
        assertTrue(a.team.players().isEmpty());
        settle(a);
        assertEquals(Arrays.asList("*", "Eva"), a.players());
        assertEquals(Arrays.asList("A"), a.names());
        assertEquals(0, a.team.pendingCount());
    }

    @Test
    public void unknownDataOfAPlayerDoNoHarm() throws IOException {
        Device a = new Device();
        a.station("A");
        startGame(a, "Hra");
        TeamKeys keys = keys(a.team);
        putOnServer(keys, "member:hodinky", "{\"id\":\"member:hodinky\",\"v\":1,\"member\":{\"device\":\"Watch\",\"seen\":800000000.5,"
                + "\"name\":\"  Dlouhé\\njméno " + String.join("", Collections.nCopies(20, "x😀")) + "\",\"battery\":3}}");
        putOnServer(keys, "member:zlo", "{\"id\":\"member:zlo\",\"v\":1,\"member\":{\"device\":7}}");
        putOnServer(keys, "member:novy", "{\"id\":\"member:novy\",\"v\":2,\"member\":{\"device\":\"iPhone\",\"seen\":1}}");
        settle(a);
        assertEquals(2, a.players().size());
        ZapisnikTeam.Player p = a.team.players().get(1);
        assertEquals("Watch", p.device);
        assertTrue(p.name.startsWith("Dlouhé jméno x😀"));
        assertEquals(40, p.name.codePointCount(0, p.name.length()));
        assertEquals(1_778_307_200_500L, p.seen);
        a.station("B");
        settle(a);
        assertEquals("the synchronization goes on", 0, a.team.pendingCount());
        a.restart();
        assertEquals("it is remembered", 2, a.players().size());
    }

    @Test
    public void playerNameIsRememberedAndCleaned() throws IOException {
        Device a = new Device();
        a.teams.setPlayerName("  Adam\nz Brna ");
        assertEquals("Adam z Brna", a.teams.playerName());
        assertEquals("Adam z Brna", a.player);
        a.restart();
        assertEquals("Adam z Brna", a.teams.playerName());
        startGame(a, "Hra");
        assertEquals("the game started later knows it", Arrays.asList("*Adam z Brna"), a.players());
    }

    // ---------------------------------------------------------------- closing the app and wrong states

    @Test
    public void gameSurvivesClosingTheApp() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        startGame(a, "Hra", b);
        a.restart();
        assertTrue(a.team.isJoined());
        assertEquals("Hra", a.team.name());
        a.station("B");
        int saves = relay.saves;
        a.team.syncOnce();
        assertEquals("only what is new is sent", saves + 1, relay.saves);
        b.team.syncOnce();
        assertEquals(Arrays.asList("A", "B"), b.names());
    }

    @Test
    public void newEndReachesTheTeam() throws IOException {
        Device a = new Device(), b = new Device();
        startGame(a, "Hra", b);
        long ends = (System.currentTimeMillis() / 1000 + 7200) * 1000;
        b.team.setEnds(ends);
        b.team.syncOnce();
        a.team.syncOnce();
        assertEquals(ends, a.team.ends());
        assertEquals((ends + ZapisnikTeam.GRACE_AFTER_END) / 1000, relay.room().expires);
    }

    @Test
    public void wrongLinksAreRefused() throws IOException {
        Device a = new Device(), b = new Device();
        startGame(a, "Hra");
        try {
            b.teams.join(new TeamLink(relay.address(), TeamKeys.newSecret()), "", Collections.<String>emptySet());
            fail("there is no such room");
        } catch (TeamRelayException e) {
            assertEquals(TeamRelayException.Kind.ROOM_GONE, e.kind);
        }
        try {
            b.teams.join(new TeamLink("https://jinde.example", a.team.link().secret), "", Collections.<String>emptySet());
            fail("another server");
        } catch (TeamRelayException e) {
            assertEquals(TeamRelayException.Kind.UNAUTHORIZED, e.kind);
        }
        assertTrue(b.model.teamGames().isEmpty());
    }

    /** The logbook was restored from a backup without the game (its file is not backed up): the game goes to the archive. */
    @Test
    public void gameWithoutItsStateMovesToTheArchive() throws IOException {
        Device a = new Device();
        a.station("A");
        a.own("B");
        startGame(a, "Hra");
        a.own("C");
        assertTrue(a.state(a.team).delete());
        a.reopen();
        assertNull(a.team);
        assertTrue(a.model.document.teams.isEmpty());
        assertTrue(a.model.teamGames().isEmpty());
        assertEquals(Arrays.asList("Hra"), gameNames(a.model.games()));
        assertEquals(new HashSet<>(Arrays.asList("A", "B")), a.archived());
        assertEquals(Arrays.asList("C"), namesOf(a.model.items()));
    }

    /** The app ended right after the state was saved, before the logbook knew about the game. */
    @Test
    public void entryCutOffInTheMiddleIsFinished() throws IOException {
        Device a = new Device(), b = new Device();
        a.station("A");
        startGame(a, "Hra");
        b.join(a.team);
        b.model.document.teams.clear();
        b.model.document.games.clear();
        b.own("moje");
        b.reopen();
        settle(b);
        assertEquals(Arrays.asList("Hra"), gameNames(b.model.teamGames()));
        assertEquals(Arrays.asList("A"), b.names());
        assertEquals(Arrays.asList("moje"), namesOf(b.model.items()));
    }

    // ---------------------------------------------------------------- the loop

    /** A thread of its own as the main one, as in the app. */
    private final class Threaded implements ZapisnikTeams.MainThread {
        final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
        final Map<Runnable, Future<?>> later = new java.util.HashMap<>();
        private Thread thread;

        Threaded() {
            mains.add(executor);
            executor.execute(() -> thread = Thread.currentThread());
        }

        public <T> T call(Callable<T> work) throws Exception {
            if (Thread.currentThread() == thread)
                return work.call();
            try {
                return executor.submit(work).get();
            } catch (ExecutionException e) {
                throw e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
            }
        }

        public void postDelayed(Runnable work, long delay) {
            synchronized (later) {
                later.put(work, executor.schedule(work, delay / 10, TimeUnit.MILLISECONDS));
            }
        }

        public void cancel(Runnable work) {
            synchronized (later) {
                Future<?> f = later.remove(work);
                if (f != null)
                    f.cancel(false);
            }
        }
    }

    private final class LiveDevice {
        final Threaded main = new Threaded();
        final ZapisnikModel model;
        final ZapisnikTeams teams;
        volatile ZapisnikTeam team;

        LiveDevice() throws Exception {
            File dir = folder.newFolder();
            model = main.call(() -> new ZapisnikModel(dir));
            teams = main.call(() -> new ZapisnikTeams(model, dir, new ZapisnikTeams.PlayerStore() {
                public String load() {
                    return "";
                }

                public void save(String name) {
                }
            }, main, true));
            main.call(() -> {
                teams.resume();
                return null;
            });
        }

        void create(String name) throws Exception {
            team = teams.create(relay.address(), name, System.currentTimeMillis() + HOUR, main.call(() -> ids(model.items())));
        }

        int count() {
            return model.teamGame(team.id) == null ? 0 : model.teamGame(team.id).stations.size();
        }

        void add(String name) throws Exception {
            main.call(() -> {
                Checkpoint c = new Checkpoint();
                c.nazev = name;
                model.add(c, team == null || !team.isJoined() ? null : team.id);
                return null;
            });
        }

        void await(String what, Callable<Boolean> condition) throws Exception {
            long until = System.currentTimeMillis() + 10_000;
            while (!main.call(condition)) {
                if (System.currentTimeMillis() > until)
                    throw new AssertionError(what);
                Thread.sleep(10);
            }
        }
    }

    @Test
    public void changesTravelByThemselvesWhileTheAppsAreOpen() throws Exception {
        LiveDevice a = new LiveDevice(), b = new LiveDevice();
        a.add("A");
        a.create("Hra");
        b.team = b.teams.join(a.main.call(a.team::link), "", Collections.<String>emptySet());
        b.await("the checkpoint came", () -> b.count() == 1);
        relay.awaitWaiting(2);   // both wait for changes now

        long start = System.nanoTime();
        b.add("B");              // interrupts the waiting of b, and the server answers a at once
        a.await("the other checkpoint came", () -> a.count() == 2);
        assertTrue("not only after the waiting ran out", (System.nanoTime() - start) / 1_000_000 < 8000);
        a.await("connected", () -> a.team.status() == ZapisnikTeam.Status.CONNECTED);

        relay.setOffline(true);
        a.await("offline", () -> a.team.status() == ZapisnikTeam.Status.OFFLINE);
        a.add("C");
        relay.setOffline(false);
        b.await("sent after the connection is back", () -> b.count() == 3);

        // The app of a goes to the background right after a change: it is sent, and the waiting ends.
        relay.awaitWaiting(2);
        a.main.call(() -> {
            Checkpoint c = new Checkpoint();
            c.nazev = "D";
            a.model.add(c, a.team.id);
            a.teams.pause();
            return null;
        });
        b.await("sent on the way out", () -> b.count() == 4);
        relay.awaitWaiting(1);
        b.add("E");
        b.await("on the server", () -> b.team.pendingCount() == 0);
        assertEquals("nothing comes in the background", 4, (int) a.main.call(a::count));
        a.main.call(() -> {
            a.teams.resume();
            return null;
        });
        a.await("it comes after the return", () -> a.count() == 5);

        // The end of the game by b reaches a by itself.
        relay.awaitWaiting(2);
        ZapisnikTeams.Finished result = b.team.endGame(System.currentTimeMillis());
        assertTrue(result.archived);
        a.await("the game ended", () -> a.teams.takeFinished() != null);
        assertFalse(a.main.call(a.team::isJoined));
        assertEquals(5, (int) a.main.call(() -> a.model.games().get(0).stations.size()));
        relay.awaitWaiting(0);
    }

    @Test
    public void leavingEndsTheWaiting() throws Exception {
        LiveDevice a = new LiveDevice();
        a.create("Hra");
        relay.awaitWaiting(1);
        a.main.call(() -> {
            a.team.leave();
            return null;
        });
        a.add("Po odchodu");
        Thread.sleep(400);
        assertEquals(2, relay.room().records.size());   // only the data about the game and the player
        assertEquals(ZapisnikTeam.Status.OFF, a.main.call(a.team::status));
    }

    @Test
    public void roomThatVanishesDuringTheGameIsReported() throws Exception {
        LiveDevice a = new LiveDevice();
        a.add("A");
        a.create("Hra");
        relay.awaitWaiting(1);
        relay.deleteRooms();
        a.await("reported", () -> a.team.status() == ZapisnikTeam.Status.GONE);
        assertTrue(a.main.call(a.team::isJoined));
        assertEquals(1, (int) a.main.call(a::count));
    }

    /** Work done on another thread reports on the main one. */
    @Test
    public void actionsReportOnTheMainThread() throws Exception {
        LiveDevice a = new LiveDevice();
        final Object[] got = new Object[3];
        a.teams.run(() -> a.teams.preview(new TeamLink(relay.address(), TeamKeys.newSecret())), (value, error) -> {
            got[0] = value;
            got[1] = error;
            got[2] = Thread.currentThread();
        });
        a.await("done", () -> got[2] != null);
        assertNull(got[0]);
        assertTrue(got[1] instanceof TeamRelayException);
        assertEquals(a.main.call(Thread::currentThread), got[2]);
    }
}
