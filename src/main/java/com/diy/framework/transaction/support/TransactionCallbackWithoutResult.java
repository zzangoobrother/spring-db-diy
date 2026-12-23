package com.diy.framework.transaction.support;

import com.diy.framework.transaction.TransactionStatus;

@FunctionalInterface
public interface TransactionCallbackWithoutResult {
    void doInTransaction(TransactionStatus status) throws Exception;
}
