# NinjaX Todo Demo

A simple task list application demonstrating the NinjaX Java web framework with JDBI, H2 database, and HTML templating.

## Features

- ✅ Add new tasks via HTML form
- ↩️ Mark tasks as completed (and undo it)
- 🗑️ Delete tasks
- 📋 View all tasks in a clean web interface
- 🔗 JSON API endpoint at `/tasks.json`

## Architecture

- **Framework**: NinjaX (modern Java web framework)
- **Database**: H2 file database (`tmp_db.mv.db` in the working directory) with JDBI
- **Migrations**: Flyway database migrations
- **Template**: NinjaX Templates (`ninjax-template`), the HTML files sit next to their Java classes
- **JSON**: Jackson for JSON serialization
- **Server**: JDK built-in HttpServer (default) or Jetty
- **Logging**: java.util.logging, configured in `conf/logging.properties`

## Running the Application

### Using Maven

The demo uses the Maven wrapper of the parent project. Install the framework modules once
from the root directory (`./mvnw install -DskipTests`), then in `ninjax-demo-todo`:

```bash
# Build the project
../mvnw clean package

# Run the application
../mvnw exec:java
```

The application will start on `http://localhost:8081`

### Choosing the server

The demo runs on two servers. `TodoApplication` picks one with the property `ninja.server`:

- `jdk` (default) - `NinjaHttpServer`, based on the HttpServer built into the JDK
- `jetty` - `NinjaJetty`, based on Eclipse Jetty

Set the default in `conf/application.conf` or override it on the command line:

```bash
../mvnw exec:java -Dninja.server=jetty

# With SuperDevMode the property has to be passed to the forked JVM
../mvnw ninjax:run -Dninja.jvmArgs=-Dninja.server=jetty
```

The integration test `TodoApplicationIntegrationTest` runs every test against both servers.

### Packaging

`../mvnw package` also builds `target/app.jar`, a single jar with all dependencies
(via the `maven-shade-plugin`). Start it with plain Java:

```bash
java -jar target/app.jar
java -Dninja.server=jetty -jar target/app.jar
```

### Using the Application

1. Open `http://localhost:8081` in your browser
2. Add tasks using the form at the top
3. Delete tasks using the delete button next to each task
4. Access the JSON API at `http://localhost:8081/tasks.json`

## License

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).
