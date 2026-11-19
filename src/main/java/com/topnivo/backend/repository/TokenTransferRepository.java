package com.topnivo.backend.repository;

import com.topnivo.backend.model.entity.TokenTransfer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TokenTransferRepository extends JpaRepository<TokenTransfer, Long> {
    List<TokenTransfer> findBySender_UsernameIgnoreCaseOrderByTransferredAtDesc(String username);
    List<TokenTransfer> findByRecipient_UsernameIgnoreCaseOrderByTransferredAtDesc(String username);
}
