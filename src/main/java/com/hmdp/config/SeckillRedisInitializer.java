package com.hmdp.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

/**
 * 秒杀库存与时间窗初始化器
 * <p>
 * 在 Spring Boot 应用启动完成后，从 MySQL 读取秒杀券配置，并预热到 Redis 中。
 */
@Component
public class SeckillRedisInitializer implements ApplicationRunner {

 @Resource
 private JdbcTemplate jdbc;

 @Resource
 private StringRedisTemplate redis;

 @Override
 public void run(ApplicationArguments args) {
  // 1. 从数据库查询所有秒杀券的库存与时间窗
  String sql = "SELECT voucher_id, stock, begin_time, end_time FROM tb_seckill_voucher";
  List<Map<String, Object>> rows = jdbc.queryForList(sql);

  // 2. 遍历并写入 Redis 缓存
  for (Map<String, Object> r : rows) {
   String id = r.get("voucher_id").toString();

   // 库存：使用 setIfAbsent (对应 Redis 的 SETNX 命令)
   // 只有在 Redis 中不存在该库存 Key 时才写入，防止应用重启时覆盖掉已经被扣减的真实库存
   String stock = r.get("stock").toString();
   redis.opsForValue().setIfAbsent("seckill:stock:" + id, stock);

   // 时间窗：直接覆盖更新
   Timestamp begin = (Timestamp) r.get("begin_time");
   Timestamp end = (Timestamp) r.get("end_time");
   redis.opsForValue().set("seckill:begin:" + id, String.valueOf(begin.getTime()));
   redis.opsForValue().set("seckill:end:" + id, String.valueOf(end.getTime()));
  }
 }
}