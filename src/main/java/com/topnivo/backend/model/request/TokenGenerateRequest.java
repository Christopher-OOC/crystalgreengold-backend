package com.topnivo.backend.model.request;

import lombok.Data;

@Data
public class TokenGenerateRequest {
    private int packageId;
    private int quantity;
    private String recipientUsername;
}
