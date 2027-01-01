package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Reading and writing of the coordinates of the GPS field; the cases are those of the iOS version. */
public class GPSCoordinateTest {

    private static void assertParses(String text, double latitude, double longitude) {
        GPSCoordinate c = GPSCoordinate.parse(text);
        assertNotNull("not recognised: " + text, c);
        assertEquals("latitude: " + text, latitude, c.latitude, 0.000001);
        assertEquals("longitude: " + text, longitude, c.longitude, 0.000001);
    }

    private static void assertRejects(String text) {
        assertNull("should be refused: " + text, GPSCoordinate.parse(text));
    }

    // ---------------------------------------------------------------- decimal degrees

    @Test
    public void decimalDegreesWithHemisphereLetters() {
        assertParses("50.08804N, 14.42076E", 50.08804, 14.42076);
        assertParses("50.08804N 14.42076E", 50.08804, 14.42076);
        assertParses("50.08804N,14.42076E", 50.08804, 14.42076);
        assertParses("N50.08804 E14.42076", 50.08804, 14.42076);
        assertParses("N 50.08804, E 14.42076", 50.08804, 14.42076);
        assertParses("50.08804° N, 14.42076° E", 50.08804, 14.42076);
        assertParses("  50.08804n,  14.42076e  ", 50.08804, 14.42076);
        assertParses("50.08804 N\n14.42076 E", 50.08804, 14.42076);
    }

    @Test
    public void decimalDegreesWithoutLetters() {
        assertParses("50.08804, 14.42076", 50.08804, 14.42076);
        assertParses("50.08804,14.42076", 50.08804, 14.42076);
        assertParses("50.08804 14.42076", 50.08804, 14.42076);
        assertParses("50.08804; 14.42076", 50.08804, 14.42076);
        assertParses("50.08804\n14.42076", 50.08804, 14.42076);
        assertParses("50.0880400, 14.4207600", 50.08804, 14.42076);
        assertParses("50°, 14°", 50, 14);
    }

    /** Czech notations with the decimal comma. */
    @Test
    public void decimalCommaIsAccepted() {
        assertParses("50,08804; 14,42076", 50.08804, 14.42076);
        assertParses("50,08804 14,42076", 50.08804, 14.42076);
        assertParses("50,08804N, 14,42076E", 50.08804, 14.42076);
        assertParses("N 50,08804 E 14,42076", 50.08804, 14.42076);
    }

    @Test
    public void southWestAndNegativeValues() {
        assertParses("33.86882S, 151.20929E", -33.86882, 151.20929);
        assertParses("40.7128N 74.0060W", 40.7128, -74.0060);
        assertParses("S 33.86882, W 70.5", -33.86882, -70.5);
        assertParses("-33.86882, 151.20929", -33.86882, 151.20929);
        assertParses("-33.86882 151.20929", -33.86882, 151.20929);
        assertParses("-33.86882,-70.5", -33.86882, -70.5);
        assertParses("−33.86882, −70.5", -33.86882, -70.5);
        assertParses("+50.08804, +14.42076", 50.08804, 14.42076);
    }

    /** The letters decide what is the latitude and what the longitude, even when the longitude is first. */
    @Test
    public void lettersDecideOrder() {
        assertParses("E 14.42076 N 50.08804", 50.08804, 14.42076);
        assertParses("14.42076E, 50.08804N", 50.08804, 14.42076);
        assertParses("14.42076E 50.08804N", 50.08804, 14.42076);
    }

    // ---------------------------------------------------------------- degrees and decimal minutes

    @Test
    public void degreesAndDecimalMinutes() {
        double latitude = 50 + 5.282 / 60;
        double longitude = 14 + 25.246 / 60;
        assertParses("N 50° 05.282′ E 014° 25.246′", latitude, longitude);
        assertParses("N 50° 05.282' E 014° 25.246'", latitude, longitude);
        assertParses("N 50 05.282 E 014 25.246", latitude, longitude);
        assertParses("50°05.282'N 14°25.246'E", latitude, longitude);
        assertParses("N50°05.282' E014°25.246'", latitude, longitude);
        assertParses("N 50° 05,282′ E 014° 25,246′", latitude, longitude);
        assertParses("n 50 5.282 e 14 25.246", latitude, longitude);
        assertParses("S 33° 52.129′ W 070° 30.000′", -(33 + 52.129 / 60), -70.5);
    }

    // ---------------------------------------------------------------- degrees, minutes and seconds

    @Test
    public void degreesMinutesAndSeconds() {
        double latitude = 50 + 5.0 / 60 + 16.941 / 3600;
        double longitude = 14 + 25.0 / 60 + 14.742 / 3600;
        assertParses("50°5'16.941\"N, 14°25'14.742\"E", latitude, longitude);
        assertParses("50°5′16.941″N 14°25′14.742″E", latitude, longitude);
        assertParses("50° 5' 16.941'' N, 14° 25' 14.742'' E", latitude, longitude);
        assertParses("N 50 5 16.941 E 14 25 14.742", latitude, longitude);
        assertParses("N 50° 5′ 16,941″ E 14° 25′ 14,742″", latitude, longitude);
        assertParses("S 33° 52' 7.752\" E 151° 12' 33.444\"", -(33 + 52.0 / 60 + 7.752 / 3600),
                151 + 12.0 / 60 + 33.444 / 3600);
    }

    // ---------------------------------------------------------------- refused notations

    @Test
    public void rejectsEmptyAndForeignText() {
        assertRejects("");
        assertRejects("   \n ");
        assertRejects("abc");
        assertRejects("u křižovatky");
        assertRejects("GPS: 50.08804N, 14.42076E");
        assertRejects("50.08804N, 14.42076E extra");
        assertNull(GPSCoordinate.parse(null));
    }

    @Test
    public void rejectsIncompleteOrAmbiguousCoordinates() {
        assertRejects("50.08804");
        assertRejects("50.08804N");
        assertRejects("N 50.08804");
        assertRejects("50.08804N 14.42076");
        assertRejects("50.08804, 14.42076, 100");
        assertRejects("50.1 14.4 3");
        assertRejects("50,08804,14,42076");
        assertRejects("50.08804N, 14.42076N");
        assertRejects("14.42076E, 50.08804E");
        assertRejects("N 50 E");
    }

    @Test
    public void rejectsOutOfRangeValues() {
        assertRejects("90.0001N, 0E");
        assertRejects("91, 14");
        assertRejects("50, 181");
        assertRejects("50N, 180.5E");
        assertRejects("-91, 14");
        assertRejects("N 50° 60.0′ E 14° 25.0′");
        assertRejects("N 50° 05.0′ E 14° 25.0' 60.0\"");
        assertRejects("N 50° 5′ 61″ E 14° 25′ 10″");
    }

    @Test
    public void rejectsContradictoryOrMalformedParts() {
        assertRejects("-50 N, 14 E");
        assertRejects("50° 5.5' 16\" N, 14° 25' 10\" E");   // decimal minutes together with seconds
        assertRejects("50.5° 5' N, 14° 25' E");               // decimal degrees together with minutes
        assertRejects("50.08804.1, 14.42076");
    }

    @Test
    public void boundaryValuesAreAccepted() {
        assertParses("90N, 180E", 90, 180);
        assertParses("90S, 180W", -90, -180);
        assertParses("-90, -180", -90, -180);
        assertParses("0, 0", 0, 0);
    }

    // ---------------------------------------------------------------- writing

    @Test
    public void formattedUsesFiveDecimalsAndHemisphereLetters() {
        assertEquals("50.08804N, 14.42076E", new GPSCoordinate(50.08804, 14.42076).formatted());
        assertEquals("33.86882S, 70.50000W", new GPSCoordinate(-33.86882, -70.5).formatted());
        assertEquals("50.08804N, 14.42076E", new GPSCoordinate(50.088044, 14.420756).formatted());
        assertEquals("5.00000N, 7.00000E", new GPSCoordinate(5, 7).formatted());
        assertEquals("0.00000N, 0.00000E", new GPSCoordinate(0, 0).formatted());
    }

    /** What the app fills in itself it must be able to read back (otherwise the button of a filled field would not open the map). */
    @Test
    public void formattedTextIsReadBackWithinFiveDecimals() {
        double[][] samples = {{50.08804, 14.42076}, {-33.86882, 151.20929}, {40.7128, -74.006}, {-54.8, -68.3},
                {0.00001, -0.00001}, {89.99999, 179.99999}, {-89.99999, -179.99999}};
        for (double[] s : samples) {
            String text = new GPSCoordinate(s[0], s[1]).formatted();
            GPSCoordinate back = GPSCoordinate.parse(text);
            assertNotNull(text, back);
            assertEquals(text, s[0], back.latitude, 0.000005);
            assertEquals(text, s[1], back.longitude, 0.000005);
        }
    }

    /** The point is the decimal separator whatever the language of the device. */
    @Test
    public void formattedIgnoresTheDefaultLocale() {
        java.util.Locale saved = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(new java.util.Locale("cs", "CZ"));
            assertEquals("50.08804N, 14.42076E", new GPSCoordinate(50.08804, 14.42076).formatted());
            assertEquals("https://mapy.com/fnc/v1/showmap?center=14.420760,50.088040&zoom=17&marker=true",
                    new GPSCoordinate(50.08804, 14.42076).mapUrl());
        } finally {
            java.util.Locale.setDefault(saved);
        }
    }

    // ---------------------------------------------------------------- link to the map

    /** Mapy.com takes the centre as longitude, latitude (the other way round than the written coordinates). */
    @Test
    public void mapUrlPutsLongitudeFirst() {
        assertEquals("https://mapy.com/fnc/v1/showmap?center=14.420760,50.088040&zoom=17&marker=true",
                new GPSCoordinate(50.08804, 14.42076).mapUrl());
        assertEquals("https://mapy.com/fnc/v1/showmap?center=-70.500000,-33.868820&zoom=17&marker=true",
                new GPSCoordinate(-33.86882, -70.5).mapUrl());
    }

    // ---------------------------------------------------------------- what the button does

    @Test
    public void buttonActionDependsOnFieldContent() {
        assertEquals(GPSCoordinate.FieldAction.LOCATE, GPSCoordinate.FieldAction.forText("").kind);
        assertEquals(GPSCoordinate.FieldAction.LOCATE, GPSCoordinate.FieldAction.forText("  \n").kind);
        assertEquals(GPSCoordinate.FieldAction.LOCATE, GPSCoordinate.FieldAction.forText(null).kind);
        GPSCoordinate.FieldAction map = GPSCoordinate.FieldAction.forText("50.08804N, 14.42076E");
        assertEquals(GPSCoordinate.FieldAction.OPEN_MAP, map.kind);
        assertEquals(new GPSCoordinate(50.08804, 14.42076), map.coordinate);
        GPSCoordinate.FieldAction spaces = GPSCoordinate.FieldAction.forText("  50.08804, 14.42076 ");
        assertEquals(GPSCoordinate.FieldAction.OPEN_MAP, spaces.kind);
        assertEquals(new GPSCoordinate(50.08804, 14.42076), spaces.coordinate);
        assertEquals(GPSCoordinate.FieldAction.UNREADABLE, GPSCoordinate.FieldAction.forText("u křižovatky").kind);
        assertEquals(GPSCoordinate.FieldAction.UNREADABLE, GPSCoordinate.FieldAction.forText("50.08804N").kind);
    }
}
