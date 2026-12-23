package com.diy.framework.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcTemplate {
    private final DataSource dataSource;

    public JdbcTemplate(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public DataSource getDataSource() {
        return dataSource;
    }

    public int update(String sql, Object... args) throws SQLException {
        return execute(conn -> conn.prepareStatement(sql), args, PreparedStatement::executeUpdate);
    }

    public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) throws SQLException {
        return execute(conn -> conn.prepareStatement(sql), args, pstmt -> {
            try (ResultSet rs = pstmt.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (rs.next()) {
                    results.add(rowMapper.mapRow(rs));
                }
                return results;
            }
        });
    }

    private <T> T execute(PreparedStatementCreator psc, Object[] args, PreparedStatementCallback<T> action) throws SQLException {
        Connection conn = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement pstmt = psc.createPreparedStatement(conn)) {
            bindArgs(pstmt, args);
            return action.doInPreparedStatement(pstmt);
        } finally {
            DataSourceUtils.releaseConnection(conn, dataSource);
        }
    }

    public <T> Optional<T> queryForObject(String sql, RowMapper<T> rowMapper, Object... args) throws SQLException {
        List<T> results = query(sql, rowMapper, args);
        if (results.size() > 1) {
            throw new IllegalStateException("결과가 1건을 초과합니다.");
        }
        return results.stream().findFirst();
    }

    private void bindArgs(PreparedStatement pstmt, Object[] args) throws SQLException {
        for (int i = 0; i < args.length; i++) {
            pstmt.setObject(i + 1, args[i]);
        }
    }
}
