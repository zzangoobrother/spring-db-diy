package com.diy.app;

import com.diy.framework.context.ApplicationContext;
import com.diy.framework.jdbc.DataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 웹 서버 없이 컨테이너만 띄우는 실행 진입점.
 * 주차가 진행되면서 여기서 확인할 내용이 늘어난다.
 */
public class DiyDbApplication {

    public static void main(final String[] args) throws SQLException {
        final ApplicationContext applicationContext = new ApplicationContext("com.diy");
        applicationContext.initialize();

        System.out.println("컨테이너 초기화 완료");

        final DataSource dataSource = applicationContext.getBean(DataSource.class);
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("RUNSCRIPT FROM 'classpath:schema.sql'");
        }

        final MemberRepository memberRepository = applicationContext.getBean(MemberRepository.class);
        memberRepository.save(new Member("memberA", 100));

        System.out.println(memberRepository.findById("memberA"));
    }
}
