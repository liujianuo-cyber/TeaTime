package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("tb_cart_item")
public class CartItem {
    @TableId(type = IdType.AUTO) private Long id;
    private Long userId;
    private Long shopId;
    private Long skuId;
    private String sugar;
    private String ice;
    private Integer quantity;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
