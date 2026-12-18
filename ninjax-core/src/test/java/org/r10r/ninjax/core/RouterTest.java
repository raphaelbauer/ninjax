package org.r10r.ninjax.core;

import static com.google.common.truth.Truth.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class RouterTest {

    private final Router router = new Router();

    @Test
    void parameterNames_areListedInOrder_withAndWithoutRegex() {
        // when
        Router.Route route = new Router.Route("GET", "/users/{id: [0-9]+}/posts/{slug}", request -> Result.ok(), List.of());

        // then
        assertThat(route.parameterNames()).containsExactly("id", "slug").inOrder();
    }

    @Test
    void routeWithoutParameters_hasNoParameterNames() {
        // when
        Router.Route route = new Router.Route("GET", "/tasks", request -> Result.ok(), List.of());

        // then
        assertThat(route.parameterNames()).isEmpty();
    }

    @Test
    void routesRegisteredAfterRouteFinderWasCreated_areNotSeen() {
        // given a RouteFinder (the servers create one at startup)
        router.GET("/before").with(request -> Result.ok());
        RouteFinder routeFinder = new RouteFinder(router);

        // when
        router.GET("/after").with(request -> Result.ok());

        // then the RouteFinder works on a snapshot
        assertThat(routeFinder.getRouteFor("GET", "/before")).isPresent();
        assertThat(routeFinder.getRouteFor("GET", "/after")).isEmpty();
    }

    @Test
    void filters_areKeptInOrder() {
        // given
        NinjaFilter first = (request, chain) -> chain.doFilter(request);
        NinjaFilter second = (request, chain) -> chain.doFilter(request);

        // when
        router.GET("/tasks").filter(first).filter(second).with(request -> Result.ok());

        // then
        assertThat(router.getRoutes().getFirst().filters()).containsExactly(first, second).inOrder();
    }
}
