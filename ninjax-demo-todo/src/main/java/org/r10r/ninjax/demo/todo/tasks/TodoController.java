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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.demo.todo.tasks.views.TodoTemplateService;
import org.r10r.ninjax.json.Json;

/**
 * Exceptions (e.g. a database error) are not caught here: the server logs them and answers with a generic 500,
 * so no internals (SQL, table names) reach the client.
 */
public class TodoController {

    private final TaskService taskService;
    private final TodoTemplateService templateService;
    private final Json json;

    public TodoController(TaskService taskService, TodoTemplateService templateService, Json json) {
        this.taskService = taskService;
        this.templateService = templateService;
        this.json = json;
    }

    public Result showTasks(Request request) {
        List<Task> tasks = taskService.findAny();
        return Result.builder()
                .html(templateService.generateTodoPage(tasks))
                .build();
    }

    public Result getTasksJson(Request request) {
        return Result.builder()
                .json(json.json(taskService.findAny()))
                .build();
    }

    public Result addTask(Request request) {
        String title = request.getParameters().get("title").orElse("").trim();
        if (title.isEmpty()) {
            return Result.builder().badRequest().text("Title cannot be empty").build();
        }
        taskService.create(new Task(null, title, "", LocalDateTime.now(), false));
        return Result.redirect("/");
    }

    public Result deleteTask(Request request) {
        Optional<Long> id = taskId(request);
        if (id.isEmpty()) {
            return invalidTaskId();
        }
        // deleting a task that is already gone is fine: it is gone either way
        taskService.delete(id.get());
        return Result.redirect("/");
    }

    public Result toggleTaskCompletion(Request request) {
        Optional<Long> id = taskId(request);
        if (id.isEmpty()) {
            return invalidTaskId();
        }
        if (!taskService.toggleCompleted(id.get())) {
            return Result.builder().notFound().text("Task not found").build();
        }
        return Result.redirect("/");
    }

    /**
     * @return the "id" parameter, or empty if it is missing or not a number
     */
    private static Optional<Long> taskId(Request request) {
        return request.getParameters().getLong("id");
    }

    private static Result invalidTaskId() {
        return Result.builder().badRequest().text("Invalid task id").build();
    }
}
