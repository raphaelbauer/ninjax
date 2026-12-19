# ninjax-db-jdbi

`NinjaJdbiImpl` gives you a [JDBI 3](https://jdbi.org/) instance per datasource, to write plain SQL without an ORM.
The SqlObject plugin is installed, so both JDBI's fluent API and `@SqlQuery`/`@SqlUpdate` interfaces work.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Maven

```xml
<dependency>
    <groupId>org.r10r</groupId>
    <artifactId>ninjax-db-jdbi</artifactId>
    <version>${ninjax.version}</version>
</dependency>
```

Brings in [ninjax-db-common](../ninjax-db-common), `jdbi3-core` and `jdbi3-sqlobject`. The connection pools usually
come from [ninjax-db-hikari](../ninjax-db-hikari).

## Usage

```java
import org.r10r.ninjax.db.jdbi.NinjaJdbiImpl;

var ninjaJdbi = new NinjaJdbiImpl(hikariProvider.get());
var taskRepository = new TaskRepository(ninjaJdbi);
```

A repository takes the `NinjaJdbi` interface, so tests can pass their own implementation:

```java
import java.util.List;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.core.mapper.reflect.ConstructorMapper;
import org.r10r.ninjax.db.jdbi.NinjaJdbi;

public class TaskRepository {

    private final Jdbi jdbi;

    public TaskRepository(NinjaJdbi ninjaJdbi) {
        this.jdbi = ninjaJdbi.getJdbi("default"); // the name from application.datasource.default.*
        this.jdbi.registerRowMapper(ConstructorMapper.factory(Task.class));
    }

    public List<Task> findAll() {
        return jdbi.withHandle(handle ->
                handle.createQuery("SELECT id, title FROM tasks").mapTo(Task.class).list());
    }
}
```

More in [Working with relational DBs](../readme.md#working-with-relational-dbs).
