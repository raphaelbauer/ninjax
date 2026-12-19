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

import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.core.mapper.reflect.ConstructorMapper;
import org.r10r.ninjax.db.jdbi.NinjaJdbi;

public class TaskRepository {

    private final Jdbi jdbi;

    public TaskRepository(NinjaJdbi ninjaJdbi) {
        this.jdbi = ninjaJdbi.getJdbi("default");

        this.jdbi.registerRowMapper(ConstructorMapper.factory(Task.class));
    }

    public List<Task> findAny() {
        return jdbi.withHandle(handle ->
            handle.createQuery("SELECT id, title, description, created_at, completed FROM tasks ORDER BY created_at DESC")
                  .mapTo(Task.class)
                  .list()
        );
    }

    public Optional<Task> findById(long id) {
        return jdbi.withHandle(handle ->
            handle.createQuery("SELECT id, title, description, created_at, completed FROM tasks WHERE id = :id")
                  .bind("id", id)
                  .mapTo(Task.class)
                  .findFirst()
        );
    }

    public long insert(String title, String description, LocalDateTime createdAt, boolean completed) {
        return jdbi.withHandle(handle ->
            handle.createUpdate(
                    "INSERT INTO tasks (title, description, created_at, completed) " +
                    "VALUES (:title, :description, :createdAt, :completed)")
                  .bind("title", title)
                  .bind("description", description)
                  .bind("createdAt", createdAt)
                  .bind("completed", completed)
                  .executeAndReturnGeneratedKeys("id")
                  .mapTo(Long.class)
                  .one()
        );
    }

    public int deleteById(long id) {
        return jdbi.withHandle(handle ->
            handle.createUpdate("DELETE FROM tasks WHERE id = :id")
                  .bind("id", id)
                  .execute()
        );
    }

    public int updateCompleted(boolean completed, long id) {
        return jdbi.withHandle(handle ->
            handle.createUpdate("UPDATE tasks SET completed = :completed WHERE id = :id")
                  .bind("completed", completed)
                  .bind("id", id)
                  .execute()
        );
    }
}