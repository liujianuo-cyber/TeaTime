package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("tb_tea_order_item")
public class TeaOrderItem {
    @TableId(type = IdType.AUTO) private Long id;
    private Long orderId;
    private Long drinkId;
    private Long skuId;
    private String drinkName;
    private String cupSize;
    private String sugar;
    private String ice;
    private Integer unitPrice;
    private Integer quantity;
    private Integer subtotal;
}
