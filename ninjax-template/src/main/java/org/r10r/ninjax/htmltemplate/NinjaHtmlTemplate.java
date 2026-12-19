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
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Builds HTML piece by piece. Strings are HTML-escaped, so user input is safe to append.
 * Use appendHtml(...) or {@link Html} only for HTML you wrote yourself.
 */
public class NinjaHtmlTemplate {

    private final StringBuilder stringBuilder = new StringBuilder();

    public void append(String string) {
        String toRender = NinjaHtmlTemplate.escapeUnsafe(string);
        stringBuilder.append(toRender);
    }
    
    /**
     * This appends a String without any html escaping (!).
     * Only do this when you created and trust that string. 
     * Never do this for anything that's coming from a user.
     *
     * @param htmlString The string that will be appended. No escaping is performed.
     */
    public void appendHtml(String htmlString) {
        stringBuilder.append(htmlString);
    }
        
    public void append(Object stringOrRawHtml) {
        String toRender = NinjaHtmlTemplateTool.renderRawHtmlOrString(stringOrRawHtml);
        stringBuilder.append(toRender);
    }

    public void append(NinjaHtmlTemplate template) {
        stringBuilder.append(template.toString());
    }

    /**
     * Escapes the five characters with a special meaning in HTML: &amp; &lt; &gt; " and '.
     * The result is safe in element content and in quoted attribute values.
     */
    public static String escapeUnsafe(String unescapedString) {
        StringBuilder escaped = new StringBuilder(unescapedString.length() + 16);
        for (int i = 0; i < unescapedString.length(); i++) {
            char c = unescapedString.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(c);
            }
        }
        return escaped.toString();
    }

    @Override
    public String toString() {
        return stringBuilder.toString();
    }

    /**
     * Writes the HTML as UTF-8. Fits Result.OutputStreamRenderer: {@code .stream(template::writeOut)}
     */
    public void writeOut(OutputStream outputStream) throws IOException {
        outputStream.write(stringBuilder.toString().getBytes(StandardCharsets.UTF_8));
    }

}