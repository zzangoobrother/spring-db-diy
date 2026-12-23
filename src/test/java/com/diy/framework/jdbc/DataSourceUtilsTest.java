package com.diy.framework.jdbc;

import com.diy.framework.transaction.support.TransactionSynchronizationManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class DataSourceUtilsTest {

    private final DataSource dataSource =
            new DriverManagerDataSource("jdbc:h2:mem:utils_test;DB_CLOSE_DELAY=-1", "sa", "");

    @Test
    @DisplayName("바인딩된 커넥션이 있으면 같은 커넥션을 반환하고, release 해도 닫히지 않는다.")
    void boundConnection() throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            TransactionSynchronizationManager.bindResource(dataSource, conn);
            try {
                Connection acquired = DataSourceUtils.getConnection(dataSource);
                DataSourceUtils.releaseConnection(acquired, dataSource);

                assertThat(acquired).isSameAs(conn);
                assertThat(conn.isClosed()).isFalse();
            } finally {
                TransactionSynchronizationManager.unbindResource(dataSource);
            }
        }
    }

    @Test
    @DisplayName("바인딩된 커넥션이 없으면 새 커넥션을 얻고, release 하면 닫힌다.")
    void unboundConnection() throws SQLException {
        Connection conn = DataSourceUtils.getConnection(dataSource);

        DataSourceUtils.releaseConnection(conn, dataSource);

        assertThat(conn.isClosed()).isTrue();
    }
}
