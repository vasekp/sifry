package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** A checkpoint together with where it belongs (the list, a game of the archive or a team game) and where it is in the order. */
final class StationRecord implements LogbookRecord {

    private static final String[] TEXTS = {"nazev", "heslo", "reseni", "upres", "pozn", "gps"};

    final String id;
    /** The texts in the order of {@link #TEXTS}. */
    private final Stamped<?>[] texts = new Stamped<?>[TEXTS.length];
    private Stamped<Double> prichod;
    private Stamped<Double> odchod;
    /** The game (of the archive, or a team one) the checkpoint belongs to; no value is the list. */
    Stamped<String> game;
    /** The order in the list or in the game: the stamp of the moment when the checkpoint was put at the end. */
    Stamped<SyncStamp> position;
    /** The last change of the files of the checkpoint: it saves the checkpoint from a concurrent deletion too. */
    SyncStamp touched;
    SyncStamp deleted;

    private StationRecord(String id) {
        this.id = id;
    }

    StationRecord(Checkpoint c, String game, SyncStamp at) {
        this(c.id);
        String[] values = textsOf(c);
        for (int i = 0; i < texts.length; i++)
            texts[i] = new Stamped<>(values[i], at);
        prichod = new Stamped<>(Wire.secondsOf(c.prichod), at);
        odchod = new Stamped<>(Wire.secondsOf(c.odchod), at);
        this.game = new Stamped<>(game, at);
        position = new Stamped<>(at, at);
        touched = at;
    }

    StationRecord copy() {
        StationRecord r = new StationRecord(id);
        System.arraycopy(texts, 0, r.texts, 0, texts.length);
        r.prichod = prichod;
        r.odchod = odchod;
        r.game = game;
        r.position = position;
        r.touched = touched;
        r.deleted = deleted;
        return r;
    }

    private static String[] textsOf(Checkpoint c) {
        return new String[]{c.nazev, c.heslo, c.reseni, c.upres, c.pozn, c.gps};
    }

    Checkpoint station() {
        Checkpoint c = new Checkpoint(id);
        c.nazev = (String) texts[0].value;
        c.heslo = (String) texts[1].value;
        c.reseni = (String) texts[2].value;
        c.upres = (String) texts[3].value;
        c.pozn = (String) texts[4].value;
        c.gps = (String) texts[5].value;
        c.prichod = Wire.msOf(prichod.value);
        c.odchod = Wire.msOf(odchod.value);
        return c;
    }

    /** Takes over the fields of an edited checkpoint; only those that really changed get the stamp. */
    void update(Checkpoint c, SyncStamp at) {
        String[] values = textsOf(c);
        for (int i = 0; i < texts.length; i++)
            if (!values[i].equals(texts[i].value))
                texts[i] = new Stamped<>(values[i], at);
        if (!Objects.equals(Wire.msOf(prichod.value), c.prichod))
            prichod = new Stamped<>(Wire.secondsOf(c.prichod), at);
        if (!Objects.equals(Wire.msOf(odchod.value), c.odchod))
            odchod = new Stamped<>(Wire.secondsOf(c.odchod), at);
    }

    /** Puts the checkpoint at the end of the list (no game) or of a game. */
    void move(String toGame, SyncStamp at) {
        game = new Stamped<>(toGame, at);
        position = new Stamped<>(at, at);
    }

    /** The same checkpoint in another game without a change of its own: the stamp stays. */
    StationRecord inGame(String other) {
        StationRecord r = copy();
        r.game = new Stamped<>(other, game.stamp);
        return r;
    }

    @Override
    public SyncId syncId() {
        return SyncId.station(id);
    }

    /** The newest change of the record (without its deletion). */
    private SyncStamp latestEdit() {
        SyncStamp s = SyncStamp.max(SyncStamp.max(prichod.stamp, odchod.stamp),
                SyncStamp.max(SyncStamp.max(game.stamp, position.stamp), touched));
        for (Stamped<?> t : texts)
            s = SyncStamp.max(s, t.stamp);
        return s;
    }

    @Override
    public SyncStamp version() {
        return SyncStamp.max(latestEdit(), deleted);
    }

    @Override
    public boolean isDeleted() {
        return deleted != null && deleted.isAfter(latestEdit());
    }

    @SuppressWarnings("unchecked")
    StationRecord merged(StationRecord o) {
        StationRecord r = copy();
        for (int i = 0; i < texts.length; i++)
            r.texts[i] = ((Stamped<String>) texts[i]).merged((Stamped<String>) o.texts[i]);
        r.prichod = prichod.merged(o.prichod);
        r.odchod = odchod.merged(o.odchod);
        r.game = game.merged(o.game);
        r.position = position.merged(o.position);
        r.touched = SyncStamp.max(touched, o.touched);
        r.deleted = SyncStamp.max(deleted, o.deleted);
        return r;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof StationRecord))
            return false;
        StationRecord o = (StationRecord) other;
        return id.equals(o.id) && Arrays.equals(texts, o.texts) && prichod.equals(o.prichod) && odchod.equals(o.odchod)
                && game.equals(o.game) && position.equals(o.position) && touched.equals(o.touched)
                && Objects.equals(deleted, o.deleted);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        for (int i = 0; i < texts.length; i++)
            m.put(TEXTS[i], Wire.json(texts[i]));
        m.put("prichod", Wire.json(prichod));
        m.put("odchod", Wire.json(odchod));
        m.put("game", Wire.json(game));
        m.put("position", Wire.json(position));
        m.put("touched", touched.toString());
        if (deleted != null)
            m.put("deleted", deleted.toString());
        return m;
    }

    static StationRecord fromJson(Map<?, ?> m) throws IOException {
        StationRecord r = new StationRecord(Wire.id(m, "id"));
        for (int i = 0; i < TEXTS.length; i++)
            r.texts[i] = Wire.stampedText(m, TEXTS[i]);
        r.prichod = Wire.stampedDate(m, "prichod", true);
        r.odchod = Wire.stampedDate(m, "odchod", true);
        r.game = Wire.stampedOptionalId(m, "game");
        r.position = Wire.stampedStamp(m, "position");
        r.touched = Wire.stamp(m, "touched");
        r.deleted = Wire.optionalStamp(m, "deleted");
        return r;
    }
}
