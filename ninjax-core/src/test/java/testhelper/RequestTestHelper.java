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
package testhelper;

import java.util.List;
import java.util.Locale;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;

public class RequestTestHelper {

    /**
     * A request for requestPath with the path parameters of the given route.
     */
    public static Request createTestRequest(String routePath, String httpMethod, String requestPath) {
        var pathParameters = new Router.Route(httpMethod, routePath, request -> Result.ok(), List.of())
                .match(requestPath)
                .orElseThrow(() -> new IllegalArgumentException(requestPath + " does not match " + routePath));

        return Request.builder()
                .httpMethod(httpMethod)
                .requestPath(requestPath)
                .pathParameters(pathParameters)
                .locale(Locale.ENGLISH)
                .build();
    }

}
