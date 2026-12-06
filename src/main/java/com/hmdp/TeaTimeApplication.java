package com.hmdp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 茶语时光启动类
 */
@MapperScan("com.hmdp.mapper")
@EnableScheduling
@SpringBootApplication
public class TeaTimeApplication {

    public static void main(String[] args) {
        SpringApplication.run(TeaTimeApplication.class, args);
    }

}