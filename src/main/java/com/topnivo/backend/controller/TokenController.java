package com.topnivo.backend.controller;

import com.topnivo.backend.model.entity.TokenVoucher;
import com.topnivo.backend.model.request.TokenGenerateRequest;
import com.topnivo.backend.model.request.TokenLoadRequest;
import com.topnivo.backend.model.response.ApiResponse;
import com.topnivo.backend.model.response.ResponseStatus;
import com.topnivo.backend.service.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/tokens")
@RequiredArgsConstructor
public class TokenController {
    private final TokenService tokenService;

    @PostMapping("/generate")
    @PreAuthorize("hasAnyAuthority('ADMIN','ROLE_ADMIN','SUPER_ADMIN','ROLE_SUPER_ADMIN','PREMIUM_STORE','ROLE_PREMIUM_STORE','SERVICE_CENTER','ROLE_SERVICE_CENTER')")
    public ResponseEntity<?> generate(@RequestBody TokenGenerateRequest request, Authentication authentication) throws jakarta.mail.MessagingException {
        TokenVoucher voucher = tokenService.generate(authentication.getName(), request.getPackageId(), request.getQuantity(), request.getRecipientUsername());
        return ResponseEntity.ok(new ApiResponse<>(ResponseStatus.CREATED.name(), "Token generated successfully", data(voucher), null));
    }

    @PostMapping("/load")
    @PreAuthorize("hasAnyAuthority('ADMIN','ROLE_ADMIN','SUPER_ADMIN','ROLE_SUPER_ADMIN','PREMIUM_STORE','ROLE_PREMIUM_STORE','SERVICE_CENTER','ROLE_SERVICE_CENTER','REGULAR_MEMBER','ROLE_REGULAR_MEMBER')")
    public ResponseEntity<?> load(@RequestBody TokenLoadRequest request, Authentication authentication) {
        TokenVoucher voucher = tokenService.load(authentication.getName(), request.getCode());
        return ResponseEntity.ok(new ApiResponse<>(ResponseStatus.SUCCESS.name(), "Token loaded successfully", data(voucher), null));
    }

    @GetMapping("/issued")
    public ResponseEntity<?> issued(Authentication authentication) {
        return ResponseEntity.ok(new ApiResponse<>(ResponseStatus.SUCCESS.name(), "Issued tokens", listData(tokenService.issuedBy(authentication.getName())), null));
    }

    @GetMapping("/received")
    public ResponseEntity<?> received(Authentication authentication) {
        return ResponseEntity.ok(new ApiResponse<>(ResponseStatus.SUCCESS.name(), "Tokens sent to you", listData(tokenService.sentTo(authentication.getName())), null));
    }

    private List<Map<String, Object>> listData(List<TokenVoucher> vouchers) {
        return vouchers.stream().map(voucher -> {
            Map<String, Object> item = new java.util.HashMap<>(data(voucher));
            item.put("generatedAt", voucher.getGeneratedAt());
            item.put("loadedAt", voucher.getLoadedAt());
            item.put("issuedBy", voucher.getGeneratedBy().getUsername());
            item.put("sentTo", voucher.getIssuedTo().getUsername());
            return item;
        }).collect(java.util.stream.Collectors.toList());
    }

    private Map<String, Object> data(TokenVoucher voucher) {
        return Map.of("code", voucher.getCode(), "packageId", voucher.getTokenPackage().getId(),
                "packageName", voucher.getTokenPackage().getName(), "quantity", voucher.getQuantity(),
                "value", voucher.getValue(), "loaded", voucher.getLoadedAt() != null);
    }
}
