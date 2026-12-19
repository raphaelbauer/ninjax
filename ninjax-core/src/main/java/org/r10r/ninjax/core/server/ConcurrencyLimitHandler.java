/*
 * Copyright (C) the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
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
                NinjaHttpServer.writeResponse(exchange,
                        NinjaRequestHandler.serviceUnavailableResponse(exchange.getRequestMethod()));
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
