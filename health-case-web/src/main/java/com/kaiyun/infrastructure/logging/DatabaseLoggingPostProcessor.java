package com.kaiyun.infrastructure.logging;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static com.kaiyun.infrastructure.logging.DatabaseOperationLog.describe;
import static com.kaiyun.infrastructure.logging.DatabaseOperationLog.jdbc;

/** 在连接池完成配置后包装应用数据源，MyBatis、JdbcTemplate 和初始化脚本共用一次拦截。 */
@Component
public class DatabaseLoggingPostProcessor implements BeanPostProcessor {
    private static final AtomicLong CONNECTIONS = new AtomicLong();

    @Override
    public Object postProcessAfterInitialization(Object bean, String name) {
        if (!(bean instanceof DataSource) || bean instanceof LoggedSource) return bean;
        return new LoggedSource((DataSource) bean);
    }

    private static final class LoggedSource extends DelegatingDataSource {
        LoggedSource(DataSource source) {
            super(source);
        }

        @Override public Connection getConnection() throws SQLException {
            return connect(false, null, null);
        }

        @Override public Connection getConnection(String user, String password) throws SQLException {
            return connect(true, user, password);
        }

        private Connection connect(boolean credentials, String user, String password) throws SQLException {
            long id = CONNECTIONS.incrementAndGet();
            long start = System.nanoTime();
            Connection target;
            try {
                target = credentials ? super.getConnection(user, password) : super.getConnection();
            } catch (SQLException | RuntimeException failure) {
                jdbc(id, "CONNECT", start, failure);
                throw failure;
            }
            return proxy(Connection.class, (connection, method, args) -> {
                String name = method.getName();
                if ("commit".equals(name) || "rollback".equals(name)) {
                    String action = "commit".equals(name) ? "COMMIT" : args == null ? "ROLLBACK" : "ROLLBACK_SAVEPOINT";
                    return execute(id, target, method, args, action);
                }
                if ("getMetaData".equals(name)) {
                    DatabaseMetaData metadata = target.getMetaData();
                    return proxy(DatabaseMetaData.class, (self, read, params) -> {
                        if ("getConnection".equals(read.getName())) return connection;
                        if (read.getReturnType() == ResultSet.class) {
                            return execute(id, metadata, read, params, "METADATA method=" + read.getName());
                        }
                        return invoke(metadata, read, params);
                    });
                }
                if (!Statement.class.isAssignableFrom(method.getReturnType())) return invoke(target, method, args);
                String sql = args == null || args.length == 0 || !(args[0] instanceof String) ? null : (String) args[0];
                long prepareStart = System.nanoTime();
                Statement statement;
                try {
                    statement = (Statement) invoke(target, method, args);
                } catch (Throwable failure) {
                    jdbc(id, describe(sql) + " phase=prepare", prepareStart, failure);
                    throw failure;
                }
                return statementProxy(id, (Connection) connection, statement, sql);
            });
        }
    }

    /** 只在实际执行时记录。普通 Statement 的批次可能包含多种操作，预编译批次只需描述一次。 */
    private static Statement statementProxy(long id, Connection connection, Statement statement, String sql) {
        Class<? extends Statement> type = statement instanceof CallableStatement ? CallableStatement.class
                : statement instanceof PreparedStatement ? PreparedStatement.class : Statement.class;
        return proxy(type, new InvocationHandler() {
            private final Set<String> operations = new LinkedHashSet<>();
            private int size;

            @Override
            public Object invoke(Object self, Method method, Object[] args) throws Throwable {
                String name = method.getName();
                if ("getConnection".equals(name)) return connection;
                String query = args != null && args.length > 0 && args[0] instanceof String ? (String) args[0] : sql;
                if ("addBatch".equals(name)) {
                    long start = System.nanoTime();
                    try {
                        Object value = DatabaseLoggingPostProcessor.invoke(statement, method, args);
                        if (size++ == 0 || args != null) operations.add(describe(query));
                        return value;
                    } catch (Throwable failure) {
                        jdbc(id, describe(query) + " phase=addBatch", start, failure);
                        throw failure;
                    }
                }
                if ("clearBatch".equals(name)) reset();
                if ("executeBatch".equals(name) || "executeLargeBatch".equals(name)) {
                    try {
                        return execute(id, statement, method, args,
                                "BATCH size=" + size + " statements=[" + String.join(" | ", operations) + "]");
                    } finally {
                        reset();
                    }
                }
                if (name.startsWith("execute")) return execute(id, statement, method, args, describe(query));
                return DatabaseLoggingPostProcessor.invoke(statement, method, args);
            }

            private void reset() {
                size = 0;
                operations.clear();
            }
        });
    }

    private static Object execute(long id, Object target, Method method, Object[] args, String operation) throws Throwable {
        long start = System.nanoTime();
        Object result;
        try {
            result = invoke(target, method, args);
        } catch (Throwable failure) {
            jdbc(id, operation, start, failure);
            throw failure;
        }
        if (result instanceof Number) {
            operation += " affected=" + result;
        } else if (Boolean.FALSE.equals(result) && target instanceof Statement) {
            // MyBatis 的增删改使用 execute()，返回布尔值，行数由 JDBC 单独提供。
            try {
                int count = ((Statement) target).getUpdateCount();
                if (count >= 0) operation += " affected=" + count;
            } catch (SQLException | RuntimeException ignored) {
                // 驱动不提供行数时仍保留原有执行结果。
            }
        }
        jdbc(id, operation, start, null);
        return result;
    }

    /** 保留 JDBC 原始异常及包装器语义，Spring 仍可根据 SQLState 翻译异常和回滚。 */
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (self, method, args) -> {
            if ("equals".equals(method.getName())) return self == args[0];
            if ("hashCode".equals(method.getName())) return System.identityHashCode(self);
            if ("unwrap".equals(method.getName()) && ((Class<?>) args[0]).isInstance(self)) return self;
            return handler.invoke(self, method, args);
        }));
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException error) {
            throw error.getCause();
        }
    }
}
