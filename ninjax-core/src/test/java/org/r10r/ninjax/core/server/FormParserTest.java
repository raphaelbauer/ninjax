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
package org.r10r.ninjax.core.server;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.PayloadTooLargeException;

class FormParserTest {

    @Test
    void parseUrlEncoded_decodesNamesAndValues_andKeepsRepeatedNames() throws Exception {
        // given
        Map<String, List<String>> parameters = new LinkedHashMap<>();

        // when
        FormParser.parseUrlEncoded("name=J%C3%BCrgen+M&tag=a&tag=b&flag&&empty=", StandardCharsets.UTF_8,
                parameters, 100);

        // then
        assertThat(parameters).containsExactly(
                "name", List.of("Jürgen M"),
                "tag", List.of("a", "b"),
                "flag", List.of(""),
                "empty", List.of("")).inOrder();
    }

    @Test
    void parseUrlEncoded_invalidPercentEncoding_isPassedOnAsItIs() throws Exception {
        // given
        Map<String, List<String>> parameters = new LinkedHashMap<>();

        // when
        FormParser.parseUrlEncoded("discount=100%", StandardCharsets.UTF_8, parameters, 100);

        // then
        assertThat(parameters).containsExactly("discount", List.of("100%"));
    }

    @Test
    void parseUrlEncoded_blankInput_addsNothing() throws Exception {
        // given
        Map<String, List<String>> parameters = new LinkedHashMap<>();

        // when
        FormParser.parseUrlEncoded("  ", StandardCharsets.UTF_8, parameters, 100);

        // then
        assertThat(parameters).isEmpty();
    }

    @Test
    void parseUrlEncoded_emptyPairsDoNotCountAsFields() throws Exception {
        // given
        Map<String, List<String>> parameters = new LinkedHashMap<>();

        // when
        FormParser.parseUrlEncoded("&&a=1&&b=2&&", StandardCharsets.UTF_8, parameters, 2);

        // then
        assertThat(parameters.keySet()).containsExactly("a", "b");
    }

    @Test
    void parseUrlEncoded_moreFieldsThanAllowed_throwsPayloadTooLarge() {
        // given
        Map<String, List<String>> parameters = new LinkedHashMap<>();

        // when
        PayloadTooLargeException exception = assertThrows(PayloadTooLargeException.class,
                () -> FormParser.parseUrlEncoded("a=1&".repeat(1001), StandardCharsets.UTF_8, parameters, 1000));

        // then
        assertThat(exception).hasMessageThat().contains("ninja.http.maxFormFields");
    }

    @Test
    void parseUrlEncodedBody_usesTheCharsetOfTheContentType() throws Exception {
        // given "ü" in ISO-8859-1 is the single byte 0xFC, percent-encoded as %FC
        Map<String, List<String>> parameters = new LinkedHashMap<>();

        // when
        FormParser.parseUrlEncodedBody(new ByteArrayInputStream("city=M%FCnchen".getBytes(StandardCharsets.US_ASCII)),
                "application/x-www-form-urlencoded; charset=ISO-8859-1", parameters, 100);

        // then
        assertThat(parameters).containsExactly("city", List.of("München"));
    }

    @Test
    void isFormMethod_isTrueForPostPutAndPatchOnly() {
        assertThat(FormParser.isFormMethod("POST")).isTrue();
        assertThat(FormParser.isFormMethod("put")).isTrue();
        assertThat(FormParser.isFormMethod("PATCH")).isTrue();
        assertThat(FormParser.isFormMethod("GET")).isFalse();
        assertThat(FormParser.isFormMethod("DELETE")).isFalse();
    }

    @Test
    void isUrlEncodedForm_ignoresCaseAndParameters() {
        assertThat(FormParser.isUrlEncodedForm("Application/X-WWW-Form-Urlencoded; charset=UTF-8")).isTrue();
        assertThat(FormParser.isUrlEncodedForm("multipart/form-data; boundary=x")).isFalse();
        assertThat(FormParser.isUrlEncodedForm("")).isFalse();
    }

    @Test
    void charsetOf_readsQuotedAndUnquotedValues_andIgnoresUnknownCharsets() {
        assertThat(FormParser.charsetOf("text/plain; charset=ISO-8859-1")).hasValue(StandardCharsets.ISO_8859_1);
        assertThat(FormParser.charsetOf("text/plain; Charset=\"utf-8\"")).hasValue(StandardCharsets.UTF_8);
        assertThat(FormParser.charsetOf("text/plain; charset=does-not-exist")).isEmpty();
        assertThat(FormParser.charsetOf("text/plain")).isEmpty();
    }
}
