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
        return new NinjaDatasourcePropertiesExtractor(new NinjaProperties(properties)).get().datasources();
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
        assertThat(datasource.name()).isEqualTo("default");
        assertThat(datasource.jdbcUrl()).isEqualTo("jdbc:h2:mem:test");
        assertThat(datasource.username()).isEqualTo("sa");
        assertThat(datasource.password()).isEqualTo("secret");
        assertThat(datasource.driver()).isEqualTo(Optional.of("org.h2.Driver"));
        assertThat(datasource.migrationConfiguration()).isEqualTo(Optional.empty());
        assertThat(datasource.properties()).containsEntry("hikari.maximumPoolSize", "5");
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
        assertThat(datasources.getFirst().name()).isEqualTo("myurldb");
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
        assertThat(datasources.stream().map(NinjaDatasourceProperties::name).toList())
                .containsExactly("db", "db2").inOrder();
        assertThat(datasources.get(0).properties()).containsExactly(
                "url", "jdbc:h2:mem:db", "username", "sa", "password", "");
        assertThat(datasources.get(1).properties()).containsEntry("hikari.maximumPoolSize", "7");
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
        assertThat(datasources.stream().map(NinjaDatasourceProperties::name).toList()).containsExactly("default");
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
        var migration = extract(properties).getFirst().migrationConfiguration().orElseThrow();

        // then
        assertThat(migration.username()).isEqualTo("admin");
        assertThat(migration.password()).isEqualTo("appSecret");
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
