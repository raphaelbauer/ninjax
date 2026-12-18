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
