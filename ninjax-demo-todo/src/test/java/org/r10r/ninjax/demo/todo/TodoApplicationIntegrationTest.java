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

import static com.google.common.truth.Truth.assertThat;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.r10r.ninjax.test.HttpTestClient;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Integration tests for the TodoApplication. Tests the full application stack
 * with real HTTP requests.
 *
 * The application is started twice: once on the JDK HttpServer ("jdk") and once
 * on Jetty ("jetty"). Every test runs against both servers.
 */
class TodoApplicationIntegrationTest {

    private static final Map<String, TodoApplication> APPLICATION_BY_SERVER = new HashMap<>();

    private final ObjectMapper objectMapper = new JsonMapper();

    @BeforeAll
    static void startApplications() {
        startApplication("jdk");
        startApplication("jetty");
    }

    private static void startApplication(String server) {
        // TodoApplication reads its configuration from system properties when it starts.
        // Each server gets its own free port and its own database.
        System.setProperty("ninja.server", server);
        System.setProperty("ninja.port", "0");
        System.setProperty("application.datasource.default.url", "jdbc:h2:./target/test-db-" + UUID.randomUUID());
        try {
            APPLICATION_BY_SERVER.put(server, new TodoApplication());
        } finally {
            System.clearProperty("ninja.server");
            System.clearProperty("ninja.port");
            System.clearProperty("application.datasource.default.url");
        }
    }

    @AfterAll
    static void stopApplications() {
        APPLICATION_BY_SERVER.values().forEach(TodoApplication::stop);
    }

    @BeforeEach
    void clearAllTasks() throws IOException {
        for (String server : APPLICATION_BY_SERVER.keySet()) {
            HttpTestClient client = clientFor(server);
            HttpTestClient.HttpTestResponse response = client.get("/tasks.json");
            if (response.statusCode() == 200) {
                JsonNode tasks = objectMapper.readTree(response.body());
                for (JsonNode task : tasks) {
                    long id = task.get("id").asLong();
                    try {
                        client.post("/tasks/delete", Map.of("id", String.valueOf(id)));
                    } catch (Exception e) {
                        // Ignore errors during cleanup
                    }
                }
            }
        }
    }

    private static HttpTestClient clientFor(String server) {
        return HttpTestClient.localhost(APPLICATION_BY_SERVER.get(server).server.port());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"jdk", "jetty"})
    void fullWorkflow_createReadUpdateDelete(String server) throws IOException {
        // given
        HttpTestClient client = clientFor(server);
        // Database is empty

        // when - Create a task
        HttpTestClient.HttpTestResponse createResponse = client.post("/tasks", Map.of("title", "Buy milk"));

        // then
        assertThat(createResponse.statusCode()).isEqualTo(303);
        assertThat(createResponse.headers().get("Location")).containsExactly("/");

        // when - Get tasks as JSON
        HttpTestClient.HttpTestResponse getResponse = client.get("/tasks.json");

        // then
        assertThat(getResponse.statusCode()).isEqualTo(200);
        JsonNode tasks = objectMapper.readTree(getResponse.body());
        assertThat(tasks.size()).isEqualTo(1);
        assertThat(tasks.get(0).get("title").asString()).isEqualTo("Buy milk");
        assertThat(tasks.get(0).get("completed").asBoolean()).isFalse();

        long taskId = tasks.get(0).get("id").asLong();

        // when - Toggle completion
        HttpTestClient.HttpTestResponse toggleResponse = client.post("/tasks/toggle", Map.of("id", String.valueOf(taskId)));

        // then
        assertThat(toggleResponse.statusCode()).isEqualTo(303);

        // Verify task is completed
        HttpTestClient.HttpTestResponse getAfterToggle = client.get("/tasks.json");
        JsonNode tasksAfterToggle = objectMapper.readTree(getAfterToggle.body());
        assertThat(tasksAfterToggle.get(0).get("completed").asBoolean()).isTrue();

        // when - Delete task
        HttpTestClient.HttpTestResponse deleteResponse = client.post("/tasks/delete", Map.of("id", String.valueOf(taskId)));

        // then
        assertThat(deleteResponse.statusCode()).isEqualTo(303);

        // Verify task is deleted
        HttpTestClient.HttpTestResponse getAfterDelete = client.get("/tasks.json");
        JsonNode tasksAfterDelete = objectMapper.readTree(getAfterDelete.body());
        assertThat(tasksAfterDelete.size()).isEqualTo(0);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"jdk", "jetty"})
    void showTasks_returnsHtmlPage(String server) throws IOException {
        // given
        HttpTestClient client = clientFor(server);
        client.post("/tasks", Map.of("title", "Test Task"));

        // when
        HttpTestClient.HttpTestResponse response = client.get("/");

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("Test Task");
        assertThat(response.body()).contains("html");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"jdk", "jetty"})
    void addTask_createsTaskAndRedirects(String server) throws IOException {
        // given
        HttpTestClient client = clientFor(server);
        // Database is empty

        // when
        HttpTestClient.HttpTestResponse response = client.post("/tasks", Map.of("title", "New Task"));

        // then
        assertThat(response.statusCode()).isEqualTo(303);
        assertThat(response.headers().get("Location")).containsExactly("/");

        // Verify task was created
        HttpTestClient.HttpTestResponse getResponse = client.get("/tasks.json");
        JsonNode tasks = objectMapper.readTree(getResponse.body());
        assertThat(tasks.size()).isEqualTo(1);
        assertThat(tasks.get(0).get("title").asString()).isEqualTo("New Task");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"jdk", "jetty"})
    void getTasksJson_returnsJsonArray(String server) throws IOException {
        // given
        HttpTestClient client = clientFor(server);
        client.post("/tasks", Map.of("title", "Task 1"));
        client.post("/tasks", Map.of("title", "Task 2"));
        client.post("/tasks", Map.of("title", "Task 3"));

        // when
        HttpTestClient.HttpTestResponse response = client.get("/tasks.json");

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode tasks = objectMapper.readTree(response.body());
        assertThat(tasks.size()).isEqualTo(3);

        // Verify order (newest first)
        assertThat(tasks.get(0).get("title").asString()).isEqualTo("Task 3");
        assertThat(tasks.get(1).get("title").asString()).isEqualTo("Task 2");
        assertThat(tasks.get(2).get("title").asString()).isEqualTo("Task 1");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"jdk", "jetty"})
    void toggleTask_changesCompletionStatus(String server) throws IOException {
        // given
        HttpTestClient client = clientFor(server);
        client.post("/tasks", Map.of("title", "Task to toggle"));

        HttpTestClient.HttpTestResponse getResponse = client.get("/tasks.json");
        JsonNode tasks = objectMapper.readTree(getResponse.body());
        long taskId = tasks.get(0).get("id").asLong();
        boolean initialCompleted = tasks.get(0).get("completed").asBoolean();

        // when
        HttpTestClient.HttpTestResponse toggleResponse = client.post("/tasks/toggle", Map.of("id", String.valueOf(taskId)));

        // then
        assertThat(toggleResponse.statusCode()).isEqualTo(303);

        // Verify status changed
        HttpTestClient.HttpTestResponse getAfterToggle = client.get("/tasks.json");
        JsonNode tasksAfterToggle = objectMapper.readTree(getAfterToggle.body());
        boolean afterCompleted = tasksAfterToggle.get(0).get("completed").asBoolean();
        assertThat(afterCompleted).isEqualTo(!initialCompleted);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"jdk", "jetty"})
    void deleteTask_removesTask(String server) throws IOException {
        // given
        HttpTestClient client = clientFor(server);
        client.post("/tasks", Map.of("title", "Task to delete"));
        client.post("/tasks", Map.of("title", "Task to keep"));

        HttpTestClient.HttpTestResponse getResponse = client.get("/tasks.json");
        JsonNode tasks = objectMapper.readTree(getResponse.body());
        assertThat(tasks.size()).isEqualTo(2);

        // Tasks are ordered DESC by created_at, so index 0 is newest ("Task to keep"), index 1 is oldest ("Task to delete")
        long taskIdToDelete = tasks.get(1).get("id").asLong();

        // when
        HttpTestClient.HttpTestResponse deleteResponse = client.post("/tasks/delete", Map.of("id", String.valueOf(taskIdToDelete)));

        // then
        assertThat(deleteResponse.statusCode()).isEqualTo(303);

        // Verify task was deleted
        HttpTestClient.HttpTestResponse getAfterDelete = client.get("/tasks.json");
        JsonNode tasksAfterDelete = objectMapper.readTree(getAfterDelete.body());
        assertThat(tasksAfterDelete.size()).isEqualTo(1);
        assertThat(tasksAfterDelete.get(0).get("title").asString()).isEqualTo("Task to keep");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"jdk", "jetty"})
    void multipleTasksWorkflow(String server) throws IOException {
        // given
        HttpTestClient client = clientFor(server);
        // Create multiple tasks
        client.post("/tasks", Map.of("title", "Task 1"));
        client.post("/tasks", Map.of("title", "Task 2"));
        client.post("/tasks", Map.of("title", "Task 3"));

        // when - Get all tasks
        HttpTestClient.HttpTestResponse getResponse = client.get("/tasks.json");

        // then
        JsonNode tasks = objectMapper.readTree(getResponse.body());
        assertThat(tasks.size()).isEqualTo(3);

        // when - Toggle first and third task
        long task1Id = tasks.get(0).get("id").asLong();
        long task3Id = tasks.get(2).get("id").asLong();
        client.post("/tasks/toggle", Map.of("id", String.valueOf(task1Id)));
        client.post("/tasks/toggle", Map.of("id", String.valueOf(task3Id)));

        // then - Verify completion status
        HttpTestClient.HttpTestResponse getAfterToggle = client.get("/tasks.json");
        JsonNode tasksAfterToggle = objectMapper.readTree(getAfterToggle.body());
        assertThat(tasksAfterToggle.get(0).get("completed").asBoolean()).isTrue();
        assertThat(tasksAfterToggle.get(1).get("completed").asBoolean()).isFalse();
        assertThat(tasksAfterToggle.get(2).get("completed").asBoolean()).isTrue();

        // when - Delete middle task
        long task2Id = tasksAfterToggle.get(1).get("id").asLong();
        client.post("/tasks/delete", Map.of("id", String.valueOf(task2Id)));

        // then - Verify deletion
        HttpTestClient.HttpTestResponse getAfterDelete = client.get("/tasks.json");
        JsonNode tasksAfterDelete = objectMapper.readTree(getAfterDelete.body());
        assertThat(tasksAfterDelete.size()).isEqualTo(2);
        assertThat(tasksAfterDelete.get(0).get("title").asString()).isEqualTo("Task 3");
        assertThat(tasksAfterDelete.get(1).get("title").asString()).isEqualTo("Task 1");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"jdk", "jetty"})
    void formPostFromAnotherWebsite_isBlocked(String server) throws Exception {
        // given: the headers a browser sends when a page on another site submits a form to the app (CSRF)
        HttpRequest request = formPost(server, "title=Hacked")
                .header("Sec-Fetch-Site", "cross-site")
                .header("Origin", "https://evil.example")
                .build();

        // when
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(response.statusCode()).isEqualTo(403);
        JsonNode tasks = objectMapper.readTree(clientFor(server).get("/tasks.json").body());
        assertThat(tasks.size()).isEqualTo(0);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"jdk", "jetty"})
    void formPostFromTheAppItself_works(String server) throws Exception {
        // given: the headers a browser sends for the form on the app's own page
        int port = APPLICATION_BY_SERVER.get(server).server.port();
        HttpRequest request = formPost(server, "title=Buy+milk")
                .header("Sec-Fetch-Site", "same-origin")
                .header("Origin", "http://localhost:" + port)
                .build();

        // when
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(response.statusCode()).isEqualTo(303);
        JsonNode tasks = objectMapper.readTree(clientFor(server).get("/tasks.json").body());
        assertThat(tasks.size()).isEqualTo(1);
    }

    private static HttpRequest.Builder formPost(String server, String formBody) {
        int port = APPLICATION_BY_SERVER.get(server).server.port();
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/tasks"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formBody));
    }
}
