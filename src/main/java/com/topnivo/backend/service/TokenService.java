package com.topnivo.backend.service;

import com.topnivo.backend.model.entity.Member;
import com.topnivo.backend.model.entity.TokenVoucher;
import com.topnivo.backend.repository.MemberRepository;
import com.topnivo.backend.repository.PackageRepository;
import com.topnivo.backend.repository.TokenVoucherRepository;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TokenService {
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final TokenVoucherRepository voucherRepository;
    private final MemberRepository memberRepository;
    private final PackageRepository packageRepository;
    private final EmailService emailService;

    @Transactional(readOnly = true)
    public List<TokenVoucher> issuedBy(String username) {
        return voucherRepository.findByGeneratedBy_UsernameIgnoreCaseOrderByGeneratedAtDesc(username);
    }

    @Transactional(readOnly = true)
    public List<TokenVoucher> sentTo(String username) {
        return voucherRepository.findByIssuedTo_UsernameIgnoreCaseOrderByGeneratedAtDesc(username);
    }

    @Transactional
    public TokenVoucher generate(String username, int packageId, int quantity, String recipientUsername) throws MessagingException {
        if (quantity < 1 || quantity > 10000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be between 1 and 10000");
        Member generator = memberRepository.findByUsernameIgnoreCase(username);
        if (generator == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Member not found");
        var tokenPackage = packageRepository.findById(packageId);
        if (tokenPackage == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        if (recipientUsername == null || recipientUsername.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Recipient username is required");
        Member recipient = memberRepository.findByUsernameIgnoreCase(recipientUsername.trim());
        if (recipient == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipient member not found");
        if (recipient.getEmail() == null || recipient.getEmail().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Recipient has no email address");
        String code;
        do { code = generateCode(); } while (voucherRepository.existsByCode(code));
        TokenVoucher voucher = voucherRepository.save(TokenVoucher.builder().code(code).tokenPackage(tokenPackage).quantity(quantity)
                .value(tokenPackage.getPrice() * quantity).generatedBy(generator).issuedTo(recipient).generatedAt(LocalDateTime.now()).build());
        emailService.sendTokenCode(recipient, voucher);
        return voucher;
    }

    @Transactional
    public TokenVoucher load(String username, String rawCode) {
        if (rawCode == null || rawCode.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token code is required");
        Member authenticatedMember = memberRepository.findByUsernameIgnoreCase(username);
        if (authenticatedMember == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Member not found");
        TokenVoucher voucher = voucherRepository.findByCodeForUpdate(rawCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Token code is invalid"));
        Member member = memberRepository.findByMemberIdForUpdate(authenticatedMember.getMemberId());
        if (voucher.getIssuedTo() == null || voucher.getIssuedTo().getId() != member.getId())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This token was issued to another member");
        if (voucher.getLoadedAt() != null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Token has already been loaded");
        member.setTokens(member.getTokens() + voucher.getValue());
        voucher.setLoadedBy(member);
        voucher.setLoadedAt(LocalDateTime.now());
        memberRepository.save(member);
        return voucherRepository.save(voucher);
    }

    private String generateCode() {
        StringBuilder code = new StringBuilder(10);
        for (int i = 0; i < 10; i++) code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return code.toString();
    }
}
