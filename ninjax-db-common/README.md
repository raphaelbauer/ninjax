# ninjax-db-common

The shared part of the database modules: `NinjaDatasourcePropertiesExtractor` reads the datasources from
`conf/application.conf`, and records like `NinjaDatasources` pass them on to
[ninjax-db-flyway](../ninjax-db-flyway), [ninjax-db-hikari](../ninjax-db-hikari) and
[ninjax-db-jdbi](../ninjax-db-jdbi).

You don't need to add this module yourself, every database module brings it in.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Configuration

Each datasource has a name (here `default`), which must not contain dots:

```properties
application.datasource.default.url=jdbc:h2:./tmp_db
application.datasource.default.username=sa
application.datasource.default.password=
# Optional:
application.datasource.default.driver=org.h2.Driver
application.datasource.default.migration.enabled=true
# Credentials for the migrations, default: username and password from above
application.datasource.default.migration.username=sa
application.datasource.default.migration.password=
# Any other key is kept for the other modules, e.g. for HikariCP
application.datasource.default.hikari.maximumPoolSize=10
```

Every `application.datasource.NAME.url` defines a datasource, so one application can use several databases.

## Usage

```java
import org.r10r.ninjax.db.jdbc.NinjaDatasourcePropertiesExtractor;
import org.r10r.ninjax.db.jdbc.NinjaDatasourcesProperties;

NinjaDatasourcesProperties datasources = new NinjaDatasourcePropertiesExtractor(ninjaProperties).get();
```

How all database modules fit together is described in
[Working with relational DBs](../readme.md#working-with-relational-dbs).
