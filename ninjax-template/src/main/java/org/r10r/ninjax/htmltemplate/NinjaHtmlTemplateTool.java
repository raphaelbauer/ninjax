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
package org.r10r.ninjax.htmltemplate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NinjaHtmlTemplateTool {

    // Precompiled regex for performance - used to replace {{yourParameter}} with the parameter in your map
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{(.+?)}}");

    public static String readResourceFile(Class<?> clazz) {
        String resourceName = clazz.getSimpleName() + ".html";
        try (InputStream is = clazz.getResourceAsStream(resourceName)) {
            if (is == null) {
                throw new RuntimeException("Resource not found: " + resourceName);
            }
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }
    
    public static String replacePlaceholders(String templateString, Map<String, ?> params) {

        Matcher matcher = PLACEHOLDER_PATTERN.matcher(templateString);
        StringBuilder sb = new StringBuilder();

        while (matcher.find()) {
            String key = matcher.group(1);
            if (!params.containsKey(key)) {
                throw new IllegalArgumentException("Missing variable for placeholder: " + key);
            }
            Object v = params.get(key);
            if (v == null) {
                throw new IllegalArgumentException("Missing variable for placeholder: " + key);
            }

            String replacement = renderRawHtmlOrString(v);
            
            // Escape $ and \ in replacement to avoid issues
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
    
    static String renderRawHtmlOrString(Object rawHtmlOrString) {
        return switch (rawHtmlOrString) {
            case NinjaHtmlTemplate ninjaHtmlTemplate -> ninjaHtmlTemplate.toString();
            case Html html -> html.rawHtml();
            case String s -> NinjaHtmlTemplate.escapeUnsafe(s);
            default -> NinjaHtmlTemplate.escapeUnsafe(String.valueOf(rawHtmlOrString));
        };

    }

}
