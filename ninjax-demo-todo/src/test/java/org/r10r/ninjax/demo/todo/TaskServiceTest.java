package org.r10r.ninjax.demo.todo;

import static com.google.common.truth.Truth.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.demo.todo.tasks.Task;
import org.r10r.ninjax.demo.todo.tasks.TaskService;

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
