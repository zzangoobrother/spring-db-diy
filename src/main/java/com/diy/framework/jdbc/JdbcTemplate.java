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

    // 사용 중인 DataSource 를 반환한다 (같은 커넥션 풀 공유 여부 검증용)
    public DataSource getDataSource() {
        return dataSource;
    }

    public int update(String sql, Object... args) throws SQLException {
        return update(conn -> conn.prepareStatement(sql), args);
    }

    private int update(PreparedStatementCreator psc, Object... args) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = psc.createPreparedStatement(conn)) {
            bindArgs(pstmt, args);
            return pstmt.executeUpdate();
        }
    }

    public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) throws SQLException {
        return query(conn -> conn.prepareStatement(sql), rowMapper, args);
    }

    private <T> List<T> query(PreparedStatementCreator psc, RowMapper<T> rowMapper, Object... args) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = psc.createPreparedStatement(conn)) {
            bindArgs(pstmt, args);

            try (ResultSet rs = pstmt.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (rs.next()) {
                    results.add(rowMapper.mapRow(rs));
                }
                return results;
            }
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
