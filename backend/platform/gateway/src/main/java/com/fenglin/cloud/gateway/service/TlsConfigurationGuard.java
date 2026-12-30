package com.fenglin.cloud.gateway.service;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;

/**
 * 网关 TLS 配置校验：启用 HTTPS 时证书与口令必须由环境变量/挂载文件提供，
 * 缺失则启动失败并给出明确变量名，避免“以为开了 HTTPS 实际还是明文”。
 */
public class TlsConfigurationGuard implements InitializingBean {

    private final Environment environment;

    public TlsConfigurationGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        boolean enabled = Boolean.parseBoolean(
                environment.getProperty("server.ssl.enabled", "false"));
        if (!enabled) {
            return;
        }
        require("FL_TLS_KEY_STORE", environment.getProperty("server.ssl.key-store"));
        String type = environment.getProperty("server.ssl.key-store-type", "PKCS12");
        if (!"PEM".equalsIgnoreCase(type)) {
            require("FL_TLS_KEY_STORE_PASSWORD",
                    environment.getProperty("server.ssl.key-store-password"));
        }
        String protocols = environment.getProperty("server.ssl.enabled-protocols", "");
        if (protocols.contains("TLSv1.1") || protocols.contains("TLSv1,") || protocols.equals("TLSv1")) {
            throw new IllegalStateException("安全配置不合规：server.ssl.enabled-protocols 仅允许 TLSv1.2/TLSv1.3。");
        }
    }

    private static void require(String envName, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("启用 HTTPS 但缺少证书配置：" + envName
                    + " 未设置（证书路径/口令应通过环境变量或 K8s Secret 挂载）。");
        }
    }
}
