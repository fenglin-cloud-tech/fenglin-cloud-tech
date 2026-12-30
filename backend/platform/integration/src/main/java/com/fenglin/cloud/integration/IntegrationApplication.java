package com.fenglin.cloud.integration;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.fenglin.cloud.common.config.EnableFlCommon;

/**
 * 连接器平台服务（fl-mid-integration）。
 *
 * <p>设计来源：docs/design-any/02-连接器平台.md；契约：contracts/connector.openapi.yaml。
 * 职责：目录、租户实例与凭据、字段映射、双向同步、Webhook 投递、统一死信。</p>
 */
@SpringBootApplication
@EnableFlCommon
@EnableScheduling
@EnableConfigurationProperties(IntegrationProperties.class)
public class IntegrationApplication {

    public static void main(String[] args) {
        SpringApplication.run(IntegrationApplication.class, args);
    }
}
