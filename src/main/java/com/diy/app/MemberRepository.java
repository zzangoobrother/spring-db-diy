package com.diy.app;

import com.diy.framework.context.annotation.Component;
import com.diy.framework.jdbc.JdbcTemplate;
import com.diy.framework.jdbc.RowMapper;

import java.sql.SQLException;
import java.util.Optional;

@Component
public class MemberRepository {
    private static final RowMapper<Member> MEMBER_MAPPER = rs -> new Member(rs.getString("member_id"), rs.getInt("money"));

    private final JdbcTemplate jdbcTemplate;

    public MemberRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void save(final Member member) throws SQLException {
        jdbcTemplate.update("insert into member (member_id, money) values (?, ?)", member.getMemberId(), member.getMoney());
    }

    public Optional<Member> findById(final String memberId) throws SQLException {
        return jdbcTemplate.queryForObject("select * from member where member_id = ?", MEMBER_MAPPER, memberId);
    }

    public int update(final Member member) throws SQLException {
        return jdbcTemplate.update("update member set money = ? where member_id = ?", member.getMoney(), member.getMemberId());
    }

    public void delete(final String memberId) throws SQLException {
        jdbcTemplate.update("delete from member where member_id = ?", memberId);
    }
}
