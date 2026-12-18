package org.r10r.ninjax.demo.todo.tasks.views;

import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.r10r.ninjax.demo.todo.tasks.Task;
import org.r10r.ninjax.htmltemplate.NinjaHtmlTemplate;
import org.r10r.ninjax.htmltemplate.NinjaHtmlTemplateTool;

public class TaskItemTemplate {

    private final static String TEMPLATE = NinjaHtmlTemplateTool.readResourceFile(TaskItemTemplate.class);
    private final static DateTimeFormatter CREATED_AT_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static NinjaHtmlTemplate render(Task task) {

        String completedClass = task.completed() ? "completed" : "";
        String completedText = task.completed() ? "✅ " : "⏳ ";
        // Not LocalDateTime.toString(): it leaves out the seconds when they are zero ("10:15" instead of "10:15:00").
        String createdAtStr = CREATED_AT_FORMAT.format(task.createdAt());
        String completed = task.completed() ? " | ✅ Completed" : "";
        String toggleButtonText = task.completed() ? "↩️ Undo" : "✅ Complete";

        var parameters = Map.of(
                "completedClass", completedClass,
                "completedText", completedText,
                "title", task.title(),
                "createdAtStr", createdAtStr,
                "completed", completed,
                "taskId", task.id().toString(),
                "toggleButtonText", toggleButtonText
        );
        var templateWithVariables = NinjaHtmlTemplateTool.replacePlaceholders(TEMPLATE, parameters);

        var template = new NinjaHtmlTemplate();
        template.appendHtml(templateWithVariables);

        return template;

    }

}
