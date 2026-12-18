package org.r10r.ninjax.db.jdbc;

import java.util.List;

public record NinjaDatasources(List<NinjaDatasource> datasources) {

    public NinjaDatasources {
        datasources = List.copyOf(datasources);
    }

    /**
     * @throws IllegalArgumentException if there is no datasource with this name
     */
    public NinjaDatasource getDatasource(String name) {
        return datasources.stream()
                .filter(datasource -> datasource.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Datasource " + name + " not found. Make sure it is configured in application.conf."));
    }

}
