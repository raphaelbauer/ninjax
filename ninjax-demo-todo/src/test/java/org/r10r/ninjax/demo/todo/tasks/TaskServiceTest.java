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

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TaskServiceTest {

    private TaskService taskService;

    @BeforeEach
    void setUp() {
        taskService = new TaskService(TestDatabase.taskRepository());
    }

    @Test
    void findAny_whenNoTasks_returnsEmptyList() {
        // given an empty database

        // when
        List<Task> tasks = taskService.findAny();

        // then
        assertThat(tasks).isEmpty();
    }

    @Test
    void create_returnsTaskWithIdAndFindAnyReturnsIt() {
        // given
        Task task = new Task(null, "Buy milk", "", LocalDateTime.now(), false);

        // when
        Task created = taskService.create(task);

        // then
        assertThat(created.id()).isNotNull();
        List<Task> stored = taskService.findAny();
        assertThat(stored.stream().map(Task::id).toList()).containsExactly(created.id());
        assertThat(stored.getFirst().title()).isEqualTo("Buy milk");
    }

    @Test
    void toggleCompleted_flipsTheState() {
        // given
        Task created = taskService.create(new Task(null, "Buy milk", "", LocalDateTime.now(), false));

        // when
        boolean toggled = taskService.toggleCompleted(created.id());

        // then
        assertThat(toggled).isTrue();
        assertThat(taskService.findAny().getFirst().completed()).isTrue();
    }

    @Test
    void toggleCompletedAndDelete_ofUnknownTask_returnFalse() {
        // when / then
        assertThat(taskService.toggleCompleted(4711)).isFalse();
        assertThat(taskService.delete(4711)).isFalse();
    }
}
