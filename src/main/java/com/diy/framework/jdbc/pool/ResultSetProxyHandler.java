package com.diy.framework.jdbc.pool;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.ResultSet;
import java.sql.Statement;

class ResultSetProxyHandler implements InvocationHandler {

    private final ResultSet resultSet;
    private final Statement statementProxy;

    ResultSetProxyHandler(final ResultSet resultSet, final Statement statementProxy) {
        this.resultSet = resultSet;
        this.statementProxy = statementProxy;
    }

    @Override
    public Object invoke(final Object proxy, final Method method, final Object[] args) throws Throwable {
        if (method.getDeclaringClass() == Object.class) {
            return switch (method.getName()) {
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> "ResultSetProxy[" + resultSet + "]";
            };
        }
        if ("getStatement".equals(method.getName())) {
            return statementProxy;
        }
        try {
            return method.invoke(resultSet, args);
        } catch (final InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
