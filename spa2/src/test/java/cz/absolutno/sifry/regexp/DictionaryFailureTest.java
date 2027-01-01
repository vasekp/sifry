package cz.absolutno.sifry.regexp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

public class DictionaryFailureTest {

    @Test
    public void networkErrorsMeanOffline() {
        assertEquals(DictionaryFailure.offline(), DictionaryFailure.from(new UnknownHostException("example.org")));
        assertEquals(DictionaryFailure.offline(), DictionaryFailure.from(new ConnectException("refused")));
        assertEquals(DictionaryFailure.offline(), DictionaryFailure.from(new SocketTimeoutException("timed out")));
        assertEquals(DictionaryFailure.offline(), DictionaryFailure.from(new SocketException("Connection reset")));
    }

    @Test
    public void fullDiskMeansNoSpace() {
        assertEquals(DictionaryFailure.noSpace(),
                DictionaryFailure.from(new IOException("write failed: ENOSPC (No space left on device)")));
        assertEquals(DictionaryFailure.noSpace(), DictionaryFailure.from(new IOException("No space left on device")));
        // wrapped: the cause names it
        assertEquals(DictionaryFailure.noSpace(),
                DictionaryFailure.from(new IOException("copy failed", new IOException("No space left on device"))));
    }

    @Test
    public void otherErrorsKeepTheirText() {
        assertEquals(DictionaryFailure.other("boom"), DictionaryFailure.from(new IOException("boom")));
        assertEquals(DictionaryFailure.other("IllegalStateException"), DictionaryFailure.from(new IllegalStateException()));
    }

    @Test
    public void aFailureStaysAsItIs() {
        DictionaryFailure failure = DictionaryFailure.http(404);
        assertSame(failure, DictionaryFailure.from(failure));
        assertEquals(404, failure.code);
        assertEquals(DictionaryFailure.Kind.HTTP, failure.kind);
    }

    @Test
    public void failuresCompareByContent() {
        assertEquals(DictionaryFailure.http(500), DictionaryFailure.http(500));
        assertNotEquals(DictionaryFailure.http(500), DictionaryFailure.http(503));
        assertNotEquals(DictionaryFailure.offline(), DictionaryFailure.corrupted());
        assertNotEquals(DictionaryFailure.other("a"), DictionaryFailure.other("b"));
    }

}
