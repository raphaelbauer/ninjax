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

import java.util.Map;
import java.util.Optional;

/**
 * The configuration of one datasource, see {@link NinjaDatasourcePropertiesExtractor}.
 *
 * @param properties all properties of this datasource without the "application.datasource.NAME." prefix,
 *                   e.g. "hikari.maximumPoolSize". Useful to configure connection pools and other tools.
 */
public record NinjaDatasourceProperties(
        String name,
        Optional<String> driver,
        String jdbcUrl,
        String username,
        String password,
        Optional<MigrationConfiguration> migrationConfiguration,
        Map<String, String> properties) {

    public NinjaDatasourceProperties {
        properties = Map.copyOf(properties);
    }

    /**
     * No password, the properties can contain it as well. A record would print everything.
     */
    @Override
    public String toString() {
        return "NinjaDatasourceProperties[name=" + name + ", driver=" + driver + ", jdbcUrl=" + jdbcUrl
                + ", username=" + username + ", migrationConfiguration=" + migrationConfiguration + "]";
    }

    /**
     * Credentials for the database migrations. They often need more rights than the application itself.
     */
    public record MigrationConfiguration(String username, String password) {

        @Override
        public String toString() {
            return "MigrationConfiguration[username=" + username + "]";
        }
    }

}
