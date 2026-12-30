package com.fenglin.cloud.eventbus.config;

import java.time.Duration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.eventbus.dao.OutboxStore;
import com.fenglin.cloud.eventbus.dao.ProcessedEventStore;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.eventbus.event.OutboxDispatcher;
import com.fenglin.cloud.eventbus.event.OutboxRelay;
import com.fenglin.cloud.eventbus.event.RoutingOutboxDispatcher;
import com.fenglin.cloud.eventbus.service.AuditEventDispatcher;
import com.fenglin.cloud.eventbus.service.EventTransport;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;
import com.fenglin.cloud.eventbus.service.OutboxAuditClient;
import com.fenglin.cloud.eventbus.service.impl.HttpEventTransport;
import com.fenglin.cloud.eventbus.service.impl.KafkaEventTransport;
import com.fenglin.cloud.eventbus.service.impl.LoggingEventTransport;

/**
 * 事件总线自动装配：引入 fl-eventbus 的服务自动获得 Outbox、中继与审计客户端，
 * 无需重复声明 Bean。网关等无数据库进程不引入本模块。
 */
@AutoConfiguration
@ConditionalOnClass(JdbcTemplate.class)
@ConditionalOnProperty(name = "fl.events.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(FlEventBusProperties.class)
@EnableScheduling
public class FlEventBusAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OutboxStore outboxStore(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper,
                                   ApplicationEventPublisher publisher, FlEventBusProperties properties) {
        return new OutboxStore(jdbcTemplate, objectMapper, publisher,
                properties.getRelay().getMaxAttempts(),
                Duration.ofMillis(properties.getRelay().getBackoffMillis()));
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(EventTransport.class)
    @ConditionalOnProperty(name = "fl.events.transport", havingValue = "kafka")
    public KafkaEventTransport kafkaEventTransport(FlEventBusProperties properties,
                                                   Environment env) {
        return new KafkaEventTransport(properties.getKafka().getBootstrapServers(),
                properties.getKafka().getClientId(), properties.getKafka().getTimeoutMillis(),
                KafkaSecurityConfig.fromEnvironment(env));
    }

    @Bean
    @ConditionalOnMissingBean(EventTransport.class)
    @ConditionalOnProperty(name = "fl.events.transport", havingValue = "http")
    public HttpEventTransport httpEventTransport(FlEventBusProperties properties,
                                                 com.fenglin.cloud.common.serviceauth
                                                         .ServiceTokenService serviceTokenService) {
        return new HttpEventTransport(properties.getHttp().getSubscribers(),
                properties.getHttp().getTimeoutMillis(), serviceTokenService);
    }

    @Bean
    @ConditionalOnMissingBean(EventTransport.class)
    @ConditionalOnProperty(name = "fl.events.transport", havingValue = "logging", matchIfMissing = true)
    public LoggingEventTransport loggingEventTransport() {
        return new LoggingEventTransport();
    }

    @Bean
    @ConditionalOnMissingBean
    public AuditEventDispatcher auditEventDispatcher(
            @Value("${fl.audit.base-url:}") String auditBaseUrl, ObjectMapper objectMapper) {
        return new AuditEventDispatcher(auditBaseUrl, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public OutboxDispatcher outboxDispatcher(AuditEventDispatcher auditEventDispatcher,
                                             EventTransport eventTransport) {
        return new RoutingOutboxDispatcher(auditEventDispatcher, eventTransport);
    }

    @Bean
    @ConditionalOnMissingBean
    public OutboxRelay outboxRelay(OutboxStore outboxStore, OutboxDispatcher outboxDispatcher,
                                   FlEventBusProperties properties) {
        FlEventBusProperties.Relay relay = properties.getRelay();
        return new OutboxRelay(outboxStore, outboxDispatcher, properties.isInlineFlush(),
                relay.getBatchSize(),
                Duration.ofMillis(relay.getStaleMillis()),
                relay.getWorkers(), relay.getPollInterval(), relay.getInitialDelay(),
                relay.getRecoverInterval());
    }

    @Bean
    @ConditionalOnMissingBean(AuditClient.class)
    public AuditClient auditClient(OutboxStore outboxStore, ObjectMapper objectMapper,
                                   FlEventBusProperties properties) {
        return new OutboxAuditClient(outboxStore, objectMapper,
                properties.getRelay().getSource());
    }

    @Bean
    @ConditionalOnMissingBean
    public DomainEventPublisher domainEventPublisher(OutboxStore outboxStore,
                                                     FlEventBusProperties properties) {
        return new DomainEventPublisher(outboxStore, properties.getRelay().getSource());
    }

    /**
     * 处理事件存储，入参依次为jdbcTemplate 入参。
     *
     * @param jdbcTemplate jdbcTemplate 入参
     *
     * @return 事件存储
     */
    @Bean
    @ConditionalOnMissingBean
    public ProcessedEventStore processedEventStore(JdbcTemplate jdbcTemplate) {
        return new ProcessedEventStore(jdbcTemplate);
    }

    @Bean
    @ConditionalOnMissingBean
    public IdempotentEventHandler idempotentEventHandler(ProcessedEventStore store,
                                                         ObjectMapper objectMapper,
                                                         FlEventBusProperties properties) {
        return new IdempotentEventHandler(store, objectMapper,
                properties.getConsumer().getMaxAttempts(),
                properties.getConsumer().getBackoffMillis());
    }
}
