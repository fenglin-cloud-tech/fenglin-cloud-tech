package com.fenglin.cloud.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;


// 令牌吊销纪元轮询依赖 Spring 调度器（IamTokenStatusClient.refreshEpoch）

/**
 * 丰麟云枢「gateway」服务启动类，负责装配本模块 Spring 上下文与运行时依赖。
 */
@EnableScheduling
@SpringBootApplication
public class GatewayApplication {

    /**
     * 处理相关数据，入参依次为args 入参。
     *
     * @param args args 入参
     */
    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
