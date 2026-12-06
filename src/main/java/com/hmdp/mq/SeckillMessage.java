package com.hmdp.mq;
import lombok.*;
import java.io.Serializable;

/**
 * 秒杀消息实体
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SeckillMessage implements Serializable {

    private Long orderId;

    private Long userId;

    private Long voucherId;

}