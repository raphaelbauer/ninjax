# ninjax-maven-plugin

Maven goals for developing NinjaX applications:

- `mvn ninjax:run` (SuperDevMode) runs your application in its own JVM and restarts it whenever `target/`
  changes, e.g. after your IDE compiled a class.
- `mvn ninjax:generateSecret` prints a new random `application.secret` (32 bytes, Base64-encoded).

Needs Maven 3.9.6 or newer.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Maven

```xml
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

## Options of `ninjax:run`

| Property | Default | Meaning |
|---|---|---|
| `ninja.mainClass` | `conf.Application` | The class to run (or `<mainClass>` in the configuration) |
| `ninja.jvmArgs` | none | Arguments for the application's JVM, e.g. `-Dninja.jvmArgs=-Dninja.server=jetty` |
| `ninja.restartDelayMillis` | `1000` | Restart once nothing changed for this long, so a compile that writes many files causes a single restart |
| `ninja.verbose` | `false` | Log the classpath, the full command and every changed file |

Set them on the command line, e.g. `mvn ninjax:run -Dninja.verbose=true`. Let your IDE compile on save, so every
edit restarts the application. More in [Create your first application](../readme.md#create-your-first-application).
