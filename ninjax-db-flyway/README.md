# ninjax-db-flyway

`NinjaFlywayMigrator` migrates your databases with [Flyway](https://github.com/flyway/flyway) when the
application starts.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Maven

```xml
<dependency>
    <groupId>org.r10r</groupId>
    <artifactId>ninjax-db-flyway</artifactId>
    <version>${ninjax.version}</version>
</dependency>
```

Brings in [ninjax-db-common](../ninjax-db-common) and `flyway-core`. `flyway-core` supports H2 and SQLite only.
For other databases add Flyway's module for it, e.g. `org.flywaydb:flyway-database-postgresql` or
`org.flywaydb:flyway-mysql`, in the same version as `flyway-core`. Add the JDBC driver of your database, too.

## Usage

Enable migrations per datasource in `conf/application.conf`:

```properties
application.datasource.default.migration.enabled=true
```

Put the migrations into `src/main/resources/migrations/NAME/`, named like `V1__Create_tasks_table.sql`
(`NAME` is the datasource name, e.g. `migrations/default/`). Then create the migrator before anything uses the
database:

```java
import org.r10r.ninjax.db.flyway.NinjaFlywayMigrator;
import org.r10r.ninjax.db.jdbc.NinjaDatasourcePropertiesExtractor;

var datasources = new NinjaDatasourcePropertiesExtractor(ninjaProperties).get();
new NinjaFlywayMigrator(datasources); // runs all pending migrations in the constructor
```

It uses `migration.username` and `migration.password` if set, migrations often need more rights than the
application. More in [Working with relational DBs](../readme.md#working-with-relational-dbs).
