package com.diy.app;

import com.diy.framework.context.annotation.Bean;
import com.diy.framework.context.annotation.Component;
import com.diy.framework.jdbc.DataSource;
import com.diy.framework.jdbc.DataSourceTransactionManager;
import com.diy.framework.jdbc.DriverManagerDataSource;
import com.diy.framework.jdbc.JdbcTemplate;
import com.diy.framework.jdbc.NamedParameterJdbcTemplate;
import com.diy.framework.jdbc.pool.SimpleConnectionPool;
import com.diy.framework.transaction.PlatformTransactionManager;

import java.time.Duration;

@Component
public class DataSourceConfig {

    private static final String URL =
            "jdbc:h2:mem:test;MODE=MySQL;DB_CLOSE_DELAY=-1";
    private static final String USERNAME = "sa";
    private static final String PASSWORD = "";
    private static final int MIN_IDLE = 5;
    private static final int MAX_POOL_SIZE = 10;
    private static final Duration CONNECTION_TIMEOUT = Duration.ofSeconds(3);

    @Bean
    public DataSource dataSource() {
        return new SimpleConnectionPool(
                new DriverManagerDataSource(URL, USERNAME, PASSWORD), MIN_IDLE, MAX_POOL_SIZE, CONNECTION_TIMEOUT);
    }

    @Bean
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean
    public NamedParameterJdbcTemplate namedParameterJdbcTemplate(JdbcTemplate jdbcTemplate) {
        return new NamedParameterJdbcTemplate(jdbcTemplate);
    }

    @Bean
    public PlatformTransactionManager transactionManager(DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }
}
