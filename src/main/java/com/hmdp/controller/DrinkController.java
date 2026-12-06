package com.hmdp.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.dto.Result;
import com.hmdp.entity.Drink;
import com.hmdp.entity.DrinkCategory;
import com.hmdp.entity.DrinkSku;
import com.hmdp.mapper.DrinkCategoryMapper;
import com.hmdp.mapper.DrinkMapper;
import com.hmdp.mapper.DrinkSkuMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 茶饮菜单控制器
 * 用于查询门店的菜单信息（分类、饮品及 SKU 规格）
 */
@RestController
@RequestMapping("/tea-menu")
public class DrinkController {

 @Resource
 private DrinkCategoryMapper categoryMapper;

 @Resource
 private DrinkMapper drinkMapper;

 @Resource
 private DrinkSkuMapper skuMapper;

 /**
  * 获取指定门店的完整菜单列表
  *
  * @param shopId 门店 ID
  * @return 包含分类、饮品及 SKU 列表的嵌套结构
  */
 @GetMapping("/shops/{shopId}")
 public Result menu(@PathVariable Long shopId) {
  List<Map<String, Object>> out = new ArrayList<>();

  // 1. 查询该门店下所有启用的饮品分类，按 sort 字段升序
  List<DrinkCategory> categories = categoryMapper.selectList(
          new QueryWrapper<DrinkCategory>()
                  .eq("shop_id", shopId)
                  .eq("status", 1)
                  .orderByAsc("sort")
  );

  // 2. 遍历分类，组装菜单数据
  for (DrinkCategory c : categories) {
   Map<String, Object> g = new LinkedHashMap<>();
   g.put("category", c);

   List<Map<String, Object>> ps = new ArrayList<>();

   // 查询该分类下所有启用的饮品
   List<Drink> drinks = drinkMapper.selectList(
           new QueryWrapper<Drink>()
                   .eq("shop_id", shopId)
                   .eq("category_id", c.getId())
                   .eq("status", 1)
   );

   for (Drink d : drinks) {
    Map<String, Object> p = new LinkedHashMap<>();
    p.put("drink", d);

    // 查询该饮品下所有启用的 SKU 规格（杯型、价格等）
    List<DrinkSku> skus = skuMapper.selectList(
            new QueryWrapper<DrinkSku>()
                    .eq("drink_id", d.getId())
                    .eq("status", 1)
    );
    p.put("skus", skus);

    ps.add(p);
   }

   g.put("products", ps);
   out.add(g);
  }

  return Result.ok(out);
 }
}