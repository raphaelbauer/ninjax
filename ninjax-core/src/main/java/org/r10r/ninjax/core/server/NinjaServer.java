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

/**
 * A running HTTP server: NinjaHttpServer (ninjax-core) or NinjaJetty (ninjax-jetty).
 *
 * The constructors of both servers start the server and return as soon as it accepts requests. The server keeps
 * the JVM alive until it is stopped, by {@link #stop()} or when the JVM shuts down (Ctrl+C, SIGTERM).
 *
 * <pre>{@code
 * NinjaServer server = new NinjaHttpServer(router, ninjaProperties);
 * server.join(); // optional: blocks the calling thread until the server stops
 * }</pre>
 */
public interface NinjaServer extends AutoCloseable {

    /**
     * @return the port the server listens on. With ninja.port=0 the operating system picks a free port, which is
     *         handy in tests.
     */
    int port();

    /**
     * Stops the server. Calling it again does nothing.
     */
    void stop();

    /**
     * Blocks the calling thread until the server is stopped.
     */
    void join() throws InterruptedException;

    /**
     * Same as {@link #stop()}, so a server can be used in try-with-resources.
     */
    @Override
    default void close() {
        stop();
    }
}
