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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * All routes of an application. Register every route and filter before the server starts:
 * the server takes a snapshot of them when it is created.
 *
 * <pre>
 * router.filter(new CrossOriginProtectionFilter()); // runs for every route
 * router.GET("/").with(controller::index);
 * router.GET("/user/{id}").with(controller::getUser);
 * router.GET("/api/{id: [0-9]+}").filter(authFilter).with(controller::getById);
 * </pre>
 */
public class Router {

    private final List<Route> routes = new ArrayList<>();
    private final List<NinjaFilter> filters = new ArrayList<>();

    /**
     * Adds a filter that runs for every route, before the route's own filters. Filters run in the order they were
     * added. Requests without a route (404, 405) are answered without running filters.
     */
    public Router filter(NinjaFilter ninjaFilter) {
        filters.add(Objects.requireNonNull(ninjaFilter, "ninjaFilter"));
        return this;
    }

    /**
     * @return the filters for every route, in the order they were added (a copy)
     */
    public List<NinjaFilter> getFilters() {
        return List.copyOf(filters);
    }

    public RouteBuilder GET(String path) {
        return new RouteBuilder("GET", path);
    }

    public RouteBuilder POST(String path) {
        return new RouteBuilder("POST", path);
    }

    public RouteBuilder PUT(String path) {
        return new RouteBuilder("PUT", path);
    }

    public RouteBuilder PATCH(String path) {
        return new RouteBuilder("PATCH", path);
    }

    public RouteBuilder DELETE(String path) {
        return new RouteBuilder("DELETE", path);
    }

    /**
     * Only needed if HEAD should behave differently from GET. Without an explicit HEAD route,
     * a HEAD request is answered by the matching GET route (the servers then send no body).
     */
    public RouteBuilder HEAD(String path) {
        return new RouteBuilder("HEAD", path);
    }

    /**
     * @return the routes in the order they were registered (a copy)
     */
    public List<Route> getRoutes() {
        return List.copyOf(routes);
    }

    /**
     * Collects the filters of one route. The route is registered by {@link #with(ControllerMethod)}.
     */
    public class RouteBuilder {

        private final String httpMethod;
        private final String path;
        private final List<NinjaFilter> filters = new ArrayList<>();

        private RouteBuilder(String httpMethod, String path) {
            this.httpMethod = httpMethod;
            this.path = path;
        }

        /**
         * Adds a filter. Filters run in the order they were added, before the controller method.
         */
        public RouteBuilder filter(NinjaFilter ninjaFilter) {
            filters.add(ninjaFilter);
            return this;
        }

        public void with(ControllerMethod controllerMethod) {
            routes.add(new Route(httpMethod, path, controllerMethod, filters));
        }
    }

    @FunctionalInterface
    public interface ControllerMethod {

        Result executeMethod(Request request);
    }

    /**
     * One route: HTTP method, path pattern, filters and controller method.
     *
     * The path may contain parameters: "{id}" matches everything between two slashes,
     * "{id: [0-9]+}" uses your own regex. Everything outside of "{...}" is matched literally,
     * so "/tasks.json" matches "/tasks.json" only (not "/tasksXjson").
     */
    public static final class Route {

        // Matches: {id} AND {id: .*?}
        // group(1) extracts the name of the group (in that case "id").
        // group(3) extracts the regex if defined
        private static final Pattern PATTERN_FOR_VARIABLE_PARTS_OF_ROUTE = Pattern.compile("\\{(.*?)(:\\s(.*?))?\\}");

        /**
         * This regex matches everything in between path slashes.
         */
        private static final String VARIABLE_ROUTES_DEFAULT_REGEX = "[^/]*";

        private final String httpMethod;
        private final String path;
        private final ControllerMethod controllerMethod;
        private final List<NinjaFilter> filters;
        private final Pattern pathRegex;

        /**
         * Names of the path parameters in the order they appear, e.g. ["id", "slug"] for
         * "/users/{id: [0-9]+}/posts/{slug}".
         */
        private final List<String> parameterNames;

        public Route(String httpMethod, String path, ControllerMethod controllerMethod, List<NinjaFilter> filters) {
            this.httpMethod = httpMethod;
            this.path = path;
            this.controllerMethod = controllerMethod;
            this.filters = List.copyOf(filters);
            this.pathRegex = Pattern.compile(convertRawUriToRegex(path));
            this.parameterNames = parseParameterNames(path);
        }

        /**
         * Matches the raw (still percent-encoded) request path against this route.
         *
         * @return the raw path parameters if the path matches, empty otherwise
         */
        public Optional<Map<String, String>> match(String requestPath) {
            Matcher matcher = pathRegex.matcher(requestPath);
            if (!matcher.matches()) {
                return Optional.empty();
            }
            // Each path parameter has a synthetic named group "p0", "p1", ... (see convertRawUriToRegex).
            // Reading by these names stays correct if a user regex contains capturing groups of its own.
            Map<String, String> pathParameters = new HashMap<>();
            for (int i = 0; i < parameterNames.size(); i++) {
                pathParameters.put(parameterNames.get(i), matcher.group("p" + i));
            }
            return Optional.of(Map.copyOf(pathParameters));
        }

        public String httpMethod() {
            return httpMethod;
        }

        /**
         * @return The path as given in the router. For instance: /home/{id}
         */
        public String path() {
            return path;
        }

        public ControllerMethod controllerMethod() {
            return controllerMethod;
        }

        public List<NinjaFilter> filters() {
            return filters;
        }

        public List<String> parameterNames() {
            return parameterNames;
        }

        private static List<String> parseParameterNames(String path) {
            List<String> names = new ArrayList<>();
            Matcher matcher = PATTERN_FOR_VARIABLE_PARTS_OF_ROUTE.matcher(path);
            while (matcher.find()) {
                names.add(matcher.group(1));
            }
            return List.copyOf(names);
        }

        static String convertRawUriToRegex(String rawUri) {
            Matcher matcher = PATTERN_FOR_VARIABLE_PARTS_OF_ROUTE.matcher(rawUri);
            StringBuilder regex = new StringBuilder();
            int endOfLastParameter = 0;

            // Each path variable becomes a synthetically named capturing group ("p0", "p1", ...).
            // Looking values up by these synthetic names (rather than by group position) makes
            // extraction independent of any capturing groups inside a user-supplied regex: those
            // inner groups simply become harmless anonymous captures we never read. Synthetic
            // names also avoid relying on the parameter name being a valid Java group identifier.
            int groupIndex = 0;
            while (matcher.find()) {
                regex.append(quoteLiteral(rawUri.substring(endOfLastParameter, matcher.start())));

                // Group 3 is the regex if provided by the user, null otherwise.
                String userRegex = matcher.group(3);
                String innerRegex = userRegex != null ? userRegex : VARIABLE_ROUTES_DEFAULT_REGEX;
                regex.append("(?<p").append(groupIndex).append(">").append(innerRegex).append(")");

                groupIndex++;
                endOfLastParameter = matcher.end();
            }
            regex.append(quoteLiteral(rawUri.substring(endOfLastParameter)));

            return "^" + regex + "$";
        }

        /**
         * The text between parameters is no regex: a "." in "/tasks.json" is a dot, not "any character".
         */
        private static String quoteLiteral(String literal) {
            return literal.isEmpty() ? "" : Pattern.quote(literal);
        }
    }

}
