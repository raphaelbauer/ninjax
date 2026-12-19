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
package org.r10r.ninjax.test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.r10r.ninjax.core.Request;

/**
 * Ready-made requests for controller tests. For anything else use {@code Request.builder()} directly:
 * all its fields have defaults.
 */
public final class TestRequest {

    private TestRequest() {
        // utility
    }

    /**
     * A GET request to "/" with English locale. Call .toBuilder() on the result to tweak it.
     */
    public static Request basic() {
        return builderFromBasic().build();
    }

    /**
     * A POST request with a JSON body and the matching Content-Type header.
     */
    public static Request withJsonBody(String path, String json) {
        return builderFromJson(path, json).build();
    }

    public static Request.Builder builderFromBasic() {
        return Request.builder().locale(Locale.ENGLISH);
    }

    public static Request.Builder builderFromJson(String path, String json) {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        return builderFromBasic()
                .httpMethod("POST")
                .requestPath(path)
                .inputStreamGetter(() -> new ByteArrayInputStream(bytes))
                .headers(new Request.Headers(Map.of(
                        "Content-Type", List.of("application/json"),
                        "Content-Length", List.of(String.valueOf(bytes.length)))));
    }
}
