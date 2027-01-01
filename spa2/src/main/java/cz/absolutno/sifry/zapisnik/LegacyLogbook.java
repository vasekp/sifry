package cz.absolutno.sifry.zapisnik;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the logbook as the versions of the app before 3.0 saved it: a Java-serialized {@code ArrayList} of
 * {@link Stanoviste} in the file {@code zapisnik}. The new logbook keeps its records in JSON ({@link ZapisnikModel}); the
 * old file is read once, when there is no JSON yet, and is then put aside, so nothing the person wrote is lost.
 */
final class LegacyLogbook {

    private LegacyLogbook() {
    }

    /** The records of the old file, in their order; throws when the file cannot be read. */
    static List<Checkpoint> read(File file) throws IOException {
        Object object;
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
            object = in.readObject();
        } catch (ClassNotFoundException e) {
            throw new IOException(e);
        }
        if (!(object instanceof List))
            throw new IOException("Not a list");
        List<Checkpoint> result = new ArrayList<>();
        for (Object o : (List<?>) object) {
            if (!(o instanceof Stanoviste))
                continue;
            Stanoviste s = (Stanoviste) o;
            Checkpoint c = new Checkpoint();
            c.nazev = orEmpty(s.nazev);
            c.heslo = orEmpty(s.heslo);
            c.prichod = s.prichod != null ? Long.valueOf(s.prichod.getTime()) : null;
            c.odchod = s.odchod != null ? Long.valueOf(s.odchod.getTime()) : null;
            c.reseni = orEmpty(s.reseni);
            c.upres = orEmpty(s.upres);
            c.pozn = orEmpty(s.pozn);
            result.add(c);
        }
        return result;
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }
}
