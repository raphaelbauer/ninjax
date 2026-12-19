# ninjax-test-utils

Helpers for testing NinjaX applications:

- `TestRequestBuilder` builds a `Request` for a controller unit test, no server needed.
- `ResultAssertions` checks a `Result` (a [Google Truth](https://truth.dev/) subject), e.g. `isOk()`,
  `hasRedirectTo("/")`, `hasJsonContent()`.
- `HttpTestClient` sends real HTTP requests to a running application in an integration test. It doesn't follow
  redirects and sends no browser headers.
- `TestRequest` has a few ready-made requests.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Maven

```xml
<dependency>
    <groupId>org.r10r</groupId>
    <artifactId>ninjax-test-utils</artifactId>
    <version>${ninjax.version}</version>
    <scope>test</scope>
</dependency>
```

Brings in `ninjax-core`, JUnit Jupiter (API and params), Google Truth and Jackson 3.

## Usage

```java
import org.r10r.ninjax.test.ResultAssertions;
import org.r10r.ninjax.test.TestRequestBuilder;

@Test
void addTask_redirectsToTheList() {
    // given
    Request request = TestRequestBuilder.create("POST", "/tasks")
            .parameter("title", "Buy milk")
            .build();

    // when
    Result result = controller.addTask(request);

    // then
    ResultAssertions.assertThat(result).hasRedirectTo("/");
}
```

For a route with path parameters set the actual path, too:
`TestRequestBuilder.create("GET", "/tasks/{id}").requestPath("/tasks/42")`.

Integration test against an application started with `ninja.port=0`:

```java
import org.r10r.ninjax.test.HttpTestClient;

HttpTestClient client = HttpTestClient.localhost(server.port());
var response = client.post("/tasks", Map.of("title", "Buy milk"));
assertThat(response.statusCode()).isEqualTo(303);
```

More in [Testing](../readme.md#testing).
