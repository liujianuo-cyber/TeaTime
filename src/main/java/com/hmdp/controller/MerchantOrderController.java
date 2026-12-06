package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.service.MerchantOrderService;
import com.hmdp.service.TeaOrderService;
import com.hmdp.utils.UserHolder;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

/**
 * 门店工作台订单控制器
 * 用于门店操作员查询权限门店、查看订单并进行制作、出餐、核销等状态流转操作
 */
@RestController
@RequestMapping("/merchant")
public class MerchantOrderController {

    @Resource
    private MerchantOrderService merchantOrderService;

    @Resource
    private TeaOrderService teaOrderService;

    /**
     * 查询当前操作员有权限管理的门店列表
     */
    @GetMapping("/shops")
    public Result shops() {
        return merchantOrderService.shops(uid());
    }

    /**
     * 查询门店订单列表（支持按状态筛选和分页）
     */
    @GetMapping("/orders")
    public Result orders(@RequestParam Long shopId,
                         @RequestParam(required = false) Integer status,
                         @RequestParam(defaultValue = "1") int current,
                         @RequestParam(defaultValue = "30") int size) {
        return merchantOrderService.orders(uid(), shopId, status, current, size);
    }

    /**
     * 查看订单详情
     */
    @GetMapping("/orders/{id}")
    public Result detail(@PathVariable Long id) {
        return merchantOrderService.detail(uid(), id);
    }

    /**
     * 开始制作 (20 已支付/待制作 -> 30 制作中)
     */
    @PostMapping("/orders/{id}/making")
    public Result making(@PathVariable Long id) {
        teaOrderService.operatorTransition(uid(), id, 20, 30);
        return Result.ok();
    }

    /**
     * 通知取餐 (30 制作中 -> 40 待取餐)
     */
    @PostMapping("/orders/{id}/ready")
    public Result ready(@PathVariable Long id) {
        teaOrderService.operatorTransition(uid(), id, 30, 40);
        return Result.ok();
    }

    /**
     * 核销完成 (40 待取餐 -> 50 已完成)
     */
    @PostMapping("/orders/{id}/complete")
    public Result complete(@PathVariable Long id) {
        teaOrderService.operatorTransition(uid(), id, 40, 50);
        return Result.ok();
    }

    /**
     * 内部辅助方法：获取当前登录用户 ID
     */
    private Long uid() {
        return UserHolder.getUser().getId();
    }
}