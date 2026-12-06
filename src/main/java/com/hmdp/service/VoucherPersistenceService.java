package com.hmdp.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;

/**
 * 秒杀订单持久化服务
 * 负责将 RabbitMQ 消费到的消息安全、幂等地落库到 MySQL
 */
@Service
public class VoucherPersistenceService {

 @Resource
 private VoucherOrderMapper mapper;

 @Resource
 private JdbcTemplate jdbc;

 /**
  * 核心落库方法（包含幂等检查和库存扣减）
  *
  * @param o 订单对象
  * @return 处理结果 ("SUCCESS", "DUPLICATE", "SOLD_OUT")
  */
 @Transactional(rollbackFor = Exception.class)
 public String persist(VoucherOrder o) {
  // 1. 根据订单 ID 查重（防重复消息：同一条消息被多次投递）
  if (mapper.selectById(o.getId()) != null) {
   return "SUCCESS";
  }

  // 2. 根据用户和券 ID 查重（业务兜底：防同一用户抢多张）
  if (mapper.selectOne(new QueryWrapper<VoucherOrder>()
          .eq("user_id", o.getUserId())
          .eq("voucher_id", o.getVoucherId())) != null) {
   return "DUPLICATE";
  }

  // 3. 数据库条件扣减库存（stock > 0 悲观防超卖）
  int updated = jdbc.update(
          "UPDATE tb_seckill_voucher SET stock = stock - 1 WHERE voucher_id = ? AND stock > 0",
          o.getVoucherId()
  );
  if (updated != 1) {
   return "SOLD_OUT";
  }

  // 4. 插入订单记录
  // 这里依靠数据库的 (user_id, voucher_id) 唯一索引 (uk_user_voucher) 做最后一道并发防重
  mapper.insert(o);

  return "SUCCESS";
 }

 /**
  * 检查订单是否存在于数据库中
  * 用于消费端在发生异常时，判断是否需要执行 Redis 补偿
  */
 public boolean exists(Long id) {
  return mapper.selectById(id) != null;
 }
}