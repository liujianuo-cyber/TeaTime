package com.hmdp.utils;

import lombok.Data;

import java.time.LocalDateTime;

@Data
//创建一个新的类 用来在Shop类的基础上增加过期时间字段 侵入性不强
public class RedisData {
    private LocalDateTime expireTime;
    private Object data;
}
