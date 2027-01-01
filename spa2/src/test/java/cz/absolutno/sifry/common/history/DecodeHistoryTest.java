package cz.absolutno.sifry.common.history;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import cz.absolutno.sifry.common.history.DecodeHistory.Line;

/** The deleted solutions; the same cases as in the iOS DecodeHistoryTests. */
public class DecodeHistoryTest {

    private final DecodeHistory history = new DecodeHistory();

    private static List<Line> line(String text) {
        return Collections.singletonList(new Line(null, text));
    }

    private String shown() {
        StringBuilder sb = new StringBuilder();
        for (DecodeHistory.Entry e : history.entries())
            sb.append(e.lines.get(0).text).append(' ');
        return sb.toString().trim();
    }

    @Test
    public void newestFirst() {
        history.record(line("A"));
        history.record(line("B"));
        history.record(line("C"));
        assertEquals("C B A", shown());
    }

    @Test
    public void nothingIsKeptOfAnEmptySolution() {
        history.record(line(""));
        history.record(Collections.<Line>emptyList());
        history.record(Arrays.asList(new Line("Řešení", ""), new Line("Zrcadlově", "")));
        assertTrue(history.isEmpty());
    }

    /** One variant with a text is enough. */
    @Test
    public void allVariantsAreKeptWhenOneHasAText() {
        history.record(Arrays.asList(new Line("Řešení", ""), new Line("Zrcadlově", "X")));
        assertEquals(1, history.entries().size());
        assertEquals(2, history.entries().get(0).lines.size());
        assertEquals("Zrcadlově", history.entries().get(0).lines.get(1).caption);
    }

    @Test
    public void theSameSolutionTwiceInARowIsKeptOnce() {
        history.record(line("A"));
        history.record(line("A"));
        assertEquals("A", shown());
        history.record(line("B"));
        history.record(line("A"));
        assertEquals("A B A", shown());
    }

    /** The same text of another variant is not the same solution. */
    @Test
    public void captionsAreCompared() {
        history.record(Collections.singletonList(new Line("Řešení", "A")));
        history.record(Collections.singletonList(new Line("Zrcadlově", "A")));
        history.record(line("A"));
        assertEquals(3, history.entries().size());
    }

    @Test
    public void theOldestAreThrownAway() {
        for (int i = 0; i < DecodeHistory.LIMIT + 5; i++)
            history.record(line("" + i));
        assertEquals(DecodeHistory.LIMIT, history.entries().size());
        assertEquals("" + (DecodeHistory.LIMIT + 4), history.entries().get(0).lines.get(0).text);
        assertEquals("5", history.entries().get(DecodeHistory.LIMIT - 1).lines.get(0).text);
    }

    /** The caller may use its list again. */
    @Test
    public void theLinesAreCopied() {
        List<Line> lines = new ArrayList<>(line("A"));
        history.record(lines);
        lines.set(0, new Line(null, "B"));
        assertEquals("A", shown());
    }

    @Test
    public void clear() {
        history.record(line("A"));
        history.clear();
        assertTrue(history.isEmpty());
        history.record(line("A"));
        assertEquals("A", shown());
    }

}
