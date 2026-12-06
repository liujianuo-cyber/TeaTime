package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("tb_drink_sku")
public class DrinkSku {
    @TableId(type = IdType.AUTO) private Long id;
    private Long drinkId;
    private String cupSize;
    private Integer price;
    private Boolean status;
}
