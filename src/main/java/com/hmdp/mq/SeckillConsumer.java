package com.hmdp.mq;

import com.hmdp.config.RabbitConfig;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.VoucherPersistenceService;
import com.rabbitmq.client.Channel;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.io.IOException;
import java.util.Collections;

/**
 * 秒杀订单消费者
 */
@Component
public class SeckillConsumer {

 /**
  * 失败补偿 Lua 脚本
  */
 private static final DefaultRedisScript<Long> COMPENSATE = new DefaultRedisScript<>();

 static {
  COMPENSATE.setLocation(new ClassPathResource("seckill_compensate.lua"));
  COMPENSATE.setResultType(Long.class);
 }

 @Resource
 private VoucherPersistenceService persistence;

 @Resource
 private StringRedisTemplate redis;

 @Resource
 private RabbitTemplate rabbit;

 @RabbitListener(queues = RabbitConfig.QUEUE)
 public void consume(SeckillMessage m, Message raw, Channel channel) throws IOException {
  long tag = raw.getMessageProperties().getDeliveryTag();
  try {
   // 1. 构建订单实体
   VoucherOrder o = new VoucherOrder();
   o.setId(m.getOrderId());
   o.setUserId(m.getUserId());
   o.setVoucherId(m.getVoucherId());

   // 2. 幂等落库
   String result = persistence.persist(o);
   if ("SUCCESS".equals(result)) {
    redis.opsForHash().put("seckill:event:" + m.getOrderId(), "status", "SUCCESS");
    channel.basicAck(tag, false);
    return;
   }

   // 3. 确定性失败，执行 Lua 脚本补偿
   if (!persistence.exists(m.getOrderId())) {
    redis.execute(COMPENSATE, Collections.emptyList(),
            m.getVoucherId().toString(),
            m.getUserId().toString(),
            m.getOrderId().toString(),
            result);
   }
   channel.basicAck(tag, false);

  } catch (Exception e) {
   // 4. 异常处理：有限重试与死信队列
   int retry = headerInt(raw, "x-retry");
   if (retry < 3) {
    // 重试次数小于 3，发送到死信交换机进行延迟重试
    rabbit.convertAndSend(RabbitConfig.EXCHANGE + ".dead", "retry", m, msg -> {
     msg.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
     msg.getMessageProperties().setHeader("x-retry", retry + 1);
     return msg;
    });
    channel.basicAck(tag, false);
   } else {
    // 重试超过 3 次，标记 UNCERTAIN 并拒接消息进入死信队列
    redis.opsForHash().put("seckill:event:" + m.getOrderId(), "status", "UNCERTAIN");
    redis.opsForHash().put("seckill:event:" + m.getOrderId(), "lastError", e.getClass().getSimpleName());
    channel.basicReject(tag, false);
   }
  }
 }

 /**
  * 获取消息头中的重试次数
  */
 private int headerInt(Message m, String k) {
  Object v = m.getMessageProperties().getHeaders().get(k);
  return v instanceof Number ? ((Number) v).intValue() : 0;
 }

}