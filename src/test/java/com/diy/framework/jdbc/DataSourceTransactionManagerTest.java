package com.diy.framework.jdbc;

import com.diy.framework.jdbc.pool.SimpleConnectionPool;
import com.diy.framework.transaction.TransactionStatus;
import com.diy.framework.transaction.support.TransactionSynchronizationManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DataSourceTransactionManagerTest {

    private static final String URL = "jdbc:h2:mem:tx_manager_test;DB_CLOSE_DELAY=-1";

    private SimpleConnectionPool pool;
    private DataSourceTransactionManager txManager;
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() throws SQLException {
        pool = new SimpleConnectionPool(new DriverManagerDataSource(URL, "sa", ""), 1, Duration.ofMillis(300));
        txManager = new DataSourceTransactionManager(pool);
        jdbcTemplate = new JdbcTemplate(pool);
        jdbcTemplate.update("CREATE TABLE IF NOT EXISTS tx_test (id INT PRIMARY KEY)");
        jdbcTemplate.update("DELETE FROM tx_test");
    }

    @AfterEach
    void tearDown() {
        pool.close();
    }

    @Test
    @DisplayName("commit 하면 변경이 반영되고, 바인딩이 해제되며 커넥션이 풀로 반납된다.")
    void commit() throws SQLException {
        TransactionStatus status = txManager.getTransaction();
        jdbcTemplate.update("INSERT INTO tx_test VALUES (1)");
        txManager.commit(status);

        assertThat(count()).isEqualTo(1);
        assertThat(TransactionSynchronizationManager.getResource(pool)).isNull();
        assertThat(pool.getConnection()).isNotNull();
    }

    @Test
    @DisplayName("rollback 하면 변경이 취소되고, 커넥션이 풀로 반납된다.")
    void rollback() throws SQLException {
        TransactionStatus status = txManager.getTransaction();
        jdbcTemplate.update("INSERT INTO tx_test VALUES (1)");
        txManager.rollback(status);

        assertThat(count()).isZero();
        assertThat(TransactionSynchronizationManager.getResource(pool)).isNull();
        assertThat(pool.getConnection()).isNotNull();
    }

    @Test
    @DisplayName("이미 완료된 status 로 commit/rollback 하면 예외가 발생한다.")
    void completedStatus() {
        TransactionStatus status = txManager.getTransaction();
        txManager.commit(status);

        assertThatThrownBy(() -> txManager.commit(status)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> txManager.rollback(status)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("트랜잭션 중 다시 getTransaction 하면 예외가 발생한다.")
    void nestedTransaction() {
        TransactionStatus status = txManager.getTransaction();
        try {
            assertThatThrownBy(() -> txManager.getTransaction()).isInstanceOf(IllegalStateException.class);
        } finally {
            txManager.rollback(status);
        }
    }

    private int count() throws SQLException {
        try (Connection conn = pool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM tx_test")) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
