package com.diy.framework.jdbc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.*;

import static org.assertj.core.api.Assertions.assertThat;

class ConnectionPracticeTest {
    private static final String URL = "jdbc:h2:mem:test;MODE=MySQL;DB_CLOSE_DELAY=-1;INIT=RUNSCRIPT FROM 'classpath:schema.sql'";

    @Test
    @DisplayName("회원을 저장하고 ID로 조회 합니다.")
    void insertAndFind() throws SQLException {
        String memberId = "memberA";
        int money = 100;

        try (Connection conn = DriverManager.getConnection(URL, "sa", "")) {
            conn.setAutoCommit(false);

            try (PreparedStatement insertStmt = conn.prepareStatement("insert into member (member_id, money) values (?, ?)");
                 PreparedStatement selectStmt = conn.prepareStatement("select member_id, money from member where member_id = ?")) {
                insertStmt.setString(1, memberId);
                insertStmt.setInt(2, money);
                int insertResult = insertStmt.executeUpdate();

                assertThat(insertResult).isEqualTo(1);

                selectStmt.setString(1, memberId);

                try (ResultSet resultSet = selectStmt.executeQuery()) {
                    assertThat(resultSet.next()).isTrue();
                    assertThat(resultSet.getString("member_id")).isEqualTo(memberId);
                    assertThat(resultSet.getInt("money")).isEqualTo(money);
                    assertThat(resultSet.next()).isFalse();
                }
            } finally {
                conn.rollback();
            }
        }
    }

}
