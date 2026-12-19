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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * Reads all datasources from the properties. A datasource "default" looks like this:
 *
 * <pre>
 * application.datasource.default.url=jdbc:h2:./tmp_db
 * application.datasource.default.username=sa
 * application.datasource.default.password=
 * application.datasource.default.driver=org.h2.Driver              (optional)
 * application.datasource.default.migration.enabled=true            (optional)
 * application.datasource.default.migration.username=sa             (optional, default: username)
 * application.datasource.default.migration.password=               (optional, default: password)
 * application.datasource.default.hikari.maximumPoolSize=10         (optional, any other key)
 * </pre>
 *
 * Every key with a ".url" directly after the name defines a datasource. Names must not contain dots.
 */
public class NinjaDatasourcePropertiesExtractor {

    private static final String DATASOURCE_PREFIX = "application.datasource.";
    private static final String DATASOURCE_URL = "url";
    private static final String DATASOURCE_USERNAME = "username";
    private static final String DATASOURCE_PASSWORD = "password";
    private static final String DATASOURCE_DRIVER = "driver";

    private static final String DATASOURCE_MIGRATION_ENABLED = "migration.enabled";
    private static final String DATASOURCE_MIGRATION_USERNAME = "migration.username";
    private static final String DATASOURCE_MIGRATION_PASSWORD = "migration.password";

    private final NinjaProperties ninjaProperties;

    public NinjaDatasourcePropertiesExtractor(NinjaProperties ninjaProperties) {
        this.ninjaProperties = ninjaProperties;
    }

    public NinjaDatasourcesProperties get() {
        List<NinjaDatasourceProperties> datasources = new ArrayList<>();
        for (String datasourceName : findDatasourceNames(ninjaProperties.getAllProperties())) {
            datasources.add(extractDatasource(datasourceName));
        }
        return new NinjaDatasourcesProperties(datasources);
    }

    /**
     * Sorted, so the datasources always come in the same order.
     */
    private static Set<String> findDatasourceNames(Map<String, String> properties) {
        String urlSuffix = "." + DATASOURCE_URL;
        Set<String> datasourceNames = new TreeSet<>();
        for (String key : properties.keySet()) {
            if (key.startsWith(DATASOURCE_PREFIX) && key.endsWith(urlSuffix)) {
                String name = key.substring(DATASOURCE_PREFIX.length(), key.length() - urlSuffix.length());
                if (!name.isEmpty() && !name.contains(".")) {
                    datasourceNames.add(name);
                }
            }
        }
        return datasourceNames;
    }

    private NinjaDatasourceProperties extractDatasource(String datasourceName) {
        String jdbcUrl = required(datasourceName, DATASOURCE_URL);
        String username = required(datasourceName, DATASOURCE_USERNAME);
        String password = required(datasourceName, DATASOURCE_PASSWORD);

        return new NinjaDatasourceProperties(
                datasourceName,
                optional(datasourceName, DATASOURCE_DRIVER),
                jdbcUrl,
                username,
                password,
                extractMigrationConfiguration(datasourceName, username, password),
                allPropertiesOf(datasourceName));
    }

    private Optional<NinjaDatasourceProperties.MigrationConfiguration> extractMigrationConfiguration(
            String datasourceName, String username, String password) {
        boolean migrationEnabled = ninjaProperties
                .getBoolean(DATASOURCE_PREFIX + datasourceName + "." + DATASOURCE_MIGRATION_ENABLED)
                .orElse(false);
        if (!migrationEnabled) {
            return Optional.empty();
        }

        // fall back to the username/password of the datasource
        String migrationUsername = optional(datasourceName, DATASOURCE_MIGRATION_USERNAME).orElse(username);
        String migrationPassword = optional(datasourceName, DATASOURCE_MIGRATION_PASSWORD).orElse(password);
        return Optional.of(new NinjaDatasourceProperties.MigrationConfiguration(migrationUsername, migrationPassword));
    }

    /**
     * All properties of this datasource without the "application.datasource.NAME." prefix,
     * e.g. "hikari.maximumPoolSize".
     */
    private Map<String, String> allPropertiesOf(String datasourceName) {
        String prefix = DATASOURCE_PREFIX + datasourceName + ".";
        Map<String, String> datasourceProperties = new HashMap<>();
        ninjaProperties.getAllProperties().forEach((key, value) -> {
            if (key.startsWith(prefix)) {
                datasourceProperties.put(key.substring(prefix.length()), value);
            }
        });
        return Map.copyOf(datasourceProperties);
    }

    private Optional<String> optional(String datasourceName, String key) {
        return ninjaProperties.get(DATASOURCE_PREFIX + datasourceName + "." + key);
    }

    private String required(String datasourceName, String key) {
        String fullKey = DATASOURCE_PREFIX + datasourceName + "." + key;
        return ninjaProperties.get(fullKey).orElseThrow(() -> new IllegalStateException(
                "Missing '" + fullKey + "' in conf/application.conf. Every datasource needs a url, username and password."));
    }

}
