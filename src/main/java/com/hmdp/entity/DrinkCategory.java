package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("tb_drink_category")
public class DrinkCategory {
    @TableId(type = IdType.AUTO) private Long id;
    private Long shopId;
    private String name;
    private Integer sort;
    private Boolean status;
}
