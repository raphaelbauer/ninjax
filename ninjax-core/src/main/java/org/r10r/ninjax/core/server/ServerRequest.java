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

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.Request;

/**
 * An incoming HTTP request, as a server hands it to the {@link NinjaRequestHandler}. Each server (NinjaHttpServer,
 * NinjaJetty) implements it on top of its own request type.
 */
public interface ServerRequest {

    /**
     * @return GET, POST, ...
     */
    String httpMethod();

    /**
     * @return the path, still URL encoded. Path parameters are decoded once, in Request.getPathParameter.
     */
    String rawPath();

    Request.Headers headers();

    List<NinjaCookie> cookies();

    /**
     * @return the IP address of the client (or of the last proxy), e.g. "203.0.113.7" or "2001:db8:0:0:0:0:0:1".
     * IPv6 addresses without brackets.
     */
    String remoteAddress();

    /**
     * Reads the parameters and uploaded files. This may read the request body, so the NinjaRequestHandler calls
     * it only once, and only for requests that matched a route.
     *
     * @throws org.r10r.ninjax.core.PayloadTooLargeException if the body is larger than allowed
     */
    Body readBody() throws IOException;

    /**
     * @param parameters query and form parameters
     * @param inputStreamGetter the request body. An empty stream if the body was already read as a form.
     * @param fileItemsGetter the uploaded files of a multipart request
     */
    record Body(
            Map<String, List<String>> parameters,
            Request.InputStreamGetter inputStreamGetter,
            Request.FileItemsGetter fileItemsGetter) {
    }
}
