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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

/**
 * Runs the application in its own JVM and restarts it when target/ changes, e.g. after the IDE compiled a class.
 */
@Mojo(name = "run", defaultPhase = LifecyclePhase.NONE, threadSafe = true, requiresDependencyResolution = ResolutionScope.RUNTIME)
public class NinjaRunMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    /**
     * Main class to run.
     */
    @Parameter(defaultValue = "conf.Application", property = "ninja.mainClass")
    private String mainClass;

    /**
     * Directory to watch for changes.
     */
    @Parameter(defaultValue = "${project.build.directory}", readonly = true, required = true)
    private File targetDirectory;

    /**
     * Extra JVM arguments (optional), e.g. -Dninja.jvmArgs=-Dninja.server=jetty
     */
    @Parameter(property = "ninja.jvmArgs")
    private List<String> jvmArgs;

    /**
     * Restart once nothing changed for this many milliseconds, so a compile that writes many files causes a single
     * restart. On macOS the JDK notices file changes only every 2 seconds or so.
     */
    @Parameter(property = "ninja.restartDelayMillis", defaultValue = "1000")
    private long restartDelayMillis;

    /**
     * Log the classpath, the full command and every changed file.
     */
    @Parameter(property = "ninja.verbose", defaultValue = "false")
    private boolean verbose;

    private Process currentProcess;

    @Override
    public void execute() throws MojoExecutionException {
        Path watchedDirectory = targetDirectory.toPath();
        Runtime.getRuntime().addShutdownHook(new Thread(this::stopApplication));
        try {
            Files.createDirectories(watchedDirectory);
            startApplication();

            try (ChangeWatcher watcher = new ChangeWatcher(watchedDirectory, Duration.ofMillis(restartDelayMillis))) {
                getLog().info("Watching for changes: " + watchedDirectory.toAbsolutePath());
                while (true) {
                    Set<Path> changes = watcher.awaitChanges();
                    if (!watcher.isWatching()) {
                        getLog().warn(watchedDirectory + " was deleted (mvn clean?). Stopping.");
                        return;
                    }
                    if (verbose) {
                        changes.forEach(changed -> getLog().info("Changed: " + changed));
                    }
                    getLog().info(changes.size() + " changes under " + watchedDirectory + ", restarting application...");
                    startApplication();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | DependencyResolutionRequiredException e) {
            throw new MojoExecutionException("Could not run " + mainClass, e);
        } finally {
            stopApplication();
        }
    }

    private synchronized void startApplication() throws IOException, DependencyResolutionRequiredException {
        stopApplication();

        String classpath = String.join(File.pathSeparator, project.getRuntimeClasspathElements());

        List<String> command = new ArrayList<>();
        // the java that runs Maven
        command.add(System.getProperty("java.home") + File.separator + "bin" + File.separator + "java");
        if (jvmArgs != null) {
            command.addAll(jvmArgs);
        }
        command.add("-cp");
        command.add(classpath);
        command.add(mainClass);

        if (verbose) {
            getLog().info("Starting application with command: " + command);
        } else {
            getLog().info("Starting application: " + mainClass + " (use -Dninja.verbose=true to see the classpath)");
        }

        currentProcess = new ProcessBuilder(command)
                .directory(project.getBasedir())
                .inheritIO() // the application logs to Maven's console
                .start();
    }

    private synchronized void stopApplication() {
        if (currentProcess == null || !currentProcess.isAlive()) {
            return;
        }
        getLog().info("Stopping running application...");
        currentProcess.destroy();
        try {
            if (!currentProcess.waitFor(5, TimeUnit.SECONDS)) {
                getLog().warn("Application did not exit gracefully, forcing termination.");
                currentProcess.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            currentProcess.destroyForcibly();
        }
    }
}
