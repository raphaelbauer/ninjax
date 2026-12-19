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

import static com.google.common.truth.Truth.assertThat;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NinjaHtmlTemplateToolTest {
    
    @Test
    void replacePlaceholders_replacesSinglePlaceholder() {
        String template = "Hello {{name}}!";
        Map<String, String> params = Map.of("name", "World");
        String result = NinjaHtmlTemplateTool.replacePlaceholders(template, params);

        assertThat(result).isEqualTo("Hello World!");
    }
    
    @Test
    void replacePlaceholders_escapes_strings() {
        //given
        String template = "Hello {{name}}!";
        Map<String, String> params = Map.of("name", "<script>alert('x');</script> & \"test\"");
        
        // when
        String result = NinjaHtmlTemplateTool.replacePlaceholders(template, params);

        // then
        assertThat(result).doesNotContain("<");
        assertThat(result).doesNotContain(">");
        assertThat(result).doesNotContain("\"");
        assertThat(result).contains("&lt;script&gt;alert(&#39;x&#39;);&lt;/script&gt; &amp; &quot;test&quot;");

    }
    
    @Test
    void replacePlaceholders_does_not_escape_html_other_NinjaHtmlTemplates() {
        // given
        String intentionalHtml = "<p>intentional html</p>";
        var intentionalHtmlTemplate = new NinjaHtmlTemplate();
        intentionalHtmlTemplate.appendHtml(intentionalHtml);

        // when
        String template = "This should include intentional html: {{intentionalHtml}}";
        Map<String, ?> params = Map.of("intentionalHtml", intentionalHtmlTemplate);
        
        // when
        String result = NinjaHtmlTemplateTool.replacePlaceholders(template, params);

        // then
        assertThat(result).isEqualTo("This should include intentional html: <p>intentional html</p>");
    }
    
    
    @Test
    void replacePlaceholders_does_not_escape_html() {
        //given
        String template = "Hello {{name}}!";
        Map<String, ?> params = Map.of("name", new Html("<script>alert('x');</script> & \"test\""));
        
        // when
        String result = NinjaHtmlTemplateTool.replacePlaceholders(template, params);

        // then
        assertThat(result).isEqualTo("Hello <script>alert('x');</script> & \"test\"!");
    }
  
}