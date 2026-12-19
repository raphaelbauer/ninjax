package org.r10r.ninjax.core.server;

import static com.google.common.truth.Truth.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.properties.NinjaProperties;

class ServerSettingsTest {

    @Test
    void from_withoutProperties_usesTheDefaults() {
        // when
        ServerSettings settings = ServerSettings.from(new NinjaProperties(Map.of()));

        // then
        assertThat(settings).isEqualTo(new ServerSettings(8080, 10485760, 10485760, 1000, 1000, 60, 300, 5));
    }

    @Test
    void from_readsEveryProperty() {
        // given
        NinjaProperties ninjaProperties = new NinjaProperties(Map.of(
                "ninja.port", "9000",
                "ninja.http.maxUploadBytes", "100",
                "ninja.http.maxInMemoryBytes", "50",
                "ninja.http.maxFormFields", "20",
                "ninja.http.maxConcurrentRequests", "7",
                "ninja.http.maxRequestTimeSeconds", "0",
                "ninja.http.maxResponseTimeSeconds", "30",
                "ninja.http.shutdownGraceSeconds", "12"));

        // when
        ServerSettings settings = ServerSettings.from(ninjaProperties);

        // then
        assertThat(settings).isEqualTo(new ServerSettings(9000, 100, 50, 20, 7, 0, 30, 12));
    }

    @Test
    void from_maxConcurrentRequestsBelowOne_isOne() {
        // when
        ServerSettings settings = ServerSettings.from(new NinjaProperties(Map.of(
                "ninja.http.maxConcurrentRequests", "0")));

        // then a server that rejects every request would be useless
        assertThat(settings.maxConcurrentRequests()).isEqualTo(1);
    }

    @Test
    void from_negativeShutdownGrace_isZero() {
        // when
        ServerSettings settings = ServerSettings.from(new NinjaProperties(Map.of(
                "ninja.http.shutdownGraceSeconds", "-1")));

        // then
        assertThat(settings.shutdownGraceSeconds()).isEqualTo(0);
    }
}
