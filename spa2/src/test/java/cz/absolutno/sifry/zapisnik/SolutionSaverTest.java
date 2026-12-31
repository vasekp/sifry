package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.TimeZone;

/** Saving a solution to a checkpoint: a text to its note, a picture to its files. */
public class SolutionSaverTest {

    private static final long NOW = 1_800_000_000_000L;

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File dir;
    private ZapisnikModel model;
    private String station;

    @Before
    public void setUp() throws IOException {
        dir = temp.newFolder();
        model = new ZapisnikModel(dir);
        station = create(null);
    }

    private String create(String game) {
        return model.addNew(game, NOW, TimeZone.getTimeZone("Europe/Prague"), true, "Stanoviště %d", null);
    }

    private SolutionSaver text(String text) {
        return new SolutionSaver(model, text, null);
    }

    private SolutionSaver picture(File file) {
        return new SolutionSaver(model, null, file);
    }

    @Test
    public void textIsAddedToTheNote() {
        assertEquals(station, text("PRVNI").save(station, NOW));
        assertEquals("PRVNI", model.station(station).pozn);
        assertEquals(station, text("DRUHE\nDVA RADKY").save(station, NOW));
        assertEquals("PRVNI\nDRUHE\nDVA RADKY", model.station(station).pozn);
        assertEquals(0, model.fileCount(station));
        assertEquals("PRVNI\nDRUHE\nDVA RADKY", new ZapisnikModel(dir).station(station).pozn);
    }

    @Test
    public void pictureIsAddedToTheFiles() throws IOException {
        byte[] content = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        File file = temp.newFile("export.png");
        Files.write(file.toPath(), content);
        assertEquals(station, picture(file).save(station, NOW));
        assertEquals(station, picture(file).save(station, NOW));
        assertEquals(2, model.fileCount(station));
        Attachment saved = model.files().files(station).get(0);
        assertTrue(saved.isPhoto());
        assertEquals("png", saved.extension());
        assertArrayEquals(content, Files.readAllBytes(model.files().file(saved).toPath()));
        assertEquals("", model.station(station).pozn);
        assertEquals(2, new ZapisnikModel(dir).fileCount(station));
    }

    @Test
    public void solutionCanBeSavedToANewCheckpoint() {
        String added = text("HESLO").saveToNew(null, NOW, this::create);
        assertNotEquals(station, added);
        assertEquals(2, model.items().size());
        assertEquals("Stanoviště 2", model.station(added).nazev);
        assertEquals("HESLO", model.station(added).pozn);
    }

    /** No empty new checkpoint is left when the picture cannot be written. */
    @Test
    public void failedSaveLeavesNothingBehind() {
        SolutionSaver missing = picture(new File(dir, "there-is-none.png"));
        assertNull(missing.saveToNew(null, NOW, this::create));
        assertEquals(1, model.items().size());
        assertNull(missing.save(station, NOW));
        assertEquals(0, model.fileCount(station));
        String[] folders = new File(dir, ZapisnikModel.FILES_FOLDER).list();
        assertTrue(folders == null || folders.length == 0);

        model.remove(station);
        assertNull("the checkpoint is gone meanwhile", text("A").save(station, NOW));
        assertNull("the game has ended meanwhile", text("A").saveToNew("no-such-game", NOW, this::create));
        assertTrue(model.items().isEmpty());
        assertFalse(model.appendNote(station, "A"));
    }
}
