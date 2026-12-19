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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TaskRepositoryTest {

    private TaskRepository taskRepository;

    @BeforeEach
    void setUp() {
        taskRepository = TestDatabase.taskRepository();
    }

    @Test
    void findAny_whenEmpty_returnsNothing() {
        // given an empty database

        // when
        var result = taskRepository.findAny();

        // then
        assertThat(result).isEmpty();
    }

    @Test
    void findAny_withData_returnsAllTasks() {
        // given
        taskRepository.insert("a title 1", "a description", LocalDateTime.now(), true);
        taskRepository.insert("a title 2", "a description", LocalDateTime.now(), true);

        // when
        var result = taskRepository.findAny();

        // then
        assertThat(result).hasSize(2);
    }

    @Test
    void updateCompletedAndDelete_changeTheStoredTask() {
        // given
        long id = taskRepository.insert("a title", "", LocalDateTime.now(), false);

        // when
        taskRepository.updateCompleted(true, id);

        // then
        assertThat(taskRepository.findById(id).orElseThrow().completed()).isTrue();
        assertThat(taskRepository.deleteById(id)).isEqualTo(1);
        assertThat(taskRepository.findById(id)).isEmpty();
    }
}
