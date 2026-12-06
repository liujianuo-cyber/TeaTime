package com.hmdp.controller;

import com.hmdp.dto.CreateOrderRequest;
import com.hmdp.dto.Result;
import com.hmdp.entity.TeaOrder;
import com.hmdp.service.TeaOrderService;
import com.hmdp.utils.UserHolder;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

/**
 * 茶饮订单控制器
 * 包含顾客端（创建、查询、支付、取消）与门店端（制作、出餐、核销）的接口
 */
@RestController
@RequestMapping("/tea-orders")
public class TeaOrderController {

    @Resource
    private TeaOrderService service;

    // ==================== 顾客端接口 ====================

    /**
     * 创建订单（顾客）
     */
    @PostMapping
    public Result create(@RequestBody CreateOrderRequest r) {
        TeaOrder o = service.create(uid(), r);
        return Result.ok(o);
    }

    /**
     * 查询本人的订单列表
     */
    @GetMapping
    public Result list() {
        return Result.ok(service.list(uid()));
    }

    /**
     * 查看订单详情
     */
    @GetMapping("/{id}")
    public Result detail(@PathVariable Long id) {
        return Result.ok(service.detail(uid(), id));
    }

    /**
     * 模拟支付（10 待支付 -> 20 已支付）
     */
    @PostMapping("/{id}/pay")
    public Result pay(@PathVariable Long id) {
        service.customerTransition(uid(), id, 10, 20);
        return Result.ok();
    }

    /**
     * 取消订单（10 待支付 -> 90 已取消）
     */
    @PostMapping("/{id}/cancel")
    public Result cancel(@PathVariable Long id) {
        service.customerTransition(uid(), id, 10, 90);
        return Result.ok();
    }

    // ==================== 门店端接口 ====================

    /**
     * 门店开始制作（20 已支付/待制作 -> 30 制作中）
     */
    @PostMapping("/{id}/making")
    public Result making(@PathVariable Long id) {
        service.operatorTransition(uid(), id, 20, 30);
        return Result.ok();
    }

    /**
     * 门店通知取餐（30 制作中 -> 40 待取餐）
     */
    @PostMapping("/{id}/ready")
    public Result ready(@PathVariable Long id) {
        service.operatorTransition(uid(), id, 30, 40);
        return Result.ok();
    }

    /**
     * 门店核销完成（40 待取餐 -> 50 已完成）
     */
    @PostMapping("/{id}/complete")
    public Result complete(@PathVariable Long id) {
        service.operatorTransition(uid(), id, 40, 50);
        return Result.ok();
    }

    /**
     * 内部辅助方法：获取当前登录用户 ID
     */
    private Long uid() {
        return UserHolder.getUser().getId();
    }
}