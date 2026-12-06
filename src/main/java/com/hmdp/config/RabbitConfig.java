package com.hmdp.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 队列与交换机配置类
 */
@Configuration
public class RabbitConfig {

 /** 秒杀业务交换机 */
 public static final String EXCHANGE = "tea.seckill.exchange";
 /** 秒杀订单路由键 */
 public static final String ROUTING = "voucher.order";
 /** 秒杀订单队列 */
 public static final String QUEUE = "tea.seckill.order";
 /** 延迟重试队列 */
 public static final String RETRY = "tea.seckill.retry";
 /** 死信队列 */
 public static final String DLQ = "tea.seckill.dlq";

 // ==================== 交换机声明 ====================

 /**
  * 秒杀业务主交换机
  */
 @Bean
 public DirectExchange seckillExchange() {
  return new DirectExchange(EXCHANGE, true, false);
 }

 /**
  * 死信交换机（用于处理失败和重试消息）
  */
 @Bean
 public DirectExchange deadExchange() {
  return new DirectExchange(EXCHANGE + ".dead", true, false);
 }

 // ==================== 队列声明 ====================

 /**
  * 秒杀订单主队列（绑定死信交换机，处理失败消息）
  */
 @Bean
 public Queue orderQueue() {
  return QueueBuilder.durable(QUEUE)
          .withArgument("x-dead-letter-exchange", EXCHANGE + ".dead")
          .withArgument("x-dead-letter-routing-key", "dead")
          .build();
 }

 /**
  * 延迟重试队列（TTL 3秒，到期后重新投递到主交换机）
  */
 @Bean
 public Queue retryQueue() {
  return QueueBuilder.durable(RETRY)
          .withArgument("x-message-ttl", 3000)
          .withArgument("x-dead-letter-exchange", EXCHANGE)
          .withArgument("x-dead-letter-routing-key", ROUTING)
          .build();
 }

 /**
  * 真正的死信队列（用于存放重试3次后仍然失败的异常消息，等待人工处理）
  */
 @Bean
 public Queue dlq() {
  return QueueBuilder.durable(DLQ).build();
 }

 // ==================== 绑定关系声明 ====================

 /**
  * 将主队列绑定到主交换机
  */
 @Bean
 public Binding orderBinding() {
  return BindingBuilder.bind(orderQueue())
          .to(seckillExchange())
          .with(ROUTING);
 }

 /**
  * 将重试队列绑定到死信交换机
  */
 @Bean
 public Binding retryBinding() {
  return BindingBuilder.bind(retryQueue())
          .to(deadExchange())
          .with("retry");
 }

 /**
  * 将死信队列绑定到死信交换机
  */
 @Bean
 public Binding deadBinding() {
  return BindingBuilder.bind(dlq())
          .to(deadExchange())
          .with("dead");
 }
}