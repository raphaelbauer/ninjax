package org.r10r.ninjax.db.jdbc;

import javax.sql.DataSource;

/**
 * A ready to use DataSource (e.g. a connection pool) and the name it has in conf/application.conf.
 */
public record NinjaDatasource(String name, DataSource dataSource) {
}
