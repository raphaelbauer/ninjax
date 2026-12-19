package org.r10r.ninjax.core;

import java.io.IOException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * The request body is larger than the server allows (ninja.http.maxUploadBytes, ninja.http.maxInMemoryBytes
 * for a multipart text field, or ninja.http.maxFormFields for the number of form fields). Both servers answer it
 * with 413 Payload Too Large.
 *
 * It is an IOException because it is thrown while the body is read. Controllers read the body lazily and can
 * only throw unchecked exceptions, so it usually arrives wrapped (e.g. in an UncheckedIOException). Use
 * {@link #isCauseOf(Throwable)} to find it.
 */
public class PayloadTooLargeException extends IOException {

    public PayloadTooLargeException(String message) {
        super(message);
    }

    /**
     * @return true if the throwable or one of its causes is a PayloadTooLargeException
     */
    public static boolean isCauseOf(Throwable throwable) {
        // remembers the causes already seen, so a cyclic cause chain can't loop forever
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable t = throwable; t != null && seen.add(t); t = t.getCause()) {
            if (t instanceof PayloadTooLargeException) {
                return true;
            }
        }
        return false;
    }
}
