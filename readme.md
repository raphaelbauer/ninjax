# NinjaX

[![Java CI with Maven](https://github.com/raphaelbauer/ninjax/actions/workflows/maven.yml/badge.svg)](https://github.com/raphaelbauer/ninjax/actions/workflows/maven.yml)
[![Maven Central](https://img.shields.io/maven-central/v/org.r10r/ninjax-core)](https://central.sonatype.com/artifact/org.r10r/ninjax-core)

This readme describes the current `main` branch. A few features may not be part of the latest release yet.

## About

NinjaX is a full-stack web framework for modern Java 25+.
Rock solid, fast, and super productive.

## Background

### Rails as a Role Model for Web Development
In the second half of the 2000s, Rails took the web development community by storm. Rails made it very simple to ship full-stack web apps. Rails did not work against HTTP, but with it, which resulted in very clear request → do stuff → response cycles.

### Java Web Development Sucked in the 2000s. Hard.
Java back then was… well… different. There was the Servlet API. There was J2EE. There were session beans. Entity beans. Lots of magic in how HTTP mapped to Java code and persistence.  
All of that tried to hide HTTP from the developer, with varying degrees of success.

In hindsight, it was a very academic approach to wrap something into “object-oriented dogmas” that worked much better when used plainly (HTTP). IMHO.

### Ninja Set Out to Combine the Best of Both Worlds in 2010
So we started the Ninja web framework around 2010 - heavily influenced by Rails, but with the ecosystem, IDEs, and language we loved so much: Java. We also added lots of innovations: stateless, scalable apps; SuperDevMode, which made developing in Java as productive as in a scripting language; and many more things.

Ninja rose to some prominence, with a couple of larger companies using it. But when Spring Boot was released, it became the clear path for most Java companies.

### Spring Boot Entering the Arena
Spring Boot offered a lightweight migration from both J2EE (which was almost dead) and Spring-based applications. And today, Spring Boot is the #1 web framework for Java.

### Java Web Development in 2026 Can Be Different. And More Beautiful.
From 2012, when Ninja started, to 2026, an awful lot has happened in Javaland.

Just to name a few:
- EJBs, WAR files, and Enterprise Java are dead.
- Servlets and servlet containers are no longer important. (Okay - people now use something conceptually similar called Kubernetes, but that’s a different story.)
- Null is (almost) dead.
- There’s a big push for immutability and the use of Optional.
- Streams and mapping were introduced and add a nice functional flavor to Java.
- Easy-to-use lambdas make calling functionals syntactically nice - finally.
- Records are an interesting way to get immutable data classes with `hashCode` and `equals` implemented out of the box.
- We got multiline strings. (Okay - we still don’t have template strings.)
- Message bundles (`.properties` files) are read as UTF-8.
- ...and many more things.

At the same time, IDE support is still amazing. Java is more fun to code than ever.

So the big question is: How would a Java web framework look in 2026 - without any baggage from the past, using all the goodies of 2026?

This is what NinjaX is about. And to be frank: it is no longer an experiment, but something based on stable tech and already used in production.

## Philosophy and Guiding North Star

### Goals and Non-Goals for NinjaX
- Be obvious. No annotations or hidden logic (e.g., aspects).
- Prefer immutability wherever possible.
- No nulls. Never use null.
- Minimize dependencies. Use as few libraries and external dependencies as possible (e.g., no Mockito, no matcher library).
- No dependency injection.
- Prefer composition over inheritance (in most cases). It’s generally easier to understand than inheritance.
- No exposure of the Servlet API whatsoever.
- One way to do things (e.g., not routing via files and annotations).
- Trading a bit of boilerplate for clarity (ease of use / debugging) is OK.
  - Validation should be done via an explicit function. No magic validation in controllers.
  - No magic injection into controller functions. All controller methods receive a request and are explicit.
  - No dependency injection. It leads to more boilerplate, but it’s more obvious and enables fast startups.

### Things that are not supported in V1
- Injection priorities won’t be part of NinjaX. If instantiation in the Assembly is done correctly, you don’t need priorities.
- No support for circular dependencies. If you have circular dependencies, you’re doing it wrong.
- A scheduler won’t be part of NinjaX. This can be done separately.
- Freemarker won’t be part of NinjaX—this is replaced by NinjaX Templates.
- HTTPS is not part of NinjaX.
- No exception-based error handling to generate results.
- NinjaX runs on the HttpServer built into the JDK (default) or on Jetty. Supporting more servers is not a goal.


## Getting Started

You'll need just 1 thing to develop with NinjaX:

- JDK (Java Development Kit), version 25 and above

Note: NinjaX is compatible with Java 25 and we'll support future Java versions with long term support.

### Installing Java
NinjaX is using the Java as programming language and the Java Virtual Machine to run your applications. 
You have to make sure that you are running at least Java in version 25.

You can check that by executing the following command:

    java -version

Which prints out the following:

    openjdk version "25.0.1" 2025-10-21

If you are using an older version, please install the latest LTS version from [Adoptium](https://adoptium.net)
or via your package manager (e.g. `apt` or `brew`).

### Create your first application

The quickest way to start is the todo demo in this repository (`ninjax-demo-todo`). It uses a database,
templates, JSON and tests, so it shows all the parts of a NinjaX application. Clone the repository, install
the framework modules once and start the demo:

```bash
git clone https://github.com/raphaelbauer/ninjax.git
cd ninjax
./mvnw install -DskipTests   # once: builds the framework modules and installs them into ~/.m2
cd ninjax-demo-todo
../mvnw ninjax:run           # starts Ninja's SuperDevMode
```

Simply open http://localhost:8081 in your browser. You'll see the NinjaX demo project ready to work on.

The demo uses the Maven wrapper of the repository (`../mvnw`) and the framework modules from `~/.m2`.
After pulling new commits, run `./mvnw install -DskipTests` in the root directory again.
To start your own application, copy the demo or start from scratch as described in
[Use NinjaX in your own project](#use-ninjax-in-your-own-project).

SuperDevMode runs the application in its own JVM and restarts it when `target/` changes. A compile writes many
files, so it waits until nothing changed for a second and then restarts once. Options:

- `-Dninja.restartDelayMillis=2000` - wait longer before restarting (default: 1000)
- `-Dninja.verbose=true` - log the classpath, the full command and every changed file
- `-Dninja.jvmArgs=-Dninja.server=jetty` - pass arguments to the application's JVM
- `-Dninja.mainClass=...` - the class to run (default: `conf.Application`)

> [!NOTE]  
> We think that fast and responsive development cycles are a key success factor for software projects. 
> SuperDevMode is our answer to that challenge. Say goodbye to long and time consuming deployment cycles while developing.
> Make sure that your IDE is compiling changes as you make edits. That way Ninja's SuperDevMode will restart and pick-up all changes.

In Netbeans that feature is called ["compile on save"](https://netbeans.apache.org/tutorial/main/kb/docs/java/javase-intro/).

### Choosing the server

NinjaX runs on the HttpServer built into the JDK (`NinjaHttpServer` in `ninjax-core`) or on Jetty
(`NinjaJetty` in `ninjax-jetty`). The demo in this repository (`ninjax-demo-todo`) supports both and picks one
with the property `ninja.server` (`jdk` is the default):

```bash
cd ninjax-demo-todo
../mvnw exec:java                       # JDK HttpServer on http://localhost:8081
../mvnw exec:java -Dninja.server=jetty  # Jetty on http://localhost:8081
```

The switch is a few lines in `TodoApplication`. In your own application simply create the server you want:
`new NinjaHttpServer(router, ninjaProperties)` or `new NinjaJetty(router, ninjaProperties)`.

Both constructors start the server and return as soon as it accepts requests. The server keeps running (and the
JVM alive) until you stop it or the JVM shuts down (Ctrl+C, SIGTERM). Both servers implement `NinjaServer`:

```java
NinjaServer server = new NinjaHttpServer(router, ninjaProperties);
server.port();  // the port it listens on. With ninja.port=0 the OS picks a free port (handy in tests)
server.join();  // blocks until the server is stopped
server.stop();  // stops it (also via try-with-resources)
```

### Use NinjaX in your own project

NinjaX is released to Maven Central with the group id `org.r10r`. Pick the modules you need, each links to its
own README:

| Module | What it contains |
|---|---|
| [`ninjax-core`](ninjax-core) | Router, request and result, filters, sessions, i18n, static assets and `NinjaHttpServer` (the JDK's HttpServer). No dependencies. |
| [`ninjax-jetty`](ninjax-jetty) | `NinjaJetty`, if you'd rather run on Jetty 12 |
| [`ninjax-json-jackson`](ninjax-json-jackson) | `Json`: render and parse JSON with Jackson 3 |
| [`ninjax-template`](ninjax-template) | NinjaX Templates (`NinjaHtmlTemplate`, `Html`) |
| [`ninjax-db-flyway`](ninjax-db-flyway) | Database migrations with Flyway |
| [`ninjax-db-hikari`](ninjax-db-hikari) | Connection pools with HikariCP |
| [`ninjax-db-jdbi`](ninjax-db-jdbi) | SQL with JDBI 3 |
| [`ninjax-test-utils`](ninjax-test-utils) | `TestRequestBuilder`, `ResultAssertions` and `HttpTestClient` for your tests |
| [`ninjax-maven-plugin`](ninjax-maven-plugin) | `mvn ninjax:run` (SuperDevMode) and `mvn ninjax:generateSecret` |

The database modules bring Flyway, HikariCP and JDBI with them. Add the JDBC driver of your database yourself,
e.g. `com.h2database:h2` or `org.postgresql:postgresql`.

```xml
<properties>
    <ninjax.version>0.7.0</ninjax.version> <!-- or newer, see the Maven Central badge at the top -->
</properties>

<dependencies>
    <dependency>
        <groupId>org.r10r</groupId>
        <artifactId>ninjax-core</artifactId>
        <version>${ninjax.version}</version>
    </dependency>
    <!-- more modules the same way, e.g. ninjax-json-jackson -->
    <dependency>
        <groupId>org.r10r</groupId>
        <artifactId>ninjax-test-utils</artifactId>
        <version>${ninjax.version}</version>
        <scope>test</scope>
    </dependency>
</dependencies>

<build>
    <plugins>
        <plugin>
            <groupId>org.r10r</groupId>
            <artifactId>ninjax-maven-plugin</artifactId>
            <version>${ninjax.version}</version>
            <configuration>
                <mainClass>com.example.Application</mainClass> <!-- the class ninjax:run starts -->
            </configuration>
        </plugin>
    </plugins>
</build>
```

Every application needs a `conf/application.conf` on the classpath, e.g. in `src/main/resources/conf/`.
The session cookie is signed with `application.secret`, so NinjaX doesn't start without one:

```properties
ninja.port=8080
# Generate your own secret with 'mvn ninjax:generateSecret'. Don't commit the secret of your production system.
application.secret=<the secret printed by mvn ninjax:generateSecret>
# Send the session cookie over plain http too. Only for local development, the default is true.
application.session.cookie.secure=false
```

`mvn ninjax:generateSecret` prints a new random secret (32 bytes, Base64-encoded). How to set it in production
without writing it into `application.conf` is described in
[Configuration properties in production](#configuration-properties-in-production).

## Basic concepts

### A Hello World Example

A basic NinjaX application looks like this:

```java
public class Application {
    
    public void main() {
        // Read application properties from file conf/application.conf
        var ninjaProperties = new NinjaProperties();

        // Create router to handle incoming requests
        var router = new Router(); 
        
        // return "Hello World" to a request coming to http://localhost:8080/
        router.GET("/").with(request -> 
            Result.builder()
                .status(Result.SC_200_OK)
                .text("Hello World")
                .build()
        );
        
        // Start the server and handle all incoming requests...
        new NinjaHttpServer(router, ninjaProperties);
    }
}
```

It needs only `ninjax-core` and a `conf/application.conf` with an `application.secret`
(see [Use NinjaX in your own project](#use-ninjax-in-your-own-project)).

### Real Application Layout

The core principles of NinjaX stay the same. For large and small applications alike:
- conf/application.conf contains all configuration as simple key value pairs
- A main application file (e.g. `TodoApplication`) contains all routes and wires together
all application components (services, repositories etc).
- By convention ...Controller classes contain all controller like logic and render the output.
- html of view classes is next to their Java classes that render the output.
- Following a Domain Driven Design e.g. putting anything related to a domain into a package is recommended (see tasks).

In the demo project (with database and one domain) this looks like the following:

```bash
├── pom.xml
└── src
    ├── main
    │   └── java                                                     # Java code, html and config side by side
    │       ├── conf
    │       │   ├── application.conf                                 # Default location for NinjaX configuration
    │       │   └── logging.properties                               # Logging configuration (java.util.logging)
    │       ├── migrations                                           # Flyway database migrations
    │       │   └── default
    │       │       └── V1__Create_tasks_table.sql
    │       └── org
    │           └── r10r
    │               └── ninjax
    │                   └── demo
    │                       └── todo
    │                           ├── TodoApplication.java             # Main bootstrapping class
    │                           ├── tasks                            # Domain tasks
    │                           │   ├── Task.java
    │                           │   ├── TaskRepository.java          # DB repository
    │                           │   ├── TaskService.java
    │                           │   ├── TodoController.java          # Controller - referenced from TodoApplication
    │                           │   └── views                        # All views for this html app
    │                           │       ├── TaskFormTemplate.java
    │                           │       ├── TaskItemTemplate.html
    │                           │       ├── TaskItemTemplate.java
    │                           │       ├── TaskListTemplate.java
    │                           │       └── TodoTemplateService.java
    │                           └── views                            # Enclosing layout for all templates
    │                               ├── LayoutTemplate.html
    │                               └── LayoutTemplate.java
    └── test                                                         # Tests live here
        ├── java
        │   └── org
        │       └── r10r
        │           └── ninjax
        │               └── demo
        │                   └── todo
        │                       ├── TodoApplicationIntegrationTest.java  # Starts the app, sends real HTTP requests
        │                       └── tasks                                # Same package as the code under test
        │                           ├── TaskRepositoryTest.java
        │                           ├── TaskServiceTest.java
        │                           ├── TestDatabase.java                # In-memory H2 database for the tests
        │                           ├── TodoControllerTest.java
        │                           └── views
        │                               └── TaskItemTemplateTest.java
        └── resources                                                # Test config will override normal config
            └── conf
                └── application.conf
```

### Configuration properties

#### Basics

`conf/application.conf` contains the configuration of your application. There's no magic here, just key-value pairs.
Every property can be overridden with a Java system property (`-Dkey=value`). A system property always wins over
the value in `application.conf`. It can also add keys that are not in `application.conf` at all, for example a
new datasource via `-Dapplication.datasource.<name>.url=...`.

#### Session properties

Sessions are stored as signed JWT in the `NINJA_SESSION` cookie. These properties control it:

| Property | Default | Description |
|----------|---------|-------------|
| `application.secret` | (required) | Base64-encoded secret (at least 32 bytes) used to sign the session. |
| `application.session.expire_time_in_seconds` | `2592000` (30 days) | Lifetime of the session in seconds. The signed token expires, not only the cookie in the browser. Each time a controller sends the session again, the lifetime starts over (sliding expiry). |
| `application.session.cookie.secure` | `true` | Only send the session cookie over HTTPS. Set to `false` for local development over plain HTTP. |
| `application.session.cookie.same_site` | `Lax` | SameSite attribute of the session cookie: `Strict`, `Lax` or `None` (case-insensitive). `Lax` stops browsers from sending the session on cross-site POST requests (CSRF). `None` requires `application.session.cookie.secure=true`. |

NinjaX refuses to start if `application.session.cookie.same_site` has an invalid value
or if it is `None` while the cookie is not secure (browsers reject such cookies).

#### Configuration properties in production

In production you usually override a few properties, like the port and the credentials.
NinjaX does not read environment variables itself. Instead, let the shell put them into system properties:

```bash
java -Dninja.port=5000 \
     -Dapplication.secret="${APPLICATION_SECRET:?not set}" \
     -Dapplication.datasource.default.url="${DATABASE_JDBC_URL:?not set}" \
     -Dapplication.datasource.default.username="${DATABASE_USERNAME:?not set}" \
     -Dapplication.datasource.default.password="${DATABASE_PASSWORD:?not set}" \
     -Dapplication.datasource.default.migration.username="${DATABASE_USERNAME:?not set}" \
     -Dapplication.datasource.default.migration.password="${DATABASE_PASSWORD:?not set}" \
     -jar target/app.jar
```

The shell replaces `${APPLICATION_SECRET}` with the value of the environment variable before Java starts,
so NinjaX simply sees `-Dapplication.secret=...`. Your container or hosting platform sets the environment variables.
This keeps secrets out of `application.conf` and out of version control.

Things to keep in mind:

- A shell has to expand the variables. This works in shell scripts, systemd's `ExecStart` and a Dockerfile
  `CMD java ...` (shell form), but not in the exec form `CMD ["java", ...]`. Kubernetes uses `$(VAR)` instead of `${VAR}`.
- `${VAR:?not set}` stops the shell with an error if the variable is missing. A plain `${VAR}` would pass an empty value.
- Quote the arguments, so values with spaces or special characters stay intact.
- The expanded values are visible in the process list (e.g. `ps`) to users on the same machine.

#### HTTP server limits

Both servers protect themselves with a few limits. The defaults are fine for most applications. Jetty uses
all of them except `maxInMemoryBytes` and the two timeouts:

| Property | Default | Meaning |
|---|---|---|
| `ninja.http.maxUploadBytes` | `10485760` (10 MiB) | Max size of a request body. Bigger bodies get a 413. |
| `ninja.http.maxInMemoryBytes` | `10485760` (10 MiB) | Max size of a single multipart text field (form fields are kept in memory). Bigger ones get a 413. Uploaded files always go to temp files. |
| `ninja.http.maxFormFields` | `1000` | Max number of fields in a query string or urlencoded form, and max number of parts (fields and files) in a multipart form. More get a 413 (Jetty: 400 for multipart). Keeps one request from becoming millions of parameters or temp files. |
| `ninja.http.maxConcurrentRequests` | `1000` | Max requests processed at the same time. Every request beyond that gets a 503 right away. Both servers run each request on a virtual thread. |
| `ninja.http.shutdownGraceSeconds` | `5` | When the server stops, running requests get up to this long to finish. An idle server stops right away. |
| `ninja.http.maxRequestTimeSeconds` | `60` | Max time from the first byte of a request until its body is fully read. Stops slow clients (slowloris) from holding connections forever. `0` = no limit. |
| `ninja.http.maxResponseTimeSeconds` | `300` | Max time from the fully read request until the response is fully written. This includes the time your controller needs. Stops clients that never read the response. `0` = no limit. |

Worst case memory for buffered request bodies is roughly `maxConcurrentRequests * maxUploadBytes`.
On a small machine lower one of them.

The two timeouts are enforced by the JDK HTTP server (`com.sun.net.httpserver`) itself. Out of the box it has
no request or response timeout at all. NinjaX maps the properties above to the JDK system properties
`sun.net.httpserver.maxReqTime` and `sun.net.httpserver.maxRspTime`. Keep in mind:

- These are JVM wide settings. They apply to every JDK HTTP server in the same JVM.
- The JDK reads them only once, when the first JDK HTTP server of the JVM is created. NinjaX sets them right
  before it creates its server. If something else in your JVM created a JDK HTTP server earlier, they have no effect.
- If you pass `-Dsun.net.httpserver.maxReqTime=...` or `-Dsun.net.httpserver.maxRspTime=...` yourself, those win.
- Further JDK knobs you can pass via `-D` if needed: `sun.net.httpserver.idleInterval` (idle keep-alive
  connections, default 30s), `jdk.httpserver.maxConnections` (open connections, default unlimited),
  `sun.net.httpserver.maxReqHeaders` (default 200) and `sun.net.httpserver.maxReqHeaderSize` (default 380 KiB).

#### Configuration properties in tests

In tests you can put a file at `src/test/resources/conf/application.conf`. It takes
precedence over the real `application.conf` file.

### HTML templating

NinjaX includes a typesafe, compiled HTML templating system called **NinjaX Templates**. 
It favors Java code over template logic.

Templates are basically Java classes that generate HTML strings. You can compose them easily.

What NinjaX Templates can do:
- Replacing of variables in .html file using {{...}}
- Escaping of unsafe content by default. Use `new Html(...)` to not escape it.

What NinjaX Templates can't do:
- No control logic. You can freely iterate and assemble your templates. But you have to do this
in the Java class that reads the html.

This simplicity allows NinjaX Templates to live without any special compiler support. At the same time
they are really simple and easy to understand.

**Example: one task of the todo list**

`TaskItemTemplate.html`, next to the Java class:

```html
<div class="task">
    <strong>{{completedText}} {{title}}</strong>
</div>
```

`TaskItemTemplate.java`:

```java
public class TaskItemTemplate {

    // Read template string only once
    private final static String TEMPLATE = NinjaHtmlTemplateTool.readResourceFile(TaskItemTemplate.class);

    public static NinjaHtmlTemplate render(Task task) {

        String completedText = task.completed() ? "✅ " : "⏳ ";

        var parameters = Map.of(
                "completedText", completedText,
                "title", task.title()   // typed in by a user: escaped, like every String
        );

        // Replace placeholders {{ ... }} with your parameters
        var templateWithVariables = NinjaHtmlTemplateTool.replacePlaceholders(TEMPLATE, parameters);

        var template = new NinjaHtmlTemplate();
        template.appendHtml(templateWithVariables);

        return template;
    }
}
```

Strings are always escaped, so a title like `<script>...</script>` shows up as text. Wrap a value in
`new Html(...)` only if it is HTML you wrote yourself, e.g. `"icon", new Html("<i class=\"icon-check\"></i>")`.
Never wrap anything a user typed in. A rendered `NinjaHtmlTemplate` can be a parameter, too: it is inserted unescaped,
which is how `LayoutTemplate` wraps the task list in the page.

### Working with JSON

NinjaX has built-in JSON support. You can easily serialize objects to JSON responses.

But in reality that's just a very thin wrapper around the [Jackson 3](https://github.com/FasterXML/jackson-databind) library.
If you need special configuration you can easily use Jackson's `JsonMapper` yourself.

Note: NinjaX uses Jackson 3, which lives in the `tools.jackson.*` packages (e.g. `tools.jackson.core.type.TypeReference`).
Annotations such as `@JsonProperty` still come from `com.fasterxml.jackson.annotation`.


```java
import org.r10r.ninjax.json.Json;
import tools.jackson.core.type.TypeReference;

public class TodoController {

    private final TaskService taskService;
    private final Json json;

    public TodoController(TaskService taskService, Json json) {
        this.taskService = taskService;
        this.json = json;
    }

    // Render: GET /tasks.json
    public Result getTasksJson(Request request) {
        List<Task> tasks = taskService.findAny();

        return Result.builder()
                .status(Result.SC_200_OK)
                .json(json.json(tasks))
                .build();
    }

    // Parse: POST /api/tasks with a body like {"title": "Buy milk"}
    public Result createTaskFromJson(Request request) {
        Optional<NewTask> newTask = json.getJsonBody(request, new TypeReference<NewTask>() {});
        if (newTask.isEmpty()) {
            return Result.badRequest("Invalid JSON");
        }
        taskService.create(new Task(null, newTask.get().title(), "", LocalDateTime.now(), false));
        return Result.builder().status(Result.SC_201_CREATED).build();
    }

    public record NewTask(String title) {}
}
```

`getJsonBody` returns an empty `Optional` if the body is no valid JSON for the type. A body larger than
`ninja.http.maxUploadBytes` is answered with `413` (see [Uploading files](#uploading-files)).

## Advanced topics

### Validation
Validation in NinjaX is explicit. There is no "magic" validation behind annotations. 
You validate data inside your controller methods.

```java
public Result addTask(Request request) {
    String title = request.getParameters().get("title").orElse("");
    
    if (title.trim().isEmpty()) {
        return Result.builder()
                .badRequest()
                .text("Title cannot be empty")
                .build();
    }
    
    // Proceed with logic...
}
```

### Sessions
The session (`NinjaSession`) is stored in the `NINJA_SESSION` cookie as a JWT signed with `application.secret`.
Nothing is kept on the server, so any instance of your application can handle any request.

The session is **signed, not encrypted**. A client can't change it without the signature check failing, but
anyone who has the cookie can read its content. Store ids (e.g. a user id) in the session, never passwords,
tokens or other secrets.

Every session expires after `application.session.expire_time_in_seconds` (default: 30 days). The expiry is
sliding: each `Result.builder().withNinjaSession(...)` gives the session a fresh lifetime, so active users stay
logged in.
Servers may differ by up to 60 seconds in their clocks, which matters if several instances share the sessions.

Keep the session small. The keys `exp`, `iat` and `nbf` are reserved for the cookie's dates. A session too large
for a cookie (about 4 KB, browsers silently drop larger ones) fails with an `IllegalStateException` when it is sent.

```java
public Result login(Request request) {
    // ... check credentials ...
    var session = new NinjaSession().withValue("userId", String.valueOf(user.id()));
    return Result.builder()
            .withNinjaSession(session)
            .redirect("/")
            .build();
}

public Result account(Request request) {
    Optional<String> userId = request.getNinjaSession().flatMap(session -> session.get("userId"));
    // ...
}

public Result logout(Request request) {
    return Result.builder()
            .deleteNinjaSession()
            .redirect("/")
            .build();
}
```

A result without `withNinjaSession(...)` or `deleteNinjaSession()` leaves the session cookie as it is.

### CSRF protection
Browsers send your session cookie with every request to your application, also when a page on another website
makes them send it (cross-site request forgery). The session cookie's default `SameSite=Lax` already stops this for
POST requests from other sites, but not from other subdomains of your site, and not for cookies of your own.
Add the `CrossOriginProtectionFilter` for full protection:

```java
var router = new Router();
router.filter(new CrossOriginProtectionFilter()); // runs for every route
router.POST("/tasks").with(controller::addTask);
```

No tokens in your forms are needed. `GET`, `HEAD` and `OPTIONS` requests always pass, so make sure they never
change anything. `POST`, `PUT`, `PATCH` and `DELETE` requests from a browser pass only if they come from your own
pages: the filter checks the `Sec-Fetch-Site` header of current browsers, and the `Origin` header of older ones.
Requests from other websites get a `403`. Requests with neither header (curl, other servers, tests) pass, because
they don't come from a browser on another website.

If your frontend runs on another origin, trust it with `new CrossOriginProtectionFilter(Set.of("https://app.example.com"))`.
Behind a reverse proxy, older browsers without `Sec-Fetch-Site` only pass if the proxy forwards the original `Host`
header (nginx: `proxy_set_header Host $host;`).

### Uploading files
File uploads are supported via `Request.getFile()` (first file of a field) and `Request.getFiles()` (all files of a field).
Ensure your form uses `enctype="multipart/form-data"`.

```java
public Result uploadFile(Request request) {
    Optional<FileItem> fileItem = request.getFile("profile_picture");
    
    if (fileItem.isPresent()) {
        FileItem file = fileItem.get();
        // Process input stream: file.inputStream()
        // Check content type: file.contentType()
    }
    
    return Result.ok();
}
```

Request bodies are limited to 10 MiB by default, on both the JDK server and Jetty. Larger uploads are
rejected before your controller runs (`413 Payload Too Large`, or `400` from Jetty for chunked multipart
uploads). Other bodies, like JSON, are limited while your controller reads them: reading past the limit throws a
`PayloadTooLargeException`, which the server answers with `413` as well (also when wrapped in an unchecked exception).
Change the limit with `ninja.http.maxUploadBytes`, e.g. `ninja.http.maxUploadBytes=52428800` for 50 MiB.

### Working with relational DBs
NinjaX supports relational databases out of the box using [Flyway](https://github.com/flyway/flyway) for migrations,
[Hikari](https://github.com/brettwooldridge/HikariCP) for connection pooling and JDBI for creating SQL.

NinjaX deliberately does not support JPA right now. [JDBI](https://jdbi.org/) is an excellent alternative to create SQL.
And it does not add any magic that is hard to reason about (as with JPA).

**Setup in `Application.java`:**

```java
// DB configuration
var ninjaDatasourceConfigProvider = new NinjaDatasourcePropertiesExtractor(ninjaProperties);
var ninjaFlywayMigrator = new NinjaFlywayMigrator(ninjaDatasourceConfigProvider.get());
var ninjaDbHikariProvider = new NinjaDbHikariProvider(ninjaDatasourceConfigProvider.get());
var ninjaJdbiImpl = new NinjaJdbiImpl(ninjaDbHikariProvider.get());

// Pass ninjaJdbiImpl to your repositories
var taskRepository = new TaskRepository(ninjaJdbiImpl);

// ... routes, then start the server ...

// Ctrl+C / SIGTERM: stop the server first (it lets running requests finish), then close the pools
Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().unstarted(() -> {
    server.stop();
    ninjaDbHikariProvider.close();
}));
```

`NinjaDbHikariProvider` has no shutdown hook of its own. The JVM runs all shutdown hooks at the same time, so it
would close the pools while the server is still finishing requests. `server.stop()` waits until the server is
stopped, even if its own shutdown hook is already stopping it.

**Repository Example (JDBI):**

```java
public class TaskRepository {
    private final Jdbi jdbi;

    public TaskRepository(NinjaJdbi ninjaJdbi) {
        this.jdbi = ninjaJdbi.getJdbi("default");
        // Map rows to the Task record via its constructor. Columns like created_at match createdAt.
        this.jdbi.registerRowMapper(ConstructorMapper.factory(Task.class));
    }

    public List<Task> findAny() {
        return jdbi.withHandle(handle ->
            handle.createQuery("SELECT id, title, description, created_at, completed FROM tasks")
                  .mapTo(Task.class)
                  .list()
        );
    }
}
```

`"default"` is the datasource name from `application.datasource.default.*` in `application.conf`.

### Internationalization
NinjaX supports I18N via message bundles.

- Message bundles live in the root of the classpath (Java convention), e.g. `messages.properties`, `messages_de.properties`
- Message bundles are UTF-8.
- Define supported languages in `application.conf`: `application.languages=en,de`. The first one is the default.

```java
// In your Application class
var ninjaMessages = new NinjaMessages(ninjaProperties);
// ... pass ninjaMessages to your controllers

// In your controller. messages.properties contains: login.welcome=Welcome, {0}!
var locale = request.getLocale();
var message = ninjaMessages.getMessage("login.welcome", locale, "User");
```

`request.getLocale()` is the language with the highest weight in the request's `Accept-Language` header
(e.g. `de` for `en;q=0.5, de`), or the JVM's default locale if there is none.

### Static assets

The `AssetsController` serves the files in the `assets` folder of the classpath, e.g. `src/main/resources/assets/**`
(or `src/main/java/assets/**` if your pom copies resources from `src/main/java`, like the demo does).
It can be used like any other controller.

Only files inside that folder are served. Paths with `..`, backslashes or NUL characters are answered with `404`.
Versions up to 0.7.0 could be tricked into serving any file of the classpath (e.g. `conf/application.conf` with
`application.secret`) with an encoded backslash (`/assets/..%5Cconf%5Capplication.conf`) on the JDK server. Upgrade,
and generate a new `application.secret` if your application was reachable with such a version.

Browsers cache the files: every response has an `ETag` computed from the content and `Cache-Control: no-cache`. The
browser asks on every use whether the file changed and gets a `304 Not Modified` without body if it didn't. When you
edit a file during development (`exec:java`, `ninjax:run`, IDE), its ETag changes right away. File types the JDK
doesn't know (`.mjs`, `.map`, `.webmanifest`, `.ico`, `.avif`, fonts) get the right `Content-Type` as well.

An example usage can be seen below.

```java
public class Application {
    
    public void main() {
        // Read application properties from file conf/application.conf
        var ninjaProperties = new NinjaProperties();

        // Create router to handle incoming requests
        var router = new Router(); 

        AssetsController assetsController = new AssetsController();

        router.GET("/favicon.ico").with(assetsController::serveStatic);
        router.GET("/assets/{fileName: .*}").with(assetsController::serveStatic);
        
        // Start the server and handle all incoming requests...
        new NinjaHttpServer(router, ninjaProperties);
    }
}
```

### Logging
NinjaX logs via java.util.logging. Call `NinjaJavaLogging.initialize()` at startup to load `conf/logging.properties`.
Libraries that log via SLF4J (Jetty, HikariCP, Flyway, JDBI) can be routed to java.util.logging with the
`org.slf4j:slf4j-jdk14` dependency. Then one file configures all logging, no matter which server you use.
This is what the demo does.

```properties
handlers=java.util.logging.ConsoleHandler

java.util.logging.ConsoleHandler.level=ALL
java.util.logging.ConsoleHandler.formatter=java.util.logging.SimpleFormatter

java.util.logging.SimpleFormatter.format=%1$tF %1$tT %4$s %2$s %5$s%6$s%n

.level=INFO
org.r10r.ninjax.level=FINE
```

If you prefer Logback, replace `slf4j-jdk14` with `logback-classic` (configured via `logback.xml`) and bridge
java.util.logging to it with `jul-to-slf4j`.

### Custom routing
Routing is defined explicitly in code using the `Router` class.

```java
var router = new Router();
router.GET("/").with(controller::index);
router.POST("/users").with(controller::createUser);
router.PUT("/users/{id}").with(controller::replaceUser);
router.PATCH("/users/{id}").with(controller::updateUser);
router.DELETE("/users/{id}").with(controller::deleteUser);

// Path parameters
router.GET("/users/{id}").with(controller::getUser);

// Regex constraints
router.GET("/users/{id: [0-9]+}").with(controller::getUserById);
```

Only the parts in `{...}` are regular expressions. Everything else is matched literally: `/tasks.json` matches
`/tasks.json` only. Up to 0.7.0 the whole path was a regex, so `.` matched any character and a route like
`/files/.*` matched every file. If you relied on that, move the regex into a parameter: `/files/{name: .*}`.

`HEAD` requests are answered by the matching `GET` route: same status and headers, but no body.
Use `router.HEAD(...)` only if a `HEAD` request should do something different.

A request for a path that has routes for other HTTP methods only, e.g. a `GET` to a form that only has a `POST`
route, is answered with `405 Method Not Allowed` and an `Allow` header listing these methods. Paths without any
route get a `404`.

Filters run before the controller. A filter can change the request (`request.toBuilder()...`) or answer right away,
e.g. with a redirect to the login page:

```java
NinjaFilter loginRequired = (request, chain) ->
        request.getNinjaSession().flatMap(session -> session.get("userId")).isPresent()
                ? chain.doFilter(request)
                : Result.redirect("/login");

router.filter(new CrossOriginProtectionFilter());                        // every route, runs first
router.GET("/account").filter(loginRequired).with(controller::account);  // this route only
```

Filters added with `router.filter(...)` run for every route, in the order they were added, before the filters of
the route. Requests without a route (`404`, `405`) don't run filters.

Query and form parameters are read from the request. `getInt` and `getLong` are empty if the parameter is missing
or not a number:

```java
public Result doStuff(Request request) {

    Optional<String> email = request.getParameters().get("email");
    int page = request.getParameters().getInt("page").orElse(1);

    // The IP address of the client. Behind a reverse proxy it is the address of the proxy.
    String clientIp = request.getRemoteAddress();

    return Result.ok();
}
```

`getRemoteAddress()` does not look at `X-Forwarded-For`, because every client can send that header with any
value. If your app runs behind a proxy that sets it, read the header yourself and trust only the part your proxy
added.


### Testing
Controllers are plain functions from `Request` to `Result`, so most tests need no server at all.
`ninjax-test-utils` (scope `test`) contains the helpers used below.

**Controller unit test** with `TestRequestBuilder` and `ResultAssertions`:

```java
class TodoControllerTest {

    // Real service on a fresh in-memory H2 database, no mocks (see TestDatabase in the demo)
    private final TaskService taskService = new TaskService(TestDatabase.taskRepository());
    private final TodoController controller =
            new TodoController(taskService, new TodoTemplateService(), new Json());

    @Test
    void addTask_createsTheTaskAndRedirectsToTheList() {
        // given
        Request request = TestRequestBuilder.create("POST", "/tasks")
                .parameter("title", "Buy milk")
                .build();

        // when
        Result result = controller.addTask(request);

        // then
        ResultAssertions.assertThat(result).hasRedirectTo("/");
        assertThat(taskService.findAny()).hasSize(1);
    }
}
```

`TestRequestBuilder.create(...)` takes the route as registered in the router. For a route with path parameters,
set the actual path too: `TestRequestBuilder.create("GET", "/tasks/{id}").requestPath("/tasks/42")` makes
`request.getPathParameter("id")` return `42`.

**Integration test** with `HttpTestClient`: start the whole application on a free port and send real HTTP requests.

```java
class TodoApplicationIntegrationTest {

    static TodoApplication app;

    @BeforeAll
    static void startApplication() {
        System.setProperty("ninja.port", "0"); // the OS picks a free port
        app = new TodoApplication();           // returns once the server accepts requests
        System.clearProperty("ninja.port");
    }

    @AfterAll
    static void stopApplication() {
        app.stop();
    }

    @Test
    void createTask() throws IOException {
        HttpTestClient client = HttpTestClient.localhost(app.server.port());

        var response = client.post("/tasks", Map.of("title", "Buy milk"));

        assertThat(response.statusCode()).isEqualTo(303); // HttpTestClient doesn't follow redirects
    }
}
```

### Debugging
Since NinjaX is just plain Java, you can debug it like any other Java application.
1. Run `TodoApplication.main()` in Debug mode in your IDE.
2. Set breakpoints in your controllers or services.
3. Enjoy full introspection.

## Deployment

Package your application as one jar that contains all dependencies (a "fat jar") with the
[maven-shade-plugin](https://maven.apache.org/plugins/maven-shade-plugin/). The demo does exactly this:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-shade-plugin</artifactId>
    <version>3.6.2</version>
    <executions>
        <execution>
            <phase>package</phase>
            <goals>
                <goal>shade</goal>
            </goals>
            <configuration>
                <outputFile>${project.build.directory}/app.jar</outputFile>
                <createDependencyReducedPom>false</createDependencyReducedPom>
                <transformers>
                    <!-- Jetty and Flyway find their parts via META-INF/services: merge these files -->
                    <transformer implementation="org.apache.maven.plugins.shade.resource.ServicesResourceTransformer"/>
                    <transformer implementation="org.apache.maven.plugins.shade.resource.ManifestResourceTransformer">
                        <mainClass>com.example.Application</mainClass>
                    </transformer>
                </transformers>
                <filters>
                    <filter>
                        <artifact>*:*</artifact>
                        <excludes>
                            <exclude>module-info.class</exclude>
                            <exclude>META-INF/versions/*/module-info.class</exclude>
                            <exclude>META-INF/*.SF</exclude>
                            <exclude>META-INF/*.DSA</exclude>
                            <exclude>META-INF/*.RSA</exclude>
                        </excludes>
                    </filter>
                </filters>
            </configuration>
        </execution>
    </executions>
</plugin>
```

1. Build the project:
   ```bash
   ./mvnw clean package
   ```
2. Run the generated jar:
   ```bash
   java -jar target/app.jar
   ```

The build warns about a few files that are in more than one jar (licenses, manifests, `conf/logging.properties`).
That is expected: for each name the jar keeps the first file, and your own project comes first. So if your project
has a `conf/logging.properties`, it wins over the default one of `ninjax-core`.

In production, set the port, `application.secret` and the database credentials with system properties as described
in [Configuration properties in production](#configuration-properties-in-production).

## Contributing
### Deployment to Maven Central

    # Make sure gpg is set up properly
    mvn -Prelease release:prepare release:perform
    # => Everything is released automatically and should be available after few minutes globally.

Log in to https://central.sonatype.com/ check releases.

## License

NinjaX is licensed under the [Apache License, Version 2.0](LICENSE). You can use it in open source and commercial
projects for free.
