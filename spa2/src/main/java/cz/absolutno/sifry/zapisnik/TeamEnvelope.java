package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The content of a record in the room before the encryption: a record of the logbook ({@code p}, with a photo or a file the
 * name of its data {@code blob}), the data about the game ({@code meta}), or a player ({@code member}).
 */
final class TeamEnvelope {

    static final String META = "meta";
    /** The version of the format of the records. */
    private static final long FORMAT_VERSION = 1;

    TeamMeta meta;
    TeamMember member;
    /** The device the {@link #member} is about. */
    String memberDevice;
    SyncRecord record;
    String blob;

    private TeamEnvelope() {
    }

    private static Map<String, Object> start(String id) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("v", FORMAT_VERSION);
        return m;
    }

    static byte[] of(TeamMeta meta) {
        Map<String, Object> m = start(META);
        m.put("meta", meta.toJson());
        return TeamRelay.bytes(m);
    }

    static byte[] of(String device, TeamMember member) {
        Map<String, Object> m = start(TeamMember.RECORD_PREFIX + device);
        m.put("member", member.toJson());
        return TeamRelay.bytes(m);
    }

    static byte[] of(SyncRecord record, String blob) {
        Map<String, Object> m = start(record.id().toString());
        m.put("p", record.payload());
        if (blob != null)
            m.put("blob", blob);
        return TeamRelay.bytes(m);
    }

    /** Null when the record cannot be decrypted or understood, or pretends to be another one. */
    static TeamEnvelope open(TeamRelay.Item item, TeamKeys keys) {
        if (item.data == null)
            return null;
        try {
            Map<?, ?> m = Wire.object(Json.parse(new String(keys.openRecord(item.data, item.id), Json.UTF8)));
            String id = Wire.text(m, "id");
            Long version = Json.number(m, "v");
            if (version == null || version > FORMAT_VERSION || !keys.recordId(id).equals(item.id))
                return null;
            TeamEnvelope e = new TeamEnvelope();
            if (id.equals(META)) {
                e.meta = TeamMeta.fromJson(Wire.object(m.get("meta")));
            } else if (id.startsWith(TeamMember.RECORD_PREFIX)) {
                e.memberDevice = id.substring(TeamMember.RECORD_PREFIX.length());
                e.member = TeamMember.fromJson(Wire.object(m.get("member")));
            } else {
                e.record = SyncRecord.fromPayload(m.get("p"));
                e.blob = Json.string(m, "blob", null);
                if (!e.record.id().toString().equals(id))
                    return null;
            }
            return e;
        } catch (IOException e) {
            return null;
        }
    }
}
