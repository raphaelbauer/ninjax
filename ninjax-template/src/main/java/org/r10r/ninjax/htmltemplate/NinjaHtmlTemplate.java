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

    public void writeOut(OutputStream outputStream) {
        try {
            outputStream.write(stringBuilder.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ioException) {
            throw new IllegalStateException("Could not find charset for UTF-8. That's totally strange. Stopping.", ioException);
        }
    }

}