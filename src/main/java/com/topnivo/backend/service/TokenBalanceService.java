package com.topnivo.backend.service;

import com.topnivo.backend.exception.exception.BadRequestException;
import com.topnivo.backend.exception.exception.NoSuchResourceException;
import com.topnivo.backend.model.entity.Member;
import com.topnivo.backend.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
public class TokenBalanceService {
    private final MemberRepository memberRepository;

    @Transactional
    public Member deduct(String memberId, double requestedAmount) {
        BigDecimal amount = BigDecimal.valueOf(requestedAmount).setScale(2, RoundingMode.HALF_UP);
        if (amount.signum() < 0) throw new IllegalArgumentException("Purchase amount cannot be negative");
        Member member = memberRepository.findByMemberIdForUpdate(memberId);
        if (member == null) throw new NoSuchResourceException("Member not found");
        BigDecimal balance = BigDecimal.valueOf(member.getTokens()).setScale(2, RoundingMode.HALF_UP);
        if (balance.compareTo(amount) < 0) throw new BadRequestException("Insufficient token balance.");
        member.setTokens(balance.subtract(amount).doubleValue());
        return memberRepository.save(member);
    }
}
