package com.hmdp.service;

import com.hmdp.dto.Result;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

@Service
public class VoucherWalletService {
    @Resource private JdbcTemplate jdbc;

    public Result myVouchers(Long userId, Integer status) {
        String sql = "SELECT vo.id voucherOrderId,vo.status,vo.create_time acquireTime," +
                "v.id voucherId,v.shop_id shopId,v.title,v.sub_title subTitle,v.rules," +
                "v.actual_value actualValue,v.pay_value payValue " +
                "FROM tb_voucher_order vo JOIN tb_voucher v ON v.id=vo.voucher_id " +
                "WHERE vo.user_id=?" + (status == null ? "" : " AND vo.status=?") +
                " ORDER BY vo.create_time DESC";
        return status == null ? Result.ok(jdbc.queryForList(sql, userId))
                : Result.ok(jdbc.queryForList(sql, userId, status));
    }
}
