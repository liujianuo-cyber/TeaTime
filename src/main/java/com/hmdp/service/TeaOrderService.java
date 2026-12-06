package com.hmdp.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.dto.CreateOrderRequest;
import com.hmdp.entity.CartItem;
import com.hmdp.entity.TeaOrder;
import com.hmdp.entity.TeaOrderItem;
import com.hmdp.mapper.CartItemMapper;
import com.hmdp.mapper.TeaOrderItemMapper;
import com.hmdp.mapper.TeaOrderMapper;
import com.hmdp.utils.RedisIdWorker;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 茶饮订单服务类
 * 包含下单、查询、状态流转及权限校验等核心业务逻辑
 */
@Service
public class TeaOrderService {

    // 订单状态常量
    public static final int PENDING_PAY = 10;
    public static final int PAID = 20;
    public static final int MAKING = 30;
    public static final int READY = 40;
    public static final int COMPLETED = 50;
    public static final int CANCELLED = 90;

    // 允许的糖度与冰量选项
    private static final Set<String> SUGARS = new HashSet<>(Arrays.asList("无糖", "三分糖", "五分糖", "七分糖", "全糖"));
    private static final Set<String> ICES = new HashSet<>(Arrays.asList("热", "常温", "少冰", "正常冰"));

    @Resource
    private CartItemMapper cartMapper;
    @Resource
    private TeaOrderMapper orderMapper;
    @Resource
    private TeaOrderItemMapper itemMapper;
    @Resource
    private RedisIdWorker idWorker;
    @Resource
    private JdbcTemplate jdbc;

    /**
     * 校验糖度和冰量是否合法
     */
    public void validateOptions(String sugar, String ice) {
        if (!SUGARS.contains(sugar) || !ICES.contains(ice)) {
            throw new IllegalArgumentException("糖度或冰量选项无效");
        }
    }

    /**
     * 创建订单（核心链路）
     */
    @Transactional(rollbackFor = Exception.class)
    public TeaOrder create(Long userId, CreateOrderRequest req) {
        // 1. 基础参数校验
        if (req == null || req.getShopId() == null || req.getRequestNo() == null
                || req.getRequestNo().trim().isEmpty() || req.getRequestNo().length() > 64
                || req.getCartItemIds() == null || req.getCartItemIds().isEmpty()) {
            throw new IllegalArgumentException("门店、请求号和购物车项不能为空");
        }

        // 2. 幂等性校验：根据 requestNo 查询是否已经生成过订单
        TeaOrder existed = orderMapper.selectOne(
                new QueryWrapper<TeaOrder>()
                        .eq("user_id", userId)
                        .eq("request_no", req.getRequestNo())
        );
        if (existed != null) {
            return existed;
        }

        // 3. 校验并获取购物车项、SKU 和商品信息 (联表查询，确保价格真实有效)
        String sql = "SELECT c.id, c.sku_id, c.quantity, c.sugar, c.ice, d.id AS drink_id, d.name, s.cup_size, s.price " +
                "FROM tb_cart_item c " +
                "JOIN tb_drink_sku s ON s.id = c.sku_id " +
                "JOIN tb_drink d ON d.id = s.drink_id " +
                "JOIN tb_shop sh ON sh.id = c.shop_id " +
                "WHERE c.user_id = ? AND c.shop_id = ? AND c.id IN (" + placeholders(req.getCartItemIds().size()) + ") " +
                "AND d.status = 1 AND s.status = 1";

        List<Map<String, Object>> rows = jdbc.queryForList(sql, args(userId, req.getShopId(), req.getCartItemIds()));

        // 防篡改校验：查出来的数量必须与请求的购物车项数量一致，防止夹带私货或使用已下架的废数据
        if (rows.size() != new HashSet<>(req.getCartItemIds()).size()) {
            throw new IllegalStateException("购物车项、门店或商品状态已变化");
        }

        // 4. 服务端重新计算总价
        int total = 0;
        for (Map<String, Object> row : rows) {
            int q = ((Number) row.get("quantity")).intValue();
            if (q < 1 || q > 20) {
                throw new IllegalArgumentException("单项数量必须为1-20");
            }
            validateOptions((String) row.get("sugar"), (String) row.get("ice"));
            total = Math.addExact(total, Math.multiplyExact(((Number) row.get("price")).intValue(), q));
        }

        // 5. 优惠券校验与计算（悲观锁）
        int discount = 0;
        if (req.getVoucherOrderId() != null) {
            // FOR UPDATE 加行锁，防止并发下同一张券被多次使用
            List<Map<String, Object>> coupons = jdbc.queryForList(
                    "SELECT vo.id, v.shop_id, v.actual_value " +
                            "FROM tb_voucher_order vo " +
                            "JOIN tb_voucher v ON v.id = vo.voucher_id " +
                            "WHERE vo.id = ? AND vo.user_id = ? AND vo.status = 1 FOR UPDATE",
                    req.getVoucherOrderId(), userId
            );
            if (coupons.isEmpty()) {
                throw new IllegalStateException("优惠券不存在、已使用或不属于当前用户");
            }
            Map<String, Object> coupon = coupons.get(0);
            if (((Number) coupon.get("shop_id")).longValue() != req.getShopId()) {
                throw new IllegalArgumentException("优惠券不适用于当前门店");
            }
            discount = Math.min(total, ((Number) coupon.get("actual_value")).intValue());
        }

        // 6. 构造并保存订单主记录
        TeaOrder order = new TeaOrder();
        order.setId(idWorker.nextId("tea-order"));
        order.setUserId(userId);
        order.setShopId(req.getShopId());
        order.setRequestNo(req.getRequestNo());
        order.setTotalAmount(total);
        order.setDiscountAmount(discount);
        order.setPayAmount(total - discount);
        order.setVoucherOrderId(req.getVoucherOrderId());
        order.setStatus(PENDING_PAY);
        // 6位取餐码生成
        order.setPickupCode(String.format("%06d", Math.floorMod(order.getId(), 1000000)));
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());

        try {
            orderMapper.insert(order);
        } catch (DuplicateKeyException e) {
            // 兜底防重：如果并发请求同时越过第 2 步的校验，利用数据库唯一索引拦截
            return orderMapper.selectOne(
                    new QueryWrapper<TeaOrder>().eq("user_id", userId).eq("request_no", req.getRequestNo())
            );
        }

        // 7. 保存订单明细快照
        for (Map<String, Object> row : rows) {
            TeaOrderItem i = new TeaOrderItem();
            i.setOrderId(order.getId());
            i.setDrinkId(num(row, "drink_id"));
            i.setSkuId(num(row, "sku_id"));
            i.setDrinkName((String) row.get("name"));
            i.setCupSize((String) row.get("cup_size"));
            i.setSugar((String) row.get("sugar"));
            i.setIce((String) row.get("ice"));

            int price = ((Number) row.get("price")).intValue();
            int q = ((Number) row.get("quantity")).intValue();
            i.setUnitPrice(price);
            i.setQuantity(q);
            i.setSubtotal(price * q);
            itemMapper.insert(i);
        }

        // 8. 核销优惠券
        if (req.getVoucherOrderId() != null) {
            int used = jdbc.update(
                    "UPDATE tb_voucher_order SET status = 2, use_time = NOW(), update_time = NOW() " +
                            "WHERE id = ? AND user_id = ? AND status = 1",
                    req.getVoucherOrderId(), userId
            );
            if (used != 1) {
                throw new IllegalStateException("优惠券已被使用");
            }
        }

        // 9. 清理已结算的购物车项
        jdbc.update(
                "DELETE FROM tb_cart_item WHERE user_id = ? AND shop_id = ? AND id IN (" + placeholders(req.getCartItemIds().size()) + ")",
                args(userId, req.getShopId(), req.getCartItemIds())
        );

        return order;
    }

    /**
     * 查询当前用户的订单列表
     */
    public List<TeaOrder> list(Long userId) {
        return orderMapper.selectList(
                new QueryWrapper<TeaOrder>().eq("user_id", userId).orderByDesc("create_time")
        );
    }

    /**
     * 查看订单详情
     */
    public Map<String, Object> detail(Long userId, Long id) {
        TeaOrder o = orderMapper.selectOne(
                new QueryWrapper<TeaOrder>().eq("id", id).eq("user_id", userId)
        );
        if (o == null) {
            throw new NoSuchElementException("订单不存在或无权访问");
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("order", o);
        r.put("items", itemMapper.selectList(new QueryWrapper<TeaOrderItem>().eq("order_id", id)));
        return r;
    }

    /**
     * 顾客状态流转（支付/取消）
     * 核心：带原状态条件和 user_id 条件更新，防止越权和非法跳转
     */
    public void customerTransition(Long userId, Long id, int from, int to) {
        String sql = "UPDATE tb_tea_order SET status = ?, update_time = NOW(), " +
                "pay_time = IF(? = 20, NOW(), pay_time), " +
                "cancel_time = IF(? = 90, NOW(), cancel_time) " +
                "WHERE id = ? AND user_id = ? AND status = ?";
        int n = jdbc.update(sql, to, to, to, id, userId, from);
        if (n != 1) {
            throw new IllegalStateException("订单不存在或状态不允许");
        }
    }

    /**
     * 门店操作员状态流转（制作/出餐/核销）
     * 核心：关联 tb_shop_operator 校验操作员是否有该门店权限
     */
    public void operatorTransition(Long operatorId, Long id, int from, int to) {
        String sql = "UPDATE tb_tea_order o " +
                "JOIN tb_shop_operator p ON p.shop_id = o.shop_id " +
                "SET o.status = ?, o.update_time = NOW() " +
                "WHERE o.id = ? AND p.user_id = ? AND p.enabled = 1 AND o.status = ?";
        int n = jdbc.update(sql, to, id, operatorId, from);
        if (n != 1) {
            throw new IllegalStateException("无门店权限或订单状态不允许");
        }
    }

    /**
     * 辅助工具：获取 Long 类型参数
     */
    private static Long num(Map<String, Object> r, String k) {
        return ((Number) r.get(k)).longValue();
    }

    /**
     * 辅助工具：生成 SQL 占位符 (?,?,?)
     */
    private static String placeholders(int n) {
        StringJoiner j = new StringJoiner(",");
        for (int i = 0; i < n; i++) {
            j.add("?");
        }
        return j.toString();
    }

    /**
     * 辅助工具：拼接 SQL 参数
     */
    private static Object[] args(Object a, Object b, List<Long> ids) {
        List<Object> x = new ArrayList<>();
        x.add(a);
        x.add(b);
        x.addAll(ids);
        return x.toArray();
    }
}