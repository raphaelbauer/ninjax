package org.r10r.ninjax.demo.todo;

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
import org.r10r.ninjax.demo.todo.tasks.TaskRepository;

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
