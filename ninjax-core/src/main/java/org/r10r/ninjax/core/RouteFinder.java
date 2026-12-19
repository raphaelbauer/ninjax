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
package org.r10r.ninjax.core;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

public class RouteFinder {

    private final List<Router.Route> routes;

    /**
     * The route that matched a request, together with the path parameters extracted by that same match.
     */
    public record RouteMatch(Router.Route route, Map<String, String> pathParameters) {
    }

    /**
     * Takes a snapshot of the router's routes. Routes registered later are not seen.
     */
    public RouteFinder(Router router) {
        this.routes = router.getRoutes();
    }

    /**
     * Finds the first route matching method and path. The route's regex runs only once per request:
     * the matcher that selected the route also provides the path parameters.
     *
     * A HEAD request without an explicit HEAD route falls back to the GET route (as required by
     * HTTP). The servers are responsible for not sending a body for HEAD requests.
     */
    public Optional<RouteMatch> getRouteFor(String httpMethod, String path) {
        Optional<RouteMatch> routeMatch = findRoute(httpMethod, path);

        if (routeMatch.isEmpty() && "HEAD".equalsIgnoreCase(httpMethod)) {
            return findRoute("GET", path);
        }

        return routeMatch;
    }

    /**
     * The HTTP methods that have a route for this path, e.g. [GET, HEAD, POST]. Used for the "Allow" header of a
     * 405 response. A GET route allows HEAD as well (see {@link #getRouteFor(String, String)}).
     *
     * @return the methods in alphabetical order, empty if no route matches the path
     */
    public Set<String> allowedMethods(String path) {
        Set<String> methods = new TreeSet<>();
        for (Router.Route route : routes) {
            if (route.match(path).isPresent()) {
                String method = route.httpMethod().toUpperCase(Locale.ROOT);
                methods.add(method);
                if (method.equals("GET")) {
                    methods.add("HEAD");
                }
            }
        }
        return methods;
    }

    private Optional<RouteMatch> findRoute(String httpMethod, String path) {
        for (Router.Route route : routes) {
            if (route.httpMethod().equalsIgnoreCase(httpMethod)) {
                Optional<Map<String, String>> pathParameters = route.match(path);
                if (pathParameters.isPresent()) {
                    return Optional.of(new RouteMatch(route, pathParameters.get()));
                }
            }
        }
        return Optional.empty();
    }

}
