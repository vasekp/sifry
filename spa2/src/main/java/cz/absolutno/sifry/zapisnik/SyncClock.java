package cz.absolutno.sifry.zapisnik;

import java.util.Locale;
import java.util.UUID;

/**
 * The clock of one device: it gives out the stamps of changes, each greater than all before it and than all the stamps
 * that came from other devices ({@link #observe}). The real time is used when it goes forward; otherwise the order grows.
 */
final class SyncClock {

    /** The mark of the device: random, created with its first logbook and never changed. */
    final String node;
    private SyncStamp last;

    SyncClock(String node, SyncStamp last) {
        this.node = node;
        this.last = last != null ? last : new SyncStamp(0, 0, node);
    }

    SyncClock() {
        this(UUID.randomUUID().toString().replace("-", "").substring(0, 8).toLowerCase(Locale.ROOT), null);
    }

    SyncStamp last() {
        return last;
    }

    /** The stamp of a new change. */
    SyncStamp tick(long now) {
        last = now > last.millis ? new SyncStamp(now, 0, node) : new SyncStamp(last.millis, last.counter + 1, node);
        return last;
    }

    /** Remembers a stamp of another device, so that the next own change is newer. */
    void observe(SyncStamp stamp) {
        if (stamp.millis > last.millis || (stamp.millis == last.millis && stamp.counter > last.counter))
            last = new SyncStamp(stamp.millis, stamp.counter, node);
    }
}
