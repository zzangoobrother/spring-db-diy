package com.diy.framework.jdbc.pool;

import com.diy.framework.jdbc.DriverManagerDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.*;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SimpleConnectionPoolTest {

    private static final String URL = "jdbc:h2:mem:pool_test;DB_CLOSE_DELAY=-1";

    private SimpleConnectionPool pool;

    private final List<SimpleConnectionPool> createdPools = new ArrayList<>();

    @BeforeEach
    void setUp() {
        pool = new SimpleConnectionPool(
                new DriverManagerDataSource(URL, "sa", ""));
        createdPools.add(pool);
    }

    @AfterEach
    void tearDown() {
        createdPools.forEach(SimpleConnectionPool::close);
    }

    private Connection physicalOf(final Connection proxy) {
        return ((ConnectionProxyHandler) Proxy.getInvocationHandler(proxy)).getConnection();
    }

    @Test
    @DisplayName("빌리고 close 한 뒤 다시 빌리면 같은 물리 커넥션이 재사용된다.")
    void reusePhysicalConnection() throws SQLException {
        final Connection first = pool.getConnection();
        final Connection firstPhysical = physicalOf(first);
        first.close();

        try (Connection second = pool.getConnection()) {
            assertThat(physicalOf(second)).isSameAs(firstPhysical);
            assertThat(second).isNotSameAs(first);
        }
    }

    @Test
    @DisplayName("close 해도 물리 커넥션은 닫히지 않고 프록시만 닫힌 상태가 된다.")
    void closeKeepsPhysicalOpen() throws SQLException {
        final Connection connection = pool.getConnection();
        final Connection physical = physicalOf(connection);

        connection.close();

        assertThat(connection.isClosed()).isTrue();
        assertThat(physical.isClosed()).isFalse();
    }

    @Test
    @DisplayName("close 를 두 번 호출해도 대기열에는 한 번만 들어간다.")
    void doubleCloseReleasesOnce() throws SQLException {
        final Connection connection = pool.getConnection();

        connection.close();
        connection.close();

        assertThat(pool.idleCount()).isEqualTo(1);
        try (Connection a = pool.getConnection();
             Connection b = pool.getConnection()) {
            assertThat(physicalOf(a)).isNotSameAs(physicalOf(b));
        }
    }

    @Test
    @DisplayName("반납한 프록시를 사용하면 SQLException 이 발생한다.")
    void useAfterCloseFails() throws SQLException {
        final Connection connection = pool.getConnection();
        connection.close();

        assertThatThrownBy(connection::createStatement)
                .isInstanceOf(SQLException.class)
                .hasMessage("이미 반납된 커넥션입니다.");
    }

    @Test
    @DisplayName("물리 커넥션의 SQLException 이 감싸지지 않고 그대로 전달된다.")
    void sqlExceptionPassesThrough() throws SQLException {
        try (Connection connection = pool.getConnection();
             Statement statement = connection.createStatement()) {
            assertThatThrownBy(() -> statement.execute("잘못된 SQL"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> connection.prepareStatement("잘못된 SQL"))
                    .isInstanceOf(SQLException.class)
                    .isNotInstanceOf(java.lang.reflect.UndeclaredThrowableException.class);
        }
    }

    @Test
    @DisplayName("반환된 커넥션으로 실제 쿼리가 동작한다.")
    void queryWorks() throws SQLException {
        try (Connection connection = pool.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("select 1")) {
            assertThat(resultSet.next()).isTrue();
            assertThat(resultSet.getInt(1)).isEqualTo(1);
        }
    }

    private SimpleConnectionPool poolOf(final int maxPoolSize, final Duration timeout) {
        final SimpleConnectionPool created =
                new SimpleConnectionPool(new DriverManagerDataSource(URL, "sa", ""), maxPoolSize, timeout);
        createdPools.add(created);
        return created;
    }

    @Test
    @DisplayName("최대 개수를 모두 빌린 상태에서 추가로 빌리면 타임아웃 후 SQLException 이 발생한다.")
    void timeoutWhenExhausted() throws SQLException {
        final SimpleConnectionPool limited = poolOf(2, Duration.ofMillis(200));
        try (Connection first = limited.getConnection();
             Connection second = limited.getConnection()) {
            final long start = System.nanoTime();
            assertThatThrownBy(limited::getConnection)
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("커넥션을 획득하지 못했습니다");
            final long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

            assertThat(elapsedMillis).isGreaterThanOrEqualTo(190);
        }
    }

    @Test
    @DisplayName("하나를 반납하면 다시 빌릴 수 있다.")
    void borrowAgainAfterRelease() throws SQLException {
        final SimpleConnectionPool limited = poolOf(2, Duration.ofMillis(200));
        final Connection first = limited.getConnection();
        try (Connection second = limited.getConnection()) {
            first.close();

            try (Connection third = limited.getConnection()) {
                assertThat(third).isNotNull();
            }
        }
    }

    @Test
    @DisplayName("close 를 두 번 호출해도 퍼밋이 최대 개수를 넘지 않는다.")
    void doubleCloseKeepsPermitsWithinMax() throws SQLException {
        final SimpleConnectionPool limited = poolOf(2, Duration.ofMillis(200));
        final Connection connection = limited.getConnection();

        connection.close();
        connection.close();

        assertThat(limited.availablePermits()).isEqualTo(2);
    }

    @Test
    @DisplayName("물리 커넥션 생성이 실패해도 퍼밋은 반환된다.")
    void permitReturnedWhenCreationFails() {
        final SimpleConnectionPool failing = new SimpleConnectionPool(
                () -> {
                    throw new SQLException("생성 실패");
                }, 2, Duration.ofMillis(200));

        assertThatThrownBy(failing::getConnection).isInstanceOf(SQLException.class);
        assertThatThrownBy(failing::getConnection).isInstanceOf(SQLException.class);

        assertThat(failing.availablePermits()).isEqualTo(2);
    }

    @Test
    @DisplayName("대기 중인 스레드는 다른 스레드가 반납하면 커넥션을 받는다.")
    void waiterReceivesReleasedConnection() throws Exception {
        final SimpleConnectionPool limited = poolOf(1, Duration.ofSeconds(5));
        final Connection held = limited.getConnection();
        final CountDownLatch waiting = new CountDownLatch(1);

        final ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            final Future<Connection> waiter = executor.submit(() -> {
                waiting.countDown();
                return limited.getConnection();
            });
            assertThat(waiting.await(2, TimeUnit.SECONDS)).isTrue();
            Thread.sleep(100); // 대기자가 실제로 블로킹되도록 잠시 둔다.
            assertThat(waiter.isDone()).isFalse();

            held.close();

            try (Connection received = waiter.get(3, TimeUnit.SECONDS)) {
                assertThat(physicalOf(received)).isNotNull();
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("여러 스레드가 동시에 빌리고 반납해도 물리 커넥션은 최대 개수를 넘지 않고 퍼밋이 새지 않는다.")
    void concurrentBorrowAndRelease() throws Exception {
        final int maxPoolSize = 5;
        final SimpleConnectionPool limited = poolOf(maxPoolSize, Duration.ofSeconds(10));
        final Set<Connection> physicals = ConcurrentHashMap.newKeySet();
        final ExecutorService executor = Executors.newFixedThreadPool(20);
        try {
            final List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < 20; t++) {
                futures.add(executor.submit(() -> {
                    for (int i = 0; i < 20; i++) {
                        try (Connection connection = limited.getConnection();
                             Statement statement = connection.createStatement();
                             ResultSet resultSet = statement.executeQuery("select 1")) {
                            physicals.add(physicalOf(connection));
                            assertThat(resultSet.next()).isTrue();
                        }
                    }
                    return null;
                }));
            }
            for (final Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS); // 예외가 있으면 여기서 던져진다.
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(physicals.size()).isLessThanOrEqualTo(maxPoolSize);
        assertThat(limited.availablePermits()).isEqualTo(maxPoolSize);
    }

    @Test
    @DisplayName("반납한 프록시에서 unwrap 을 호출하면 SQLException 이 발생한다.")
    void unwrapAfterCloseFails() throws SQLException {
        final Connection connection = pool.getConnection();
        connection.close();

        assertThatThrownBy(() -> connection.unwrap(Connection.class))
                .isInstanceOf(SQLException.class)
                .hasMessage("이미 반납된 커넥션입니다.");
    }

    @Test
    @DisplayName("커밋하지 않고 반납하면 롤백되고 autoCommit 이 복구된다.")
    void rollbackOnRelease() throws SQLException {
        try (Connection setup = pool.getConnection(); Statement statement = setup.createStatement()) {
            statement.execute("create table if not exists pool_rollback(id int)");
            statement.execute("delete from pool_rollback");
        }

        final Connection dirty = pool.getConnection();
        dirty.setAutoCommit(false);
        try (Statement statement = dirty.createStatement()) {
            statement.execute("insert into pool_rollback values (1)");
        }
        dirty.close();

        try (Connection next = pool.getConnection();
             Statement statement = next.createStatement();
             ResultSet resultSet = statement.executeQuery("select count(*) from pool_rollback")) {
            assertThat(next.getAutoCommit()).isTrue();
            assertThat(resultSet.next()).isTrue();
            assertThat(resultSet.getInt(1)).isZero();
        }
    }

    @Test
    @DisplayName("닫혀 버린 물리 커넥션은 폐기되고 다음 대여에서 새 커넥션이 만들어진다.")
    void brokenConnectionIsDiscarded() throws SQLException {
        final Connection broken = pool.getConnection();
        final Connection brokenPhysical = physicalOf(broken);
        brokenPhysical.close();
        broken.close();

        assertThat(pool.availablePermits()).isEqualTo(10);

        try (Connection next = pool.getConnection();
             Statement statement = next.createStatement();
             ResultSet resultSet = statement.executeQuery("select 1")) {
            assertThat(physicalOf(next)).isNotSameAs(brokenPhysical);
            assertThat(resultSet.next()).isTrue();
        }
        assertThat(pool.availablePermits()).isEqualTo(10);
    }

    @Test
    @DisplayName("풀을 종료하면 대기열의 물리 커넥션이 닫히고 이후 대여는 실패하며 close 는 반복해도 안전하다.")
    void closePool() throws SQLException {
        final Connection connection = pool.getConnection();
        final Connection physical = physicalOf(connection);
        connection.close();
        assertThat(pool.idleCount()).isEqualTo(1);

        pool.close();
        pool.close();

        assertThat(physical.isClosed()).isTrue();
        assertThat(pool.idleCount()).isZero();
        assertThatThrownBy(pool::getConnection)
                .isInstanceOf(SQLException.class)
                .hasMessage("커넥션 풀이 종료되었습니다.");
    }

    @Test
    @DisplayName("풀 종료 후 반납된 커넥션은 대기열에 들어가지 않고 물리적으로 닫힌다.")
    void releaseAfterShutdownClosesPhysical() throws SQLException {
        final Connection connection = pool.getConnection();
        final Connection physical = physicalOf(connection);

        pool.close();
        connection.close();

        assertThat(physical.isClosed()).isTrue();
        assertThat(pool.idleCount()).isZero();
        assertThat(pool.availablePermits()).isEqualTo(10);
    }

    private static class CountingDataSource implements com.diy.framework.jdbc.DataSource {
        private final com.diy.framework.jdbc.DataSource delegate = new DriverManagerDataSource(URL, "sa", "");
        private final List<Connection> created = new ArrayList<>();

        @Override
        public Connection getConnection() throws SQLException {
            final Connection connection = delegate.getConnection();
            created.add(connection);
            return connection;
        }
    }

    @Test
    @DisplayName("minIdle 만큼 물리 커넥션이 생성 직후 미리 만들어진다.")
    void warmUpCreatesMinIdle() {
        final CountingDataSource counting = new CountingDataSource();

        final SimpleConnectionPool warmed = new SimpleConnectionPool(counting, 3, 5, Duration.ofMillis(200));
        createdPools.add(warmed);

        assertThat(counting.created).hasSize(3);
        assertThat(warmed.idleCount()).isEqualTo(3);
        assertThat(warmed.availablePermits()).isEqualTo(5);
    }

    @Test
    @DisplayName("warm-up 된 커넥션은 첫 대여 때 새로 만들지 않고 재사용한다.")
    void warmedConnectionIsReused() throws SQLException {
        final CountingDataSource counting = new CountingDataSource();
        final SimpleConnectionPool warmed = new SimpleConnectionPool(counting, 2, 5, Duration.ofMillis(200));
        createdPools.add(warmed);

        try (Connection connection = warmed.getConnection()) {
            assertThat(counting.created).hasSize(2);
            assertThat(counting.created).contains(physicalOf(connection));
        }
    }

    @Test
    @DisplayName("minIdle 이 음수이거나 maxPoolSize 보다 크면 예외가 발생한다.")
    void invalidMinIdle() {
        final com.diy.framework.jdbc.DataSource ds = new DriverManagerDataSource(URL, "sa", "");

        assertThatThrownBy(() -> new SimpleConnectionPool(ds, -1, 5, Duration.ofMillis(200)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SimpleConnectionPool(ds, 6, 5, Duration.ofMillis(200)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("warm-up 도중 생성이 실패하면 예외가 나고 앞서 만든 커넥션은 모두 닫힌다.")
    void warmUpFailureClosesCreated() {
        final CountingDataSource counting = new CountingDataSource();
        final int[] calls = {0};

        assertThatThrownBy(() -> new SimpleConnectionPool(() -> {
            if (++calls[0] == 3) {
                throw new SQLException("생성 실패");
            }
            return counting.getConnection();
        }, 5, 5, Duration.ofMillis(200)))
                .isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(SQLException.class);

        assertThat(counting.created).hasSize(2);
        assertThat(counting.created).allSatisfy(c -> assertThat(c.isClosed()).isTrue());
    }

    @Test
    @DisplayName("풀을 종료하면 warm-up 된 유휴 커넥션도 물리적으로 닫힌다.")
    void closeClosesWarmedConnections() {
        final CountingDataSource counting = new CountingDataSource();
        final SimpleConnectionPool warmed = new SimpleConnectionPool(counting, 3, 5, Duration.ofMillis(200));

        warmed.close();

        assertThat(counting.created).hasSize(3);
        assertThat(counting.created).allSatisfy(c -> assertThat(c.isClosed()).isTrue());
        assertThat(warmed.idleCount()).isZero();
    }

    private StatementProxyHandler handlerOf(final Statement statementProxy) {
        return (StatementProxyHandler) Proxy.getInvocationHandler(statementProxy);
    }

    private ConnectionProxyHandler handlerOf(final Connection connectionProxy) {
        return (ConnectionProxyHandler) Proxy.getInvocationHandler(connectionProxy);
    }

    @Test
    @DisplayName("statement.getConnection() 은 커넥션 프록시를 돌려주고, 닫아도 물리 커넥션은 열려 있다.")
    void statementGetConnectionReturnsProxy() throws SQLException {
        final Connection connection = pool.getConnection();
        final Connection physical = physicalOf(connection);
        final Statement statement = connection.createStatement();

        assertThat(statement.getConnection()).isSameAs(connection);
        statement.getConnection().close();

        assertThat(connection.isClosed()).isTrue();
        assertThat(physical.isClosed()).isFalse();
        assertThat(pool.idleCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("resultSet.getStatement() 는 Statement 프록시를 돌려주고 그 getConnection() 도 커넥션 프록시다.")
    void resultSetGetStatementReturnsProxy() throws SQLException {
        try (Connection connection = pool.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("select 1")) {
            assertThat(resultSet.getStatement()).isSameAs(statement);
            assertThat(resultSet.getStatement().getConnection()).isSameAs(connection);
        }
    }

    @Test
    @DisplayName("Statement 를 닫지 않고 커넥션을 반납하면 물리 Statement 가 닫힌다.")
    void unclosedStatementClosedOnRelease() throws SQLException {
        final Connection connection = pool.getConnection();
        final Statement statement = connection.createStatement();
        final Statement physicalStatement = handlerOf(statement).getStatement();
        final ConnectionProxyHandler handler = handlerOf(connection);
        assertThat(handler.openStatementCount()).isEqualTo(1);

        connection.close();

        assertThat(physicalStatement.isClosed()).isTrue();
        assertThat(handler.openStatementCount()).isZero();
    }

    @Test
    @DisplayName("Statement 를 직접 닫으면 열린 Statement 목록에서 빠지고 중복 close 도 안전하다.")
    void closingStatementRemovesFromOpenList() throws SQLException {
        try (Connection connection = pool.getConnection()) {
            final ConnectionProxyHandler handler = handlerOf(connection);
            final Statement first = connection.createStatement();
            final Statement second = connection.createStatement();
            assertThat(handler.openStatementCount()).isEqualTo(2);

            first.close();
            first.close();

            assertThat(handler.openStatementCount()).isEqualTo(1);
            assertThat(handlerOf(first).getStatement().isClosed()).isTrue();
            assertThat(handlerOf(second).getStatement().isClosed()).isFalse();
        }
    }

    @Test
    @DisplayName("PreparedStatement 프록시로 파라미터 바인딩 쿼리가 동작한다.")
    void preparedStatementProxyWorks() throws SQLException {
        try (Connection connection = pool.getConnection();
             PreparedStatement statement = connection.prepareStatement("select ?")) {
            statement.setInt(1, 42);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                assertThat(resultSet.getInt(1)).isEqualTo(42);
                assertThat(resultSet.getStatement()).isSameAs(statement);
            }
            assertThat(statement.getConnection()).isSameAs(connection);
        }
    }

    @Test
    @DisplayName("격리 수준과 스키마를 바꾸고 반납해도 다음 사용자에게는 기본값이 돌아온다.")
    void stateResetOnRelease() throws SQLException {
        try (Connection setup = pool.getConnection(); Statement statement = setup.createStatement()) {
            statement.execute("create schema if not exists other_schema");
        }

        final Connection dirty = pool.getConnection();
        final Connection physical = physicalOf(dirty);
        final ConnectionState defaults = ConnectionState.capture(physical);

        dirty.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
        dirty.setSchema("OTHER_SCHEMA");
        assertThat(physical.getTransactionIsolation()).isEqualTo(Connection.TRANSACTION_SERIALIZABLE);
        assertThat(physical.getSchema()).isEqualTo("OTHER_SCHEMA");
        dirty.close();

        try (Connection next = pool.getConnection()) {
            assertThat(physicalOf(next)).isSameAs(physical);
            assertThat(physical.getTransactionIsolation()).isEqualTo(defaults.transactionIsolation());
            assertThat(physical.getSchema()).isEqualTo(defaults.schema()).isNotEqualTo("OTHER_SCHEMA");
            assertThat(ConnectionState.capture(physical)).isEqualTo(defaults);
        }
    }
}
