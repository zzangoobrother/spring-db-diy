package com.diy.framework.jdbc.pool;

import com.diy.framework.jdbc.DataSource;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class SimpleConnectionPool implements DataSource, AutoCloseable {

    private static final String SHUTDOWN_MESSAGE = "커넥션 풀이 종료되었습니다.";
    private static final int DEFAULT_MIN_IDLE = 0;
    private static final int DEFAULT_MAX_POOL_SIZE = 10;
    private static final Duration DEFAULT_CONNECTION_TIMEOUT = Duration.ofSeconds(3);
    private static final int VALIDATION_TIMEOUT_SECONDS = 1;

    private final DataSource dataSource;
    private final int minIdle;
    private final int maxPoolSize;
    private final Duration connectionTimeout;

    private final BlockingQueue<PoolEntry> idle = new LinkedBlockingQueue<>();

    private final Semaphore permits;

    private final AtomicBoolean shutdown = new AtomicBoolean(false);

    public SimpleConnectionPool(final DataSource dataSource) {
        this(dataSource, DEFAULT_MIN_IDLE, DEFAULT_MAX_POOL_SIZE, DEFAULT_CONNECTION_TIMEOUT);
    }

    public SimpleConnectionPool(final DataSource dataSource, final int maxPoolSize, final Duration connectionTimeout) {
        this(dataSource, DEFAULT_MIN_IDLE, maxPoolSize, connectionTimeout);
    }

    public SimpleConnectionPool(final DataSource dataSource, final int minIdle, final int maxPoolSize,
                                final Duration connectionTimeout) {
        if (maxPoolSize <= 0) {
            throw new IllegalArgumentException("maxPoolSize 는 1 이상이어야 합니다. maxPoolSize=" + maxPoolSize);
        }
        if (minIdle < 0 || minIdle > maxPoolSize) {
            throw new IllegalArgumentException(
                    "minIdle 은 0 이상 maxPoolSize 이하여야 합니다. minIdle=" + minIdle + ", maxPoolSize=" + maxPoolSize);
        }
        if (connectionTimeout == null || connectionTimeout.isNegative()) {
            throw new IllegalArgumentException("connectionTimeout 은 null 이거나 음수일 수 없습니다.");
        }
        this.dataSource = dataSource;
        this.minIdle = minIdle;
        this.maxPoolSize = maxPoolSize;
        this.connectionTimeout = connectionTimeout;
        this.permits = new Semaphore(maxPoolSize, true);
        warmUp();
    }

    private void warmUp() {
        try {
            for (int i = 0; i < minIdle; i++) {
                idle.offer(createEntry());
            }
        } catch (final SQLException | RuntimeException e) {
            closeIdle();
            throw new IllegalStateException("커넥션 풀 초기화(warm-up)에 실패했습니다. minIdle=" + minIdle, e);
        }
    }

    @Override
    public Connection getConnection() throws SQLException {
        checkNotShutdown();
        acquirePermit();

        final PoolEntry entry;
        try {
            if (shutdown.get()) {
                throw new SQLException(SHUTDOWN_MESSAGE);
            }
            entry = takeIdleOrCreate();
        } catch (final SQLException | RuntimeException e) {
            permits.release();
            throw e;
        }

        final ConnectionProxyHandler handler = new ConnectionProxyHandler(entry, this);
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class[]{Connection.class},
                handler);
    }

    private void checkNotShutdown() throws SQLException {
        if (shutdown.get()) {
            throw new SQLException(SHUTDOWN_MESSAGE);
        }
    }

    private void acquirePermit() throws SQLException {
        try {
            if (!permits.tryAcquire(connectionTimeout.toNanos(), TimeUnit.NANOSECONDS)) {
                throw new SQLException("커넥션을 획득하지 못했습니다. timeout=" + connectionTimeout.toMillis()
                        + "ms, maxPoolSize=" + maxPoolSize);
            }
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("커넥션 획득 대기 중 인터럽트되었습니다.", e);
        }
    }

    private PoolEntry takeIdleOrCreate() throws SQLException {
        PoolEntry entry;
        while ((entry = idle.poll()) != null) {
            if (isUsable(entry.physical())) {
                return entry;
            }
            closeQuietly(entry.physical());
        }

        return createEntry();
    }

    private PoolEntry createEntry() throws SQLException {
        final Connection physical = dataSource.getConnection();
        try {
            return new PoolEntry(physical, ConnectionState.capture(physical));
        } catch (final SQLException | RuntimeException e) {
            closeQuietly(physical);
            throw e;
        }
    }

    private boolean isUsable(final Connection connection) {
        try {
            return connection.isValid(VALIDATION_TIMEOUT_SECONDS);
        } catch (final SQLException e) {
            return false;
        }
    }

    void release(final PoolEntry entry) {
        final Connection physical = entry.physical();
        try {
            if (shutdown.get()) {
                closeQuietly(physical);
                return;
            }
            resetState(physical, entry.defaults());
            idle.offer(entry);

            if (shutdown.get()) {
                closeIdle();
            }
        } catch (final SQLException e) {
            closeQuietly(physical);
        } finally {
            permits.release();
        }
    }

    private void resetState(final Connection physical, final ConnectionState defaults) throws SQLException {
        if (!physical.getAutoCommit()) {
            physical.rollback();
        }
        if (physical.getAutoCommit() != defaults.autoCommit()) {
            physical.setAutoCommit(defaults.autoCommit());
        }
        if (physical.isReadOnly() != defaults.readOnly()) {
            physical.setReadOnly(defaults.readOnly());
        }
        if (physical.getTransactionIsolation() != defaults.transactionIsolation()) {
            physical.setTransactionIsolation(defaults.transactionIsolation());
        }
        if (!Objects.equals(physical.getCatalog(), defaults.catalog())) {
            physical.setCatalog(defaults.catalog());
        }
        if (!Objects.equals(physical.getSchema(), defaults.schema())) {
            physical.setSchema(defaults.schema());
        }
        physical.clearWarnings();
    }

    @Override
    public void close() {
        shutdown.set(true);
        closeIdle();
    }

    private void closeIdle() {
        PoolEntry entry;
        while ((entry = idle.poll()) != null) {
            closeQuietly(entry.physical());
        }
    }

    private void closeQuietly(final Connection connection) {
        try {
            connection.close();
        } catch (final SQLException ignored) {
        }
    }

    int idleCount() {
        return idle.size();
    }

    int availablePermits() {
        return permits.availablePermits();
    }
}
