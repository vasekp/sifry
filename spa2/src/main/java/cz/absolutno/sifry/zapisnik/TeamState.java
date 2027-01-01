package cz.absolutno.sifry.zapisnik;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** What one team game remembers between the starts of the app (every game has its file, see {@link ZapisnikTeams}); the data of the logbook are in {@code zapisnik.json}. */
final class TeamState {

    final TeamLink link;
    TeamMeta meta;
    /** The name or the end of the game was changed on this device and the server does not know yet. */
    boolean metaPending;
    /** The number of the last change of the room that was downloaded. */
    long since;
    /**
     * The versions of the records on the server (by their names there) that this device builds on: the changes are sent with
     * them, so that the server refuses to overwrite what somebody else changed meanwhile.
     */
    final Map<String, Long> known = new HashMap<>();
    /** The files that are on the server already. */
    final Set<String> blobs = new HashSet<>();
    /** The records that this version of the app does not understand (a newer format): they are not overwritten. */
    final Set<String> blocked = new HashSet<>();
    /** When the server deletes the room, or null. */
    Long expires;
    Long lastSync;
    /** The server does not have the room any more. */
    boolean gone;
    /** The players by the marks of their devices, this one too. */
    final Map<String, TeamMember> members = new TreeMap<>();
    /** The data about this player changed and the server does not know yet. */
    boolean memberPending;

    TeamState(TeamLink link, TeamMeta meta, boolean metaPending) {
        this.link = link;
        this.meta = meta;
        this.metaPending = metaPending;
    }

    /** Returns whether it was saved. */
    boolean save(File file) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("version", 1L);
        m.put("server", link.server);
        m.put("secret", Base64Text.encodeUrl(link.secret));
        m.put("meta", meta.toJson());
        m.put("metaPending", metaPending);
        m.put("since", since);
        m.put("known", known);
        m.put("blobs", new ArrayList<Object>(blobs));
        m.put("blocked", new ArrayList<Object>(blocked));
        m.put("expires", expires);
        m.put("lastSync", lastSync);
        m.put("gone", gone);
        Map<String, Object> players = new LinkedHashMap<>();
        for (Map.Entry<String, TeamMember> e : members.entrySet())
            players.put(e.getKey(), e.getValue().toJson());
        m.put("members", players);
        m.put("memberPending", memberPending);
        return Json.writeFile(file, m);
    }

    /** The saved state; null when there is none (or the file cannot be read). */
    static TeamState load(File file) {
        if (!file.isFile())
            return null;
        try {
            Map<?, ?> m = Wire.object(Json.parse(Json.readText(file)));
            byte[] secret = Base64Text.decodeUrl(Wire.text(m, "secret"));
            if (secret.length != TeamKeys.SECRET_BYTES)
                return null;
            TeamState s = new TeamState(new TeamLink(Wire.text(m, "server"), secret),
                    TeamMeta.fromJson(Wire.object(m.get("meta"))), Boolean.TRUE.equals(m.get("metaPending")));
            Long since = Json.number(m, "since");
            s.since = since == null ? 0 : since;
            for (Map.Entry<?, ?> e : Wire.object(m.get("known")).entrySet())
                if (e.getValue() instanceof Long)
                    s.known.put((String) e.getKey(), (Long) e.getValue());
            addTexts(Json.list(m, "blobs"), s.blobs);
            addTexts(Json.list(m, "blocked"), s.blocked);
            s.expires = Json.number(m, "expires");
            s.lastSync = Json.number(m, "lastSync");
            s.gone = Boolean.TRUE.equals(m.get("gone"));
            s.memberPending = Boolean.TRUE.equals(m.get("memberPending"));
            if (m.get("members") instanceof Map)
                s.readMembers((Map<?, ?>) m.get("members"));
            else
                s.adoptMembers();
            return s;
        } catch (IOException e) {
            return null;
        }
    }

    /** A player that cannot be read is not worth losing the game: it is left out. */
    private void readMembers(Map<?, ?> players) {
        for (Map.Entry<?, ?> e : players.entrySet()) {
            try {
                members.put((String) e.getKey(), TeamMember.fromJson(Wire.object(e.getValue())));
            } catch (IOException x) {
                // comes again with the next change of the player
            }
        }
    }

    /** The state is from a version that did not know the players: what it could not read is downloaded once more. */
    private void adoptMembers() {
        known.keySet().removeAll(blocked);
        blocked.clear();
        since = 0;
    }

    private static void addTexts(List<?> from, Set<String> into) {
        for (Object o : from)
            if (o instanceof String)
                into.add((String) o);
    }
}
