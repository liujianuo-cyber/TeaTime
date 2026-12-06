package com.hmdp.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.dto.CartRequest;
import com.hmdp.dto.Result;
import com.hmdp.entity.CartItem;
import com.hmdp.entity.Drink;
import com.hmdp.entity.DrinkSku;
import com.hmdp.mapper.CartItemMapper;
import com.hmdp.mapper.DrinkMapper;
import com.hmdp.mapper.DrinkSkuMapper;
import com.hmdp.service.TeaOrderService;
import com.hmdp.utils.UserHolder;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.time.LocalDateTime;

/**
 * 购物车控制器
 * 处理用户添加、查询、修改数量及删除购物车项的操作
 */
@RestController
@RequestMapping("/cart")
public class CartController {

 @Resource
 private CartItemMapper mapper;
 @Resource
 private DrinkMapper drinkMapper;
 @Resource
 private DrinkSkuMapper skuMapper;
 @Resource
 private TeaOrderService orderService;

 /**
  * 添加商品到购物车
  * 包含参数校验、SKU有效性校验、门店一致性校验及合并同类项
  */
 @PostMapping
 public Result add(@RequestBody CartRequest r) {
  // 1. 基础参数校验
  if (r.getShopId() == null || r.getSkuId() == null || r.getQuantity() == null
          || r.getQuantity() < 1 || r.getQuantity() > 20) {
   return Result.fail("数量必须为1-20");
  }
  // 校验糖度、冰量是否合法
  orderService.validateOptions(r.getSugar(), r.getIce());

  // 2. 校验 SKU 及饮品状态
  DrinkSku s = skuMapper.selectById(r.getSkuId());
  Drink d = s == null ? null : drinkMapper.selectById(s.getDrinkId());

  if (s == null || d == null || !Boolean.TRUE.equals(s.getStatus())
          || !Boolean.TRUE.equals(d.getStatus()) || !r.getShopId().equals(d.getShopId())) {
   return Result.fail("SKU不存在、已下架或不属于该门店");
  }

  Long u = UserHolder.getUser().getId();

  // 3. 查询购物车是否已有相同的规格项 (同用户、同门店、同SKU、同糖冰)
  CartItem c = mapper.selectOne(new QueryWrapper<CartItem>()
          .eq("user_id", u)
          .eq("shop_id", r.getShopId())
          .eq("sku_id", r.getSkuId())
          .eq("sugar", r.getSugar())
          .eq("ice", r.getIce()));

  // 4. 存在则合并数量，不存在则新增
  if (c != null) {
   int q = c.getQuantity() + r.getQuantity();
   if (q > 20) {
    return Result.fail("单项数量不能超过20");
   }
   c.setQuantity(q);
   c.setUpdateTime(LocalDateTime.now());
   mapper.updateById(c);
   return Result.ok(c);
  }

  c = new CartItem();
  c.setUserId(u);
  c.setShopId(r.getShopId());
  c.setSkuId(r.getSkuId());
  c.setSugar(r.getSugar());
  c.setIce(r.getIce());
  c.setQuantity(r.getQuantity());
  c.setCreateTime(LocalDateTime.now());
  c.setUpdateTime(LocalDateTime.now());
  mapper.insert(c);

  return Result.ok(c);
 }

 /**
  * 查询当前用户在指定门店的购物车列表
  */
 @GetMapping
 public Result list(@RequestParam Long shopId) {
  return Result.ok(mapper.selectList(new QueryWrapper<CartItem>()
          .eq("user_id", UserHolder.getUser().getId())
          .eq("shop_id", shopId)
          .orderByDesc("update_time")));
 }

 /**
  * 修改购物车中某项的数量
  */
 @PutMapping("/{id}")
 public Result quantity(@PathVariable Long id, @RequestParam Integer quantity) {
  if (quantity == null || quantity < 1 || quantity > 20) {
   return Result.fail("数量必须为1-20");
  }
  CartItem c = owned(id);
  if (c == null) {
   return Result.fail("购物车项不存在");
  }
  c.setQuantity(quantity);
  c.setUpdateTime(LocalDateTime.now());
  mapper.updateById(c);
  return Result.ok(c);
 }

 /**
  * 删除购物车中的某项
  */
 @DeleteMapping("/{id}")
 public Result delete(@PathVariable Long id) {
  CartItem c = owned(id);
  if (c == null) {
   return Result.fail("购物车项不存在");
  }
  mapper.deleteById(id);
  return Result.ok();
 }

 /**
  * 内部辅助方法：根据 ID 查询购物车项，并强制校验该条目属于当前登录用户（防越权）
  */
 private CartItem owned(Long id) {
  return mapper.selectOne(new QueryWrapper<CartItem>()
          .eq("id", id)
          .eq("user_id", UserHolder.getUser().getId()));
 }
}