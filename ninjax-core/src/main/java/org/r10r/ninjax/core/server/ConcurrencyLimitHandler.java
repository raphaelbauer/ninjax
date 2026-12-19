package org.r10r.ninjax.core.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.util.concurrent.Semaphore;

/**
 * Lets at most maxConcurrentRequests requests into the delegate at the same time. Every request beyond that gets a
 * 503 right away. Without this cap each request gets its own virtual thread, and a flood of requests (each
 * buffering a body of up to maxUploadBytes) could exhaust memory.
 */
final class ConcurrencyLimitHandler implements HttpHandler {

    static final String SERVICE_UNAVAILABLE_TEXT = "Service unavailable. Too many requests right now, please try again.";

    private final Semaphore permits;
    private final HttpHandler delegate;

    ConcurrencyLimitHandler(int maxConcurrentRequests, HttpHandler delegate) {
        this.permits = new Semaphore(maxConcurrentRequests);
        this.delegate = delegate;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!permits.tryAcquire()) {
            try (exchange) {
                NinjaHttpServer.writeResponse(exchange, NinjaRequestHandler.textResponse(
                        503, SERVICE_UNAVAILABLE_TEXT, exchange.getRequestMethod()));
            }
            return;
        }
        try {
            delegate.handle(exchange);
        } finally {
            permits.release();
        }
    }
}
