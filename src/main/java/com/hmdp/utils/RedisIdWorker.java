package com.hmdp.utils;

import ch.qos.logback.classic.spi.EventArgUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
public class RedisIdWorker {

    //开始时间戳
    private static final long BEGIN_TIMESTAMP=1767225600L;
    //定义序列号位数
    private static final int COUNT_BITS=32;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    public long nextId(String keyPrefix){
        //前缀以区分不同的业务
        //1、生成时间戳
        LocalDateTime now = LocalDateTime.now();
        long nowSecond=now.toEpochSecond(ZoneOffset.UTC);
        long timeStamp=nowSecond- BEGIN_TIMESTAMP;
        //2、生成序列号
        //Redis单个key的自增长有上限 64位
        //获取当前日期 精确到天
        String date = now.format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        Long count = stringRedisTemplate.opsForValue().increment("icr:" + keyPrefix + ":" + date);
        //3、拼接并返回
        //数字的高位时时间戳 低位是序列号 位运算返回long
        return timeStamp << COUNT_BITS | count;
    }

}
