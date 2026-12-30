package com.fenglin.cloud.authz;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.fenglin.cloud.common.config.EnableFlCommon;

/**
 * 丰麟云枢「authz」服务启动类，负责装配本模块 Spring 上下文与运行时依赖。
 */
@SpringBootApplication
@EnableFlCommon
public class AuthzApplication {

    /**
     * 处理相关数据，入参依次为args 入参。
     *
     * @param args args 入参
     */
    public static void main(String[] args) {
        SpringApplication.run(AuthzApplication.class, args);
    }
}
