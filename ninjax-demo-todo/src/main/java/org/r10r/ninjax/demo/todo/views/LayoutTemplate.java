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
package org.r10r.ninjax.demo.todo.views;

import java.util.Map;
import org.r10r.ninjax.htmltemplate.NinjaHtmlTemplate;
import org.r10r.ninjax.htmltemplate.NinjaHtmlTemplateTool;

public class LayoutTemplate {

    private final static String TEMPLATE = NinjaHtmlTemplateTool.readResourceFile(LayoutTemplate.class);

    public static NinjaHtmlTemplate render(String title, NinjaHtmlTemplate content) {

        var parameters = Map.of(
                "title", title,
                "content", content
        );
        var templateWithVariables = NinjaHtmlTemplateTool.replacePlaceholders(TEMPLATE, parameters);
        
        var template = new NinjaHtmlTemplate();
        template.appendHtml(templateWithVariables);

        return template;
    }

}
