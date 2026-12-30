package com.fenglin.cloud.rls.service.impl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import com.fenglin.cloud.rls.service.SecretResolver;

/**
 * 本地/私有化 DSN 解析：支持 {@code env:NAME}、{@code file:/path} 与配置映射。
 * 生产环境应替换为 KMS/Vault 实现；解析结果不写日志。
 */
public class ConfiguredSecretResolver implements SecretResolver {

    private final Map<String, String> secrets;

    public ConfiguredSecretResolver(Map<String, String> secrets) {
        this.secrets = secrets == null ? Map.of() : Map.copyOf(secrets);
    }

    @Override
    public String resolve(String secretRef) {
        if (secretRef == null || secretRef.isBlank()) {
            return null;
        }
        if (secretRef.startsWith("env:")) {
            return System.getenv(secretRef.substring("env:".length()));
        }
        if (secretRef.startsWith("file:")) {
            Path path = Path.of(secretRef.substring("file:".length()));
            try {
                return Files.readString(path).trim();
            } catch (IOException ex) {
                return null;
            }
        }
        String configured = secrets.get(secretRef);
        if (configured != null) {
            return configured;
        }
        return secretRef.startsWith("jdbc:") ? secretRef : null;
    }
}
