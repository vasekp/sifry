package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

public class TeamTextsTest {

    @Test
    public void newGameEndsTonightOrTomorrow() throws Exception {
        TimeZone zone = TimeZone.getTimeZone("Europe/Prague");
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
        f.setTimeZone(zone);
        String[][] cases = {{"2026-12-22 09:00", "2026-12-22 23:59"}, {"2026-12-22 20:58", "2026-12-22 23:59"},
                {"2026-12-22 21:30", "2026-12-23 23:59"}, {"2026-12-31 23:59", "2027-01-01 23:59"},
                {"2026-10-24 22:00", "2026-10-25 23:59"}};
        for (String[] c : cases)
            assertEquals(c[0], c[1], f.format(TeamTexts.defaultEnds(f.parse(c[0]).getTime(), zone)));
    }

    @Test
    public void playerWasSeenAtATimeAndOnOtherDaysOnADate() throws Exception {
        TimeZone zone = TimeZone.getTimeZone("Europe/Prague");
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
        f.setTimeZone(zone);
        long now = f.parse("2026-12-24 00:30").getTime();
        Locale cs = new Locale("cs");
        assertEquals("0:05", TeamTexts.seenTime(f.parse("2026-12-24 00:05").getTime(), now, cs, zone));
        assertEquals("23. 12. 2026 23:55", TeamTexts.seenTime(f.parse("2026-12-23 23:55").getTime(), now, cs, zone).replace('\u00a0', ' '));
        assertTrue(TeamTexts.isRecent(now - ZapisnikTeam.MEMBER_INTERVAL, now));
        assertTrue("the clock of the other phone is ahead", TeamTexts.isRecent(now + 60_000, now));
        assertFalse(TeamTexts.isRecent(now - ZapisnikTeam.RECENTLY - 1, now));
    }

    @Test
    public void whatWaitsFollowsTheState() {
        assertEquals("", TeamTexts.withWaiting("", ""));
        assertEquals("Čeká: 2", TeamTexts.withWaiting("", "Čeká: 2"));
        assertEquals("Připojuji se…", TeamTexts.withWaiting("Připojuji se…", ""));
        assertEquals("Připojuji se… Čeká: 2", TeamTexts.withWaiting("Připojuji se…", "Čeká: 2"));
        assertEquals("Synchronizováno 10:00 · Čeká: 2", TeamTexts.withWaiting("Synchronizováno 10:00", "Čeká: 2"));
    }
}
