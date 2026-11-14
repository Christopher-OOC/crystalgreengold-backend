package com.topnivo.backend.repository;

import com.topnivo.backend.model.entity.TokenVoucher;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface TokenVoucherRepository extends JpaRepository<TokenVoucher, Long> {
    boolean existsByCode(String code);
    List<TokenVoucher> findByGeneratedBy_UsernameIgnoreCaseOrderByGeneratedAtDesc(String username);
    List<TokenVoucher> findByIssuedTo_UsernameIgnoreCaseOrderByGeneratedAtDesc(String username);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from TokenVoucher v where v.code = :code")
    Optional<TokenVoucher> findByCodeForUpdate(@Param("code") String code);
}
