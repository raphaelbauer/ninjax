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
package org.r10r.ninjax.demo.todo.tasks;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.demo.todo.tasks.views.TodoTemplateService;
import org.r10r.ninjax.json.Json;
import org.r10r.ninjax.test.ResultAssertions;
import org.r10r.ninjax.test.TestRequest;
import org.r10r.ninjax.test.TestRequestBuilder;

/**
 * Unit tests for TodoController. Uses a real TaskService on an in-memory database.
 */
class TodoControllerTest {

    private TaskService taskService;
    private TodoController controller;

    @BeforeEach
    void setUp() {
        taskService = new TaskService(TestDatabase.taskRepository());
        controller = new TodoController(taskService, new TodoTemplateService(), new Json());
    }

    @Test
    void showTasks_rendersTheTasksAsHtml() throws IOException {
        // given
        taskService.create(new Task(null, "Buy milk", "", LocalDateTime.now(), false));

        // when
        Result result = controller.showTasks(TestRequest.basic());

        // then
        ResultAssertions.assertThat(result).isOk();
        ResultAssertions.assertThat(result).hasHtmlContent();
        assertThat(bodyOf(result)).contains("Buy milk");
    }

    @Test
    void showTasks_whenTheDatabaseFails_throws_soTheServerAnswersWithAGeneric500() {
        // given a database without tables
        controller = new TodoController(new TaskService(TestDatabase.taskRepositoryWithoutTables()),
                new TodoTemplateService(), new Json());

        // when / then
        assertThrows(RuntimeException.class, () -> controller.showTasks(TestRequest.basic()));
    }

    @Test
    void getTasksJson_returnsTheTasksAsJson() throws IOException {
        // given
        taskService.create(new Task(null, "Buy milk", "", LocalDateTime.now(), false));

        // when
        Result result = controller.getTasksJson(TestRequest.basic());

        // then
        ResultAssertions.assertThat(result).isOk();
        ResultAssertions.assertThat(result).hasJsonContent();
        assertThat(bodyOf(result)).contains("\"title\":\"Buy milk\"");
    }

    @Test
    void addTask_createsTheTaskAndRedirectsToTheList() {
        // given
        Request request = post("/tasks").parameter("title", "  Buy milk  ").build();

        // when
        Result result = controller.addTask(request);

        // then
        ResultAssertions.assertThat(result).hasRedirectTo("/");
        assertThat(taskService.findAny()).hasSize(1);
        assertThat(taskService.findAny().get(0).title()).isEqualTo("Buy milk");
    }

    @Test
    void addTask_withoutTitle_isABadRequest() {
        // when
        Result result = controller.addTask(post("/tasks").parameter("title", "   ").build());

        // then
        ResultAssertions.assertThat(result).isBadRequest();
        assertThat(taskService.findAny()).isEmpty();
    }

    @Test
    void deleteTask_deletesTheTaskAndRedirectsToTheList() {
        // given
        Task task = taskService.create(new Task(null, "Buy milk", "", LocalDateTime.now(), false));

        // when
        Result result = controller.deleteTask(post("/tasks/delete").parameter("id", task.id().toString()).build());

        // then
        ResultAssertions.assertThat(result).hasRedirectTo("/");
        assertThat(taskService.findAny()).isEmpty();
    }

    @Test
    void deleteTask_withMissingOrInvalidId_isABadRequest() {
        ResultAssertions.assertThat(controller.deleteTask(post("/tasks/delete").build())).isBadRequest();
        ResultAssertions.assertThat(controller.deleteTask(post("/tasks/delete").parameter("id", "abc").build()))
                .isBadRequest();
    }

    @Test
    void toggleTaskCompletion_marksTheTaskAsCompleted() {
        // given
        Task task = taskService.create(new Task(null, "Buy milk", "", LocalDateTime.now(), false));

        // when
        Result result = controller.toggleTaskCompletion(
                post("/tasks/toggle").parameter("id", task.id().toString()).build());

        // then
        ResultAssertions.assertThat(result).hasRedirectTo("/");
        assertThat(taskService.findAny().get(0).completed()).isTrue();
    }

    @Test
    void toggleTaskCompletion_unknownTask_isNotFound() {
        // when
        Result result = controller.toggleTaskCompletion(post("/tasks/toggle").parameter("id", "999").build());

        // then
        ResultAssertions.assertThat(result).isNotFound();
    }

    @Test
    void toggleTaskCompletion_invalidId_isABadRequest() {
        // when
        Result result = controller.toggleTaskCompletion(post("/tasks/toggle").parameter("id", "1x").build());

        // then
        ResultAssertions.assertThat(result).isBadRequest();
    }

    private static TestRequestBuilder post(String routePath) {
        return TestRequestBuilder.create("POST", routePath);
    }

    private static String bodyOf(Result result) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        result.outputStreamRenderer().orElseThrow().streamTo(body);
        return body.toString(StandardCharsets.UTF_8);
    }
}
