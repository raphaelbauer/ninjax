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
package org.r10r.ninjax.json;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;
import org.r10r.ninjax.core.PayloadTooLargeException;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import java.util.logging.Level;
import java.util.logging.Logger;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Very simple and basic Json rendering.
 *
 * You may want to create your own class if you have different requirements
 */
public class Json {
    
    private static final Logger logger = Logger.getLogger(Json.class.getName());

    // Jackson 3 supports java.time and Optional out of the box - no extra modules needed.
    private final static JsonMapper objectMapper = JsonMapper.builder().build();

    
    /**
     * This method returns an Optional of your class.
     * 
     * Optional&lt;List&lt;TestRecord&gt;&gt; result = json.getJsonBody(request, new TypeReference&lt;List&lt;TestRecord&gt;&gt;() {});
     * The TypeReference allows to use Generics freely in your deserializations.
     * 
     * If the body is not valid JSON for the requested type you get an empty Optional.
     *
     * Exception: if the request body exceeds the server&#39;s maxUploadBytes limit an
     * UncheckedIOException is thrown, so the server can answer with 413 Payload Too Large
     * instead of treating the request like invalid JSON.
     *
     * @param <A> The class you want to deserialize
     * @param request The request that contains a link to the input stream that then will be deserialized to Json
     * @param typeRef The TypeReference that allows you to deserialize more complex generics.
     * @return s The class that was created from the Json.
     */
    public <A> Optional<A> getJsonBody(Request request, TypeReference<A> typeRef) {
        try (var inputStream = request.getInputStream()) {
            return Optional.of(objectMapper.readValue(inputStream, typeRef));
        } catch (IOException | JacksonException ex) {
            if (PayloadTooLargeException.isCauseOf(ex)) {
                throw new UncheckedIOException(new IOException("Request body exceeds maxUploadBytes", ex));
            }
            // A client error, not a server bug: no SEVERE log, so bad requests can't flood the logs.
            logger.log(Level.FINE, "Request body is not valid JSON for the requested type", ex);
            return Optional.empty();
        }
    }
    
    /**
     * Renders the object as JSON while the response is written.
     *
     * If serialization fails (or the client goes away) the exception is thrown on, so the server
     * aborts the response instead of sending truncated JSON with status 200.
     */
    public Result.OutputStreamRenderer json(Object objectToRenderAsJson) {
        return outputStream -> objectMapper.writeValue(outputStream, objectToRenderAsJson);
    }
}
