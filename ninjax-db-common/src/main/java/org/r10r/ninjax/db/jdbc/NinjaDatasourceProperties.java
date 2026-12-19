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
