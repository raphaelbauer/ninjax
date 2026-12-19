package org.r10r.ninjax.db.hikari;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.db.jdbc.NinjaDatasourceProperties;
import org.r10r.ninjax.db.jdbc.NinjaDatasourcesProperties;

class NinjaDbHikariProviderTest {

    private static NinjaDatasourceProperties h2InMemory(String name, Map<String, String> properties) {
        return new NinjaDatasourceProperties(name, Optional.empty(), "jdbc:h2:mem:" + name, "sa", "",
                Optional.empty(), properties);
    }

    @Test
    void get_returnsTheSamePoolsEveryTime() {
        // given
        try (var provider = new NinjaDbHikariProvider(new NinjaDatasourcesProperties(
                List.of(h2InMemory("hikariSamePools", Map.of()))))) {

            // when
            var first = provider.get().getDatasource("hikariSamePools").getDataSource();
            var second = provider.get().getDatasource("hikariSamePools").getDataSource();

            // then no second pool was created
            assertThat(second).isSameInstanceAs(first);
        }
    }

    @Test
    void close_closesAllPools() {
        // given
        var provider = new NinjaDbHikariProvider(new NinjaDatasourcesProperties(List.of(
                h2InMemory("hikariCloseOne", Map.of()),
                h2InMemory("hikariCloseTwo", Map.of()))));

        // when
        provider.close();

        // then
        for (var datasource : provider.get().getDatasources()) {
            assertThat(((HikariDataSource) datasource.getDataSource()).isClosed()).isTrue();
        }
    }

    @Test
    void hikariProperties_areHandedToThePool() {
        // given
        try (var provider = new NinjaDbHikariProvider(new NinjaDatasourcesProperties(List.of(
                h2InMemory("hikariProperties", Map.of("hikari.maximumPoolSize", "3", "url", "ignored")))))) {

            // when
            var pool = (HikariDataSource) provider.get().getDatasource("hikariProperties").getDataSource();

            // then
            assertThat(pool.getMaximumPoolSize()).isEqualTo(3);
        }
    }

    @Test
    void extractHikariProperties_stripsOnlyTheLeadingPrefix() {
        // when
        Properties properties = NinjaDbHikariProvider.extractHikariProperties(Map.of(
                "hikari.poolName", "hikari.pool",
                "hikari.dataSource.hikariOption", "x",
                "url", "jdbc:h2:mem:x"));

        // then
        assertThat(properties).containsExactly(
                "poolName", "hikari.pool",
                "dataSource.hikariOption", "x");
    }

    @Test
    void failingDatasource_isReportedAtConstruction() {
        // given a datasource with a JDBC url no driver understands
        var broken = new NinjaDatasourceProperties("broken", Optional.empty(), "jdbc:does-not-exist:x", "sa", "",
                Optional.empty(), Map.of());

        // when / then
        assertThrows(RuntimeException.class, () -> new NinjaDbHikariProvider(new NinjaDatasourcesProperties(
                List.of(h2InMemory("hikariBeforeBroken", Map.of()), broken))));
    }
}
