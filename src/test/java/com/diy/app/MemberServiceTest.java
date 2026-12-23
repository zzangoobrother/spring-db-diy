package com.diy.app;

import com.diy.framework.jdbc.DataSource;
import com.diy.framework.jdbc.DataSourceTransactionManager;
import com.diy.framework.jdbc.DriverManagerDataSource;
import com.diy.framework.jdbc.JdbcTemplate;
import com.diy.framework.jdbc.NamedParameterJdbcTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberServiceTest {

    private static final String URL = "jdbc:h2:mem:service_test;MODE=MySQL;DB_CLOSE_DELAY=-1";

    private static final String MEMBER_A = "memberA";
    private static final String MEMBER_B = "memberB";
    private static final String MEMBER_EX = "ex";

    private MemberRepository memberRepository;
    private MemberService memberService;

    @BeforeEach
    void setUp() throws SQLException {
        DataSource dataSource = new DriverManagerDataSource(URL, "sa", "");
        memberRepository = new MemberRepository(new NamedParameterJdbcTemplate(new JdbcTemplate(dataSource)));
        memberService = new MemberService(new DataSourceTransactionManager(dataSource), memberRepository);

        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("RUNSCRIPT FROM 'classpath:schema.sql'");
        }
    }

    @AfterEach
    void tearDown() throws SQLException {
        memberRepository.delete(MEMBER_A);
        memberRepository.delete(MEMBER_B);
        memberRepository.delete(MEMBER_EX);
    }

    @Test
    @DisplayName("정상 이체: 출금 계좌는 감소하고 입금 계좌는 증가한다.")
    void transfer() throws SQLException {
        memberRepository.save(new Member(MEMBER_A, 10000));
        memberRepository.save(new Member(MEMBER_B, 10000));

        memberService.transfer(MEMBER_A, MEMBER_B, 2000);

        assertThat(memberRepository.findById(MEMBER_A).get().getMoney()).isEqualTo(8000);
        assertThat(memberRepository.findById(MEMBER_B).get().getMoney()).isEqualTo(12000);
    }

    @Test
    @DisplayName("이체 중 예외 발생: 트랜잭션이 롤백되어 출금도 취소되고 돈이 증발하지 않는다.")
    void transferWithExceptionRollsBack() throws SQLException {
        memberRepository.save(new Member(MEMBER_A, 10000));
        memberRepository.save(new Member(MEMBER_EX, 10000));

        assertThatThrownBy(() -> memberService.transfer(MEMBER_A, MEMBER_EX, 2000))
                .isInstanceOf(IllegalStateException.class);

        assertThat(memberRepository.findById(MEMBER_A).get().getMoney()).isEqualTo(10000);
        assertThat(memberRepository.findById(MEMBER_EX).get().getMoney()).isEqualTo(10000);
    }
}
