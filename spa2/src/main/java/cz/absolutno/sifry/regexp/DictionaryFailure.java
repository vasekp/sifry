package cz.absolutno.sifry.regexp;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/** Why a dictionary could not be obtained. */
public final class DictionaryFailure extends Exception {

    public enum Kind {
        /** The device is offline, the connection dropped or is too slow. */
        OFFLINE,
        /** The server answered with an error (HTTP status {@link #code}). */
        HTTP,
        /** The downloaded file is not the expected one (different size or checksum). */
        CORRUPTED,
        /** There is no space left on the device. */
        NO_SPACE,
        /** Anything else ({@link #text} is the message from the system). */
        OTHER
    }

    public final Kind kind;
    /** HTTP status for {@link Kind#HTTP}, otherwise 0. */
    public final int code;
    /** Message for {@link Kind#OTHER}, otherwise {@code null}. */
    public final String text;

    private DictionaryFailure(Kind kind, int code, String text) {
        super(kind + (code != 0 ? " " + code : "") + (text != null ? ": " + text : ""));
        this.kind = kind;
        this.code = code;
        this.text = text;
    }

    public static DictionaryFailure offline() {
        return new DictionaryFailure(Kind.OFFLINE, 0, null);
    }

    public static DictionaryFailure http(int code) {
        return new DictionaryFailure(Kind.HTTP, code, null);
    }

    public static DictionaryFailure corrupted() {
        return new DictionaryFailure(Kind.CORRUPTED, 0, null);
    }

    public static DictionaryFailure noSpace() {
        return new DictionaryFailure(Kind.NO_SPACE, 0, null);
    }

    public static DictionaryFailure other(String text) {
        return new DictionaryFailure(Kind.OTHER, 0, text);
    }

    /** Classifies an error from the network or the file system. */
    public static DictionaryFailure from(Throwable error) {
        if (error instanceof DictionaryFailure)
            return (DictionaryFailure) error;
        // A full disk is reported as an IOException whose message (or one of its causes) names ENOSPC.
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            String message = t.getMessage();
            if (message != null && (message.contains("ENOSPC") || message.contains("No space left")))
                return noSpace();
        }
        if (error instanceof UnknownHostException || error instanceof ConnectException
                || error instanceof NoRouteToHostException || error instanceof SocketTimeoutException
                || error instanceof SocketException)
            return offline();
        String message = error.getMessage();
        return other(message != null ? message : error.getClass().getSimpleName());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DictionaryFailure)) return false;
        DictionaryFailure f = (DictionaryFailure) o;
        return kind == f.kind && code == f.code && (text == null ? f.text == null : text.equals(f.text));
    }

    @Override
    public int hashCode() {
        return kind.hashCode() * 31 + code;
    }

}
