package com.diy.framework.jdbc;

import com.diy.framework.context.annotation.Bean;
import com.diy.framework.context.annotation.Component;
import com.diy.framework.jdbc.pool.SimpleConnectionPool;

import java.time.Duration;

@Component
public class DataSourceConfig {

    private static final String URL =
            "jdbc:h2:mem:test;MODE=MySQL;DB_CLOSE_DELAY=-1";
    private static final String USERNAME = "sa";
    private static final String PASSWORD = "";
    private static final int MAX_POOL_SIZE = 10;
    private static final Duration CONNECTION_TIMEOUT = Duration.ofSeconds(3);

    @Bean
    public DataSource dataSource() {
        return new SimpleConnectionPool(
                new DriverManagerDataSource(URL, USERNAME, PASSWORD), MAX_POOL_SIZE, CONNECTION_TIMEOUT);
    }
}
