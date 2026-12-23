package com.diy.app;

import com.diy.framework.context.annotation.Component;
import com.diy.framework.transaction.PlatformTransactionManager;
import com.diy.framework.transaction.TransactionStatus;
import com.diy.framework.transaction.support.TransactionTemplate;

import java.sql.SQLException;

@Component
public class MemberService {

    private final TransactionTemplate transactionTemplate;
    private final MemberRepository memberRepository;

    public MemberService(PlatformTransactionManager transactionManager, MemberRepository memberRepository) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.memberRepository = memberRepository;
    }

    public void transfer(String fromId, String toId, int money) throws SQLException {
        transactionTemplate.executeWithoutResult(status -> bizLogic(fromId, toId, money));
    }

    private void bizLogic(String fromId, String toId, int money) throws SQLException {
        final Member from = findMember(fromId);
        final Member to = findMember(toId);

        memberRepository.update(new Member(fromId, from.getMoney() - money));
        validate(to);
        memberRepository.update(new Member(toId, to.getMoney() + money));
    }

    private Member findMember(String memberId) throws SQLException {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 회원입니다. memberId=" + memberId));
    }

    private void validate(Member to) {
        if ("ex".equals(to.getMemberId())) {
            throw new IllegalStateException("이체 중 예외 발생");
        }
    }
}
