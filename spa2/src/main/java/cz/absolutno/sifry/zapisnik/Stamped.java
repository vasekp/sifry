package cz.absolutno.sifry.zapisnik;

import java.util.Objects;

/** A value with the stamp of its last change. Of two versions the one with the newer stamp holds. */
final class Stamped<T> {

    /** May be null (a checkpoint without a time of arrival, a checkpoint that is not in the archive). */
    final T value;
    final SyncStamp stamp;

    Stamped(T value, SyncStamp stamp) {
        this.value = value;
        this.stamp = stamp;
    }

    Stamped<T> merged(Stamped<T> other) {
        return other.stamp.isAfter(stamp) ? other : this;
    }

    /** The new value with the stamp; the same value keeps the stamp it has (returns this). */
    Stamped<T> with(T newValue, SyncStamp at) {
        return Objects.equals(value, newValue) ? this : new Stamped<>(newValue, at);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Stamped && Objects.equals(value, ((Stamped<?>) o).value) && stamp.equals(((Stamped<?>) o).stamp);
    }

    @Override
    public int hashCode() {
        return stamp.hashCode();
    }
}
