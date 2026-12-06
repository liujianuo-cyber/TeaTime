package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("tb_tea_order")
public class TeaOrder {
    @TableId(type = IdType.INPUT) private Long id;
    private Long userId;
    private Long shopId;
    private String requestNo;
    private Integer totalAmount;
    private Integer discountAmount;
    private Integer payAmount;
    private Long voucherOrderId;
    private Integer status;
    private String pickupCode;
    private LocalDateTime payTime;
    private LocalDateTime cancelTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
