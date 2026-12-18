package org.r10r.ninjax.core;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RequestBuilderTest {

    @Test
    void builderWithoutAnySettings_isAnEmptyGetRequestToRoot() throws IOException {
        // when
        Request request = Request.builder().build();

        // then
        assertThat(request.getHttpMethod()).isEqualTo("GET");
        assertThat(request.getRequestPath()).isEqualTo("/");
        assertThat(request.getInputStream().readAllBytes()).isEmpty();
        assertThat(request.getFiles("file")).isEmpty();
        assertThat(request.getHeaders().getHeaders()).isEmpty();
        assertThat(request.getParameters().getParameters()).isEmpty();
        assertThat(request.getNinjaCookies()).isEmpty();
        assertThat(request.getNinjaSession()).isEmpty();
        assertThat(request.getPathParameters()).isEmpty();
    }

    @Test
    void toBuilder_keepsEverything() {
        // given
        Request original = Request.builder()
                .httpMethod("POST")
                .requestPath("/tasks")
                .ninjaSession(new NinjaSession(Map.of("userId", "7")))
                .parameters(new Request.Parameters(Map.of("title", List.of("Buy milk"))))
                .build();

        // when
        Request copy = original.toBuilder().requestPath("/other").build();

        // then
        assertThat(copy.getHttpMethod()).isEqualTo("POST");
        assertThat(copy.getRequestPath()).isEqualTo("/other");
        assertThat(copy.getNinjaSession().flatMap(s -> s.get("userId"))).isEqualTo(Optional.of("7"));
        assertThat(copy.getParameters().get("title")).isEqualTo(Optional.of("Buy milk"));
    }

    @Test
    void withoutNinjaSession_removesTheSession() {
        // given
        Request withSession = Request.builder().ninjaSession(new NinjaSession()).build();

        // when
        Request withoutSession = withSession.toBuilder().withoutNinjaSession().build();

        // then
        assertThat(withoutSession.getNinjaSession()).isEmpty();
    }

    @Test
    void parameters_areImmutable_evenIfTheSourceChanges() {
        // given
        List<String> values = new ArrayList<>(List.of("a"));
        Request.Parameters parameters = new Request.Parameters(Map.of("tag", values));

        // when the source list changes afterwards
        values.add("b");

        // then the parameters don't change, and they can't be changed
        assertThat(parameters.getAll("tag")).containsExactly("a");
        assertThrows(UnsupportedOperationException.class, () -> parameters.getAll("tag").add("c"));
        assertThrows(UnsupportedOperationException.class, () -> parameters.getParameters().put("x", List.of()));
    }

    @Test
    void parameters_getReturnsFirstValue_getAllReturnsAll() {
        // given
        Request.Parameters parameters = new Request.Parameters(Map.of("tag", List.of("a", "b")));

        // when / then
        assertThat(parameters.get("tag")).isEqualTo(Optional.of("a"));
        assertThat(parameters.getAll("tag")).containsExactly("a", "b").inOrder();
        assertThat(parameters.get("missing")).isEmpty();
        assertThat(parameters.getAll("missing")).isEmpty();
    }
}
