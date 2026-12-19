package org.r10r.ninjax.core;

import java.util.List;
import java.util.Map;
import java.util.Optional;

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
