package com.diy.framework.transaction;

public interface PlatformTransactionManager {

    TransactionStatus getTransaction();

    void commit(TransactionStatus status);

    void rollback(TransactionStatus status);
}
