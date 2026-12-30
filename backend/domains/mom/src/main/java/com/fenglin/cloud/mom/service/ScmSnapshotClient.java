package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dao.MomRepository.PlantRow;
import com.fenglin.cloud.mom.dto.MomDtos.InventorySyncResult;

/**
 * SCM 库存快照客户端：调用供应链只读内部接口 {@code /internal/scm/stock-snapshot}，
 * 按 SCM 物料汇总在库数量后写入本域库存快照（单工厂口径：落到本租户第一个启用工厂）。
 * 未配置 SCM 地址时不发起远程调用，返回本地模式提示。
 */
@Component
public class ScmSnapshotClient {

    private static final Logger log = LoggerFactory.getLogger(ScmSnapshotClient.class);

    private final JdbcTemplate jdbc;
    private final MomMasterDataService masterData;
    private final RestClient restClient;

    public ScmSnapshotClient(JdbcTemplate jdbc, MomMasterDataService masterData,
                             @Value("${fl.mom.scm-base-url:}") String baseUrl,
                             @Value("${fl.mom.timeout-ms:1500}") long timeoutMillis,
                             ServiceTokenService
                                     serviceTokenService) {
        this.jdbc = jdbc;
        this.masterData = masterData;
        if (baseUrl == null || baseUrl.isBlank()) {
            this.restClient = null;
        } else {
            Duration timeout = Duration.ofMillis(Math.max(200, timeoutMillis));
            HttpClient httpClient = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(timeout)
                    .build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(timeout);
            this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                    .requestInterceptor(new com.fenglin.cloud.common.serviceauth
                            .ServiceAuthInterceptor(serviceTokenService))
                    .build();
        }
    }

    /**
     * 同步相关数据。
     *
     * @return 相关数据
     */
    public InventorySyncResult sync() {
        String tenantId = MomSupport.requireTenant();
        if (restClient == null) {
            return new InventorySyncResult(0, "LOCAL", "未配置 SCM 地址（FL_SCM_URI），跳过快照同步");
        }
        JsonNode response = restClient.get()
                .uri(uri -> uri.path("/internal/scm/stock-snapshot")
                        .queryParam("tenantId", tenantId).build())
                .header("X-FL-User", "fl-biz-mom")
                .header("X-FL-Client", "fl-biz-mom")
                .header("X-FL-Tenant", tenantId)
                .retrieve()
                .body(JsonNode.class);
        if (response == null || !"OK".equals(response.path("code").asText(""))) {
            throw new IllegalStateException("SCM 库存快照返回失败");
        }
        List<PlantRow> plants = jdbc.query("SELECT id, tenant_id, code, name, address, manager, status, created_at, "
                + "updated_at FROM mom_plant WHERE tenant_id = ?"
                + " AND status = 'ACTIVE' ORDER BY code LIMIT 1", MomRepository.PLANT_MAPPER, tenantId);
        if (plants.isEmpty()) {
            return new InventorySyncResult(0, "SCM", "当前租户没有启用的工厂，未写入库存快照");
        }
        String plantId = plants.get(0).id();
        Map<String, BigDecimal> quantityByScmMaterial = new HashMap<>();
        for (JsonNode node : response.path("data")) {
            String scmMaterialId = text(node, "materialId");
            BigDecimal quantity = node.path("quantity").decimalValue();
            if (scmMaterialId == null || quantity == null) {
                continue;
            }
            quantityByScmMaterial.merge(scmMaterialId, quantity, BigDecimal::add);
        }
        int synced = 0;
        List<MaterialRow> materials = jdbc.query("SELECT id, tenant_id, code, name, spec, unit, category, "
                + "material_type, source_type, scm_material_id, planning_strategy, lead_days, safety_stock, status, "
                + "created_at, updated_at FROM mom_material"
                + " WHERE tenant_id = ? AND scm_material_id IS NOT NULL",
                MomRepository.MATERIAL_MAPPER, tenantId);
        for (MaterialRow material : materials) {
            BigDecimal onHand = quantityByScmMaterial.get(material.scmMaterialId());
            if (onHand == null) {
                continue;
            }
            masterData.upsertInventory(tenantId, material.id(), material.code(), plantId, null,
                    onHand, BigDecimal.ZERO, material.safetyStock());
            synced++;
        }
        log.info("[mom-scm] 已同步库存快照 {} 条，tenant={}", synced, tenantId);
        return new InventorySyncResult(synced, "SCM",
                "已从 SCM 同步库存快照，落到工厂 " + plants.get(0).code());
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
