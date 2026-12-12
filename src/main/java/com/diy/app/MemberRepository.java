package com.diy.app;

import com.diy.framework.context.annotation.Component;
import com.diy.framework.jdbc.JdbcTemplate;
import com.diy.framework.jdbc.RowMapper;

import java.sql.PreparedStatement;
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
        jdbcTemplate.update(conn -> {
            PreparedStatement ps = conn.prepareStatement("insert into member (member_id, money) values (?, ?)");
            ps.setString(1, member.getMemberId());
            ps.setInt(2, member.getMoney());
            return ps;
        });
    }

    public Optional<Member> findById(final String memberId) throws SQLException {
        return jdbcTemplate.queryForObject(conn -> {
            PreparedStatement ps = conn.prepareStatement("select * from member where member_id = ?");
            ps.setString(1, memberId);
            return ps;
        }, MEMBER_MAPPER);
    }

    public int update(final Member member) throws SQLException {
        return jdbcTemplate.update(conn -> {
            PreparedStatement ps = conn.prepareStatement("update member set money = ? where member_id = ?");
            ps.setInt(1, member.getMoney());
            ps.setString(2, member.getMemberId());
            return ps;
        });
    }

    public void delete(final String memberId) throws SQLException {
        jdbcTemplate.update(conn -> {
            PreparedStatement ps = conn.prepareStatement("delete from member where member_id = ?");
            ps.setString(1, memberId);
            return ps;
        });
    }
}
