package com.diy.app;

import com.diy.framework.context.ApplicationContext;
import com.diy.framework.jdbc.DataSource;
import com.diy.framework.jdbc.JdbcTemplate;
import com.diy.framework.jdbc.pool.SimpleConnectionPool;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class DataSourceConfigTest {

    @Test
    @DisplayName("DataSourceConfig 가 DataSource 빈으로 커넥션 풀을 등록하고 커넥션을 열 수 있다.")
    void dataSourceBean() throws SQLException {
        final ApplicationContext context = new ApplicationContext("com.diy.app");
        context.initialize();

        final DataSource dataSource = context.getBean(DataSource.class);

        assertThat(dataSource).isInstanceOf(SimpleConnectionPool.class);
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.isValid(1)).isTrue();
        }
    }

    @Test
    @DisplayName("JdbcTemplate 빈은 DataSource 빈과 같은 인스턴스(같은 커넥션 풀)를 사용한다.")
    void jdbcTemplateSharesDataSource() {
        final ApplicationContext context = new ApplicationContext("com.diy.app");
        context.initialize();

        final JdbcTemplate jdbcTemplate = context.getBean(JdbcTemplate.class);

        assertThat(jdbcTemplate).isNotNull();
        assertThat(jdbcTemplate.getDataSource()).isSameAs(context.getBean(DataSource.class));
    }

    @Test
    @DisplayName("MemberService 는 인터페이스 타입(PlatformTransactionManager)으로 생성자 주입된다.")
    void memberServiceInjected() {
        final ApplicationContext context = new ApplicationContext("com.diy.app");
        context.initialize();

        assertThat(context.getBean(MemberService.class)).isNotNull();
    }
}
