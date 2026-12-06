package com.hmdp.config;

import lombok.var;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;

@Configuration
public class RedissonConfig {
    @Value("${spring.redis.host}") private String host;
    @Value("${spring.redis.port}") private int port;
    @Value("${spring.redis.password:}") private String password;
    @Bean
    public RedissonClient redissonClient() {
        //配置
        Config config = new Config();
        org.redisson.config.SingleServerConfig server = config.useSingleServer().setAddress("redis://" + host + ":" + port);
        if (StringUtils.hasText(password)) server.setPassword(password);
        //创建Redisson对象
        return Redisson.create(config);
    }
}
