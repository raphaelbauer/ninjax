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
