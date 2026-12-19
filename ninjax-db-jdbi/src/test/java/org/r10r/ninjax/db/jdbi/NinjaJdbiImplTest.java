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
package org.r10r.ninjax.db.jdbi;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.h2.jdbcx.JdbcDataSource;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.db.jdbc.NinjaDatasource;
import org.r10r.ninjax.db.jdbc.NinjaDatasources;

class NinjaJdbiImplTest {

    private static NinjaDatasources h2Datasource(String name) {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        return new NinjaDatasources(List.of(new NinjaDatasource(name, dataSource)));
    }

    @Test
    void getJdbi_returnsAWorkingJdbiForAConfiguredDatasource() {
        // given
        NinjaJdbiImpl ninjaJdbi = new NinjaJdbiImpl(h2Datasource("jdbiDefault"));

        // when
        Jdbi jdbi = ninjaJdbi.getJdbi("jdbiDefault");

        // then
        int one = jdbi.withHandle(handle -> handle.createQuery("SELECT 1").mapTo(Integer.class).one());
        assertThat(one).isEqualTo(1);
    }

    @Test
    void getJdbi_failsForAnUnknownDatasource() {
        // given
        NinjaJdbiImpl ninjaJdbi = new NinjaJdbiImpl(h2Datasource("jdbiKnown"));

        // when
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> ninjaJdbi.getJdbi("typo"));

        // then the message names the missing and the configured datasources
        assertThat(exception).hasMessageThat().contains("'typo'");
        assertThat(exception).hasMessageThat().contains("[jdbiKnown]");
    }
}
