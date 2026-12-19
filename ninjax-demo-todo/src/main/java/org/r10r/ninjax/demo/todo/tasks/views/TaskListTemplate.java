/*
 * Copyright (C) the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.r10r.ninjax.demo.todo.tasks.views;

import org.r10r.ninjax.demo.todo.tasks.Task;
import org.r10r.ninjax.htmltemplate.NinjaHtmlTemplate;

import java.util.List;

public class TaskListTemplate {
    
    public static NinjaHtmlTemplate render(List<Task> tasks) {
        NinjaHtmlTemplate template = new NinjaHtmlTemplate();
        
        template.appendHtml("<h1>📝 Todo List - NinjaX Framework Demo</h1>");
        
        // Add task form
        template.append(TaskFormTemplate.render());
        
        template.appendHtml("<h2>Tasks</h2>");
        
        if (tasks.isEmpty()) {
            template.appendHtml("<p class=\"empty-message\">No tasks yet. Add one above! 🚀</p>");
        } else {
            for (Task task : tasks) {
                template.append(TaskItemTemplate.render(task));
            }
        }
        
        return template;
    }
}