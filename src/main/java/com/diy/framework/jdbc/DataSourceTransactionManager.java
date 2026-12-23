package com.diy.framework.jdbc;

import com.diy.framework.transaction.PlatformTransactionManager;
import com.diy.framework.transaction.TransactionException;
import com.diy.framework.transaction.TransactionStatus;
import com.diy.framework.transaction.support.TransactionSynchronizationManager;

import java.sql.Connection;
import java.sql.SQLException;

public class DataSourceTransactionManager implements PlatformTransactionManager {

    private final DataSource dataSource;

    public DataSourceTransactionManager(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public TransactionStatus getTransaction() {
        if (TransactionSynchronizationManager.getResource(dataSource) != null) {
            throw new IllegalStateException("중첩 트랜잭션은 지원하지 않습니다.");
        }
        Connection conn = null;
        try {
            conn = dataSource.getConnection();
            conn.setAutoCommit(false);
            TransactionSynchronizationManager.bindResource(dataSource, conn);
            return new TransactionStatus();
        } catch (SQLException e) {
            closeQuietly(conn);
            throw new TransactionException("트랜잭션을 시작하지 못했습니다.", e);
        }
    }

    @Override
    public void commit(TransactionStatus status) {
        complete(status, true);
    }

    @Override
    public void rollback(TransactionStatus status) {
        complete(status, false);
    }

    private void complete(TransactionStatus status, boolean commit) {
        if (status.isCompleted()) {
            throw new IllegalStateException("이미 완료된 트랜잭션입니다.");
        }
        status.setCompleted();

        Connection conn = TransactionSynchronizationManager.unbindResource(dataSource);
        TransactionException failure = null;
        try {
            if (commit) {
                conn.commit();
            } else {
                conn.rollback();
            }
        } catch (SQLException e) {
            failure = new TransactionException(commit ? "커밋에 실패했습니다." : "롤백에 실패했습니다.", e);
        }
        try {
            conn.setAutoCommit(true);
        } catch (SQLException e) {
            if (failure != null) {
                failure.addSuppressed(e);
            }
        } finally {
            closeQuietly(conn);
        }
        if (failure != null) {
            throw failure;
        }
    }

    private void closeQuietly(Connection conn) {
        if (conn == null) {
            return;
        }
        try {
            conn.close();
        } catch (SQLException ignored) {
        }
    }
}
