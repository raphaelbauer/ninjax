package org.r10r.ninjax.test;

import static com.google.common.truth.Truth.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.NinjaSession;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Router;

class TestRequestBuilderTest {

    @Test
    void headers_arePassedToTheRequest() {
        // given
        TestRequestBuilder builder = TestRequestBuilder.create(new Router(), "/tasks", "POST")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .headers(Map.of("X-Multi", List.of("a", "b")));

        // when
        Request request = builder.build();

        // then
        assertThat(request.getHeaders().get("content-type")).isEqualTo(Optional.of("application/x-www-form-urlencoded"));
        assertThat(request.getHeaders().getAll("X-Multi")).containsExactly("a", "b").inOrder();
    }

    @Test
    void pathParametersParametersBodyAndSession_arePassedToTheRequest() throws IOException {
        // given
        TestRequestBuilder builder = TestRequestBuilder.create(new Router(), "/tasks/{id}", "PUT")
                .requestPath("/tasks/42")
                .parameter("title", "Buy milk")
                .body("{\"done\":true}")
                .session(new NinjaSession(Map.of("userId", "7")));

        // when
        Request request = builder.build();

        // then
        assertThat(request.getPathParameter("id")).isEqualTo(Optional.of("42"));
        assertThat(request.getParameters().get("title")).isEqualTo(Optional.of("Buy milk"));
        assertThat(new String(request.getInputStreamGetter().get().readAllBytes(), StandardCharsets.UTF_8))
                .isEqualTo("{\"done\":true}");
        assertThat(request.getNinjaSession().flatMap(s -> s.get("userId"))).isEqualTo(Optional.of("7"));
    }
}
