package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class JsonTest {

    private static Object roundTrip(Object value) throws IOException {
        return Json.parse(Json.write(value));
    }

    @Test
    public void writesAndReadsTextWithSpecialCharacters() throws IOException {
        String text = "řádek 1\nřádek 2\t\"uvozovky\" \\ lomítko / a tečka\u2028 \u0001 emoji 😀 ✓";
        assertEquals(text, roundTrip(text));
        assertEquals("", roundTrip(""));
    }

    @Test
    public void controlCharactersAreEscaped() {
        String json = Json.write("a\u0001b\u2028");
        assertEquals("\"a\\u0001b\\u2028\"", json);
    }

    @Test
    public void numbersWithoutFractionAreLongsOthersDoubles() throws IOException {
        assertEquals(Long.valueOf(1_800_000_000_123L), Json.parse("1800000000123"));
        assertEquals(Long.valueOf(-5), Json.parse("-5"));
        assertEquals(Double.valueOf(2.5), Json.parse("2.5"));
        assertEquals(Double.valueOf(1e3), Json.parse("1e3"));
        assertEquals("1800000000123", Json.write(1_800_000_000_123L));
    }

    @Test
    public void readsBooleansAndNull() throws IOException {
        assertEquals(Boolean.TRUE, Json.parse("true"));
        assertEquals(Boolean.FALSE, Json.parse(" false "));
        assertNull(Json.parse("null"));
        assertEquals("null", Json.write(null));
    }

    @Test
    public void keepsOrderOfObjectKeysAndNesting() throws IOException {
        Map<String, Object> inner = new LinkedHashMap<>();
        inner.put("b", 2L);
        inner.put("a", Arrays.<Object>asList("x", null, true));
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("z", inner);
        map.put("m", new ArrayList<Object>());
        map.put("k", new LinkedHashMap<String, Object>());
        String json = Json.write(map);
        assertEquals("{\"z\":{\"b\":2,\"a\":[\"x\",null,true]},\"m\":[],\"k\":{}}", json);
        Object back = Json.parse(json);
        assertEquals(map, back);
        assertEquals(Arrays.asList("z", "m", "k"), new ArrayList<>(((Map<?, ?>) back).keySet()));
    }

    @Test
    public void toleratesWhiteSpaceAndByteOrderMark() throws IOException {
        Object v = Json.parse("\uFEFF \n{ \"a\" : [ 1 , 2 ] ,\r\n \"b\" : \"c\" }\t");
        Map<?, ?> m = (Map<?, ?>) v;
        assertEquals(Arrays.<Object>asList(1L, 2L), m.get("a"));
        assertEquals("c", m.get("b"));
    }

    @Test
    public void readsUnicodeEscapes() throws IOException {
        assertEquals("Žluťoučký", Json.parse("\"\\u017dlu\\u0165ou\\u010dk\\u00fd\""));
        assertEquals("a/b", Json.parse("\"a\\/b\""));
    }

    @Test
    public void refusesBrokenText() {
        String[] broken = {"", "   ", "tohle není JSON", "{", "[1,", "{\"a\"}", "{\"a\":1,}", "[1 2]", "\"abc", "\"\\x\"",
                "\"\\u12\"", "{\"a\":1} extra", "[1,2]]", "nul", "-", "1.2.3"};
        for (String text : broken) {
            try {
                Json.parse(text);
                fail("should be refused: " + text);
            } catch (IOException expected) {
                // fine
            }
        }
    }

    @Test
    public void helpersReadValuesWithDefaults() throws IOException {
        Map<?, ?> m = (Map<?, ?>) Json.parse("{\"s\":\"x\",\"n\":7,\"l\":[1],\"bad\":true}");
        assertEquals("x", Json.string(m, "s", "d"));
        assertEquals("d", Json.string(m, "n", "d"));
        assertEquals("d", Json.string(m, "missing", "d"));
        assertEquals(Long.valueOf(7), Json.number(m, "n"));
        assertNull(Json.number(m, "s"));
        assertNull(Json.number(m, "missing"));
        assertEquals(1, Json.list(m, "l").size());
        assertTrue(Json.list(m, "bad").isEmpty());
        List<?> none = Json.list(m, "missing");
        assertTrue(none.isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesToWriteForeignObjects() {
        Json.write(new Object());
    }
}
