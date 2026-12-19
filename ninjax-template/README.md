# ninjax-template

NinjaX Templates: build HTML in plain Java. Templates are `.html` files next to their Java class with `{{key}}`
placeholders. There is no template language: loops and conditions are Java code. Values are HTML-escaped by
default. It has no dependencies.

Part of [NinjaX](../readme.md), licensed under the [Apache License 2.0](../LICENSE).

## Maven

```xml
<dependency>
    <groupId>org.r10r</groupId>
    <artifactId>ninjax-template</artifactId>
    <version>${ninjax.version}</version>
</dependency>
```

## Usage

`TaskItemTemplate.html` sits in the same package as `TaskItemTemplate.java`: in `src/main/resources`, or right next
to the class in `src/main/java` if your pom copies non-Java files from there (like the
[demo's pom](../ninjax-demo-todo/pom.xml) does):

```html
<div class="task"><strong>{{title}}</strong></div>
```

`TaskItemTemplate.java`:

```java
import java.util.Map;
import org.r10r.ninjax.htmltemplate.NinjaHtmlTemplateTool;

public class TaskItemTemplate {

    private static final String TEMPLATE = NinjaHtmlTemplateTool.readResourceFile(TaskItemTemplate.class);

    public static String render(Task task) {
        // task.title() was typed in by a user: escaped, like every String
        return NinjaHtmlTemplateTool.replacePlaceholders(TEMPLATE, Map.of("title", task.title()));
    }
}
```

The classes:

- `NinjaHtmlTemplateTool` loads the `.html` file of a class and replaces its placeholders.
- `NinjaHtmlTemplate` composes HTML: `append(String)` escapes, `appendHtml(String)` doesn't.
- `Html` marks a placeholder value as trusted HTML, which is inserted unescaped. A `NinjaHtmlTemplate` value is
  inserted unescaped, too. Never use either for anything a user typed in.

Send the result with `Result.builder().status(Result.SC_200_OK).html(html).build()`. More in
[HTML templating](../readme.md#html-templating).
