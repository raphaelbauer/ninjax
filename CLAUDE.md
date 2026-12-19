# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

NinjaX is a modern, full-stack Java 25 web framework emphasizing simplicity, performance, and explicitness. Unlike traditional Java frameworks, it deliberately avoids dependency injection containers, annotations for configuration, and "magic" conventions. The framework prioritizes immutability, type safety via records, and manual dependency composition.

**Repository:** https://github.com/raphaelbauer/ninjax
**Version:** see `<version>` in the root `pom.xml`
**Java Version:** 25 (uses modern Java features extensively)

## Build and Test Commands

### Maven Commands
Modules build in parallel: `.mvn/maven.config` sets `-T 1C`. Add `-T 1` for a serial build with readable logs.

```bash
# Full build with all tests
mvn clean install

# Compile all modules
mvn clean compile

# Run all tests
mvn test

# Run specific test class
mvn test -Dtest=ClassName

# Run specific test method
mvn test -Dtest=ClassName#methodName

# Build JARs without running tests
mvn package -DskipTests

# Deploy to Maven Central (requires release profile, serial build)
mvn deploy -Prelease -T 1
```

### Running the Demo Application
```bash
# Build and run the todo demo
cd ninjax-demo-todo
mvn clean package
mvn exec:java                       # runs on the JDK HttpServer (default)
mvn exec:java -Dninja.server=jetty  # runs on Jetty
java -jar target/app.jar            # the fat jar built by maven-shade-plugin during package
```

The demo runs on http://localhost:8081 by default.
The server is picked by the property `ninja.server` (`jdk` or `jetty`) in `TodoApplication`.

### Module-Specific Testing
```bash
# Test specific module
cd ninjax-core && mvn test

# Build specific module (plus the modules it depends on)
mvn package -pl ninjax-core -am
```

## Module Architecture

This is a multi-module Maven project with clear separation of concerns:

### Core Modules
- **ninjax-core** - Framework core (Router, Request, Result, sessions, JWT, the shared server pipeline `NinjaRequestHandler`,
  NinjaHttpServer on the JDK's built-in HttpServer)
- **ninjax-jetty** - Optional Jetty 12 based server (`NinjaJetty`), same Router/Request/Result as the JDK server
- **ninjax-json-jackson** - JSON rendering and parsing with Jackson 3 (`Json`)
- **ninjax-template** - HTML templating (`NinjaHtmlTemplate`, `NinjaHtmlTemplateTool`, `Html`)
- **ninjax-maven-plugin** - Maven tooling (`mvn ninjax:run` with restart on change, `mvn ninjax:generateSecret`)

### Database Modules
- **ninjax-db-common** - Shared datasource configuration and models
- **ninjax-db-hikari** - HikariCP connection pool integration
- **ninjax-db-flyway** - Flyway database migration support
- **ninjax-db-jdbi** - JDBI3 SQL Objects integration

### Testing Modules
- **ninjax-test-utils** - Test utilities (`TestRequest`, `TestRequestBuilder`, `ResultAssertions`, `HttpTestClient`)

### Demo
- **ninjax-demo-todo** - Working todo list application demonstrating framework usage.
  Runs on the JDK HttpServer or on Jetty (`-Dninja.server=jdk|jetty`); its integration test covers both servers.

## Core Architecture Principles

### 1. No Dependency Injection Framework
Dependencies are manually composed in an "Assembly" class (typically the main application class). All dependencies are declared as final fields initialized in declaration order.

**Example:**
```java
public class TodoApplication {
    public final NinjaProperties ninjaProperties = new NinjaProperties();
    final private NinjaDatasourcePropertiesExtractor datasourceExtractor =
        new NinjaDatasourcePropertiesExtractor(ninjaProperties);
    final private NinjaFlywayMigrator migrator =
        new NinjaFlywayMigrator(datasourceExtractor.get());
    public final Router router = new Router();
    public final NinjaServer server = new NinjaHttpServer(router, ninjaProperties); // or NinjaJetty
}
```

### 2. Route-Based Configuration (No Annotations)
Routes are defined programmatically in the Router using a fluent API:

```java
router.GET("/").with(controller::index);
router.POST("/tasks").with(controller::addTask);
router.GET("/user/{id}").with(controller::getUser);
router.GET("/api/{id: [0-9]+}").with(controller::getById); // Path param with regex
router.PUT("/tasks/{id}").with(controller::replaceTask);   // also PATCH, DELETE and HEAD
```

Register all routes before the server starts: `RouteFinder` takes a snapshot of the routes.
`Router.Route.match(rawPath)` returns the raw path parameters, `Request.getPathParameter(name)` decodes them.
A HEAD request without an explicit `router.HEAD(...)` route falls back to the GET route (in `RouteFinder`).
Both servers (`NinjaHttpServer`, `NinjaJetty`) then send status and headers but never invoke the body renderer.

Only the `{...}` parts of a route are regexes. Literal text is quoted (`Pattern.quote`), so `/tasks.json` does not
match `/tasksXjson`. A path that has routes for other methods only is answered with 405 and an `Allow` header
(`RouteFinder.allowedMethods`), a path without any route with 404.

### 3. Immutable Request/Result Pattern
- **Request**: Immutable class (with builder) containing all HTTP request data (method, path, headers, params, body,
  remote address, session, locale). `Request.builder()` has defaults for every field, so tests only set what matters.
- **Result**: Immutable record representing HTTP response (status, content, cookies, session state)
- Controllers are pure functions: `Request → Result`
- The body is written by a `Result.OutputStreamRenderer`, which may throw `IOException`. Don't catch it in a renderer:
  the server aborts the response, so a client never gets a truncated body with status 200.

### 4. Functional Filter Chain
Filters implement `NinjaFilter` interface and form a chain of responsibility. Each filter can inspect the request, modify it, and either continue the chain or short-circuit with a Result.
`router.filter(...)` adds a filter for every route (snapshotted by `NinjaRequestHandler`, runs before the route's own
filters), e.g. `CrossOriginProtectionFilter` (CSRF protection via `Sec-Fetch-Site`/`Origin`, no tokens).

### 5. JWT-Based Sessions
Sessions are stateless JWT tokens stored in cookies. Session data is serialized as JWT claims with HMAC SHA256 signatures. This enables horizontal scaling without session stores. The session is signed, not encrypted: clients can read it, so never store secrets in it.

## Request/Response Flow

Both servers share one pipeline, `NinjaRequestHandler` in `org.r10r.ninjax.core.server`. A server only adapts its
own request type (`ServerRequest`) and writes the computed `ServerResponse`.

```
HTTP Request
    ↓
[NinjaHttpServer / NinjaJetty]
    └─ Wrap the native request as a ServerRequest (JdkServerRequest / JettyServerRequest)
    ↓
[NinjaRequestHandler]  (ninjax-core, same for both servers)
    ├─ RouteFinder: match route by method + path regex (404 if none)
    ├─ Read parameters + files (only for matched routes), session from JWT cookie, locale from Accept-Language
    ├─ Build immutable Request object
    ├─ FilterChain: router filters → route filters → ControllerMethod → Result
    └─ Result → ServerResponse: default headers (nosniff), session cookie, no body for HEAD
    ↓
[NinjaHttpServer / NinjaJetty]
    ├─ Write status, headers and cookies
    └─ Stream body via OutputStreamRenderer
    ↓
HTTP Response
```

Exceptions become `NinjaRequestHandler.errorResponse(...)`: 413 for a `PayloadTooLargeException` (also when wrapped),
500 for everything else.

## Database Integration Pattern

Database setup follows this initialization sequence:

1. **NinjaProperties** - Load `conf/application.conf`
2. **NinjaDatasourcePropertiesExtractor** - Parse datasource configs
3. **NinjaFlywayMigrator** - Run pending database migrations
4. **NinjaDbHikariProvider** - Create HikariCP connection pools
5. **NinjaJdbiImpl** - Wrap pools with JDBI (SqlObject plugin installed)
6. **Repositories** - JDBI fluent API (as in the demo) or SqlObject interfaces with @SqlQuery/@SqlUpdate
7. **Services** - Business logic using repositories

### Database Configuration
Configuration in `conf/application.conf`:
```properties
application.datasource.default.driver=org.h2.Driver
application.datasource.default.url=jdbc:h2:./tmp_db
application.datasource.default.username=sa
application.datasource.default.password=
application.datasource.default.migration.enabled=true
```

Datasource names must not contain dots. `NinjaDbHikariProvider` hands every `application.datasource.NAME.hikari.*`
property to HikariCP, creates the pools once and is `AutoCloseable`.

### JDBI Usage Pattern
The demo's `TaskRepository` uses JDBI's fluent API (`jdbi.withHandle(handle -> handle.createQuery(...))`).
Alternatively define SQL interfaces:
```java
public interface TaskRepositoryInterface {
    @SqlQuery("SELECT id, title, description FROM tasks")
    @RegisterConstructorMapper(Task.class)
    List<Task> findAll();

    @SqlUpdate("INSERT INTO tasks (title) VALUES (:title)")
    @GetGeneratedKeys
    long insert(@BindBean Task task);
}
```

Use via on-demand proxy (recommended - handles connections automatically):
```java
public TaskRepository(NinjaJdbi ninjaJdbi) {
    this.taskRepo = ninjaJdbi.getJdbi("default").onDemand(TaskRepositoryInterface.class);
}
```

### Flyway Migrations
Migrations located at: `src/main/resources/migrations/{datasource_name}/`
Named: `V{version}__{description}.sql` (e.g., `V1__Create_tasks_table.sql`)

## Templating System (ninjax-template)

A minimal, programmatic HTML templating system in `org.r10r.ninjax.htmltemplate`:

1. **NinjaHtmlTemplate** - Builder for composing HTML programmatically
2. **NinjaHtmlTemplateTool** - Placeholder replacement and loading templates from resource files
3. **Html** - Wrapper marking a String as trusted raw HTML

### Usage Patterns

**Pattern 1: Direct Composition**
```java
NinjaHtmlTemplate template = new NinjaHtmlTemplate();
template.appendHtml("<h1>Hello</h1>");   // trusted HTML, not escaped
template.append(userInput);              // escaped
String html = template.toString();
```

**Pattern 2: Resource Files with Placeholders**
```java
String templateHtml = NinjaHtmlTemplateTool.readResourceFile(MyTemplate.class); // Loads MyTemplate.html
Map<String, Object> params = Map.of("title", "Page", "content", new Html(trustedHtml));
String rendered = NinjaHtmlTemplateTool.replacePlaceholders(templateHtml, params);
```

Resource files use `{{key}}` syntax for placeholders and must be next to the Java class.

**XSS Prevention:** Strings are HTML-escaped by default (`append(String)` and placeholder values).
Only `appendHtml(...)`, `Html` and nested `NinjaHtmlTemplate` values are inserted unescaped, so use them
for trusted content only. `NinjaHtmlTemplate.escapeUnsafe(...)` escapes manually.

## Code Style and Conventions

### Modern Java Features
- **Records** for immutable data (Result, NinjaSession, NinjaCookie, etc.)
- **Sealed interfaces** for exhaustive pattern matching (NinjaSessionState)
- **Text blocks** (`"""..."""`) for multi-line strings
- **Optional<T>** instead of null - use extensively
- **Streams** for collection processing

### Naming Conventions
- Packages: `org.r10r.ninjax.*` (lowercase)
- Classes: PascalCase
- Methods: camelCase
- Constants: SCREAMING_SNAKE_CASE
- Variables: camelCase, prefer `final` by default

### Code Structure
- Indentation: 4 spaces
- Line length: ~120 characters
- Brace style: Opening brace on same line
- No unused imports
- Import order: Java stdlib → Third-party → NinjaX
- Every `.java` file starts with the Apache 2.0 license header (copy it from any existing file). See `LICENSE`.

### What to Avoid
- Dependency injection frameworks/containers
- Annotations for configuration (use programmatic routing)
- Null references (use Optional)
- Exception-based control flow (return Result with status codes)
- Mocking frameworks in tests (use manual test doubles or real implementations)

### What to Embrace
- Modern Java features (records, text blocks, sealed types)
- Explicit dependency management via Assembly pattern
- Immutable data structures
- Functional programming patterns
- Route-based configuration
- Constructor-based dependency passing

## Testing

### Framework
- **JUnit 6.1.3** (Jupiter) for test structure
- **Google Truth 1.4.5** for assertions (`assertThat(x).isEqualTo(y)`)
- **Testcontainers 2.0.5** for database testing
- No mocking frameworks - use real implementations or manual test doubles

### Test Structure
Follow Given-When-Then pattern:
```java
@Test
void shouldParseJsonBody() {
    // Given (every Request.builder() field has a default: GET "/", no body, no headers, ...)
    Request request = Request.builder()
        .httpMethod("POST")
        .inputStreamGetter(() -> jsonStream)
        .build();

    // When
    Optional<User> user = json.getJsonBody(request, new TypeReference<User>() {});

    // Then
    assertThat(user.isPresent()).isTrue();
    assertThat(user.get().name()).isEqualTo("Alice");
}
```

### Test Package Structure
Mirror production package structure in `src/test/java`.

## Technology Stack

- **Java**: 25
- **Web Server**: JDK built-in `com.sun.net.httpserver` (ninjax-core) or Eclipse Jetty 12.1.16 ee10 (ninjax-jetty)
- **JSON**: Jackson 3.3.1 (`tools.jackson.*` packages; java.time and Optional support built in)
- **Database**: JDBI 3.55.0, HikariCP 7.1.0, Flyway 13.15.0, H2 2.5.252
- **Sessions**: own minimal HS256 JWT implementation in `org.r10r.ninjax.core.jwt` (`Jwt.sign` / `Jwt.verify`, no JJWT)
- **Logging**: java.util.logging in the framework; the demo routes SLF4J 2.0.20 (Jetty, HikariCP, Flyway, JDBI) to it via `slf4j-jdk14`
- **Testing**: JUnit 6.1.3, Google Truth 1.4.5; Testcontainers 2.0.5 is managed in the root pom. No mocking framework:
  use real implementations (e.g. in-memory H2, see the demo's `TestDatabase`) or hand-written test doubles

## Configuration

Application configuration lives in `conf/application.conf` on the classpath (properties format). The demos keep it in `src/main/java/conf/application.conf`.

**Required Properties:**
- `application.secret` - Secret key for JWT session signing (base64-encoded)

**Optional Properties:**
- `ninja.port` - HTTP server port (default: 8080). `0` lets the OS pick a free port, `server.port()` tells which (for tests)
- `ninja.http.maxUploadBytes` - Max request body size, 413 beyond (default: 10485760)
- `ninja.http.maxInMemoryBytes` - Max size of a multipart text field (kept in memory), 413 beyond. Files always go to temp files (default: 10485760)
- `ninja.http.maxFormFields` - Max fields of a query string or urlencoded form and max parts of a multipart form, 413 beyond (default: 1000)
- `ninja.http.maxConcurrentRequests` - Max requests processed at once, 503 beyond (default: 1000)
- `ninja.http.maxRequestTimeSeconds` - Max time to receive a request incl. body, 0 = no limit (default: 60)
- `ninja.http.maxResponseTimeSeconds` - Max time from received request to written response, 0 = no limit (default: 300)
- `ninja.http.shutdownGraceSeconds` - Time running requests get to finish when the server stops (default: 5)
- `application.session.expire_time_in_seconds` - Session lifetime, sliding: renewed whenever the session is sent again (default: 2592000 = 30 days)
- `application.session.cookie.secure` - Secure flag for session cookie
- `application.session.cookie.same_site` - SameSite attribute for session cookie: Strict|Lax|None, case-insensitive (default: Lax). Invalid values and `None` without `secure=true` fail at startup

The two `ninja.http.*TimeSeconds` timeouts are mapped to the JVM wide `sun.net.httpserver.maxReqTime`/`maxRspTime`
system properties (JDK default: no limit). The JDK reads them once, when the first `HttpServer` of the JVM is created,
so `NinjaHttpServer` sets them right before `HttpServer.create(...)`. Explicit `-Dsun.net.httpserver.*` flags win.

## Key Design Patterns

1. **Builder Pattern** - Request, Result, NinjaCookie use fluent builder APIs
2. **Chain of Responsibility** - FilterChain for middleware processing
3. **Assembly Pattern** - Manual dependency composition in application class
4. **Functional Interface** - ControllerMethod enables lambda-based routing
5. **Record (Java 16+)** - Immutable data structures throughout
6. **Sealed Interface** - NinjaSessionState for compile-time exhaustiveness
7. **Lazy Evaluation** - Functional getters in Request (InputStreamGetter, etc.)

## Performance Characteristics

- Fast startup (no classpath scanning, no DI container)
- Direct Jetty usage (minimal abstraction overhead)
- Efficient connection pooling via HikariCP
- Stateless JWT sessions (horizontal scaling ready)
- Memory-efficient streaming for large responses

## Working with This Codebase

When making changes:
1. Read existing code first to understand patterns
2. Maintain immutability - use records where possible
3. Avoid introducing nulls - use Optional instead
4. Follow explicit dependency composition pattern
5. Add tests using JUnit (Jupiter) and Google Truth
6. Keep it simple - this framework breaks from Java tradition intentionally
