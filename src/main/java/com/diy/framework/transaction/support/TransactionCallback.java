package com.diy.framework.transaction.support;

import com.diy.framework.transaction.TransactionStatus;

@FunctionalInterface
public interface TransactionCallback<T> {
    T doInTransaction(TransactionStatus status) throws Exception;
}
