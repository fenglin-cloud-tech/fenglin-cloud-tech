package com.fenglin.cloud.oac;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.fenglin.cloud.common.config.EnableFlCommon;

/**
 * 丰麟云枢「oac」服务启动类，负责装配本模块 Spring 上下文与运行时依赖。
 */
@SpringBootApplication
@EnableFlCommon
public class OacApplication {

    public static void main(String[] args) {
        SpringApplication.run(OacApplication.class, args);
    }
}
