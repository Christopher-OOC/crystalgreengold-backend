package com.topnivo.backend.service;

import com.topnivo.backend.exception.exception.BadRequestException;
import com.topnivo.backend.exception.exception.ErrorMessages;
import com.topnivo.backend.exception.exception.NoSuchResourceException;
import com.topnivo.backend.model.entity.Member;
import com.topnivo.backend.model.entity.Role;
import com.topnivo.backend.model.entity.TokenVoucher;
import com.topnivo.backend.repository.MemberRepository;
import com.topnivo.backend.repository.PackageRepository;
import com.topnivo.backend.repository.TokenVoucherRepository;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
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
        Member generator = memberRepository.findByUsernameIgnoreCase(username);
        if (generator == null) throw new NoSuchResourceException("Member not found");
        var tokenPackage = packageRepository.findById(packageId);
        if (tokenPackage == null) throw new NoSuchResourceException("Package not found");
        if (recipientUsername == null || recipientUsername.isBlank()) throw new NoSuchResourceException("Recipient username is required");
        Member recipient = memberRepository.findByUsernameIgnoreCase(recipientUsername.trim());
        if (recipient == null) throw new NoSuchResourceException("Recipient member not found");
        if (recipient.getEmail() == null || recipient.getEmail().isBlank()) throw new NoSuchResourceException("Recipient has no email address");

        validateTokenPurchasePermissions(generator, recipient);

        double tokenValue = tokenPackage.getPrice() * quantity;

        if (tokenValue > generator.getTokens()) {
            throw new BadRequestException("You do not have that amount of token");
        }

        String code;
        do { code = generateCode(); } while (voucherRepository.existsByCode(code));
        TokenVoucher voucher = voucherRepository.save(TokenVoucher.builder().code(code).tokenPackage(tokenPackage).quantity(quantity)
                .value(tokenValue).generatedBy(generator).issuedTo(recipient).generatedAt(LocalDateTime.now()).build());
        emailService.sendTokenCode(recipient, voucher);
        return voucher;
    }

    private void validateTokenPurchasePermissions(Member generator, Member recipient) {

        UserRoleType generatorRole = determineUserRoleType(generator);
        UserRoleType recipientRole = determineUserRoleType(recipient);

        boolean isAllowed = switch (generatorRole) {
            case SERVICE_CENTER ->
                    recipientRole == UserRoleType.REGULAR_MEMBER;

            case PREMIUM_STORE ->
                    recipientRole == UserRoleType.SERVICE_CENTER;

            case ADMIN ->
                    recipientRole == UserRoleType.PREMIUM_STORE;

            default -> false;
        };

        if (!isAllowed) {
            throw new BadRequestException(
                    String.format(
                            "Token generation is not permitted from %s to %s",
                            generatorRole,
                            recipientRole
                    )
            );
        }
    }

    private UserRoleType determineUserRoleType(Member member) {
        var authorities = member.getRoles();

        String role = authorities.stream()
                .map(Role::getName)
                .filter(r -> !r.equals("ROLE_REGULAR_MEMBER"))
                .findFirst()
                .orElse("ROLE_REGULAR_MEMBER");

        return UserRoleType.fromString(role);
    }

    public enum UserRoleType {
        REGULAR_MEMBER,
        SERVICE_CENTER,
        PREMIUM_STORE,
        ADMIN,
        SUPER_ADMIN,
        UNKNOWN;

        public static UserRoleType fromString(String role) {
            return switch (role) {
                case "ROLE_REGULAR_MEMBER" -> REGULAR_MEMBER;
                case "ROLE_SERVICE_CENTER" -> SERVICE_CENTER;
                case "ROLE_PREMIUM_STORE" -> PREMIUM_STORE;
                case "ROLE_ADMIN" -> ADMIN;
                case "ROLE_SUPER_ADMIN" -> SUPER_ADMIN;
                default -> UNKNOWN;
            };
        }
    }

    @Transactional
    public TokenVoucher load(String username, String rawCode) {
        if (rawCode == null || rawCode.isBlank()) throw new NoSuchResourceException("Token code is required");
        Member authenticatedMember = memberRepository.findByUsernameIgnoreCase(username);
        if (authenticatedMember == null) throw new NoSuchResourceException("Member not found");
        TokenVoucher voucher = voucherRepository.findByCodeForUpdate(rawCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new NoSuchResourceException("Token code is invalid"));
        Member member = memberRepository.findByMemberIdForUpdate(authenticatedMember.getMemberId());
        if (voucher.getIssuedTo() == null || voucher.getIssuedTo().getId() != member.getId())
            throw new NoSuchResourceException("This token was issued to another member");
        if (voucher.getLoadedAt() != null) throw new NoSuchResourceException("Token has already been loaded");

        Member generator = voucher.getGeneratedBy();
        generator.setTokens(generator.getTokens() - voucher.getValue());

        member.setTokens(member.getTokens() + voucher.getValue());
        voucher.setLoadedBy(member);
        voucher.setLoadedAt(LocalDateTime.now());
        memberRepository.save(member);
        memberRepository.save(generator);
        return voucherRepository.save(voucher);
    }

    private String generateCode() {
        StringBuilder code = new StringBuilder(10);
        for (int i = 0; i < 10; i++) code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return code.toString();
    }
}
