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

import static com.google.common.truth.Truth.assertThat;

import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * A client that closes the connection while the response is written is no server error.
 */
class NinjaHttpServerClientAbortTest {

    private final Logger serverLogger = Logger.getLogger(NinjaHttpServer.class.getName());
    private final Logger requestHandlerLogger = Logger.getLogger(NinjaRequestHandler.class.getName());
    private final List<LogRecord> logRecords = new CopyOnWriteArrayList<>();
    private final Handler recordingHandler = new Handler() {
        @Override
        public void publish(LogRecord logRecord) {
            logRecords.add(logRecord);
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    };
    private Level originalServerLogLevel;

    @BeforeEach
    void recordLogs() {
        originalServerLogLevel = serverLogger.getLevel();
        serverLogger.setLevel(Level.FINE);
        serverLogger.addHandler(recordingHandler);
        requestHandlerLogger.addHandler(recordingHandler);
    }

    @AfterEach
    void stopRecordingLogs() {
        serverLogger.removeHandler(recordingHandler);
        requestHandlerLogger.removeHandler(recordingHandler);
        serverLogger.setLevel(originalServerLogLevel);
    }

    @Test
    void clientClosingTheConnectionDuringTheBody_isLoggedAtFine_notAsSevereError() throws Exception {
        // given a response far bigger than the socket buffers
        CountDownLatch rendererFailed = new CountDownLatch(1);
        Router router = new Router();
        router.GET("/big").with(request -> Result.builder().stream(out -> {
            try {
                byte[] chunk = new byte[64 * 1024];
                for (int i = 0; i < 10_000; i++) {
                    out.write(chunk);
                }
            } finally {
                rendererFailed.countDown();
            }
        }).build());

        try (NinjaServer server = new NinjaHttpServer(router, new NinjaProperties(Map.of(
                "ninja.port", "0",
                "application.secret", "RHwx0fWz73AlJx1fulfkrYKL5Yo7t8F1H8xUajByE28=")))) {

            // when the client reads the start of the response and closes the connection
            try (Socket socket = new Socket("localhost", server.port())) {
                socket.getOutputStream().write(
                        "GET /big HTTP/1.1\r\nHost: localhost\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                socket.getInputStream().readNBytes(1000);
            }

            // then
            assertThat(rendererFailed.await(10, TimeUnit.SECONDS)).isTrue();
            awaitLogRecord("client closed the connection");
            assertThat(logRecords.stream().map(LogRecord::getLevel).toList()).doesNotContain(Level.SEVERE);
        }
    }

    private void awaitLogRecord(String messagePart) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            if (logRecords.stream().anyMatch(r -> r.getMessage() != null && r.getMessage().contains(messagePart))) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("No log record containing '" + messagePart + "' in " + logRecords.stream()
                .map(r -> r.getLevel() + " " + r.getMessage()).toList());
    }
}
