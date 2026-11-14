package com.topnivo.backend.model.request;

import com.topnivo.backend.model.constant.MemberType;
import lombok.Data;

@Data
public class DirectProductPurchaseRequest {
    private String productId;
    private String storeId;
    private int quantity;
    private MemberType memberType;
    private String address;
    private String phoneNumber;
}
