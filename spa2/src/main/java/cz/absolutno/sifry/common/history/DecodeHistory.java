package cz.absolutno.sifry.common.history;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The solutions of one decoding component that were deleted by the round cross or by "Smazat vše", the newest first.
 * They live in memory only, and only as long as the component is open. They are shown in grey below the current solution
 * when the setting "Zobrazovat historii" is on (one for all components, off at first).
 */
public final class DecodeHistory {

    /** The key of the setting "Zobrazovat historii". */
    public static final String PREF_KEY = "pref_history";

    /** At most so many entries; the oldest ones are thrown away. */
    static final int LIMIT = 100;

    /** One line of an entry: the text of the solution and the caption above it (the variant in Morse code, else null). */
    public static final class Line {
        public final String caption;
        public final String text;

        public Line(String caption, String text) {
            this.caption = caption;
            this.text = text;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Line))
                return false;
            Line other = (Line) o;
            return text.equals(other.text) && (caption == null ? other.caption == null : caption.equals(other.caption));
        }

        @Override
        public int hashCode() {
            return text.hashCode() + (caption == null ? 0 : 31 * caption.hashCode());
        }
    }

    /** One deleted solution: usually one line, in Morse code all the four variants. */
    public static final class Entry {
        public final List<Line> lines;

        Entry(List<Line> lines) {
            this.lines = Collections.unmodifiableList(new ArrayList<>(lines));
        }
    }

    private final ArrayList<Entry> entries = new ArrayList<>();

    /** From the newest. */
    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /**
     * Keeps a solution that is being deleted. Nothing is kept when the solution is empty and when it is the same as the
     * last one (who enters the same thing twice does not want to see it twice).
     */
    public void record(List<Line> lines) {
        boolean empty = true;
        for (Line line : lines)
            if (line.text.length() > 0)
                empty = false;
        if (empty || (!entries.isEmpty() && entries.get(0).lines.equals(lines)))
            return;
        entries.add(0, new Entry(lines));
        while (entries.size() > LIMIT)
            entries.remove(entries.size() - 1);
    }

    public void clear() {
        entries.clear();
    }

}
