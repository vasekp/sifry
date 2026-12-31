package cz.absolutno.sifry.zapisnik;

import android.content.Context;

import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import cz.absolutno.sifry.R;

/** The texts and the icons that tell how a team game is doing and who is in it. */
final class TeamTexts {

    private TeamTexts() {
    }

    static String time(long ms) {
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, ZapisnikFormat.locale()).format(new Date(ms));
    }

    /** Why an action with the server did not succeed. */
    static String error(Context c, IOException e) {
        if (!(e instanceof TeamRelayException))
            return c.getString(R.string.tZTeamErrNetwork);
        TeamRelayException r = (TeamRelayException) e;
        switch (r.kind) {
            case ROOM_GONE:
                return c.getString(R.string.tZTeamErrGone);
            case UNAUTHORIZED:
                return c.getString(R.string.tZTeamUnauthorized);
            case RATE_LIMITED:
                return c.getString(R.string.tZTeamErrRate);
            case QUOTA:
                return c.getString(R.string.tZTeamErrQuota);
            default:
                return c.getString(R.string.tZTeamErrServer, r.code > 0 ? String.valueOf(r.code) : "–");
        }
    }

    /** The state of the connection; null when there is nothing to say. */
    private static String connection(Context c, ZapisnikTeam team) {
        switch (team.status()) {
            case CONNECTING:
                return c.getString(R.string.tZTeamConnecting);
            case CONNECTED:
                return team.lastSync() == null ? null : c.getString(R.string.tZTeamSynced, time(team.lastSync()));
            case OFFLINE:
                return c.getString(R.string.tZTeamOffline);
            case GONE:
                return c.getString(R.string.tZTeamGone);
            case UNAUTHORIZED:
                return c.getString(R.string.tZTeamUnauthorized);
            case QUOTA:
                return c.getString(R.string.tZTeamQuota);
            default:
                return null;
        }
    }

    /** What the screen of the game says under its name. */
    static List<String> status(Context c, ZapisnikTeam team) {
        List<String> lines = new ArrayList<>();
        if (team.isClosing())
            lines.add(c.getString(R.string.tZTeamClosing));
        else if (team.hasEnded())
            lines.add(c.getString(R.string.tZTeamEnded));
        String connection = connection(c, team);
        if (connection != null)
            lines.add(connection);
        if (team.pendingCount() > 0)
            lines.add(c.getString(R.string.tZTeamWaiting, String.valueOf(team.pendingCount())));
        List<String> large = team.tooLargeNames();
        if (!large.isEmpty())
            lines.add(c.getString(R.string.tZTeamTooLarge, join(large, ", ")));
        return lines;
    }

    /** The state on one line above the checkpoints of the game. */
    static String shortStatus(Context c, ZapisnikTeam team) {
        if (team.isClosing())
            return c.getString(R.string.tZTeamClosing);
        String status = connection(c, team);
        return withWaiting(status == null ? "" : status,
                team.pendingCount() == 0 ? "" : c.getString(R.string.tZTeamWaiting, String.valueOf(team.pendingCount())));
    }

    static String withWaiting(String status, String waiting) {
        if (status.isEmpty() || waiting.isEmpty())
            return status + waiting;
        return status + (status.endsWith(".") || status.endsWith("…") ? " " : " · ") + waiting;
    }

    // ---------------------------------------------------------------- the players

    /** The first line of a player: the name, or the kind of the device when there is none. */
    static String playerName(ZapisnikTeam.Player p) {
        return p.name.isEmpty() ? p.device : p.name;
    }

    /** The second line: the device and when the player was last heard of. */
    static String playerNote(Context c, ZapisnikTeam.Player p, long now) {
        String seen;
        if (p.me)
            seen = c.getString(R.string.tZTeamPlayerMe);
        else if (isRecent(p.seen, now))
            seen = c.getString(R.string.tZTeamPlayerNow);
        else
            seen = c.getString(R.string.tZTeamPlayerSeen, seenTime(p.seen, now, ZapisnikFormat.locale(), ZapisnikFormat.timeZone()));
        return p.name.isEmpty() ? seen : p.device + " · " + seen;
    }

    static boolean isRecent(long seen, long now) {
        return now - seen < ZapisnikTeam.RECENTLY;
    }

    /** Today only the time is enough. */
    static String seenTime(long seen, long now, Locale locale, TimeZone zone) {
        DateFormat day = DateFormat.getDateInstance(DateFormat.SHORT, locale);
        day.setTimeZone(zone);
        DateFormat f = day.format(new Date(seen)).equals(day.format(new Date(now)))
                ? DateFormat.getTimeInstance(DateFormat.SHORT, locale)
                : DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale);
        f.setTimeZone(zone);
        return f.format(new Date(seen));
    }

    static int deviceIcon(String device) {
        switch (device) {
            case "Android":
            case "iPhone":
                return R.drawable.ic_player_phone;
            case "iPad":
                return R.drawable.ic_player_tablet;
            case "Mac":
                return R.drawable.ic_player_computer;
            default:
                return R.drawable.ic_player;
        }
    }

    static String join(List<String> parts, String separator) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0)
                sb.append(separator);
            sb.append(p);
        }
        return sb.toString();
    }

    /** The icon by the name of the game in the lists. */
    static int stateIcon(ZapisnikTeam team) {
        if (team.hasEnded() || team.status() == ZapisnikTeam.Status.GONE)
            return R.drawable.ic_team_ended;
        switch (team.status()) {
            case CONNECTED:
                return team.pendingCount() > 0 ? R.drawable.ic_team_sync : R.drawable.ic_team_ok;
            case CONNECTING:
                return R.drawable.ic_team_sync;
            case OFFLINE:
                return R.drawable.ic_team_offline;
            default:
                return R.drawable.ic_team_warning;
        }
    }

    /** The end offered for a new game: today at 23:59, or tomorrow when it is late in the evening. */
    static long defaultEnds(long now, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 23);
        c.set(Calendar.MINUTE, 59);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() - now <= 3 * 3_600_000L)
            c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }
}
