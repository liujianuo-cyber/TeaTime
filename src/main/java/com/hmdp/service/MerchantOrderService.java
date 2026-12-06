package com.hmdp.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.dto.Result;
import com.hmdp.entity.TeaOrder;
import com.hmdp.entity.TeaOrderItem;
import com.hmdp.mapper.TeaOrderItemMapper;
import com.hmdp.mapper.TeaOrderMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class MerchantOrderService {
    @Resource private JdbcTemplate jdbc;
    @Resource private TeaOrderMapper orderMapper;
    @Resource private TeaOrderItemMapper itemMapper;

    public Result shops(Long operatorId) {
        return Result.ok(jdbc.queryForList(
                "SELECT s.id,s.name,s.address,s.open_hours FROM tb_shop s " +
                        "JOIN tb_shop_operator p ON p.shop_id=s.id " +
                        "WHERE p.user_id=? AND p.enabled=1 ORDER BY s.id", operatorId));
    }

    public Result orders(Long operatorId, Long shopId, Integer status, int current, int size) {
        requirePermission(operatorId, shopId);
        int safeCurrent = Math.max(current, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        QueryWrapper<TeaOrder> wrapper = new QueryWrapper<TeaOrder>()
                .eq("shop_id", shopId)
                .eq(status != null, "status", status)
                .orderByAsc("CASE status WHEN 20 THEN 1 WHEN 30 THEN 2 WHEN 40 THEN 3 ELSE 4 END")
                .orderByDesc("create_time");
        Page<TeaOrder> page = orderMapper.selectPage(new Page<>(safeCurrent, safeSize), wrapper);
        return Result.ok(page.getRecords(), page.getTotal());
    }

    public Result detail(Long operatorId, Long orderId) {
        TeaOrder order = orderMapper.selectById(orderId);
        if (order == null) throw new IllegalArgumentException("订单不存在");
        requirePermission(operatorId, order.getShopId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("order", order);
        result.put("items", itemMapper.selectList(new QueryWrapper<TeaOrderItem>().eq("order_id", orderId)));
        return Result.ok(result);
    }

    private void requirePermission(Long operatorId, Long shopId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM tb_shop_operator WHERE user_id=? AND shop_id=? AND enabled=1",
                Integer.class, operatorId, shopId);
        if (count == null || count == 0) throw new IllegalStateException("无该门店的操作权限");
    }
}
