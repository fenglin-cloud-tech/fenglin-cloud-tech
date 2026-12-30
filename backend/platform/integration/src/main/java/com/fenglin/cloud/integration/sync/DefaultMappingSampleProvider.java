package com.fenglin.cloud.integration.sync;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.integration.adapter.AdapterException;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchPage;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchRequest;
import com.fenglin.cloud.integration.adapter.AdapterRegistry;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.ConnectorCatalogRepository;
import com.fenglin.cloud.integration.instance.InstanceRepository;
import com.fenglin.cloud.integration.instance.InstanceService;
import com.fenglin.cloud.integration.mapping.MappingSampleProvider;

/**
 * 映射预览的真实样本来源：按实例凭据拉取对端前 N 条，仅用于预览，不落业务库。
 */
@Component
public class DefaultMappingSampleProvider implements MappingSampleProvider {

    private final InstanceRepository instanceRepository;
    private final InstanceService instanceService;
    private final ConnectorCatalogRepository catalogRepository;
    private final AdapterRegistry adapterRegistry;

    public DefaultMappingSampleProvider(InstanceRepository instanceRepository,
                                        InstanceService instanceService,
                                        ConnectorCatalogRepository catalogRepository,
                                        AdapterRegistry adapterRegistry) {
        this.instanceRepository = instanceRepository;
        this.instanceService = instanceService;
        this.catalogRepository = catalogRepository;
        this.adapterRegistry = adapterRegistry;
    }

    @Override
    public List<Map<String, Object>> fetch(String tenantId, String instanceId, String objectCode,
                                           int limit) {
        InstanceRepository.InstanceRow instance = instanceRepository.find(tenantId, instanceId)
                .orElseThrow(() -> ApiException.notFound("连接器实例不存在：" + instanceId));
        ConnectorDefinition definition = catalogRepository.find(instance.connectorCode())
                .orElseThrow(() -> ApiException.notFound("连接器目录缺失"));
        try {
            FetchPage page = adapterRegistry.require(definition.protocol()).fetch(
                    new FetchRequest(instanceId, instance.endpoint(), instance.authType(),
                            instanceService.credential(instance), objectCode, null, null,
                            Math.min(20, Math.max(1, limit)), 0, instance.timezone(),
                            instanceService.rateLimitOf(instance).maxRequestsPerSecond()));
            return page.records().stream().map(record -> record.data()).toList();
        } catch (AdapterException ex) {
            throw new ApiException("FL140104", "拉取预览样本失败：" + ex.getMessage(),
                    HttpStatus.FAILED_DEPENDENCY);
        }
    }
}
