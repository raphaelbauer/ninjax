# Learnings for working on NinjaX

The main project guide is `/CLAUDE.md` at the repo root. This file collects practical learnings.

## Java version policy
- The bytecode target is the latest **LTS** Java (currently 25), set once via `<java.release>` in the root `pom.xml`.
  The readme promises LTS support, so don't jump to non-LTS releases (26, 27) just because they exist.
- Building with a newer local JDK (e.g. 26) is fine, because the compiler uses `<release>`.
- CI (`.github/workflows/maven.yml`) runs on Temurin with the LTS version.

## Upgrading dependencies
- All versions live in the root `pom.xml` (`<properties>` + `dependencyManagement`).
  A few plugin/tooling versions sit in module poms: `ninjax-maven-plugin` (maven-plugin-api/core/annotations,
  maven-plugin-plugin) and the demo pom (`exec-maven-plugin`).
- Look up the latest stable versions straight from Maven Central metadata, e.g.
  `curl -s https://repo.maven.apache.org/maven2/org/jdbi/jdbi3-core/maven-metadata.xml`.
  Filter out alpha/beta/RC/M versions. Sort with `sort -V`.
- **Maven**: the wrapper (`.mvn/wrapper/maven-wrapper.properties`) uses Maven 3.10.x, a GA line maintained next to
  3.9.x. Maven 4 is still RC, so don't use it. Maven 3.10 validates POMs more strictly (duplicate dependencies/plugins
  fail the build) and orders the classpath breadth-first. Fix POM errors instead of using `-Dmaven.resolver.validation=off`.
- **ninjax-maven-plugin** deliberately compiles against the Maven **3.9.x** API (`maven-plugin-api`/`maven-core`,
  latest 3.9.x patch) and declares `requiredMavenVersion` 3.9.6, so users on Maven 3.9 can still run it. Don't bump
  those two to 3.10 together with the wrapper.
- `exec-maven-plugin` 3.7+ needs Maven 3.9+ and runs `exec:java` in a non-daemon thread it waits for (the demo's
  static `main` blocks in `server.join()`).
- Check JDK GA status via `https://api.adoptium.net/v3/info/available_releases`.
- Check the build log afterwards for new deprecation notes and compare the test count with the previous build.
- Verify the release profile without signing: `./mvnw -Prelease -Dgpg.skip -DskipTests package`. It logs many javadoc
  "no comment" warnings for our own public API, which are expected (no dependency causes them).
- Smoke-test the demo on both servers (`mvn exec:java` with `-Dninja.server=jdk|jetty`, then `curl localhost:8081/`).

## Library notes
- **Jackson 3** uses the `tools.jackson.*` packages (`tools.jackson.core:jackson-databind`) and is managed via
  `tools.jackson:jackson-bom`. java.time/Optional support is built in, so no jsr310/jdk8 modules are needed.
  Exceptions are unchecked (`JacksonException`). `JsonNode.asText()` is deprecated, so use `asString()`.
  Annotations still come from `com.fasterxml.jackson.core:jackson-annotations`.
- **JUnit 6** keeps the Jupiter coordinates and packages. It needs a recent surefire (pinned in root `pluginManagement`).
- **Testcontainers 2** renamed modules, e.g. `org.testcontainers:postgresql` became `testcontainers-postgresql`.
- **Flyway 13** logs "H2 2.5.x is newer than the version Flyway has been verified with". It is harmless and the migrations work.
- **Maven plugin**: inject `MavenProject`/`MavenSession` with `@Parameter(defaultValue = "${project}", readonly = true)`,
  not the deprecated `@Component`.
- **JWT**: there is no JWT library. `ninjax-core/.../core/jwt/Jwt` has `sign(claims, key)` and `verify(token, key)`
  (HS256 only, strict JSON parser in `JwtJson`). Date claims (`nbf`, `iat`, `exp`) are handled in
  `NinjaSessionConverter`. Keep the wire format stable (`JwtTest.OLD_IMPLEMENTATION_TOKEN`) or user sessions break.
- Sessions always get an `exp` (default 30 days, sliding). `exp`/`iat`/`nbf` are stripped when a cookie is read and
  are reserved keys in `NinjaSession`. Tokens of 0.7.0 without `exp` expire at `iat` + lifetime; `nbf` has 60 s
  tolerance for clock skew between servers. JWT numbers below 2^31 are parsed as `Integer`: use `Number` in tests.
- `junit:junit:4.x` shows up on the test classpath only transitively via Google Truth. That is expected.

## Building and testing
- `.mvn/maven.config` sets `-T 1C`: modules build in parallel (one thread per CPU core), which halves the build
  time. Compiling takes ~2 s, the rest is tests. A `-T 1` on the command line overrides it (serial build with
  readable logs). The release runs with `-T 1` (`<arguments>` of the maven-release-plugin in the root pom).
  Parallel test JVMs (`-DforkCount=1C`) were tried: not faster on top of `-T 1C`, and timing-sensitive server tests
  (`NinjaHttpServerLifecycleTest`) got flaky under that load.
- To find slow tests, sort the `Time elapsed` of the surefire output. A test class that takes much longer than the
  sum of its tests loses the time in `@BeforeAll`/`@AfterAll` (starting/stopping servers).
- The IDE's Java language server (VS Code / Eclipse JDT) compiles into the same `target/classes` as Maven. After
  switching branches, Maven's incremental build can then run stale or broken class files ("Unresolved compilation
  problem" at runtime). Use `./mvnw clean test` after switching branches, or build in a git worktree outside the
  IDE workspace.
- `git stash` is shared between all worktrees of the repository. Prefer a temporary patch (`git diff > file`) or
  WIP commit when checking that a test fails without a fix.
- Tests that start a real server (`NinjaHttpServer`, `NinjaJetty`) create it with `ninja.port=0`, talk to
  `server.port()` and call `server.stop()` in `@AfterAll`. The constructors return once the server accepts requests,
  so no thread and no port polling is needed. To check that a HEAD response has no body, read the response with a
  raw `Socket`: `java.net.http.HttpClient` hides it.
- Close the test's `HttpClient` before `NinjaJetty.stop()`. Jetty waits up to 1 s for idle keep-alive connections
  when it stops (`AbstractConnector.shutdownIdleTimeout`), so an open client costs a second per server stop. The
  JDK HttpServer does not wait.
- `exec:java` and `ninjax:run` in `ninjax-demo-todo` use the framework modules from `~/.m2`. Run
  `./mvnw install -DskipTests` in the root first, or the demo runs stale snapshots (e.g. a 500 because an old
  `ninjax-template` jar still needs the removed Guava).
- `ChangeWatcherTest` (ninjax-maven-plugin) uses the real file system. The JDK's WatchService on macOS polls every
  ~2 seconds, so each test takes ~2.5 s there (fast on Linux). The tests run concurrently
  (`@Execution(CONCURRENT)`, enabled in the module's `src/test/resources/junit-platform.properties`), so the class
  takes ~2.5 s instead of ~8 s.
- **java.net.http.HttpClient** silently retries a GET once when the server closes the connection without a response.
  Use POST in tests that expect such a failure.

## Code notes
- `Request` is a final class with a hand-written builder, not a record: its public API uses `getX()` getters
  (`getLocale()`, `getFile()`, ...), which a record would turn into `x()` accessors. Null checks live in the constructor only.
- Uploaded files come from a single `FileItemsGetter`; `getFile(name)` is simply the first element of `getFiles(name)`.
- `AssetsController` builds classpath resource names as strings and rejects `..`, `\` and NUL segments. Don't go
  back to `java.nio.file.Path`: on Unix `\` is no separator for `Path`, but the classloader of a directory classpath
  resolves `assets/..\conf` (after `\` -> `/`) to `conf/`, which leaked `application.secret` up to 0.7.0.
- `Request.getRemoteAddress()` comes from `ServerRequest.remoteAddress()`. Jetty's `getRemoteAddr()` puts IPv6
  addresses in brackets, the JDK's `getHostAddress()` does not, so `JettyServerRequest` removes them. The builder
  default is `127.0.0.1`. `X-Forwarded-For` is deliberately not used (any client can send it).
- `CrossOriginProtectionFilter` follows Go's `http.CrossOriginProtection`: `Sec-Fetch-Site` decides if present,
  else `Origin` host vs. `Host` header; neither header passes (not a browser). `java.net.http.HttpClient` may set
  `Origin` and `Sec-Fetch-Site` (only `Host`, `Connection`, ... are restricted), so integration tests can fake a
  browser with it; `HttpTestClient` sends neither header, so its posts pass the filter.
- `Request.Parameters` and `Request.Headers` hold `Map<String, List<String>>` (immutable, deep copied). Jetty's
  `String[]` parameter map is converted in `NinjaJettyHelper.toParameters`.
- `NinjaProperties` has typed getters (`getInt`, `getLong`, `getBoolean`) that fail with the key name on invalid
  values. Use them instead of parsing yourself. Booleans accept only true/false: a typo must not turn security off.
- Tests create properties with `new NinjaProperties(Map.of(...))`. It reads neither `conf/application.conf` nor
  system properties, so no subclass and no `System.setProperty` is needed.
- `Router.Route` is a static nested class with `match(path)`. Tests create one with `new Router.Route(...)`.

## HTTP server notes
- **One pipeline for both servers**: `NinjaRequestHandler` (ninjax-core, `org.r10r.ninjax.core.server`) does routing,
  building the Request, filters/controller, session cookie, default headers, HEAD and error responses. The servers
  only implement `ServerRequest` (`JdkServerRequest`, `JettyServerRequest`) and copy the `ServerResponse` into their
  own response. Put new request/response behavior into the handler, so both servers get it. Test it there with a
  fake `ServerRequest` (see `NinjaRequestHandlerTest`), no server needed.
- JDK server internals are split into package-private classes: `RequestBodyParser` (query + form bodies),
  `MultipartParser`, `CookieHeaders`, `ConcurrencyLimitHandler`. Unit tests drive them with `FakeHttpExchange`.
- `LimitedInputStream` is public because Jetty uses it too: both servers limit bodies without Content-Length (chunked)
  while they are read.
- Server settings (port, limits, timeouts) and their defaults live in one place: `ServerSettings.from(ninjaProperties)`.
- **HEAD**: the JDK `HttpServer` logs a warning and throws on body writes if a HEAD response is sent with a content
  length >= 0, so use `sendResponseHeaders(status, -1)`. Jetty silently drops HEAD body bytes itself.
  Both servers skip the `OutputStreamRenderer` for HEAD.
- Query strings and urlencoded bodies are parsed by `FormParser` (ninjax-core) on both servers, for POST/PUT/PATCH.
  Never use Jetty's `getParameterMap()` for urlencoded bodies: it gets quadratically slower with repeated keys
  (400 KB of `a=1&` took 4.6 s). Jetty still parses multipart itself, its parts are capped by `setMaxFormKeys`.
  DELETE bodies are not parsed into parameters, but stay readable via the request input stream.
- **JDK HttpServer** (`com.sun.net.httpserver`) reads its `sun.net.httpserver.*` settings in a static initializer,
  i.e. once per JVM when the first server is created. Setting them later has no effect (also in tests that share a JVM).
  The JDK default for `maxReqTime`/`maxRspTime` is "no limit". Tests that depend on these settings run in a child JVM
  (see `SlowClientTimeoutCheck` started by `NinjaHttpServerLimitsTest`).

- An IOException after the response started is a client abort (`NinjaRequestHandler.isClientAbort`): logged at
  FINE, no error response. Before, every aborted download logged a SEVERE stack trace.
- `stop()` of both servers waits if another thread (the shutdown hook) is already stopping, so "stop the server,
  then close the pools" is safe. Library components must not register their own shutdown hooks: the JVM runs all
  hooks at the same time. Jetty needs a `GracefulHandler` around the context to let running requests finish.
- Jetty runs requests on virtual threads (`QueuedThreadPool.setVirtualThreadsExecutor`) and applies
  `maxConcurrentRequests` with a semaphore in `NinjaServletFilter`, like `ConcurrencyLimitHandler` on the JDK server.

## Demo application
- There is a single demo module, `ninjax-demo-todo`. `TodoApplication` picks the server with the property
  `ninja.server` (`jdk` = `NinjaHttpServer`, default; `jetty` = `NinjaJetty`), e.g. `mvn exec:java -Dninja.server=jetty`.
  With `ninjax:run` (forks a JVM) the property must reach the forked JVM: `-Dninja.jvmArgs=-Dninja.server=jetty`.
- The server constructors return once the server accepts requests (`NinjaServer`), so `new TodoApplication()` is a
  running app with `server.port()`/`server.stop()`. `TodoApplication.main` is static and blocks in `server.join()`.
  Don't use an instance `main()` there: the launcher would create one app (starting a server) before calling it.
- `TodoApplicationIntegrationTest` starts the app once per server (free port and own H2 database each) and runs every
  test against both via `@ParameterizedTest`. It sets the system properties, creates the app (`NinjaProperties`
  reads them in the constructor) and clears them again.
- Demo controllers don't catch exceptions: the server (`NinjaRequestHandler.errorResponse`) logs them and answers a
  generic 500, so no internals leak. Invalid input (e.g. a non-numeric id) is a 400, not a 500.
  Collaborators like `TodoTemplateService` are created in `TodoApplication` and passed in.
- `mvn package` in the demo also builds `target/app.jar` (maven-shade-plugin, `java -jar`). It is written via
  `<outputFile>`, so it is neither installed nor released: the demo is published to Maven Central with every
  release, and its artifact stays the thin jar. `ServicesResourceTransformer` is required, Jetty and Flyway load
  their parts via `META-INF/services`. The shade warnings about duplicate LICENSE/NOTICE/MANIFEST files and
  `conf/logging.properties` (also shipped by `ninjax-core`) are expected: the project's own jar comes first, so the
  demo's logging config wins. Smoke-test it on both servers after dependency upgrades.
- The README's code snippets are not compiled. When changing them, check them against the real classes (the demo
  is the reference), e.g. by pasting them into a throwaway test in the demo. Or compile them outside the repo:
  `./mvnw -q -pl ninjax-demo-todo -am compile dependency:build-classpath -Dmdep.outputFile=<tmp>/cp.txt
  -Dmdep.includeScope=test`, then `javac -cp "$(cat <tmp>/cp.txt)"` on the snippets (fragments wrapped in a class
  with stub fields).
- Every module has its own short `README.md`: what it is, its Maven dependency (and what it brings in), a small
  example, links into the main `readme.md`. The details live in the main readme, so keep the module READMEs short
  and update them together with it. The main readme's module table links to them.
- Logging: `slf4j-jdk14` routes SLF4J (Jetty, HikariCP, Flyway, JDBI) to java.util.logging, and
  `NinjaJavaLogging.initialize()` loads `conf/logging.properties`. One config for both servers, no Logback.
  Never add `jul-to-slf4j` next to `slf4j-jdk14`, as that creates a logging loop.

## Repository hygiene
- `AGENTS.md` only points to `CLAUDE.md`. Update `CLAUDE.md` (and this file), never a second copy.
- License: Apache 2.0. `LICENSE` is the unchanged text of https://www.apache.org/licenses/LICENSE-2.0.txt, so GitHub
  detects it: don't edit it. The root pom declares the license for Maven Central. Every `.java` file starts with the
  same Apache header ("Copyright (C) the original author or authors.", no year to maintain). Copy it from any
  existing file into new ones.
- Logs and H2 database files (`*.log`, `*.mv.db`) are gitignored. Running the demo creates `tmp_db.mv.db` in the
  working directory. It is not under `target/` on purpose: `ninjax:run` watches `target/` and would restart on
  every database write.
- The demo has no Maven wrapper of its own. Use the root one (`../mvnw` inside `ninjax-demo-todo`).
- No Guava and no Mockito: `ninjax-core` and `ninjax-template` have no runtime dependencies at all.
  Tests use real implementations (in-memory H2) or hand-written test doubles.

