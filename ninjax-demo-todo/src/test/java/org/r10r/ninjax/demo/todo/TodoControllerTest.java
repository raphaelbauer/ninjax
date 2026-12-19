package org.r10r.ninjax.demo.todo;

import org.r10r.ninjax.demo.todo.tasks.TaskService;
import org.r10r.ninjax.demo.todo.tasks.Task;
import org.r10r.ninjax.demo.todo.tasks.TodoController;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import static org.r10r.ninjax.test.ResultAssertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.json.Json;
import org.r10r.ninjax.test.TestRequest;

/**
 * Unit tests for TodoController. Uses a real TaskService on an in-memory database.
 */
class TodoControllerTest {

    private TaskService taskService;
    private TodoController controller;

    @BeforeEach
    void setUp() {
        // given
        taskService = new TaskService(TestDatabase.taskRepository());
        controller = new TodoController(taskService, new Json());
    }

    // showTasks endpoint
    @Test
    void showTasks_whenNoTasks_returns200WithEmptyList() {
        // given
        Request request = TestRequest.basic();

        // when
        Result result = controller.showTasks(request);

        // then
        assertThat(result).hasStatus(200);
        assertThat(result).hasHtmlContent();
    }

    @Test
    void showTasks_whenTasksExist_returns200WithHtmlContent() {

        // given
        taskService.create(new Task(null, "title 1", "", LocalDateTime.now(), true));
        taskService.create(new Task(null, "title 2", "", LocalDateTime.now(), false));

        Request request = TestRequest.basic();

        // when
        Result result = controller.showTasks(request);

        // then
        assertThat(result).hasStatus(200);
        assertThat(result).hasHtmlContent();
        assertThat(result).hasContent();
    }

    @Test
    void showTasks_whenServiceFails_doesNotLeakExceptionMessage() throws Exception {
        // given a database without tables: the SQL error message names tables and columns
        controller = new TodoController(new TaskService(TestDatabase.taskRepositoryWithoutTables()), new Json());
        Request request = TestRequest.basic();

        // when
        Result result = controller.showTasks(request);

        // then
        assertThat(result).isInternalServerError();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        result.outputStreamRenderer().orElseThrow().streamTo(body);
        com.google.common.truth.Truth.assertThat(body.toString(StandardCharsets.UTF_8))
                .isEqualTo("Error showing tasks. Please try again later.");
    }
}
