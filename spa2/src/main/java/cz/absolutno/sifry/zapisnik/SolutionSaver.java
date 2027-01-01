package cz.absolutno.sifry.zapisnik;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Saves a solution to a checkpoint: a text is added to its note, a picture to its files. The methods return the id of the
 * checkpoint, or null when it could not be done (the storage is full, the checkpoint is gone meanwhile); nothing is then
 * left behind.
 */
final class SolutionSaver {

    /** How a new checkpoint is created (its name, the time, the search for the position). */
    interface Creator {
        /** {@code game} is a team game, or null for the own list. */
        String create(String game);
    }

    private final ZapisnikModel model;
    private final String text;
    private final File picture;

    /** Either the text or the picture (a PNG file) is null. */
    SolutionSaver(ZapisnikModel model, String text, File picture) {
        this.model = model;
        this.text = text;
        this.picture = picture;
    }

    String save(String station, long now) {
        if (model.station(station) == null)
            return null;
        return write(station, now) ? station : null;
    }

    String saveToNew(String game, long now, Creator creator) {
        if (game != null && model.teamGame(game) == null)
            return null;
        String station = creator.create(game);
        if (write(station, now))
            return station;
        model.remove(station);
        return null;
    }

    private boolean write(String station, long now) {
        if (text != null)
            return model.appendNote(station, text);
        AttachmentStore files = model.files();
        // Its ending makes it a photo, also on the other devices.
        String name = AttachmentStore.photoName(now, "png");
        AttachmentStore.Pending pending = files.prepare(station, name, name, now);
        try (InputStream in = new FileInputStream(picture)) {
            AttachmentStore.copy(in, pending);
            files.commit(pending);
            return true;
        } catch (IOException e) {
            files.discard(pending);
            return false;
        }
    }
}
