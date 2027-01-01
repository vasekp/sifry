package cz.absolutno.sifry.zapisnik;

/**
 * The name of one record for the synchronization: its kind and key (the id of a game or a checkpoint; for a photo and a
 * file the id of the checkpoint, a slash and the name of the photo or the folder of the file). The text form
 * {@code <kind>:<key>} is the name of the record between the devices.
 */
final class SyncId implements Comparable<SyncId> {

    /** The kinds in the order in which the received records are processed (games and checkpoints before their files). */
    enum Kind {
        GAME("game"), STATION("station"), PHOTO("photo"), FILE("file");

        final String text;

        Kind(String text) {
            this.text = text;
        }
    }

    final Kind kind;
    final String key;

    SyncId(Kind kind, String key) {
        this.kind = kind;
        this.key = key;
    }

    static SyncId game(String id) {
        return new SyncId(Kind.GAME, id);
    }

    static SyncId station(String id) {
        return new SyncId(Kind.STATION, id);
    }

    static SyncId photo(String key) {
        return new SyncId(Kind.PHOTO, key);
    }

    static SyncId file(String key) {
        return new SyncId(Kind.FILE, key);
    }

    /** The name from its text form; null when it is not one. */
    static SyncId parse(String text) {
        int colon = text == null ? -1 : text.indexOf(':');
        if (colon < 0)
            return null;
        for (Kind k : Kind.values())
            if (k.text.equals(text.substring(0, colon)))
                return new SyncId(k, text.substring(colon + 1));
        return null;
    }

    @Override
    public int compareTo(SyncId o) {
        int c = kind.compareTo(o.kind);
        return c != 0 ? c : key.compareTo(o.key);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SyncId && kind == ((SyncId) o).kind && key.equals(((SyncId) o).key);
    }

    @Override
    public int hashCode() {
        return kind.ordinal() * 31 + key.hashCode();
    }

    @Override
    public String toString() {
        return kind.text + ":" + key;
    }
}
