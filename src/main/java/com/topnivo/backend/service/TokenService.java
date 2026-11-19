package com.topnivo.backend.service;

import com.topnivo.backend.exception.exception.BadRequestException;
import com.topnivo.backend.exception.exception.NoSuchResourceException;
import com.topnivo.backend.model.constant.TransactionStatus;
import com.topnivo.backend.model.constant.TransactionType;
import com.topnivo.backend.model.entity.Member;
import com.topnivo.backend.model.entity.Role;
import com.topnivo.backend.model.entity.TokenTransfer;
import com.topnivo.backend.model.entity.Transaction;
import com.topnivo.backend.repository.MemberRepository;
import com.topnivo.backend.repository.TransactionRepository;
import com.topnivo.backend.repository.TokenTransferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TokenService {
    private final MemberRepository memberRepository;
    private final TokenTransferRepository tokenTransferRepository;
    private final TransactionRepository transactionRepository;

    @Transactional(readOnly = true)
    public List<TokenTransfer> issuedBy(String username) {
        return tokenTransferRepository.findBySender_UsernameIgnoreCaseOrderByTransferredAtDesc(username);
    }

    @Transactional(readOnly = true)
    public List<TokenTransfer> sentTo(String username) {
        return tokenTransferRepository.findByRecipient_UsernameIgnoreCaseOrderByTransferredAtDesc(username);
    }

    @Transactional
    public TokenTransfer transfer(String username, double requestedAmount, String recipientUsername) {
        if (!Double.isFinite(requestedAmount) || requestedAmount <= 0) {
            throw new BadRequestException("Token amount must be greater than zero");
        }
        if (recipientUsername == null || recipientUsername.isBlank()) throw new NoSuchResourceException("Recipient username is required");
        Member generatorAccount = memberRepository.findByUsernameIgnoreCase(username);
        if (generatorAccount == null) throw new NoSuchResourceException("Member not found");
        Member recipientAccount = memberRepository.findByUsernameIgnoreCase(recipientUsername.trim());
        Member recipient = recipientAccount;
        if (recipient == null) throw new NoSuchResourceException("Recipient member not found");

        // Lock both balances in a stable order so simultaneous transfers cannot overspend either wallet.
        Member generator;
        if (generatorAccount.getMemberId().compareTo(recipientAccount.getMemberId()) <= 0) {
            generator = memberRepository.findByMemberIdForUpdate(generatorAccount.getMemberId());
            recipient = memberRepository.findByMemberIdForUpdate(recipientAccount.getMemberId());
        } else {
            recipient = memberRepository.findByMemberIdForUpdate(recipientAccount.getMemberId());
            generator = memberRepository.findByMemberIdForUpdate(generatorAccount.getMemberId());
        }
        if (generator == null || recipient == null) throw new NoSuchResourceException("Member not found");
        BigDecimal amount = BigDecimal.valueOf(requestedAmount).setScale(2, RoundingMode.HALF_UP);
        if (amount.signum() <= 0) throw new BadRequestException("Token amount must be greater than zero");

        validateTokenPurchasePermissions(generator, recipient);
        BigDecimal senderBalance = BigDecimal.valueOf(generator.getTokens()).setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(senderBalance) > 0) {
            throw new BadRequestException("You do not have that amount of token");
        }

        generator.setTokens(senderBalance.subtract(amount).doubleValue());
        recipient.setTokens(BigDecimal.valueOf(recipient.getTokens()).setScale(2, RoundingMode.HALF_UP).add(amount).doubleValue());
        memberRepository.save(generator);
        memberRepository.save(recipient);

        LocalDateTime transferredAt = LocalDateTime.now();
        TokenTransfer transfer = tokenTransferRepository.save(TokenTransfer.builder()
                .amount(amount.doubleValue())
                .sender(generator)
                .recipient(recipient)
                .transferredAt(transferredAt)
                .build());
        String referenceId = "TOKEN_TRANSFER:" + transfer.getId();
        transactionRepository.saveAll(List.of(
                tokenTransaction(generator, amount.doubleValue(),
                        "Sent " + amount.toPlainString() + " tokens to " + recipient.getUsername(), referenceId, transferredAt),
                tokenTransaction(recipient, amount.doubleValue(),
                        "Received " + amount.toPlainString() + " tokens from " + generator.getUsername(), referenceId, transferredAt)
        ));
        return transfer;
    }

    private Transaction tokenTransaction(Member member, double amount, String message, String referenceId, LocalDateTime time) {
        return Transaction.builder()
                .memberId(member.getMemberId())
                .referenceId(referenceId)
                .orderId("")
                .amount(amount)
                .message(message)
                .type(TransactionType.INTERNAL_TRANSFER)
                .status(TransactionStatus.COMPLETED)
                .transactionDate(time)
                .build();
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
}
