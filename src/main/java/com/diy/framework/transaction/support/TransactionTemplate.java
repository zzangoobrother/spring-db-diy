package com.diy.framework.transaction.support;

import com.diy.framework.transaction.PlatformTransactionManager;
import com.diy.framework.transaction.TransactionException;
import com.diy.framework.transaction.TransactionStatus;

import java.util.Objects;

public class TransactionTemplate {

    private final PlatformTransactionManager transactionManager;

    public TransactionTemplate(PlatformTransactionManager transactionManager) {
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
    }

    public <T> T execute(TransactionCallback<T> action) {
        TransactionStatus status = transactionManager.getTransaction();
        T result;

        try {
            result = action.doInTransaction(status);
        } catch (RuntimeException | Error e) {
            rollbackOnException(status, e);
            throw e;
        } catch (Exception e) {
            rollbackOnException(status, e);
            throw new TransactionException("트랜잭션 콜백에서 checked 예외가 발생했습니다.", e);
        }

        transactionManager.commit(status);
        return result;
    }

    public void executeWithoutResult(TransactionCallbackWithoutResult action) {
        execute(status -> {
            action.doInTransaction(status);
            return null;
        });
    }

    private void rollbackOnException(TransactionStatus status, Throwable cause) {
        if (status.isCompleted()) {
            return;
        }

        try {
            transactionManager.rollback(status);
        } catch (RuntimeException | Error e) {
            cause.addSuppressed(e);
        }
    }
}
