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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.Result;

/**
 * The response to write, as computed by the {@link NinjaRequestHandler}. A server only copies it into its own
 * response type.
 *
 * @param status the HTTP status code
 * @param contentType the value of the Content-Type header
 * @param headers all other headers: the Result's headers plus the defaults of DefaultResponseHeaders
 * @param cookies the session cookie (if the session changed) and the Result's cookies
 * @param contentLength the body size if it is known in advance. Also present for HEAD responses, which
 *        announce the size the GET body would have.
 * @param body writes the body. Empty for HEAD requests and for results without a body.
 */
public record ServerResponse(
        int status,
        String contentType,
        Map<String, List<String>> headers,
        List<NinjaCookie> cookies,
        OptionalLong contentLength,
        Optional<Result.OutputStreamRenderer> body) {

    public ServerResponse {
        headers = Collections.unmodifiableMap(new LinkedHashMap<>(headers)); // keeps the order
        cookies = List.copyOf(cookies);
    }
}
