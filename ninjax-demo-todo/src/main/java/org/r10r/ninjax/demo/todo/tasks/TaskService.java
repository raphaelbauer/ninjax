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

import java.util.List;

public class TaskService {

    private final TaskRepository taskRepository;

    public TaskService(TaskRepository taskRepository) {
        this.taskRepository = taskRepository;
    }

    public List<Task> findAny() {
        return taskRepository.findAny();
    }

    public Task create(Task task) {
        var id = taskRepository.insert(task.title(), task.description(), task.createdAt(), task.completed());
        return task.withId(id);
    }

    public boolean delete(long id) {
        return taskRepository.deleteById(id) > 0;
    }

    public boolean toggleCompleted(long id) {
        java.util.Optional<Task> task = taskRepository.findById(id);
        if (task.isPresent()) {
            Task currentTask = task.get();
            return taskRepository.updateCompleted(!currentTask.completed(), id) > 0;
        }
        return false;
    }
}
