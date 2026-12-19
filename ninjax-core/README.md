# ninjax-core

The core of NinjaX: router, request and result, filters, sessions, configuration, i18n, static assets and
`NinjaHttpServer`, an HTTP server on top of the HttpServer built into the JDK. It has no dependencies.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Maven

```xml
<dependency>
    <groupId>org.r10r</groupId>
    <artifactId>ninjax-core</artifactId>
    <version>${ninjax.version}</version>
</dependency>
```

## Usage

```java
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;
import org.r10r.ninjax.core.server.NinjaHttpServer;

public class Application {

    public static void main(String[] args) {
        var ninjaProperties = new NinjaProperties(); // reads conf/application.conf from the classpath
        var router = new Router();

        router.GET("/").with(request -> Result.ok("Hello World"));

        new NinjaHttpServer(router, ninjaProperties); // returns once the server accepts requests
    }
}
```

The application needs a `conf/application.conf` on the classpath with at least an `application.secret`, see
[Use NinjaX in your own project](../readme.md#use-ninjax-in-your-own-project).

## What's inside

| Package | Contents |
|---|---|
| `org.r10r.ninjax.core` | `Router`, `Request`, `Result`, `NinjaFilter`, `NinjaSession`, `NinjaCookie`, `NinjaMessages` (i18n), `AssetsController`, `CrossOriginProtectionFilter` |
| `org.r10r.ninjax.core.server` | `NinjaHttpServer`, the `NinjaServer` interface and `NinjaRequestHandler`, the request pipeline that [ninjax-jetty](../ninjax-jetty) uses, too |
| `org.r10r.ninjax.core.properties` | `NinjaProperties`: reads `conf/application.conf`, system properties override its values |
| `org.r10r.ninjax.core.jwt` | A minimal HS256 JWT implementation for the session cookie |

## More in the main readme

- [Basic concepts](../readme.md#basic-concepts) and [Configuration properties](../readme.md#configuration-properties)
- [Sessions](../readme.md#sessions), [CSRF protection](../readme.md#csrf-protection),
  [Uploading files](../readme.md#uploading-files)
- [Internationalization](../readme.md#internationalization), [Static assets](../readme.md#static-assets),
  [Logging](../readme.md#logging), [Custom routing](../readme.md#custom-routing)
