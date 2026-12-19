# ninjax-db-hikari

`NinjaDbHikariProvider` creates one [HikariCP](https://github.com/brettwooldridge/HikariCP) connection pool per
configured datasource.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Maven

```xml
<dependency>
    <groupId>org.r10r</groupId>
    <artifactId>ninjax-db-hikari</artifactId>
    <version>${ninjax.version}</version>
</dependency>
```

Brings in [ninjax-db-common](../ninjax-db-common) and HikariCP. Add the JDBC driver of your database yourself,
e.g. `com.h2database:h2` or `org.postgresql:postgresql`.

## Usage

```java
import org.r10r.ninjax.db.hikari.NinjaDbHikariProvider;
import org.r10r.ninjax.db.jdbc.NinjaDatasourcePropertiesExtractor;
import org.r10r.ninjax.db.jdbc.NinjaDatasources;

var datasources = new NinjaDatasourcePropertiesExtractor(ninjaProperties).get();
var hikariProvider = new NinjaDbHikariProvider(datasources); // creates the pools
NinjaDatasources pools = hikariProvider.get();               // pass them on, e.g. to NinjaJdbiImpl
```

Every `hikari.*` property of a datasource goes to HikariCP, e.g.
`application.datasource.default.hikari.maximumPoolSize=10`.

The provider has no shutdown hook of its own. Close it after the server stopped, so running requests keep their
database:

```java
Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().unstarted(() -> {
    server.stop();          // waits for running requests
    hikariProvider.close();
}));
```

More in [Working with relational DBs](../readme.md#working-with-relational-dbs).
