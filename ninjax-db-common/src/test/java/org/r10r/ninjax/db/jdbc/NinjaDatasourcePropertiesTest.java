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
