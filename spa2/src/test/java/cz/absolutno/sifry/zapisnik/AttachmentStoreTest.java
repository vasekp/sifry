package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AttachmentStoreTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File root;
    private AttachmentStore store;

    @Before
    public void setUp() throws IOException {
        root = new File(temp.newFolder(), "ZapisnikFiles");
        store = new AttachmentStore(root);
    }

    private Attachment add(String station, String name, String content, long now) throws IOException {
        AttachmentStore.Pending p = store.prepare(station, name, "soubor", now);
        AttachmentStore.copy(new ByteArrayInputStream(content.getBytes("UTF-8")), p);
        return store.commit(p);
    }

    @Test
    public void addedFileIsListedWithItsContent() throws IOException {
        Attachment a = add("s1", "foto.jpg", "obsah", 1000);
        assertEquals(Collections.singletonList(a), store.files("s1"));
        assertEquals(5, a.size);
        assertEquals("foto.jpg", a.name);
        assertEquals("a photo is marked in the name of its folder", "1000p", a.folder);
        assertTrue(a.isPhoto());
        assertEquals(1000, a.addedAt());
        assertEquals(1000, a.addedAt());
        File f = store.file(a);
        assertTrue(f.isFile());
        assertEquals(new File(new File(new File(root, "s1"), "1000p"), "foto.jpg"), f);
        assertEquals(1, store.count("s1"));
        assertEquals(0, store.count("other"));
    }

    @Test
    public void filesAreReadFromTheDiskByANewStoreInTheOrderTheyWereAdded() throws IOException {
        add("s1", "b.pdf", "2", 2000);
        add("s1", "a.pdf", "1", 1000);   // the clock went back: it is still the second file
        add("s1", "c.txt", "3", 30000);
        List<String> names = new ArrayList<>();
        for (Attachment a : new AttachmentStore(root).files("s1"))
            names.add(a.name);
        assertEquals(Arrays.asList("b.pdf", "a.pdf", "c.txt"), names);
        assertEquals(Arrays.asList("2000", "2001", "30000"), folders(new AttachmentStore(root).files("s1")));
    }

    private static List<String> folders(List<Attachment> list) {
        List<String> r = new ArrayList<>();
        for (Attachment a : list)
            r.add(a.folder);
        return r;
    }

    /** Numbers, not text: 9999 is before 10000 (folders put there by something else than {@link #add}). */
    @Test
    public void filesAreSortedByNumberNotByText() throws IOException {
        for (String[] f : new String[][]{{"10000", "y.bin"}, {"9999", "x.bin"}, {"100000", "z.bin"}}) {
            File dir = new File(new File(root, "s9"), f[0]);
            assertTrue(dir.mkdirs());
            assertTrue(new File(dir, f[1]).createNewFile());
        }
        assertEquals(Arrays.asList("9999", "10000", "100000"), folders(new AttachmentStore(root).files("s9")));
    }

    /** The folder of a new file is always greater than the others, even when the clock was put back or two files come in the same millisecond. */
    @Test
    public void folderNamesAlwaysGrow() throws IOException {
        Attachment a = add("s1", "a.txt", "a", 5000);
        Attachment b = add("s1", "b.txt", "b", 5000);
        Attachment c = add("s1", "c.txt", "c", 1);
        assertEquals("5000", a.folder);
        assertEquals("5001", b.folder);
        assertEquals("5002", c.folder);
    }

    @Test
    public void twoAdditionsInProgressGetDifferentFolders() {
        AttachmentStore.Pending p1 = store.prepare("s1", "a.txt", "soubor", 7000);
        AttachmentStore.Pending p2 = store.prepare("s1", "b.txt", "soubor", 7000);
        assertNotEquals(p1.folder, p2.folder);
    }

    @Test
    public void sameNameInSameCheckpointIsKept() throws IOException {
        add("s1", "foto.jpg", "1", 1000);
        add("s1", "foto.jpg", "2", 2000);
        assertEquals(2, store.count("s1"));
    }

    @Test
    public void failedCopyLeavesNothingBehind() throws IOException {
        AttachmentStore.Pending p = store.prepare("s1", "a.txt", "soubor", 1000);
        InputStream broken = new InputStream() {
            int n;

            @Override
            public int read() throws IOException {
                throw new IOException("boom");
            }

            @Override
            public int read(byte[] b) throws IOException {
                if (n++ == 0) {
                    b[0] = 1;
                    return 1;
                }
                throw new IOException("boom");
            }
        };
        try {
            AttachmentStore.copy(broken, p);
            fail("the copy should fail");
        } catch (IOException expected) {
            // fine
        }
        assertFalse(p.file().exists());
        assertEquals(0, store.count("s1"));
        store.discard(p);
        assertFalse(new File(root, "s1").exists());
    }

    @Test
    public void discardRemovesThePartFolderAndTheEmptyCheckpointFolder() throws IOException {
        AttachmentStore.Pending p = store.prepare("s1", "a.txt", "soubor", 1000);
        AttachmentStore.copy(new ByteArrayInputStream(new byte[]{1, 2, 3}), p);
        assertTrue(p.file().isFile());
        store.discard(p);
        assertFalse(p.file().exists());
        assertFalse(new File(root, "s1").exists());
    }

    @Test
    public void discardKeepsOtherFilesOfTheCheckpoint() throws IOException {
        add("s1", "keep.txt", "k", 1000);
        AttachmentStore.Pending p = store.prepare("s1", "a.txt", "soubor", 2000);
        AttachmentStore.copy(new ByteArrayInputStream(new byte[]{1}), p);
        store.discard(p);
        assertEquals(1, store.count("s1"));
        assertTrue(new File(root, "s1").isDirectory());
    }

    @Test
    public void leftoversOfInterruptedCopiesAreCleanedWhenTheCheckpointIsRead() throws IOException {
        add("s1", "ok.txt", "ok", 1000);
        File part = new File(new File(root, "s1"), "2000.part");
        assertTrue(part.mkdirs());
        assertTrue(new File(part, "half.bin").createNewFile());
        // Things that are not files of the app are ignored but not deleted.
        File foreign = new File(new File(root, "s1"), "poznamky");
        assertTrue(foreign.mkdirs());

        AttachmentStore fresh = new AttachmentStore(root);
        assertEquals(1, fresh.count("s1"));
        assertFalse(part.exists());
        assertTrue(foreign.exists());
    }

    @Test
    public void removeDeletesTheFileAndItsFolder() throws IOException {
        Attachment a = add("s1", "a.txt", "a", 1000);
        Attachment b = add("s1", "b.txt", "b", 2000);
        store.remove(a);
        assertEquals(Collections.singletonList(b), store.files("s1"));
        assertFalse(new File(new File(root, "s1"), "1000").exists());
        store.remove(b);
        assertEquals(0, store.count("s1"));
        assertFalse("the empty folder of the checkpoint goes too", new File(root, "s1").exists());
    }

    @Test
    public void removeAllTouchesOnlyTheGivenCheckpoints() throws IOException {
        add("s1", "a.txt", "a", 1000);
        add("s1", "b.txt", "b", 2000);
        add("s2", "c.txt", "c", 3000);
        add("s3", "d.txt", "d", 4000);
        store.removeAll(Arrays.asList("s1", "s2"));
        assertEquals(0, store.count("s1"));
        assertEquals(0, store.count("s2"));
        assertEquals(1, store.count("s3"));
        assertFalse(new File(root, "s1").exists());
        assertEquals(1, new AttachmentStore(root).count("s3"));
        assertEquals(1, store.totalCount(Arrays.asList("s1", "s2", "s3")));
    }

    @Test
    public void removingFilesOfUnknownCheckpointIsHarmless() {
        store.removeAll("nobody");
        assertEquals(0, store.count("nobody"));
    }

    // ---------------------------------------------------------------- names

    @Test
    public void cleanFileNameReplacesTroublesomeCharacters() {
        assertEquals("a-b-c.pdf", AttachmentStore.cleanFileName("a:b*c.pdf", "soubor"));
        assertEquals("zprava.txt", AttachmentStore.cleanFileName("../../etc/zprava.txt", "soubor"));
        assertEquals("zprava.txt", AttachmentStore.cleanFileName("C:\\Users\\x\\zprava.txt", "soubor"));
        assertEquals("a-b.txt", AttachmentStore.cleanFileName("a\nb.txt", "soubor"));
        assertEquals("Česká fotka.JPG", AttachmentStore.cleanFileName("Česká fotka.JPG", "soubor"));
    }

    @Test
    public void cleanFileNameStripsEdgesAndShortensLongNames() {
        assertEquals("tajne.txt", AttachmentStore.cleanFileName("  ..tajne...txt", "soubor"));
        assertEquals("soubor", AttachmentStore.cleanFileName("", "soubor"));
        assertEquals("soubor", AttachmentStore.cleanFileName(null, "soubor"));
        assertEquals("soubor", AttachmentStore.cleanFileName("...", "soubor"));
        assertEquals("soubor.png", AttachmentStore.cleanFileName("...png", "soubor"));
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 300; i++)
            longName.append('x');
        String cleaned = AttachmentStore.cleanFileName(longName + ".pdf", "soubor");
        assertEquals(80 + 4, cleaned.length());
        assertTrue(cleaned.endsWith(".pdf"));
    }

    @Test
    public void cleanFileNameKeepsOnlyReasonableExtension() {
        assertEquals("a", AttachmentStore.cleanFileName("a", "soubor"));
        assertEquals("a.tar", AttachmentStore.cleanFileName("a.tar", "soubor"));
        assertEquals("a.tar.gz", AttachmentStore.cleanFileName("a.tar.gz", "soubor"));
        assertEquals("a.txt", AttachmentStore.cleanFileName("a.t xt", "soubor"));
    }

    @Test
    public void imagesAreRecognisedByExtension() {
        for (String n : new String[]{"a.jpg", "a.JPEG", "a.png", "a.gif", "a.webp", "a.bmp", "a.heic", "a.HEIF"})
            assertTrue(n, AttachmentStore.isImageName(n));
        for (String n : new String[]{"a.pdf", "a", "jpg", "a.mp4", "a.jpg.txt", ""})
            assertFalse(n, AttachmentStore.isImageName(n));
    }

    @Test
    public void attachmentKnowsItsParts() {
        Attachment a = new Attachment("s1", "123", "Plan města.v2.pdf", 10);
        assertEquals("pdf", a.extension());
        assertEquals("PDF", a.kindLabel());
        assertEquals("Plan města.v2", a.baseName());
        assertFalse(a.isImage());
        assertEquals("s1/123/10", a.key());
        assertEquals(new Attachment("s1", "123", "jiny.txt", 1), a);
        assertTrue(new Attachment("s1", "1", "x.JPG", 1).isImage());
        assertEquals("", new Attachment("s1", "1", "x", 1).extension());
        assertEquals("x", new Attachment("s1", "1", "x", 1).baseName());
    }

    @Test
    public void folderNameAcceptsOnlyDigits() {
        assertTrue(AttachmentStore.isFolderName("1800000000123"));
        assertFalse(AttachmentStore.isFolderName(""));
        assertFalse(AttachmentStore.isFolderName("12.part"));
        assertFalse(AttachmentStore.isFolderName(".DS_Store"));
        assertFalse(AttachmentStore.isFolderName("1234567890123456789"));
    }
}
