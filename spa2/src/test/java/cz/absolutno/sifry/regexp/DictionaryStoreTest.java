package cz.absolutno.sifry.regexp;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class DictionaryStoreTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private DictionaryStore store;
    private File folder;
    private final byte[] payload = "kocka:kočka\npes:pes\n".getBytes(StandardCharsets.UTF_8);
    private DownloadableDictionary small;

    @Before
    public void setUp() throws Exception {
        folder = new File(temp.getRoot(), "dictionaries");
        store = new DictionaryStore(folder);
        small = new DownloadableDictionary("test.canon", "https://example.org/test.canon.gz", payload.length,
                sha256Hex(payload));
    }

    static String sha256Hex(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder hex = new StringBuilder();
        for (byte b : digest)
            hex.append(String.format("%02x", b));
        return hex.toString();
    }

    private File file(byte[] data) throws IOException {
        File f = temp.newFile();
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(data);
        }
        return f;
    }

    private Set<String> filesInFolder() {
        String[] names = folder.list();
        return names == null ? new HashSet<String>() : new HashSet<>(Arrays.asList(names));
    }

    // Catalog

    @Test
    public void catalogDescribesTheRealFileAndItIsNotInThePackage() {
        DownloadableDictionary czech = DownloadableDictionary.CZECH;
        assertEquals(16_963_039L, czech.size);
        assertEquals(64, czech.sha256.length());
        assertTrue(czech.url.startsWith("https://"));
        assertEquals("cs.canon-26c8f61d.gz", czech.fileName());
        assertEquals(czech, DownloadableDictionary.named("cs.canon"));
        assertNull(DownloadableDictionary.named("en.canon"));
        // The licence of the Czech dictionary (GPL v2 only) does not allow it in the package; the English one stays.
        assertFalse(new File("src/main/assets/raw/cs.canon.gz").exists());
        assertTrue(new File("src/main/assets/raw/en.canon.gz").exists());
    }

    // Checksum

    @Test
    public void sha256MatchesKnownVectors() throws Exception {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                DictionaryStore.sha256(file("abc".getBytes(StandardCharsets.UTF_8))));
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                DictionaryStore.sha256(file(new byte[0])));
        byte[] big = new byte[3_500_000]; // more than a few blocks of the reading buffer
        for (int i = 0; i < big.length; i++)
            big[i] = (byte) (i * 31 + i / 7);
        assertEquals(sha256Hex(big), DictionaryStore.sha256(file(big)));
    }

    // Install

    @Test
    public void installMovesTheVerifiedFile() throws Exception {
        assertNull(store.installedFile(small));
        File incoming = file(payload);
        store.install(incoming, small);
        File installed = store.installedFile(small);
        assertNotNull(installed);
        assertEquals(store.file(small), installed);
        assertArrayEquals(payload, Files.readAllBytes(installed.toPath()));
        assertFalse("the file was moved", incoming.exists());
        assertEquals(Collections.singleton(small.fileName()), filesInFolder());
    }

    @Test
    public void installRejectsWrongContentAndLeavesNothingBehind() throws Exception {
        byte[] other = payload.clone();
        other[0] ^= 1; // the same size, one bit different
        try {
            store.install(file(other), small);
            fail("a damaged file must not be installed");
        } catch (DictionaryFailure e) {
            assertEquals(DictionaryFailure.corrupted(), e);
        }
        assertNull(store.installedFile(small));
        assertTrue(filesInFolder().isEmpty());
    }

    @Test
    public void installRejectsWrongSize() throws Exception {
        for (byte[] data : new byte[][]{Arrays.copyOf(payload, payload.length - 1), Arrays.copyOf(payload, payload.length + 1)}) {
            try {
                store.install(file(data), small);
                fail("a file of the wrong size must not be installed");
            } catch (DictionaryFailure e) {
                assertEquals(DictionaryFailure.corrupted(), e);
            }
        }
        assertNull(store.installedFile(small));
    }

    @Test
    public void installReplacesAnExistingFile() throws Exception {
        store.install(file(payload), small);
        store.install(file(payload), small);
        assertEquals(Collections.singleton(small.fileName()), filesInFolder());
    }

    @Test
    public void installedFileNeedsTheExactSize() throws Exception {
        assertTrue(folder.mkdirs());
        try (FileOutputStream out = new FileOutputStream(store.file(small))) {
            out.write(payload, 0, payload.length - 3);
        }
        assertNull("an unfinished file is not a dictionary", store.installedFile(small));
    }

    // Remove and clean up

    @Test
    public void removeAndCleanUpTouchOnlyTheirOwnFiles() throws Exception {
        store.install(file(payload), small);
        File old = new File(folder, "test.canon-deadbeef.gz");
        File part = store.newPartFile();
        File foreign = new File(folder, "notes.txt");
        assertTrue(old.createNewFile());
        assertTrue(foreign.createNewFile());
        assertTrue(part.exists());

        store.cleanUp(Collections.singletonList(small));
        Set<String> expected = new HashSet<>(Arrays.asList(small.fileName(), "notes.txt"));
        assertEquals("only the old version and the leftover of a download went", expected, filesInFolder());

        store.remove(small);
        assertNull(store.installedFile(small));
        store.remove(small); // deleting what is not there is no problem
        assertEquals(Collections.singleton("notes.txt"), filesInFolder());
    }

    @Test
    public void cleanUpWithoutAFolderDoesNothing() {
        store.cleanUp(Collections.singletonList(small));
        assertFalse(folder.exists());
    }

    @Test
    public void partFileLiesInTheSameFolderAsTheDictionaries() throws Exception {
        File part = store.newPartFile();
        assertEquals(folder, part.getParentFile());
        assertTrue(part.getName().endsWith(".part"));
    }

}
