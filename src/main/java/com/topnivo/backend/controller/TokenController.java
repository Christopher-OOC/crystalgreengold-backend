package com.topnivo.backend.controller;

import com.topnivo.backend.model.entity.TokenTransfer;
import com.topnivo.backend.model.request.TokenSendRequest;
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

@RestController
@RequestMapping("/api/v1/tokens")
@RequiredArgsConstructor
public class TokenController {
    private final TokenService tokenService;

    @PostMapping("/send")
    @PreAuthorize("hasAnyAuthority('ADMIN','ROLE_ADMIN','SUPER_ADMIN','ROLE_SUPER_ADMIN','PREMIUM_STORE','ROLE_PREMIUM_STORE','SERVICE_CENTER','ROLE_SERVICE_CENTER')")
    public ResponseEntity<?> send(@RequestBody TokenSendRequest request, Authentication authentication) {
        TokenTransfer transfer = tokenService.transfer(authentication.getName(), request.getAmount(), request.getRecipientUsername());
        return ResponseEntity.ok(new ApiResponse<>(ResponseStatus.SUCCESS.name(), "Tokens sent successfully", data(transfer), null));
    }

    @GetMapping("/issued")
    public ResponseEntity<?> issued(Authentication authentication) {
        return ResponseEntity.ok(new ApiResponse<>(ResponseStatus.SUCCESS.name(), "Issued tokens", listData(tokenService.issuedBy(authentication.getName())), null));
    }

    @GetMapping("/received")
    public ResponseEntity<?> received(Authentication authentication) {
        return ResponseEntity.ok(new ApiResponse<>(ResponseStatus.SUCCESS.name(), "Tokens sent to you", listData(tokenService.sentTo(authentication.getName())), null));
    }

    private List<Map<String, Object>> listData(List<TokenTransfer> transfers) {
        return transfers.stream().map(this::data).toList();
    }

    private Map<String, Object> data(TokenTransfer transfer) {
        Map<String, Object> item = new java.util.HashMap<>();
        item.put("id", transfer.getId());
        item.put("amount", transfer.getAmount());
        item.put("value", transfer.getAmount());
        item.put("sender", transfer.getSender().getUsername());
        item.put("recipient", transfer.getRecipient().getUsername());
        item.put("transferredAt", transfer.getTransferredAt());
        return item;
    }
}
