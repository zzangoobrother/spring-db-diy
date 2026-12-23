package com.diy.framework.transaction.support;

import com.diy.framework.jdbc.DataSource;

import java.sql.Connection;
import java.util.HashMap;
import java.util.Map;

public final class TransactionSynchronizationManager {

    private static final ThreadLocal<Map<DataSource, Connection>> resources = new ThreadLocal<>();

    private TransactionSynchronizationManager() {
    }

    public static void bindResource(DataSource dataSource, Connection connection) {
        Map<DataSource, Connection> map = resources.get();
        if (map == null) {
            map = new HashMap<>();
            resources.set(map);
        }
        if (map.putIfAbsent(dataSource, connection) != null) {
            throw new IllegalStateException("이미 현재 스레드에 바인딩된 커넥션이 있습니다.");
        }
    }

    public static Connection getResource(DataSource dataSource) {
        Map<DataSource, Connection> map = resources.get();
        return map == null ? null : map.get(dataSource);
    }

    public static Connection unbindResource(DataSource dataSource) {
        Map<DataSource, Connection> map = resources.get();
        Connection removed = map == null ? null : map.remove(dataSource);
        if (removed == null) {
            throw new IllegalStateException("현재 스레드에 바인딩된 커넥션이 없습니다.");
        }
        if (map.isEmpty()) {
            resources.remove();
        }
        return removed;
    }
}
