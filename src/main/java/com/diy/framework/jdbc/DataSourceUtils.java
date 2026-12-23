package com.diy.framework.jdbc;

import com.diy.framework.transaction.support.TransactionSynchronizationManager;

import java.sql.Connection;
import java.sql.SQLException;

public final class DataSourceUtils {

    private DataSourceUtils() {
    }

    public static Connection getConnection(DataSource dataSource) throws SQLException {
        Connection bound = TransactionSynchronizationManager.getResource(dataSource);
        return bound != null ? bound : dataSource.getConnection();
    }

    public static void releaseConnection(Connection connection, DataSource dataSource) throws SQLException {
        if (connection == null || connection == TransactionSynchronizationManager.getResource(dataSource)) {
            return;
        }
        connection.close();
    }
}
