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

    public int update(PreparedStatementCreator psc) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = psc.createPreparedStatement(conn)) {
            return pstmt.executeUpdate();
        }
    }

    public <T> List<T> query(PreparedStatementCreator psc, RowMapper<T> rowMapper) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = psc.createPreparedStatement(conn);
             ResultSet rs = pstmt.executeQuery()) {
            List<T> results = new ArrayList<>();
            while (rs.next()) {
                results.add(rowMapper.mapRow(rs));
            }
            return results;
        }
    }

    public <T> Optional<T> queryForObject(PreparedStatementCreator psc, RowMapper<T> rowMapper) throws SQLException {
        List<T> results = query(psc, rowMapper);
        if (results.size() > 1) {
            throw new IllegalStateException("결과가 1건을 초과합니다.");
        }
        return results.stream().findFirst();
    }
}
