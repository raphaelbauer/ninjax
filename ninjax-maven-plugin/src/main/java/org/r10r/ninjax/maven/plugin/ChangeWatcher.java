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

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Watches a directory tree (target/) and reports changes in batches. A compile writes many files in many
 * directories, so the application should restart once afterwards, not once per file or directory.
 */
final class ChangeWatcher implements AutoCloseable {

    private final WatchService watchService;
    private final Duration quietPeriod;
    private final Map<WatchKey, Path> directoryByKey = new HashMap<>();

    /**
     * @param quietPeriod a batch is complete when nothing changed for this long
     */
    ChangeWatcher(Path root, Duration quietPeriod) throws IOException {
        this.watchService = root.getFileSystem().newWatchService();
        this.quietPeriod = quietPeriod;
        registerTree(root);
    }

    /**
     * @return false once every watched directory was deleted (e.g. by mvn clean)
     */
    boolean isWatching() {
        return !directoryByKey.isEmpty();
    }

    /**
     * @return the directories watched right now
     */
    Set<Path> watchedDirectories() {
        return Set.copyOf(directoryByKey.values());
    }

    /**
     * Blocks until something changed and then nothing changed for the quiet period.
     *
     * @return the changed files and directories
     */
    Set<Path> awaitChanges() throws IOException, InterruptedException {
        Set<Path> changes = new LinkedHashSet<>();
        while (changes.isEmpty() && isWatching()) {
            WatchKey key = watchService.take();
            while (key != null) {
                collectChanges(key, changes);
                // more changes of the same batch?
                key = watchService.poll(quietPeriod.toMillis(), TimeUnit.MILLISECONDS);
            }
        }
        return changes;
    }

    private void collectChanges(WatchKey key, Set<Path> changes) throws IOException {
        Path directory = directoryByKey.get(key);
        for (WatchEvent<?> event : key.pollEvents()) {
            if (directory == null) {
                continue;
            }
            if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                changes.add(directory); // events were lost, but something in this directory changed
                continue;
            }
            Path changed = directory.resolve((Path) event.context());
            changes.add(changed);
            if (event.kind() == StandardWatchEventKinds.ENTRY_CREATE
                    && Files.isDirectory(changed, LinkOption.NOFOLLOW_LINKS)) {
                registerTree(changed);
            }
        }
        if (!key.reset()) {
            directoryByKey.remove(key); // the directory was deleted
        }
    }

    private void registerTree(Path root) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                WatchKey key = directory.register(watchService,
                        StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_DELETE,
                        StandardWatchEventKinds.ENTRY_MODIFY);
                directoryByKey.put(key, directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    @Override
    public void close() throws IOException {
        watchService.close();
    }
}
