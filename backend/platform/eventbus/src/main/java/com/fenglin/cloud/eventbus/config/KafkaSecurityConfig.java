package com.fenglin.cloud.eventbus.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.core.env.Environment;

/**
 * Kafka 安全参数解析：把环境变量映射为 Kafka 客户端配置。
 *
 * <p>基线（等保 CN-03/CN-04）：</p>
 * <pre>
 * FL_KAFKA_SECURITY_PROTOCOL=SASL_SSL
 * FL_KAFKA_SASL_MECHANISM=SCRAM-SHA-512
 * FL_KAFKA_SASL_JAAS_CONFIG=org.apache.kafka.common.security.scram.ScramLoginModule
 *   required username="fl-events" password="***";
 * FL_KAFKA_SSL_TRUSTSTORE_LOCATION=/etc/fl/kafka/truststore.jks
 * FL_KAFKA_SSL_TRUSTSTORE_PASSWORD=***
 * FL_KAFKA_SSL_ENDPOINT_IDENTIFICATION_ALGORITHM=https
 * </pre>
 *
 * <p>未配置 {@code FL_KAFKA_SECURITY_PROTOCOL} 时不附加任何安全参数（本地开发 PLAINTEXT）；
 * 生产编排模板强制注入上述变量，缺失时由部署流水线校验失败。</p>
 */
public final class KafkaSecurityConfig {

    private KafkaSecurityConfig() {
    }

    /**
     * 由入参还原相关数据，入参依次为environment 入参。
     *
     * @param environment environment 入参
     *
     * @return 相关数据
     */
    public static Map<String, String> fromEnvironment(Environment environment) {
        Map<String, String> props = new LinkedHashMap<>();
        put(props, "security.protocol", environment.getProperty("FL_KAFKA_SECURITY_PROTOCOL"));
        put(props, "sasl.mechanism", environment.getProperty("FL_KAFKA_SASL_MECHANISM"));
        put(props, "sasl.jaas.config", environment.getProperty("FL_KAFKA_SASL_JAAS_CONFIG"));
        put(props, "ssl.truststore.location",
                environment.getProperty("FL_KAFKA_SSL_TRUSTSTORE_LOCATION"));
        put(props, "ssl.truststore.password",
                environment.getProperty("FL_KAFKA_SSL_TRUSTSTORE_PASSWORD"));
        put(props, "ssl.keystore.location",
                environment.getProperty("FL_KAFKA_SSL_KEYSTORE_LOCATION"));
        put(props, "ssl.keystore.password",
                environment.getProperty("FL_KAFKA_SSL_KEYSTORE_PASSWORD"));
        put(props, "ssl.endpoint.identification.algorithm",
                environment.getProperty("FL_KAFKA_SSL_ENDPOINT_IDENTIFICATION_ALGORITHM"));
        return Map.copyOf(props);
    }

    private static void put(Map<String, String> props, String key, String value) {
        if (value != null && !value.isBlank()) {
            props.put(key, value.trim());
        }
    }
}
