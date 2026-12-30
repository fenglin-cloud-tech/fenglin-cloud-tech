package com.fenglin.cloud.integration.runtime;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.integration.adapter.AdapterException;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeRequest;
import com.fenglin.cloud.integration.adapter.AdapterRegistry;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.ConnectorCatalogRepository;
import com.fenglin.cloud.integration.config.IntegrationProperties;
import com.fenglin.cloud.integration.instance.InstanceRepository;
import com.fenglin.cloud.integration.instance.InstanceService;

/**
 * 连接器实例健康检查（设计 02 §9.3）：HEALTHY / DEGRADED / UNREACHABLE。
 * 状态变化发布 fl.integration.instance.status.changed.v1，供管理端实时刷新。
 */
@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);

    private final InstanceRepository instanceRepository;
    private final InstanceService instanceService;
    private final ConnectorCatalogRepository catalogRepository;
    private final AdapterRegistry adapterRegistry;
    private final DomainEventPublisher eventPublisher;
    private final Clock clock;
    private final IntegrationProperties properties;

    public HealthService(InstanceRepository instanceRepository, InstanceService instanceService,
                         ConnectorCatalogRepository catalogRepository,
                         AdapterRegistry adapterRegistry, DomainEventPublisher eventPublisher,
                         Clock clock,
                         IntegrationProperties properties) {
        this.instanceRepository = instanceRepository;
        this.instanceService = instanceService;
        this.catalogRepository = catalogRepository;
        this.adapterRegistry = adapterRegistry;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.properties = properties;
    }

    /**
     * 校验相关数据，入参依次为租户标识、实例。
     *
     * @param tenantId 租户标识
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    public String check(String tenantId, String instanceId) {
        InstanceRepository.InstanceRow instance = instanceRepository.find(tenantId, instanceId)
                .orElse(null);
        if (instance == null) {
            return "UNKNOWN";
        }
        String health;
        String message = null;
        try {
            ConnectorDefinition definition = catalogRepository.find(instance.connectorCode())
                    .orElseThrow(() -> new IllegalStateException("目录缺失"));
            String objectCode = definition.objects().isEmpty() ? null
                    : definition.objects().get(0).objectCode();
            adapterRegistry.require(definition.protocol()).probe(new ProbeRequest(instanceId,
                    instance.endpoint(), instance.authType(),
                    instanceService.credential(instance), objectCode, instance.timezone()));
            health = "HEALTHY";
        } catch (AdapterException ex) {
            health = ex.failureType() == AdapterException.FailureType.AUTH
                    ? "DEGRADED" : "UNREACHABLE";
            message = ex.getMessage();
        } catch (RuntimeException ex) {
            health = "DEGRADED";
            message = ex.getMessage();
        }
        boolean changed = !health.equals(instance.healthStatus());
        instanceRepository.updateHealth(tenantId, instanceId, health, message,
                Instant.now(clock));
        if (changed) {
            try {
                eventPublisher.publish("fl.integration.instance.status.changed.v1",
                        "fl.integration.instance.status.changed.v1",
                        Map.of("instanceId", instanceId, "healthStatus", health,
                                "previousStatus", instance.healthStatus()));
            } catch (RuntimeException ex) {
                log.warn("实例健康事件发布失败 instanceId={}", instanceId);
            }
        }
        return health;
    }

    /** 巡检入口：由 HealthScheduler 调用，也可由运维手动触发。 */
    public int checkDue(int limit) {
        List<InstanceRepository.InstanceRow> candidates =
                instanceRepository.listForHealthCheck(Math.max(1, limit));
        int checked = 0;
        for (InstanceRepository.InstanceRow instance : candidates) {
            try {
                check(instance.tenantId(), instance.instanceId());
                checked++;
            } catch (RuntimeException ex) {
                log.warn("健康检查失败 instanceId={}", instance.instanceId());
            }
        }
        return checked;
    }

    /**
     * 处理相关数据。
     */
    @Scheduled(fixedDelayString = "${fl.integration.health.check-interval-ms:300000}")
    public void tick() {
        if (!properties.getHealth().isSchedulerEnabled()) {
            return;
        }
        checkDue(50);
    }
}
