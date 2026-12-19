package org.r10r.ninjax.db.jdbc;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.properties.NinjaProperties;

class NinjaDatasourcePropertiesExtractorTest {

    private static List<NinjaDatasourceProperties> extract(Map<String, String> properties) {
        return new NinjaDatasourcePropertiesExtractor(new NinjaProperties(properties)).get().getDatasources();
    }

    @Test
    void extractsAllFieldsOfADatasource() {
        // given
        Map<String, String> properties = Map.of(
                "application.datasource.default.url", "jdbc:h2:mem:test",
                "application.datasource.default.username", "sa",
                "application.datasource.default.password", "secret",
                "application.datasource.default.driver", "org.h2.Driver",
                "application.datasource.default.hikari.maximumPoolSize", "5");

        // when
        List<NinjaDatasourceProperties> datasources = extract(properties);

        // then
        assertThat(datasources).hasSize(1);
        NinjaDatasourceProperties datasource = datasources.getFirst();
        assertThat(datasource.getName()).isEqualTo("default");
        assertThat(datasource.getJdbcUrl()).isEqualTo("jdbc:h2:mem:test");
        assertThat(datasource.getUsername()).isEqualTo("sa");
        assertThat(datasource.getPassword()).isEqualTo("secret");
        assertThat(datasource.getDriver()).isEqualTo(Optional.of("org.h2.Driver"));
        assertThat(datasource.getMigrationConguration()).isEqualTo(Optional.empty());
        assertThat(datasource.getProperties()).containsEntry("hikari.maximumPoolSize", "5");
    }

    @Test
    void datasourceNameContainingUrl_isParsedCorrectly() {
        // given a name that contains "url" (the old regex based parsing turned "myurldb" into "m")
        Map<String, String> properties = Map.of(
                "application.datasource.myurldb.url", "jdbc:h2:mem:test",
                "application.datasource.myurldb.username", "sa",
                "application.datasource.myurldb.password", "");

        // when
        List<NinjaDatasourceProperties> datasources = extract(properties);

        // then
        assertThat(datasources).hasSize(1);
        assertThat(datasources.getFirst().getName()).isEqualTo("myurldb");
    }

    @Test
    void datasourceWhoseNameIsPrefixOfAnother_getsOnlyItsOwnProperties() {
        // given "db" is a prefix of "db2"
        Map<String, String> properties = Map.of(
                "application.datasource.db.url", "jdbc:h2:mem:db",
                "application.datasource.db.username", "sa",
                "application.datasource.db.password", "",
                "application.datasource.db2.url", "jdbc:h2:mem:db2",
                "application.datasource.db2.username", "sa",
                "application.datasource.db2.password", "",
                "application.datasource.db2.hikari.maximumPoolSize", "7");

        // when
        List<NinjaDatasourceProperties> datasources = extract(properties);

        // then datasources come sorted by name, and db has none of the db2 properties
        assertThat(datasources.stream().map(NinjaDatasourceProperties::getName).toList())
                .containsExactly("db", "db2").inOrder();
        assertThat(datasources.get(0).getProperties()).containsExactly(
                "url", "jdbc:h2:mem:db", "username", "sa", "password", "");
        assertThat(datasources.get(1).getProperties()).containsEntry("hikari.maximumPoolSize", "7");
    }

    @Test
    void nestedUrlKeys_areNoDatasources() {
        // given a ".url" key deeper inside a datasource, e.g. a property passed on to the JDBC driver
        Map<String, String> properties = Map.of(
                "application.datasource.default.url", "jdbc:h2:mem:test",
                "application.datasource.default.username", "sa",
                "application.datasource.default.password", "",
                "application.datasource.default.hikari.dataSource.url", "jdbc:h2:mem:other");

        // when
        List<NinjaDatasourceProperties> datasources = extract(properties);

        // then
        assertThat(datasources.stream().map(NinjaDatasourceProperties::getName).toList()).containsExactly("default");
    }

    @Test
    void migrationCredentials_fallBackToDatasourceCredentials() {
        // given
        Map<String, String> properties = Map.of(
                "application.datasource.default.url", "jdbc:h2:mem:test",
                "application.datasource.default.username", "app",
                "application.datasource.default.password", "appSecret",
                "application.datasource.default.migration.enabled", "true",
                "application.datasource.default.migration.username", "admin");

        // when
        var migration = extract(properties).getFirst().getMigrationConguration().orElseThrow();

        // then
        assertThat(migration.getMigrationUsername()).isEqualTo("admin");
        assertThat(migration.getMigrationPassword()).isEqualTo("appSecret");
    }

    @Test
    void missingUsername_failsWithTheMissingKey() {
        // given
        Map<String, String> properties = Map.of(
                "application.datasource.default.url", "jdbc:h2:mem:test",
                "application.datasource.default.password", "");

        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> extract(properties));

        // then
        assertThat(exception).hasMessageThat().contains("'application.datasource.default.username'");
    }

    @Test
    void noDatasources_givesEmptyList() {
        // when
        List<NinjaDatasourceProperties> datasources = extract(Map.of("ninja.port", "8080"));

        // then
        assertThat(datasources).isEmpty();
    }
}
