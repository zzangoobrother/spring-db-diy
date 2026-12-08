package com.diy.framework.jdbc.pool;

import java.sql.Connection;
import java.sql.SQLException;

record ConnectionState(boolean autoCommit, boolean readOnly, int transactionIsolation, String catalog, String schema) {

    static ConnectionState capture(final Connection connection) throws SQLException {
        return new ConnectionState(
                connection.getAutoCommit(),
                connection.isReadOnly(),
                connection.getTransactionIsolation(),
                connection.getCatalog(),
                connection.getSchema());
    }
}
