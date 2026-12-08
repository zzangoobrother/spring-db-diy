package com.diy.framework.jdbc.pool;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

class StatementProxyHandler implements InvocationHandler {

    private final Statement statement;
    private final Connection connectionProxy;
    private final ConnectionProxyHandler connectionProxyHandler;

    StatementProxyHandler(final Statement statement, final Connection connectionProxy,
                          final ConnectionProxyHandler connectionProxyHandler) {
        this.statement = statement;
        this.connectionProxy = connectionProxy;
        this.connectionProxyHandler = connectionProxyHandler;
    }

    static Object newProxy(final Class<?> type, final InvocationHandler handler) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    Statement getStatement() {
        return statement;
    }

    @Override
    public Object invoke(final Object proxy, final Method method, final Object[] args) throws Throwable {
        final String name = method.getName();

        if (method.getDeclaringClass() == Object.class) {
            return switch (name) {
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> "StatementProxy[" + statement + "]";
            };
        }
        if ("getConnection".equals(name)) {
            return connectionProxy;
        }
        if ("close".equals(name)) {
            try {
                statement.close();
            } finally {
                connectionProxyHandler.forget((Statement) proxy);
            }
            return null;
        }

        final Object result;
        try {
            result = method.invoke(statement, args);
        } catch (final InvocationTargetException e) {
            throw e.getCause();
        }

        if (method.getReturnType() == ResultSet.class && result != null) {
            return newProxy(ResultSet.class,
                    new ResultSetProxyHandler((ResultSet) result, (Statement) proxy));
        }
        return result;
    }
}
