package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("tb_drink")
public class Drink {
    @TableId(type = IdType.AUTO) private Long id;
    private Long shopId;
    private Long categoryId;
    private String name;
    private String image;
    private String description;
    private Boolean status;
}
