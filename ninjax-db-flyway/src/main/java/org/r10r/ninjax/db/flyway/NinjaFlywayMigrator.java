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