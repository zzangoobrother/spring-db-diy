package com.diy.framework.transaction.support;

import com.diy.framework.jdbc.DataSource;
import com.diy.framework.jdbc.DriverManagerDataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransactionSynchronizationManagerTest {

    private final DataSource dataSource =
            new DriverManagerDataSource("jdbc:h2:mem:sync_test;DB_CLOSE_DELAY=-1", "sa", "");

    @Test
    @DisplayName("바인딩한 커넥션을 조회하고, 해제하면 조회되지 않는다.")
    void bindGetUnbind() throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            TransactionSynchronizationManager.bindResource(dataSource, conn);

            assertThat(TransactionSynchronizationManager.getResource(dataSource)).isSameAs(conn);
            assertThat(TransactionSynchronizationManager.unbindResource(dataSource)).isSameAs(conn);
            assertThat(TransactionSynchronizationManager.getResource(dataSource)).isNull();
        }
    }

    @Test
    @DisplayName("이미 바인딩된 DataSource 에 다시 바인딩하면 예외가 발생한다.")
    void duplicateBind() throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            TransactionSynchronizationManager.bindResource(dataSource, conn);
            try {
                assertThatThrownBy(() -> TransactionSynchronizationManager.bindResource(dataSource, conn))
                        .isInstanceOf(IllegalStateException.class);
            } finally {
                TransactionSynchronizationManager.unbindResource(dataSource);
            }
        }
    }

    @Test
    @DisplayName("바인딩되지 않은 상태에서 해제하면 예외가 발생한다.")
    void unbindWithoutBind() {
        assertThatThrownBy(() -> TransactionSynchronizationManager.unbindResource(dataSource))
                .isInstanceOf(IllegalStateException.class);
    }
}
