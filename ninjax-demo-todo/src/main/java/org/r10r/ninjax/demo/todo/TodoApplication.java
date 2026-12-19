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
package org.r10r.ninjax.demo.todo;

import org.r10r.ninjax.demo.todo.tasks.TaskService;
import org.r10r.ninjax.demo.todo.tasks.TodoController;
import org.r10r.ninjax.demo.todo.tasks.TaskRepository;
import org.r10r.ninjax.demo.todo.tasks.views.TodoTemplateService;
import java.util.Optional;
import org.r10r.ninjax.core.CrossOriginProtectionFilter;
import org.r10r.ninjax.core.NinjaJavaLogging;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;
import org.r10r.ninjax.core.server.NinjaHttpServer;
import org.r10r.ninjax.core.server.NinjaServer;
import org.r10r.ninjax.db.jdbi.NinjaJdbiImpl;
import org.r10r.ninjax.db.hikari.NinjaDbHikariProvider;
import org.r10r.ninjax.db.flyway.NinjaFlywayMigrator;
import org.r10r.ninjax.db.jdbc.NinjaDatasourcePropertiesExtractor;
import org.r10r.ninjax.jetty.NinjaJetty;
import org.r10r.ninjax.json.Json;

public class TodoApplication {

    public final NinjaServer server;
    private final NinjaDbHikariProvider ninjaDbHikariProvider;

    public TodoApplication(MockableComponents mockableComponents) {
        NinjaJavaLogging.initialize();

        // Ninja properties
        var ninjaProperties = new NinjaProperties();

        // DB configuration
        var ninjaDatasourceConfigProvider = new NinjaDatasourcePropertiesExtractor(ninjaProperties);
        var ninjaFlywayMigrator = new NinjaFlywayMigrator(ninjaDatasourceConfigProvider.get());
        this.ninjaDbHikariProvider = new NinjaDbHikariProvider(ninjaDatasourceConfigProvider.get());
        var ninjaJdbiImpl = new NinjaJdbiImpl(ninjaDbHikariProvider.get());

        // App wiring
        var json = new Json();
        var taskRepository = new TaskRepository(ninjaJdbiImpl);
        var taskService = mockableComponents.taskService.orElseGet(() -> new TaskService(taskRepository));
        var todoTemplateService = new TodoTemplateService();
        var todoController = new TodoController(taskService, todoTemplateService, json);

        var router = new Router();
        // Blocks form posts that other websites make a visitor's browser send (CSRF)
        router.filter(new CrossOriginProtectionFilter());
        router.GET("/").with(todoController::showTasks);
        router.POST("/tasks").with(todoController::addTask);
        router.POST("/tasks/delete").with(todoController::deleteTask);
        router.POST("/tasks/toggle").with(todoController::toggleTaskCompletion);
        router.GET("/tasks.json").with(todoController::getTasksJson);

        // Server startup. Pick the server with the property ninja.server (default: jdk).
        // The constructors return as soon as the server accepts requests.
        var serverName = ninjaProperties.get("ninja.server").orElse("jdk");
        this.server = switch (serverName) {
            case "jdk" -> new NinjaHttpServer(router, ninjaProperties);
            case "jetty" -> new NinjaJetty(router, ninjaProperties);
            default -> throw new IllegalArgumentException(
                    "Unknown ninja.server '" + serverName + "'. Use 'jdk' or 'jetty'.");
        };

        // Ctrl+C / SIGTERM: first the server (it lets running requests finish), then the database pools
        Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().unstarted(this::stop));
    }

    /**
     * Stops the server, then closes the database pools. Calling it again does nothing.
     */
    public void stop() {
        server.stop();
        ninjaDbHikariProvider.close();
    }

    public TodoApplication() {
        this(MockableComponents.nothingMocked());
    }

    public static void main(String[] args) throws InterruptedException {
        new TodoApplication().server.join();
    }


    // For testing only
    public record MockableComponents(Optional<TaskService> taskService) {
        public static MockableComponents nothingMocked() {
            return new MockableComponents(Optional.empty());
        }
    }
}
