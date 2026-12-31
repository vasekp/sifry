package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * The data about a photo of a checkpoint. The photo itself never changes, so it travels once. What people draw over it in the
 * iOS version (the annotations: strokes and labels) travels with the record. This version cannot show or change the
 * annotations, but it keeps them as they came and merges them by the same rules, so nothing drawn by the others is lost.
 */
final class PhotoRecord implements LogbookRecord {

    /** The stamps of one stroke or label. */
    static final class Mark {
        /** The last change: the addition, an edit of a label, or the deletion. */
        final SyncStamp changed;
        /** The addition: the order of drawing. */
        final SyncStamp order;
        final boolean removed;

        Mark(SyncStamp changed, SyncStamp order, boolean removed) {
            this.changed = changed;
            this.order = order;
            this.removed = removed;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Mark))
                return false;
            Mark o = (Mark) other;
            return changed.equals(o.changed) && order.equals(o.order) && removed == o.removed;
        }

        @Override
        public int hashCode() {
            return changed.hashCode();
        }
    }

    private static final Pattern FILE_NAME = Pattern.compile("[0-9]{1,18}\\.[A-Za-z0-9]{1,16}");

    final String stationId;
    /** {@code <time of adding in ms>.<extension>}, the same on all the devices. */
    final String fileName;
    SyncStamp added;
    SyncStamp deleted;
    /** The stamps of the annotations by the id of the stroke or label. */
    private Map<String, Mark> marks = new TreeMap<>();

    private PhotoRecord(String stationId, String fileName) {
        this.stationId = stationId;
        this.fileName = fileName;
    }

    PhotoRecord(String stationId, String fileName, SyncStamp added) {
        this(stationId, fileName);
        this.added = added;
    }

    PhotoRecord copy() {
        PhotoRecord r = new PhotoRecord(stationId, fileName);
        r.added = added;
        r.deleted = deleted;
        r.marks = new TreeMap<>(marks);
        return r;
    }

    static String key(String stationId, String fileName) {
        return stationId + "/" + fileName;
    }

    String key() {
        return key(stationId, fileName);
    }

    /** The time of adding (the name without the extension). */
    String stampName() {
        return fileName.substring(0, fileName.indexOf('.'));
    }

    String extension() {
        return fileName.substring(fileName.indexOf('.') + 1);
    }

    @Override
    public SyncId syncId() {
        return SyncId.photo(key());
    }

    private SyncStamp latestEdit() {
        SyncStamp s = added;
        for (Mark m : marks.values())
            s = SyncStamp.max(s, m.changed);
        return s;
    }

    @Override
    public SyncStamp version() {
        return SyncStamp.max(latestEdit(), deleted);
    }

    @Override
    public boolean isDeleted() {
        return deleted != null && deleted.isAfter(latestEdit());
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof PhotoRecord))
            return false;
        PhotoRecord o = (PhotoRecord) other;
        return key().equals(o.key()) && added.equals(o.added) && Objects.equals(deleted, o.deleted) && marks.equals(o.marks);
    }

    @Override
    public int hashCode() {
        return key().hashCode();
    }

    @Override
    public Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("stationID", stationId);
        m.put("fileName", fileName);
        m.put("added", added.toString());
        if (deleted != null)
            m.put("deleted", deleted.toString());
        Map<String, Object> list = new LinkedHashMap<>();
        for (Map.Entry<String, Mark> e : marks.entrySet()) {
            Map<String, Object> mark = new LinkedHashMap<>();
            mark.put("c", e.getValue().changed.toString());
            if (!e.getValue().order.equals(e.getValue().changed))
                mark.put("o", e.getValue().order.toString());
            if (e.getValue().removed)
                mark.put("r", Boolean.TRUE);
            list.put(e.getKey(), mark);
        }
        m.put("marks", list);
        return m;
    }

    /** The name becomes a path on the disk, so anything but {@code <digits>.<letters>} is refused. */
    static PhotoRecord fromJson(Map<?, ?> m) throws IOException {
        PhotoRecord r = new PhotoRecord(Wire.id(m, "stationID"), Wire.text(m, "fileName"));
        if (!FILE_NAME.matcher(r.fileName).matches())
            throw new IOException("Bad name of a photo");
        r.added = Wire.stamp(m, "added");
        r.deleted = Wire.optionalStamp(m, "deleted");
        if (m.get("marks") != null) {
            for (Map.Entry<?, ?> e : Wire.object(m.get("marks")).entrySet()) {
                Map<?, ?> mark = Wire.object(e.getValue());
                SyncStamp changed = Wire.stamp(mark, "c");
                SyncStamp order = Wire.optionalStamp(mark, "o");
                r.marks.put(Wire.normalId((String) e.getKey()),
                        new Mark(changed, order != null ? order : changed, Boolean.TRUE.equals(mark.get("r"))));
            }
        }
        return r;
    }

    // ---------------------------------------------------------------- annotations

    private static final String STROKES = "strokes";
    private static final String LABELS = "labels";
    private static final String VERSION = "version";

    /** The annotations of a photo nobody has drawn on. */
    static Map<String, Object> noAnnotations() {
        return annotations(1L, new ArrayList<>(), new ArrayList<>());
    }

    private static Map<String, Object> annotations(long version, List<Object> strokes, List<Object> labels) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(LABELS, labels);
        m.put(STROKES, strokes);
        m.put(VERSION, version);
        return m;
    }

    /** The annotations as they came, with the missing parts filled in. */
    static Map<String, Object> readAnnotations(Object o) {
        if (!(o instanceof Map))
            return noAnnotations();
        Map<?, ?> m = (Map<?, ?>) o;
        return annotations(versionOf(m), new ArrayList<Object>(Json.list(m, STROKES)), new ArrayList<Object>(Json.list(m, LABELS)));
    }

    static boolean isEmpty(Map<String, Object> annotations) {
        return Json.list(annotations, STROKES).isEmpty() && Json.list(annotations, LABELS).isEmpty();
    }

    private static long versionOf(Map<?, ?> annotations) {
        Long v = Json.number(annotations, VERSION);
        return v == null ? 1 : v;
    }

    /** The strokes and labels by their id. */
    private static Map<String, Object> items(Map<String, Object> annotations, String kind) {
        Map<String, Object> r = new HashMap<>();
        for (Object item : Json.list(annotations, kind)) {
            String id = item instanceof Map ? Json.string((Map<?, ?>) item, "id", null) : null;
            if (id != null)
                r.put(Wire.normalId(id), item);
        }
        return r;
    }

    /** A version of a photo with its annotations. */
    static final class Drawn {
        final PhotoRecord record;
        final Map<String, Object> annotations;

        Drawn(PhotoRecord record, Map<String, Object> annotations) {
            this.record = record;
            this.annotations = annotations;
        }
    }

    private static final class Kept {
        final SyncStamp order;
        final String id;
        final Object item;
        final boolean label;

        Kept(SyncStamp order, String id, Object item, boolean label) {
            this.order = order;
            this.id = id;
            this.item = item;
            this.label = label;
        }
    }

    /**
     * Merges two versions of a photo with the annotations: of each stroke and label the version with the newer change holds
     * and its content comes from the side whose version holds.
     */
    static Drawn merge(Drawn a, Drawn b) {
        PhotoRecord record = a.record.copy();
        record.added = SyncStamp.min(a.record.added, b.record.added);
        record.deleted = SyncStamp.max(a.record.deleted, b.record.deleted);
        Map<String, Object> strokesA = items(a.annotations, STROKES), labelsA = items(a.annotations, LABELS);
        Map<String, Object> strokesB = items(b.annotations, STROKES), labelsB = items(b.annotations, LABELS);
        Set<String> ids = new TreeSet<>(a.record.marks.keySet());
        ids.addAll(b.record.marks.keySet());
        ids.addAll(strokesA.keySet());
        ids.addAll(labelsA.keySet());
        ids.addAll(strokesB.keySet());
        ids.addAll(labelsB.keySet());

        Map<String, Mark> marks = new TreeMap<>();
        List<Kept> kept = new ArrayList<>();
        for (String id : ids) {
            Mark ma = markOf(a.record, id, strokesA.containsKey(id) || labelsA.containsKey(id));
            Mark mb = markOf(b.record, id, strokesB.containsKey(id) || labelsB.containsKey(id));
            boolean fromB = ma == null || (mb != null && mb.changed.isAfter(ma.changed));
            Mark winner = fromB ? mb : ma;
            if (winner == null)
                continue;
            if (ma != null && mb != null)
                winner = new Mark(winner.changed, SyncStamp.min(ma.order, mb.order), winner.removed);
            // An item without stamps (from the time before the synchronization) gets none here either.
            if (!winner.changed.equals(SyncStamp.ZERO))
                marks.put(id, winner);
            if (winner.removed)
                continue;
            Object stroke = pick(strokesA.get(id), strokesB.get(id), fromB);
            Object label = pick(labelsA.get(id), labelsB.get(id), fromB);
            if (stroke != null || label != null)
                kept.add(new Kept(winner.order, id, stroke != null ? stroke : label, stroke == null));
        }
        record.marks = marks;
        Collections.sort(kept, new Comparator<Kept>() {
            public int compare(Kept x, Kept y) {
                int c = x.order.compareTo(y.order);
                return c != 0 ? c : x.id.compareTo(y.id);
            }
        });
        List<Object> strokes = new ArrayList<>();
        List<Object> labels = new ArrayList<>();
        for (Kept k : kept)
            (k.label ? labels : strokes).add(k.item);
        return new Drawn(record, annotations(Math.max(versionOf(a.annotations), versionOf(b.annotations)), strokes, labels));
    }

    private static Mark markOf(PhotoRecord record, String id, boolean drawn) {
        Mark m = record.marks.get(id);
        return m == null && drawn ? new Mark(SyncStamp.ZERO, SyncStamp.ZERO, false) : m;
    }

    private static Object pick(Object a, Object b, boolean preferB) {
        Object first = preferB ? b : a;
        return first != null ? first : preferB ? a : b;
    }
}
