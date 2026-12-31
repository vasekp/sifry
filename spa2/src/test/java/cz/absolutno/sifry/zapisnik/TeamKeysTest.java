package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Random;

/** The keys and links of a team game: they must come out the same as in the iOS version (the values are from PROTOCOL.md). */
public class TeamKeysTest {

    private static final byte[] SECRET = new byte[32];

    static {
        for (int i = 0; i < 32; i++)
            SECRET[i] = (byte) i;
    }

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    public void derivationMatchesTheProtocol() {
        TeamKeys k = new TeamKeys(SECRET);
        assertEquals("FU1g5rkhPF9rskSRTlumhA", k.room);
        assertEquals("PJdVhJG3LOxI6VEIrmQkvJmMkuyups3gI5VYqY9Ojb8", k.token);
        assertEquals("E150F719-BBF5-40AD-965A-8D670934C282", k.gameId);
        assertEquals("ltxpe3AckqAfkhWxiUXBAQ", k.recordId("meta"));
        assertEquals("zTSaBOj0bvDfsrSNnEzduA", k.recordId("station:00000000-0000-0000-0000-000000000001"));
        assertEquals("MB40wFh6-tzj8O4BH2SHlQ", k.blobId(utf8("abc")));
    }

    @Test
    public void sealedRecordOpensOnlyUnderItsOwnName() throws IOException {
        TeamKeys k = new TeamKeys(SECRET);
        byte[] sealed = k.sealRecord(utf8("příliš žluťoučký"), "a");
        assertEquals(utf8("příliš žluťoučký").length + TeamKeys.OVERHEAD, sealed.length);
        assertArrayEquals(utf8("příliš žluťoučký"), k.openRecord(sealed, "a"));
        assertRefused(() -> k.openRecord(sealed, "b"));
        assertRefused(() -> k.openBlob(sealed, "a"));
        assertRefused(() -> new TeamKeys(new byte[32]).openRecord(sealed, "a"));
        assertRefused(() -> k.openRecord(new byte[5], "a"));
        assertArrayEquals(new byte[0], k.openBlob(k.sealBlob(new byte[0], "x"), "x"));
    }

    private interface Opening {
        void run() throws IOException;
    }

    private static void assertRefused(Opening o) {
        try {
            o.run();
        } catch (IOException e) {
            return;
        }
        fail("opened");
    }

    @Test
    public void base64IsTheSameAsInJava() throws IOException {
        Random random = new Random(1);
        for (int n = 0; n < 70; n++) {
            byte[] data = new byte[n];
            random.nextBytes(data);
            assertEquals(Base64.getEncoder().encodeToString(data), Base64Text.encode(data));
            assertEquals(Base64.getUrlEncoder().withoutPadding().encodeToString(data), Base64Text.encodeUrl(data));
            assertArrayEquals(data, Base64Text.decode(Base64Text.encode(data)));
            assertArrayEquals(data, Base64Text.decodeUrl(Base64Text.encodeUrl(data)));
        }
        for (String bad : new String[]{"A", "AB*D", "AB\nD", "A===", "ab-_"})
            assertRefused(() -> Base64Text.decode(bad));
    }

    @Test
    public void linkRoundTripsAndAcceptsTheWebForm() {
        TeamLink link = new TeamLink("https://team.domofmuz.cz", SECRET);
        assertEquals("absolutno://tym?s=https://team.domofmuz.cz#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8", link.toString());
        assertEquals(link, TeamLink.parse(link.toString()));
        assertEquals("the escaped form is read too", link, TeamLink.parse(
                "absolutno://tym?s=https%3A%2F%2Fteam.domofmuz.cz#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"));
        assertEquals(link, TeamLink.parse("https://team.domofmuz.cz/tym#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"));
        assertEquals("in the middle of a message", link, TeamLink.parse("Připoj se:\n" + link + " – dík"));
        TeamLink local = TeamLink.parse("http://127.0.0.1:8787/tym#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8");
        assertNotNull(local);
        assertEquals("http://127.0.0.1:8787", local.server);
    }

    @Test
    public void textsThatAreNotLinksAreRefused() {
        for (String bad : new String[]{null, "", "ahoj", "absolutno://tym?s=https://team.domofmuz.cz",
                "absolutno://tym?s=https://team.domofmuz.cz#kratke",
                "absolutno://jiny?s=https://team.domofmuz.cz#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8",
                "absolutno://tym#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8",
                "absolutno://tym?s=ftp://team.domofmuz.cz#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8",
                "https://team.domofmuz.cz/jinam#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"})
            assertNull(String.valueOf(bad), TeamLink.parse(bad));
    }

    @Test
    public void serversAreComparedWithoutCaseSlashAndDefaultPort() {
        assertTrue(TeamLink.sameServer("https://team.domofmuz.cz", "HTTPS://Team.DomofMuz.cz:443/"));
        assertFalse(TeamLink.sameServer("https://team.domofmuz.cz", "http://team.domofmuz.cz"));
        assertFalse(TeamLink.sameServer("https://team.domofmuz.cz", "https://team.domofmuz.cz:8443"));
        assertFalse(TeamLink.sameServer("https://team.domofmuz.cz", "https://team.domofmuz.cz.jinde.cz"));
        assertFalse("a user in the address is a trick", TeamLink.sameServer("https://team.domofmuz.cz", "https://team.domofmuz.cz@jinde.cz"));
        assertFalse(TeamLink.sameServer(null, null));
    }
}
