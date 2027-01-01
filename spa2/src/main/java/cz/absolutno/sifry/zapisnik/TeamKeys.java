package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * The keys of a team game. Everything is derived from the secret in the link (32 random bytes behind the {@code #}, never
 * sent to the server) by HKDF-SHA256: the name of the room on the server, the token for the access to it, the key for the
 * encryption, and the key for the names of the records. So the server sees only random names, sizes and times. The protocol
 * is described in {@code absolutno-relay/PROTOCOL.md}; the iOS version derives the same.
 */
final class TeamKeys {

    private static final String SALT = "absolutno-tym-1";
    static final int SECRET_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BYTES = 16;
    /** By how much an encrypted content is longer. */
    static final int OVERHEAD = NONCE_BYTES + TAG_BYTES;

    private static final SecureRandom RANDOM = new SecureRandom();

    /** The name of the room on the server. */
    final String room;
    /** The token for the access to the room (the server remembers only its hash). */
    final String token;
    /** The game of the archive into which the team game is archived: the same on all the devices of the team. */
    final String gameId;
    private final byte[] enc;
    private final byte[] ids;

    TeamKeys(byte[] secret) {
        byte[] prk = hmac(SALT.getBytes(Json.UTF8), secret);
        room = Base64Text.encodeUrl(expand(prk, "room", 16));
        token = Base64Text.encodeUrl(expand(prk, "auth", 32));
        enc = expand(prk, "enc", 32);
        ids = expand(prk, "id", 32);
        byte[] g = expand(prk, "game", 16);
        g[6] = (byte) (g[6] & 0x0F | 0x40);
        g[8] = (byte) (g[8] & 0x3F | 0x80);
        ByteBuffer b = ByteBuffer.wrap(g);
        gameId = new UUID(b.getLong(), b.getLong()).toString().toUpperCase(Locale.ROOT);
    }

    static byte[] newSecret() {
        byte[] secret = new byte[SECRET_BYTES];
        RANDOM.nextBytes(secret);
        return secret;
    }

    /** The second step of HKDF; no key is longer than one block. */
    private static byte[] expand(byte[] prk, String info, int count) {
        byte[] text = info.getBytes(Json.UTF8);
        byte[] block = Arrays.copyOf(text, text.length + 1);
        block[text.length] = 1;
        return Arrays.copyOf(hmac(prk, block), count);
    }

    private static byte[] hmac(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e); // every Android has it
        }
    }

    /** The name of a record on the server ({@code name} is the text of a {@link SyncId}, or {@code meta}). */
    String recordId(String name) {
        return Base64Text.encodeUrl(Arrays.copyOf(hmac(ids, ("r:" + name).getBytes(Json.UTF8)), 16));
    }

    /** The name of a file on the server by its content (the same content is uploaded only once). */
    String blobId(byte[] content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content);
            ByteBuffer b = ByteBuffer.allocate(2 + digest.length);
            b.put((byte) 'b').put((byte) ':').put(digest);
            return Base64Text.encodeUrl(Arrays.copyOf(hmac(ids, b.array()), 16));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    byte[] sealRecord(byte[] plain, String id) {
        return seal(plain, "r", id);
    }

    byte[] openRecord(byte[] sealed, String id) throws IOException {
        return open(sealed, "r", id);
    }

    byte[] sealBlob(byte[] plain, String id) {
        return seal(plain, "b", id);
    }

    byte[] openBlob(byte[] sealed, String id) throws IOException {
        return open(sealed, "b", id);
    }

    /** The encrypted data are bound to the room and the name (the server cannot pass them off as another record). */
    private Cipher cipher(int mode, byte[] nonce, String kind, String id) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(enc, "AES"), new GCMParameterSpec(TAG_BYTES * 8, nonce));
        c.updateAAD((SALT + "|" + kind + "|" + room + "|" + id).getBytes(Json.UTF8));
        return c;
    }

    /** AES-256-GCM: 12 bytes of the nonce, the encrypted text, 16 bytes of the tag. */
    private byte[] seal(byte[] plain, String kind, String id) {
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            RANDOM.nextBytes(nonce);
            byte[] out = Arrays.copyOf(nonce, OVERHEAD + plain.length);
            cipher(Cipher.ENCRYPT_MODE, nonce, kind, id).doFinal(plain, 0, plain.length, out, NONCE_BYTES);
            return out;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private byte[] open(byte[] sealed, String kind, String id) throws IOException {
        if (sealed.length < OVERHEAD)
            throw new IOException("Too short");
        try {
            return cipher(Cipher.DECRYPT_MODE, Arrays.copyOf(sealed, NONCE_BYTES), kind, id)
                    .doFinal(sealed, NONCE_BYTES, sealed.length - NONCE_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IOException("Cannot decrypt");
        }
    }
}
