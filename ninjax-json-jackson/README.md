# ninjax-json-jackson

`Json` renders objects as JSON responses and parses JSON request bodies. It is a thin wrapper around
[Jackson 3](https://github.com/FasterXML/jackson-databind). If you need special settings, use Jackson's
`JsonMapper` yourself.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Maven

```xml
<dependency>
    <groupId>org.r10r</groupId>
    <artifactId>ninjax-json-jackson</artifactId>
    <version>${ninjax.version}</version>
</dependency>
```

Brings in `ninjax-core` and Jackson 3. Jackson 3 lives in the `tools.jackson.*` packages, its annotations
(e.g. `@JsonProperty`) still come from `com.fasterxml.jackson.annotation`.

## Usage

```java
import org.r10r.ninjax.json.Json;
import tools.jackson.core.type.TypeReference;

Json json = new Json();

// Render
Result result = Result.builder()
        .status(Result.SC_200_OK)
        .json(json.json(tasks))
        .build();

// Parse: empty if the body is no valid JSON for the type
Optional<NewTask> newTask = json.getJsonBody(request, new TypeReference<NewTask>() {});
```

A body larger than `ninja.http.maxUploadBytes` is answered with `413`. The full example is in
[Working with JSON](../readme.md#working-with-json).
