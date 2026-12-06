package com.hmdp.dto;

import lombok.Data;
import java.util.List;

@Data
public class CreateOrderRequest {
    private Long shopId;
    private String requestNo;
    private List<Long> cartItemIds;
    /** Optional acquired voucher order to redeem. */
    private Long voucherOrderId;
}
