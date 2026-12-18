package org.r10r.ninjax.core.server;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.r10r.ninjax.core.PayloadTooLargeException;

/**
 * An InputStream that throws a PayloadTooLargeException as soon as more than maxBytes were read from it.
 * Both servers wrap request bodies in it, also those without Content-Length (chunked).
 */
public final class LimitedInputStream extends FilterInputStream {

    private final long maxBytes;
    private long count;

    public LimitedInputStream(InputStream in, long maxBytes) {
        super(in);
        this.maxBytes = maxBytes;
    }

    @Override
    public int read() throws IOException {
        int r = super.read();
        if (r >= 0) {
            increment(1);
        }
        return r;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        int r = super.read(b, off, len);
        if (r > 0) {
            increment(r);
        }
        return r;
    }

    private void increment(long n) throws PayloadTooLargeException {
        count += n;
        if (count > maxBytes) {
            throw new PayloadTooLargeException("Request body exceeded maxUploadBytes=" + maxBytes);
        }
    }
}
