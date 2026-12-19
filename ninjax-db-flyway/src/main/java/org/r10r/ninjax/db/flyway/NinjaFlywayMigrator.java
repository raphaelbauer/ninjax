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
package org.r10r.ninjax.db.flyway;

import org.r10r.ninjax.db.jdbc.NinjaDatasourceProperties;
import org.r10r.ninjax.db.jdbc.NinjaDatasourcesProperties;
import org.flywaydb.core.Flyway;

public class NinjaFlywayMigrator {

    public NinjaFlywayMigrator(NinjaDatasourcesProperties ninjaDatasourceConfigs) {

        for (NinjaDatasourceProperties datasourceConfig : ninjaDatasourceConfigs.datasources()) {
            datasourceConfig.migrationConfiguration().ifPresent(migrationConfiguration -> {
                Flyway flyway = Flyway.configure()
                        .dataSource(datasourceConfig.jdbcUrl(), migrationConfiguration.username(), migrationConfiguration.password())
                        .locations("classpath:migrations/" + datasourceConfig.name() + "/")
                        .load();
                flyway.migrate();
            });
        }
    }

}