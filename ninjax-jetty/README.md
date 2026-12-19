# ninjax-jetty

`NinjaJetty` runs a NinjaX application on Jetty 12 instead of the HttpServer built into the JDK (`NinjaHttpServer`
in [ninjax-core](../ninjax-core)). Both servers use the same request pipeline, so routes, filters, sessions and
configuration work the same on both. Every request runs on a virtual thread.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Maven

```xml
<dependency>
    <groupId>org.r10r</groupId>
    <artifactId>ninjax-jetty</artifactId>
    <version>${ninjax.version}</version>
</dependency>
```

Brings in `ninjax-core` and Jetty 12 (`jetty-server`, `jetty-ee10-servlet`).

## Usage

Create a `NinjaJetty` where you would create a `NinjaHttpServer`:

```java
import org.r10r.ninjax.core.server.NinjaServer;
import org.r10r.ninjax.jetty.NinjaJetty;

NinjaServer server = new NinjaJetty(router, ninjaProperties); // returns once the server accepts requests
```

It reads `ninja.port` and the `ninja.http.*` limits like `NinjaHttpServer`, except `maxInMemoryBytes` and the two
timeouts, see [HTTP server limits](../readme.md#http-server-limits).

The todo demo picks the server at startup with `-Dninja.server=jdk|jetty`, see
[Choosing the server](../readme.md#choosing-the-server).
