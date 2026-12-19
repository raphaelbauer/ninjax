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
package org.r10r.ninjax.maven.plugin;

import static com.google.common.truth.Truth.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

/**
 * Uses the real file system. On macOS the JDK polls for changes every 2 seconds, so each test takes a few seconds
 * there. The tests run at the same time (each has its own temp directory), so the class takes only as long as one.
 * Parallel execution is enabled in src/test/resources/junit-platform.properties.
 */
@Timeout(60)
@Execution(ExecutionMode.CONCURRENT)
class ChangeWatcherTest {

    @TempDir
    Path target;

    @Test
    void awaitChanges_returnsChangesInSeveralDirectoriesAsOneBatch() throws Exception {
        // given
        Files.createDirectories(target.resolve("classes/a"));
        Files.createDirectories(target.resolve("classes/b"));
        try (ChangeWatcher watcher = new ChangeWatcher(target, Duration.ofMillis(500))) {

            // when a compile writes files into several directories
            Files.writeString(target.resolve("classes/a/One.class"), "1");
            Files.writeString(target.resolve("classes/b/Two.class"), "2");
            Files.writeString(target.resolve("classes/a/Three.class"), "3");
            Set<Path> changes = watcher.awaitChanges();

            // then
            assertThat(changes).containsAtLeast(
                    target.resolve("classes/a/One.class"),
                    target.resolve("classes/b/Two.class"),
                    target.resolve("classes/a/Three.class"));
            assertThat(watcher.isWatching()).isTrue();
        }
    }

    @Test
    void awaitChanges_startsWatchingNewDirectories() throws Exception {
        try (ChangeWatcher watcher = new ChangeWatcher(target, Duration.ofMillis(500))) {
            // when a compile creates a new package directory
            Files.createDirectories(target.resolve("classes/newpackage"));
            Set<Path> changes = watcher.awaitChanges();

            // then
            assertThat(changes).contains(target.resolve("classes"));
            assertThat(watcher.watchedDirectories()).containsAtLeast(
                    target, target.resolve("classes"), target.resolve("classes/newpackage"));
        }
    }

    @Test
    void isWatching_isFalseOnceTheWatchedDirectoryIsDeleted() throws Exception {
        // given
        Path watched = Files.createDirectories(target.resolve("watched"));
        try (ChangeWatcher watcher = new ChangeWatcher(watched, Duration.ofMillis(500))) {

            // when
            Files.delete(watched);
            watcher.awaitChanges();

            // then
            assertThat(watcher.isWatching()).isFalse();
        }
    }
}
