package com.diy.framework.jdbc.pool;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

class ConnectionProxyHandler implements InvocationHandler {

    private final PoolEntry entry;
    private final Connection connection;
    private final SimpleConnectionPool pool;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private final Set<Statement> openStatements = ConcurrentHashMap.newKeySet();

    ConnectionProxyHandler(final PoolEntry entry, final SimpleConnectionPool pool) {
        this.entry = entry;
        this.connection = entry.physical();
        this.pool = pool;
    }

    Connection getConnection() {
        return connection;
    }

    int openStatementCount() {
        return openStatements.size();
    }

    void forget(final Statement statementProxy) {
        openStatements.remove(statementProxy);
    }

    @Override
    public Object invoke(final Object proxy, final Method method, final Object[] args) throws Throwable {
        final String name = method.getName();

        if (method.getDeclaringClass() == Object.class) {
            return switch (name) {
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> "ConnectionProxy[" + connection + ", closed=" + closed.get() + "]";
            };
        }

        if ("close".equals(name)) {
            if (closed.compareAndSet(false, true)) {
                closeOpenStatements();
                pool.release(entry);
            }
            return null;
        }
        if ("isClosed".equals(name)) {
            return closed.get();
        }

        if (closed.get()) {
            throw new SQLException("이미 반납된 커넥션입니다.");
        }

        final Object result = delegate(method, args);

        if (result != null && Statement.class.isAssignableFrom(method.getReturnType())) {
            return wrapStatement(method.getReturnType(), (Statement) result, (Connection) proxy);
        }
        return result;
    }

    private Statement wrapStatement(final Class<?> type, final Statement physicalStatement,
                                    final Connection connectionProxy) {
        final Statement statementProxy = (Statement) StatementProxyHandler.newProxy(
                type, new StatementProxyHandler(physicalStatement, connectionProxy, this));
        openStatements.add(statementProxy);
        return statementProxy;
    }

    private void closeOpenStatements() {
        for (final Statement statementProxy : openStatements) {
            try {
                statementProxy.close();
            } catch (final SQLException ignored) {
            }
        }
        openStatements.clear();
    }

    private Object delegate(final Method method, final Object[] args) throws Throwable {
        try {
            return method.invoke(connection, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
