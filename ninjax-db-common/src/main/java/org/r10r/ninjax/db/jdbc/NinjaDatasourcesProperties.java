package org.r10r.ninjax.db.jdbc;

import java.util.List;

/**
 * The configuration of all datasources, see {@link NinjaDatasourcePropertiesExtractor}.
 */
public record NinjaDatasourcesProperties(List<NinjaDatasourceProperties> datasources) {

    public NinjaDatasourcesProperties {
        datasources = List.copyOf(datasources);
    }

}
