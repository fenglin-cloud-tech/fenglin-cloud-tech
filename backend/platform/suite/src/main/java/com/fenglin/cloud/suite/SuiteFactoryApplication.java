package com.fenglin.cloud.suite;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.fenglin.cloud.common.config.EnableFlCommon;
import com.fenglin.cloud.suite.config.SuiteFactoryProperties;

/**
 * 行业套件工厂服务（fl-mid-suite）：制品导入导出、签名校验、市场与评审。
 */
@SpringBootApplication
@EnableFlCommon
@EnableScheduling
@EnableConfigurationProperties(SuiteFactoryProperties.class)
public class SuiteFactoryApplication {

    /**
     * 处理相关数据，入参依次为args 入参。
     *
     * @param args args 入参
     */
    public static void main(String[] args) {
        SpringApplication.run(SuiteFactoryApplication.class, args);
    }
}
