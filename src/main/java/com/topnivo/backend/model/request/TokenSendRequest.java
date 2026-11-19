package com.topnivo.backend.model.request;

import lombok.Data;

@Data
public class TokenSendRequest {
    private double amount;
    private String recipientUsername;
}
