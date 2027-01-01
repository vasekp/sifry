package cz.absolutno.sifry.zapisnik;

import java.io.IOException;

/** The server of the team game answered, but not as we wanted (a failed connection is another {@link IOException}). */
final class TeamRelayException extends IOException {

    enum Kind {
        /** The server does not have the room (the game ended and the server deleted it, or it never existed). */
        ROOM_GONE,
        /** The server refused the token (the link does not belong to the room). */
        UNAUTHORIZED,
        /** The server is full, or the room is over its limit. */
        QUOTA,
        /** Too many new rooms from one address. */
        RATE_LIMITED,
        TOO_LARGE,
        /** Anything else; the code of HTTP is in {@link #code}, 0 when the answer cannot be understood. */
        SERVER
    }

    final Kind kind;
    final int code;

    TeamRelayException(Kind kind, int code) {
        super(kind + " " + code);
        this.kind = kind;
        this.code = code;
    }
}
