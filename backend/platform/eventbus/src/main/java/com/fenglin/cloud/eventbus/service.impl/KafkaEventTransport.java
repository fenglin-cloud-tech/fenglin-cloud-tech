package com.fenglin.cloud.eventbus.service.impl;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;

import com.fenglin.cloud.eventbus.config.KafkaSecurityConfig;
import com.fenglin.cloud.eventbus.service.EventDeliveryException;
import com.fenglin.cloud.eventbus.service.EventTransport;
import com.fenglin.cloud.eventbus.service.OutboxMessage;

/**
 * Kafka 事件总线适配器。同步等待 broker ack，失败抛出异常交给 Outbox 重试，
 * 开启幂等生产者（enable.idempotence）避免重试导致 broker 端重复写入。
 *
 * <p>安全基线：生产必须使用 {@code SASL_SSL}。安全参数由
 * {@link KafkaSecurityConfig} 从环境变量解析，未配置时保持 PLAINTEXT（仅本地开发）。</p>
 */
public class KafkaEventTransport implements EventTransport, AutoCloseable {

    private final KafkaProducer<String, String> producer;
    private final long timeoutMillis;

    public KafkaEventTransport(String bootstrapServers, String clientId, long timeoutMillis) {
        this(bootstrapServers, clientId, timeoutMillis, Map.of());
    }

    public KafkaEventTransport(String bootstrapServers, String clientId, long timeoutMillis,
                               Map<String, String> securityProps) {
        this.timeoutMillis = timeoutMillis;
        this.producer = new KafkaProducer<>(producerConfig(bootstrapServers, clientId,
                securityProps));
    }

    public static Map<String, Object> producerConfig(String bootstrapServers, String clientId) {
        return producerConfig(bootstrapServers, clientId, Map.of());
    }

    public static Map<String, Object> producerConfig(String bootstrapServers, String clientId,
                                              Map<String, String> securityProps) {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ProducerConfig.CLIENT_ID_CONFIG, clientId);
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        config.put(ProducerConfig.ACKS_CONFIG, "all");
        config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        config.put(ProducerConfig.RETRIES_CONFIG, 3);
        config.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 2000);
        config.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 5000);
        config.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 3000);
        if (securityProps != null) {
            config.putAll(securityProps);
        }
        return config;
    }

    @Override
    public void send(OutboxMessage message) {
        try {
            producer.send(new ProducerRecord<>(message.topic(), message.tenantId(), message.payload()))
                    .get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EventDeliveryException("Kafka 投递被中断：eventId=" + message.id(), ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new EventDeliveryException("Kafka 投递失败：eventId=" + message.id(), ex);
        }
    }

    @Override
    public void close() {
        producer.close();
    }
}
