package com.diy.framework.transaction.support;

import com.diy.framework.transaction.PlatformTransactionManager;
import com.diy.framework.transaction.TransactionException;
import com.diy.framework.transaction.TransactionStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransactionTemplateTest {

    private final RecordingTransactionManager manager = new RecordingTransactionManager();
    private final TransactionTemplate template = new TransactionTemplate(manager);

    @Test
    @DisplayName("execute 는 콜백 결과를 반환하고 커밋한다.")
    void executeCommitsAndReturnsResult() {
        String result = template.execute(status -> "ok");

        assertThat(result).isEqualTo("ok");
        assertThat(manager.calls).containsExactly("begin", "commit");
    }

    @Test
    @DisplayName("executeWithoutResult 는 콜백을 실행하고 커밋한다.")
    void executeWithoutResultCommits() {
        List<String> executed = new ArrayList<>();

        template.executeWithoutResult(status -> executed.add("run"));

        assertThat(executed).containsExactly("run");
        assertThat(manager.calls).containsExactly("begin", "commit");
    }

    @Test
    @DisplayName("런타임 예외는 롤백 후 그대로 다시 던진다.")
    void runtimeExceptionRollsBackAndRethrows() {
        IllegalStateException cause = new IllegalStateException("boom");

        assertThatThrownBy(() -> template.executeWithoutResult(status -> { throw cause; }))
                .isSameAs(cause);
        assertThat(manager.calls).containsExactly("begin", "rollback");
    }

    @Test
    @DisplayName("Error 도 롤백 후 그대로 다시 던진다.")
    void errorRollsBackAndRethrows() {
        AssertionError cause = new AssertionError("fatal");

        assertThatThrownBy(() -> template.executeWithoutResult(status -> { throw cause; }))
                .isSameAs(cause);
        assertThat(manager.calls).containsExactly("begin", "rollback");
    }

    @Test
    @DisplayName("checked 예외는 롤백 후 TransactionException 으로 감싸 던진다.")
    void checkedExceptionIsWrapped() {
        SQLException cause = new SQLException("db");

        assertThatThrownBy(() -> template.executeWithoutResult(status -> { throw cause; }))
                .isInstanceOf(TransactionException.class)
                .hasCause(cause);
        assertThat(manager.calls).containsExactly("begin", "rollback");
    }

    @Test
    @DisplayName("롤백이 실패해도 원래 예외가 전파되고 롤백 예외는 suppressed 로 남는다.")
    void rollbackFailureIsSuppressed() {
        manager.failOnRollback = true;
        IllegalStateException cause = new IllegalStateException("boom");

        assertThatThrownBy(() -> template.executeWithoutResult(status -> { throw cause; }))
                .isSameAs(cause);
        assertThat(cause.getSuppressed()).hasSize(1);
        assertThat(cause.getSuppressed()[0]).isInstanceOf(TransactionException.class);
    }

    @Test
    @DisplayName("콜백 안에서 이미 완료된 트랜잭션은 예외가 나도 다시 롤백하지 않는다.")
    void completedStatusIsNotRolledBackAgain() {
        IllegalStateException cause = new IllegalStateException("boom");

        assertThatThrownBy(() -> template.executeWithoutResult(status -> {
            manager.rollback(status);
            throw cause;
        })).isSameAs(cause);
        assertThat(manager.calls).containsExactly("begin", "rollback");
    }

    @Test
    @DisplayName("커밋이 실패하면 롤백하지 않고 커밋 예외를 그대로 던진다.")
    void commitFailureIsPropagatedWithoutRollback() {
        manager.failOnCommit = true;

        assertThatThrownBy(() -> template.execute(status -> "ok"))
                .isInstanceOf(TransactionException.class)
                .hasMessage("commit 실패");
        assertThat(manager.calls).containsExactly("begin", "commit");
    }

    private static class RecordingTransactionManager implements PlatformTransactionManager {
        final List<String> calls = new ArrayList<>();
        boolean failOnCommit;
        boolean failOnRollback;

        @Override
        public TransactionStatus getTransaction() {
            calls.add("begin");
            return new TransactionStatus();
        }

        @Override
        public void commit(TransactionStatus status) {
            status.setCompleted();
            calls.add("commit");
            if (failOnCommit) {
                throw new TransactionException("commit 실패", null);
            }
        }

        @Override
        public void rollback(TransactionStatus status) {
            status.setCompleted();
            calls.add("rollback");
            if (failOnRollback) {
                throw new TransactionException("rollback 실패", null);
            }
        }
    }
}
