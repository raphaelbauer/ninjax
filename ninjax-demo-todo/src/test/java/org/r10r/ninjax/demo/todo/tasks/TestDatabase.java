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
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.r10r.ninjax.db.flyway.NinjaFlywayMigrator;
import org.r10r.ninjax.db.hikari.NinjaDbHikariProvider;
import org.r10r.ninjax.db.jdbc.NinjaDatasourceProperties;
import org.r10r.ninjax.db.jdbc.NinjaDatasourcesProperties;
import org.r10r.ninjax.db.jdbi.NinjaJdbi;
import org.r10r.ninjax.db.jdbi.NinjaJdbiImpl;

/**
 * Fresh in-memory H2 databases for tests. Real databases instead of mocks: fast, and the SQL is tested too.
 */
final class TestDatabase {

    private TestDatabase() {
    }

    /**
     * @return a repository on a new, empty database with all migrations applied
     */
    static TaskRepository taskRepository() {
        return new TaskRepository(newDatabase(true));
    }

    /**
     * @return a repository on a new database without any tables, so every query fails
     */
    static TaskRepository taskRepositoryWithoutTables() {
        return new TaskRepository(newDatabase(false));
    }

    private static NinjaJdbi newDatabase(boolean migrate) {
        var datasource = new NinjaDatasourceProperties(
                "default",
                Optional.empty(),
                "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1",
                "sa",
                "",
                migrate ? Optional.of(new NinjaDatasourceProperties.MigrationConfiguration("sa", "")) : Optional.empty(),
                Map.of("hikari.maximumPoolSize", "2"));
        var datasources = new NinjaDatasourcesProperties(List.of(datasource));

        new NinjaFlywayMigrator(datasources);
        return new NinjaJdbiImpl(new NinjaDbHikariProvider(datasources).get());
    }
}
