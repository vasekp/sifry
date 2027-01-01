package cz.absolutno.sifry.zapisnik;

/**
 * The stamp of one change, for merging the logbooks of several devices (a hybrid logical clock): the milliseconds of
 * the real time, the order within the same millisecond, and the mark of the device that made the change.
 *
 * <p>Stamps can be compared and each belongs to a single change on a single device. Of two versions of the same field
 * the newer one always wins, and every device picks the same one in whatever order the versions meet. The clock never
 * goes back, not even when the person changes the time of the device (see {@link SyncClock}). The text form
 * {@code <ms>.<order>.<device>} is the same as in the iOS version.
 */
final class SyncStamp implements Comparable<SyncStamp> {

    static final SyncStamp ZERO = new SyncStamp(0, 0, "");

    final long millis;
    final int counter;
    final String node;

    SyncStamp(long millis, int counter, String node) {
        this.millis = millis;
        this.counter = counter;
        this.node = node;
    }

    /** The stamp from its text form; null when it is not one. */
    static SyncStamp parse(String text) {
        if (text == null)
            return null;
        int first = text.indexOf('.');
        int second = first < 0 ? -1 : text.indexOf('.', first + 1);
        if (second < 0)
            return null;
        try {
            long millis = Long.parseLong(text.substring(0, first));
            int counter = Integer.parseInt(text.substring(first + 1, second));
            return millis < 0 || counter < 0 ? null : new SyncStamp(millis, counter, text.substring(second + 1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public int compareTo(SyncStamp o) {
        int c = Long.compare(millis, o.millis);
        if (c == 0)
            c = Integer.compare(counter, o.counter);
        return c != 0 ? c : node.compareTo(o.node);
    }

    boolean isAfter(SyncStamp o) {
        return compareTo(o) > 0;
    }

    /** The newer of two stamps, either of which may be missing. */
    static SyncStamp max(SyncStamp a, SyncStamp b) {
        if (a == null)
            return b;
        return b == null || a.compareTo(b) >= 0 ? a : b;
    }

    static SyncStamp min(SyncStamp a, SyncStamp b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SyncStamp && compareTo((SyncStamp) o) == 0;
    }

    @Override
    public int hashCode() {
        return (int) (millis ^ (millis >>> 32)) * 31 + counter * 7 + node.hashCode();
    }

    @Override
    public String toString() {
        return millis + "." + counter + "." + node;
    }
}
