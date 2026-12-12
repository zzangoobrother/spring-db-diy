package com.diy.app;

import com.diy.framework.jdbc.DataSource;
import com.diy.framework.jdbc.DriverManagerDataSource;
import com.diy.framework.jdbc.JdbcTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

class MemberRepositoryTest {

    private static final String URL = "jdbc:h2:mem:test;MODE=MySQL;DB_CLOSE_DELAY=-1";

    private final String memberId = "memberA";
    private final int money = 100;

    private MemberRepository memberRepository;

    @BeforeEach
    void setUp() throws SQLException {
        DataSource dataSource = new DriverManagerDataSource(URL, "sa", "");
        memberRepository = new MemberRepository(new JdbcTemplate(dataSource));

        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("RUNSCRIPT FROM 'classpath:schema.sql'");
        }
    }

    @Test
    @DisplayName("회원을 저장하고 ID로 조회합니다.")
    void save() throws SQLException {
        memberRepository.save(new Member(memberId, money));

        assertThat(memberRepository.findById(memberId))
                .hasValueSatisfying(m -> {assertThat(m.getMemberId()).isEqualTo(memberId);
                    assertThat(m.getMoney()).isEqualTo(money);});
    }

    @Test
    @DisplayName("회원 잔액을 수정할 수 있다")
    void update() throws SQLException {
        memberRepository.save(new Member(memberId, money));

        int update = memberRepository.update(new Member(memberId, 200));

        assertThat(update).isEqualTo(1);
        assertThat(memberRepository.findById(memberId))
                .hasValueSatisfying(m -> assertThat(m.getMoney()).isEqualTo(200));
    }

    @Test
    @DisplayName("회원을 삭제하면 조회되지 않는다.")
    void delete() throws SQLException {
        memberRepository.save(new Member(memberId, money));

        memberRepository.delete(memberId);

        assertThat(memberRepository.findById(memberId)).isEmpty();
    }

    @Test
    @DisplayName("존재하지 않는 ID로 조회하면 빈 Optional이 반환된다.")
    void findByIdNotFound() throws SQLException {
        assertThat(memberRepository.findById("nonExistent")).isEmpty();
    }

    @Test
    @DisplayName("존재하지 않는 회원을 수정하면 0이 반환된다.")
    void updateNotFound() throws SQLException {
        int update = memberRepository.update(new Member("nonExistent", 200));

        assertThat(update).isZero();
    }
}