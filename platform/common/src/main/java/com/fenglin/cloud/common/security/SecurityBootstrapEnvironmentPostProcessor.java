package com.fenglin.cloud.common.security;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * 启动最早期（配置加载后、容器刷新前）的安全配置校验：
 * 缺失或弱值直接终止启动，避免在连接数据库/对外监听之后才暴露问题。
 *
 * <p>通过 {@code META-INF/spring.factories} 注册，对所有引入 fl-common 的服务生效。</p>
 */
public class SecurityBootstrapEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment,
                                       SpringApplication application) {
        String url = environment.getProperty("spring.datasource.url", "");
        if (url.startsWith("jdbc:postgresql")) {
            SecretPolicy.require("FL_DB_PASSWORD",
                    environment.getProperty("spring.datasource.password"), 12);
        }
        String cryptoSalt = environment.getProperty("fl.security.crypto-salt");
        if (cryptoSalt != null && !cryptoSalt.isBlank()) {
            SecretPolicy.validate("FL_CRYPTO_SALT", cryptoSalt, 16);
        }
    }
}
