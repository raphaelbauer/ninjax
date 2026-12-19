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
package org.r10r.ninjax.demo.todo.tasks.views;

import static com.google.common.truth.Truth.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.demo.todo.tasks.Task;

class TaskItemTemplateTest {

    @Test
    void rendersCreationTimeWithZeroSeconds() {
        // given a task created at exactly 10:15:00 (LocalDateTime.toString() gives "2026-12-18T10:15")
        Task task = new Task(1L, "Buy milk", "", LocalDateTime.of(2026, 12, 18, 10, 15), false);

        // when
        String html = TaskItemTemplate.render(task).toString();

        // then
        assertThat(html).contains("2026-12-18 10:15:00");
    }

    @Test
    void escapesTheTitle() {
        // given
        Task task = new Task(1L, "<script>alert(1)</script>", "", LocalDateTime.of(2026, 12, 18, 10, 15, 30), false);

        // when
        String html = TaskItemTemplate.render(task).toString();

        // then
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(html).doesNotContain("<script>");
    }
}
