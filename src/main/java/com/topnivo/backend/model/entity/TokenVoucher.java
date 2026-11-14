package com.topnivo.backend.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "token_vouchers", indexes = @Index(name = "idx_token_voucher_code", columnList = "code", unique = true))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TokenVoucher {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 10)
    private String code;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    private com.topnivo.backend.model.entity.Package tokenPackage;
    @Column(nullable = false)
    private int quantity;
    @Column(name = "token_value", nullable = false, columnDefinition = "DECIMAL(19,2)")
    private double value;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Member generatedBy;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Member issuedTo;
    @ManyToOne(fetch = FetchType.LAZY)
    private Member loadedBy;
    private LocalDateTime generatedAt;
    private LocalDateTime loadedAt;
}
