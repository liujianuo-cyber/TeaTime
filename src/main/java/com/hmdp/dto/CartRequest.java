package com.hmdp.dto;

import lombok.Data;

@Data
public class CartRequest {
    private Long shopId;
    private Long skuId;
    private String sugar;
    private String ice;
    private Integer quantity;
}
