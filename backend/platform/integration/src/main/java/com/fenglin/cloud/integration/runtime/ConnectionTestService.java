package com.fenglin.cloud.integration.runtime;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.integration.adapter.AdapterException;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchPage;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeRequest;
import com.fenglin.cloud.integration.adapter.AdapterRegistry;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.ConnectorCatalogRepository;
import com.fenglin.cloud.integration.instance.AuthType;
import com.fenglin.cloud.integration.instance.CredentialValidator;
import com.fenglin.cloud.integration.instance.EndpointPolicy;
import com.fenglin.cloud.integration.instance.InstanceDtos.Check;
import com.fenglin.cloud.integration.instance.InstanceDtos.ConnectionTestRequest;
import com.fenglin.cloud.integration.instance.InstanceDtos.ConnectionTestResult;
import com.fenglin.cloud.integration.instance.InstanceDtos.RateLimit;
import com.fenglin.cloud.integration.instance.InstanceRepository;
import com.fenglin.cloud.integration.instance.InstanceService;

/**
 * 连通性与权限探测（AC-02-01）：只读探测、不落业务数据，返回逐项检查结果。
 * 全部通过返回 200；任一失败返回 424 + data.details（FL140104）。
 */
@Service
public class ConnectionTestService {

    private final InstanceRepository instanceRepository;
    private final InstanceService instanceService;
    private final ConnectorCatalogRepository catalogRepository;
    private final AdapterRegistry adapterRegistry;
    private final EndpointPolicy endpointPolicy;
    private final Clock clock;

    public ConnectionTestService(InstanceRepository instanceRepository,
                                 InstanceService instanceService,
                                 ConnectorCatalogRepository catalogRepository,
                                 AdapterRegistry adapterRegistry, EndpointPolicy endpointPolicy,
                                 Clock clock) {
        this.instanceRepository = instanceRepository;
        this.instanceService = instanceService;
        this.catalogRepository = catalogRepository;
        this.adapterRegistry = adapterRegistry;
        this.endpointPolicy = endpointPolicy;
        this.clock = clock;
    }

    public ResponseEntity<ApiResponse<?>> test(
            String instanceId, ConnectionTestRequest request) {
        String tenantId = TenantContext.requireTenantId();
        InstanceRepository.InstanceRow instance = instanceRepository.find(tenantId, instanceId)
                .orElseThrow(() -> ApiException.notFound("连接器实例不存在：" + instanceId));
        String objectCode = request == null || request.objectCode() == null
                ? null : request.objectCode();
        int dryRunLimit = request == null || request.dryRunLimit() == null
                ? 1 : Math.min(20, Math.max(1, request.dryRunLimit()));
        long started = System.nanoTime();
        List<Check> checks = new ArrayList<>();

        boolean endpointOk = true;
        try {
            endpointPolicy.validateInstanceEndpoint(instance.endpoint(), instance.networkProfile());
            checks.add(new Check("ENDPOINT", true, "endpoint 协议与出口策略通过"));
        } catch (ApiException ex) {
            endpointOk = false;
            checks.add(new Check("ENDPOINT", false, ex.getMessage()));
        }

        boolean credentialOk = true;
        Map<String, Object> credential = null;
        try {
            CredentialValidator.validate(AuthType.parse(instance.authType()),
                    credential = instanceService.credential(instance));
            checks.add(new Check("CREDENTIAL", true, "凭据完整且可解密"));
        } catch (RuntimeException ex) {
            credentialOk = false;
            checks.add(new Check("CREDENTIAL", false, "凭据校验失败：" + ex.getMessage()));
        }

        RateLimit rateLimit = instanceService.rateLimitOf(instance);
        boolean rateOk = rateLimit.maxRequestsPerSecond() != null
                && rateLimit.maxRequestsPerSecond() >= 1
                && rateLimit.maxRequestsPerSecond() <= 5000;
        checks.add(new Check("RATE_LIMIT", rateOk, "限流 " + rateLimit.maxRequestsPerSecond()
                + " rps / " + rateLimit.maxConcurrency() + " 并发"));

        ConnectorDefinition definition = catalogRepository.find(instance.connectorCode())
                .orElseThrow(() -> ApiException.notFound("连接器目录缺失"));
        String probeObject = objectCode != null ? objectCode
                : definition.objects().isEmpty() ? null : definition.objects().get(0).objectCode();
        boolean authOk = false;
        AdapterException.FailureType failureType = null;
        int sampleCount = 0;
        try {
            if (credential == null) {
                throw new AdapterException(AdapterException.FailureType.AUTH, "凭据不可用");
            }
            adapterRegistry.require(definition.protocol()).probe(new ProbeRequest(instanceId,
                    instance.endpoint(), instance.authType(), credential, probeObject,
                    instance.timezone()));
            authOk = true;
            checks.add(new Check("AUTH", true, "对端认证与连通性正常"));
        } catch (AdapterException ex) {
            failureType = ex.failureType();
            checks.add(new Check("AUTH", false, ex.getMessage()));
        }

        if (objectCode != null && authOk) {
            try {
                FetchPage page = adapterRegistry.require(definition.protocol()).fetch(
                        new FetchRequest(instanceId, instance.endpoint(), instance.authType(),
                                credential, objectCode, null, null, dryRunLimit, 0,
                                instance.timezone(), rateLimit.maxRequestsPerSecond()));
                sampleCount = page.records().size();
                checks.add(new Check("OBJECT", true,
                        "对象 " + objectCode + " 读取 " + sampleCount + " 条样本"));
            } catch (AdapterException ex) {
                failureType = ex.failureType();
                checks.add(new Check("OBJECT", false, ex.getMessage()));
            }
        }

        boolean ok = endpointOk && credentialOk && rateOk && authOk
                && checks.stream().filter(check -> "OBJECT".equals(check.name()))
                        .allMatch(Check::ok);
        int latency = (int) ((System.nanoTime() - started) / 1_000_000);
        ConnectionTestResult result = new ConnectionTestResult(ok, latency, checks,
                objectCode == null ? null : sampleCount);
        updateHealth(instance, ok, credentialOk, failureType, checks);
        if (ok) {
            return ResponseEntity.ok(ApiResponse.ok(result));
        }
        return ResponseEntity.status(HttpStatus.FAILED_DEPENDENCY)
                .body(new ApiResponse<>("FL140104", "连通性、认证或对象读取检查未通过",
                        TenantContext.requestId(), Map.of("details", checks)));
    }

    private void updateHealth(InstanceRepository.InstanceRow instance, boolean ok,
                              boolean credentialOk, AdapterException.FailureType failureType,
                              List<Check> checks) {
        String health;
        if (ok) {
            health = "HEALTHY";
        } else if (!credentialOk || (failureType != null
                && failureType != AdapterException.FailureType.TRANSIENT)) {
            health = "DEGRADED";
        } else {
            health = "UNREACHABLE";
        }
        String message = checks.stream().filter(check -> !check.ok())
                .map(check -> check.name() + "：" + check.message())
                .reduce((a, b) -> a + "；" + b).orElse(null);
        instanceRepository.updateHealth(instance.tenantId(), instance.instanceId(), health,
                message, Instant.now(clock));
    }
}
