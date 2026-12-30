package com.fenglin.cloud.eventbus;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.fenglin.cloud.eventbus.config.KafkaSecurityConfig;
import com.fenglin.cloud.eventbus.service.impl.KafkaEventTransport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kafka 安全基线：环境变量映射为 Kafka 客户端配置，未配置时不附加任何安全参数。
 */
class KafkaSecurityConfigTest {

    @Test
    void mapsSaslSslEnvironment() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("FL_KAFKA_SECURITY_PROTOCOL", "SASL_SSL")
                .withProperty("FL_KAFKA_SASL_MECHANISM", "SCRAM-SHA-512")
                .withProperty("FL_KAFKA_SASL_JAAS_CONFIG",
                        "org.apache.kafka.common.security.scram.ScramLoginModule required "
                                + "username=\"fl-events\" password=\"***\";")
                .withProperty("FL_KAFKA_SSL_TRUSTSTORE_LOCATION", "/etc/fl/kafka/truststore.jks")
                .withProperty("FL_KAFKA_SSL_ENDPOINT_IDENTIFICATION_ALGORITHM", "https");

        Map<String, String> props = KafkaSecurityConfig.fromEnvironment(environment);
        assertEquals("SASL_SSL", props.get("security.protocol"));
        assertEquals("SCRAM-SHA-512", props.get("sasl.mechanism"));
        assertEquals("https", props.get("ssl.endpoint.identification.algorithm"));
        assertTrue(props.get("sasl.jaas.config").contains("ScramLoginModule"));

        Map<String, Object> producer = KafkaEventTransport.producerConfig("kafka:9093", "fl-test",
                props);
        assertEquals("SASL_SSL", producer.get("security.protocol"));
        assertEquals("SCRAM-SHA-512", producer.get("sasl.mechanism"));
        assertEquals(Boolean.TRUE, producer.get("enable.idempotence"));
    }

    @Test
    void emptyEnvironmentKeepsPlaintextForLocalDev() {
        assertTrue(KafkaSecurityConfig.fromEnvironment(new MockEnvironment()).isEmpty());
        Map<String, Object> producer = KafkaEventTransport.producerConfig("localhost:9092", "fl");
        assertFalse(producer.containsKey("security.protocol"));
        assertEquals("all", producer.get("acks"));
    }
}
