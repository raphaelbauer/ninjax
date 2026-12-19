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
package org.r10r.ninjax.db.hikari;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.r10r.ninjax.db.jdbc.NinjaDatasource;
import org.r10r.ninjax.db.jdbc.NinjaDatasourceProperties;
import org.r10r.ninjax.db.jdbc.NinjaDatasources;
import org.r10r.ninjax.db.jdbc.NinjaDatasourcesProperties;

/**
 * Creates one HikariCP connection pool per configured datasource. The pools are created once, in the
 * constructor, and closed by close().
 *
 * Close the pools only after the server stopped, otherwise requests that are still running lose their database:
 * <pre>
 * server.stop();             // waits for running requests
 * hikariProvider.close();
 * </pre>
 * There is deliberately no shutdown hook in here: the JVM runs all shutdown hooks at the same time, so a hook of
 * its own would close the pools while the server is still finishing requests.
 *
 * Properties starting with "hikari." are handed to HikariCP, e.g.
 * application.datasource.default.hikari.maximumPoolSize=10
 * See all supported properties here: https://github.com/brettwooldridge/HikariCP
 */
public class NinjaDbHikariProvider implements AutoCloseable {

    private static final String HIKARI_PREFIX = "hikari.";

    private final List<HikariDataSource> pools;
    private final NinjaDatasources ninjaDatasources;

    public NinjaDbHikariProvider(NinjaDatasourcesProperties ninjaDatasourceConfigs) {
        List<HikariDataSource> createdPools = new ArrayList<>();
        List<NinjaDatasource> datasources = new ArrayList<>();
        try {
            for (NinjaDatasourceProperties config : ninjaDatasourceConfigs.datasources()) {
                HikariDataSource pool = createPool(config);
                createdPools.add(pool);
                datasources.add(new NinjaDatasource(config.name(), pool));
            }
        } catch (RuntimeException e) {
            // e.g. the second database is not reachable: don't leak the pools created so far
            createdPools.forEach(HikariDataSource::close);
            throw e;
        }

        this.pools = List.copyOf(createdPools);
        this.ninjaDatasources = new NinjaDatasources(datasources);
    }

    /**
     * @return the datasources. Every call returns the same pools.
     */
    public NinjaDatasources get() {
        return ninjaDatasources;
    }

    /**
     * Closes all pools. Calling it more than once is fine.
     */
    @Override
    public void close() {
        pools.forEach(HikariDataSource::close);
    }

    private static HikariDataSource createPool(NinjaDatasourceProperties config) {
        HikariConfig hikariConfig = new HikariConfig(extractHikariProperties(config.properties()));
        config.driver().ifPresent(hikariConfig::setDriverClassName);
        hikariConfig.setJdbcUrl(config.jdbcUrl());
        hikariConfig.setUsername(config.username());
        hikariConfig.setPassword(config.password());
        return new HikariDataSource(hikariConfig);
    }

    static Properties extractHikariProperties(Map<String, String> allPropertiesOfThisDatasource) {
        Properties properties = new Properties();
        allPropertiesOfThisDatasource.forEach((key, value) -> {
            if (key.startsWith(HIKARI_PREFIX)) {
                properties.put(key.substring(HIKARI_PREFIX.length()), value);
            }
        });
        return properties;
    }

}
