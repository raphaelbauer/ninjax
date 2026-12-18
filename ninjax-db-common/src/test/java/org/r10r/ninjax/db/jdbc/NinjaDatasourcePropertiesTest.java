package org.r10r.ninjax.db.jdbc;

import static com.google.common.truth.Truth.assertThat;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class NinjaDatasourcePropertiesTest {

    @Test
    void toString_doesNotContainPasswords() {
        // given
        var properties = new NinjaDatasourceProperties(
                "default",
                Optional.empty(),
                "jdbc:h2:mem:test",
                "app",
                "appSecret",
                Optional.of(new NinjaDatasourceProperties.MigrationConfiguration("admin", "adminSecret")),
                Map.of("password", "appSecret"));

        // when
        String text = properties.toString();

        // then
        assertThat(text).contains("jdbc:h2:mem:test");
        assertThat(text).contains("admin");
        assertThat(text).doesNotContain("appSecret");
        assertThat(text).doesNotContain("adminSecret");
    }
}
