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

import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * The settings of the HTTP servers, read from NinjaProperties. NinjaHttpServer uses all of them, NinjaJetty all but
 * maxInMemoryBytes and the two timeouts.
 *
 * @param port ninja.port (default 8080)
 * @param maxUploadBytes ninja.http.maxUploadBytes (default 10 MiB): max request body size, 413 beyond
 * @param maxInMemoryBytes ninja.http.maxInMemoryBytes (default 10 MiB): max size of a multipart text field,
 *        413 beyond. Text fields become String parameters, so they are kept in memory.
 * @param maxFormFields ninja.http.maxFormFields (default 1000): max number of pairs in a query string or
 *        urlencoded body and max number of parts in a multipart body, 413 beyond (Jetty: 400 for multipart).
 *        Keeps a single request from turning into millions of parameters or temp files.
 * @param maxConcurrentRequests ninja.http.maxConcurrentRequests (default 1000): requests beyond this are
 *        answered with 503 right away instead of piling up. Worst case memory for buffered bodies is roughly
 *        maxConcurrentRequests * maxUploadBytes.
 * @param maxRequestTimeSeconds ninja.http.maxRequestTimeSeconds (default 60): max time from the first byte of a
 *        request until its body is fully read. Protects against slow clients (slowloris). 0 = no limit.
 * @param maxResponseTimeSeconds ninja.http.maxResponseTimeSeconds (default 300): max time from the fully read
 *        request until the response is fully written (controller time included). 0 = no limit.
 * @param shutdownGraceSeconds ninja.http.shutdownGraceSeconds (default 5): when the server stops, running requests
 *        get up to this long to finish. Stopping an idle server does not wait.
 */
public record ServerSettings(
        int port,
        long maxUploadBytes,
        long maxInMemoryBytes,
        int maxFormFields,
        int maxConcurrentRequests,
        long maxRequestTimeSeconds,
        long maxResponseTimeSeconds,
        long shutdownGraceSeconds) {

    private static final int DEFAULT_PORT = 8080;
    private static final long DEFAULT_LIMIT_BYTES = 10L * 1024L * 1024L; // 10 MiB

    // the same default as Jetty's maxFormKeys
    private static final int DEFAULT_MAX_FORM_FIELDS = 1000;

    // Virtual threads make waiting requests cheap, so the cap is well above the classic 200 thread pools of
    // Jetty/Tomcat. We answer 503 instead of queueing, so a too low cap would reject normal bursts.
    private static final int DEFAULT_MAX_CONCURRENT_REQUESTS = 1000;

    // Request time covers slow uploads too: 60s still allows a 10 MiB body at ~1.4 Mbit/s.
    // Response time includes controller time and streaming large responses, so it is more generous.
    private static final long DEFAULT_MAX_REQUEST_TIME_SECONDS = 60;
    private static final long DEFAULT_MAX_RESPONSE_TIME_SECONDS = 300;

    // Enough for normal requests to finish, well below the 30 seconds Kubernetes waits before it kills a pod.
    private static final long DEFAULT_SHUTDOWN_GRACE_SECONDS = 5;

    public static ServerSettings from(NinjaProperties ninjaProperties) {
        return new ServerSettings(
                ninjaProperties.getInt("ninja.port").orElse(DEFAULT_PORT),
                ninjaProperties.getLong("ninja.http.maxUploadBytes").orElse(DEFAULT_LIMIT_BYTES),
                ninjaProperties.getLong("ninja.http.maxInMemoryBytes").orElse(DEFAULT_LIMIT_BYTES),
                ninjaProperties.getInt("ninja.http.maxFormFields").orElse(DEFAULT_MAX_FORM_FIELDS),
                Math.max(1, ninjaProperties.getInt("ninja.http.maxConcurrentRequests")
                        .orElse(DEFAULT_MAX_CONCURRENT_REQUESTS)),
                ninjaProperties.getLong("ninja.http.maxRequestTimeSeconds").orElse(DEFAULT_MAX_REQUEST_TIME_SECONDS),
                ninjaProperties.getLong("ninja.http.maxResponseTimeSeconds").orElse(DEFAULT_MAX_RESPONSE_TIME_SECONDS),
                Math.max(0, ninjaProperties.getLong("ninja.http.shutdownGraceSeconds")
                        .orElse(DEFAULT_SHUTDOWN_GRACE_SECONDS)));
    }
}
