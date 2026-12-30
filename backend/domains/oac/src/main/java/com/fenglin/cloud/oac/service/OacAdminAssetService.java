package com.fenglin.cloud.oac.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 行政资产领用（OAC → EAM）：OAC 只做申请单与 EAM 单据引用，不复制资产台账。
 * 以 {@code sourceRef}（申请单 ID）幂等，重复提交返回同一 EAM 领用记录。
 */
@Service
public class OacAdminAssetService {

    private final JdbcTemplate jdbc;
    private final OacEamFacilityClient eamClient;
    private final DomainEventPublisher eventPublisher;
    private final boolean linkageEnabled;

    public OacAdminAssetService(JdbcTemplate jdbc, OacEamFacilityClient eamClient,
                                DomainEventPublisher eventPublisher,
                                @Value("${fl.oac.eam-asset-linkage-enabled:false}")
                                boolean linkageEnabled) {
        this.jdbc = jdbc;
        this.eamClient = eamClient;
        this.eventPublisher = eventPublisher;
        this.linkageEnabled = linkageEnabled;
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record AssetIssueRequest(@NotBlank String assetId, String assetNo, String departmentId,
                                    String departmentName, String custodianId,
                                    String custodianName, String remark) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record AssetIssue(String id, String assetId, String assetNo, String departmentId,
                             String custodianId, String custodianName, String status,
                             String eamIssueId, String createdAt) {
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AssetIssue issue(AssetIssueRequest request) {
        String tenantId = OacSupport.requireTenant();
        String assetId = OacSupport.requireText(request.assetId(), "assetId");
        String issueId = OacSupport.id("aiss");
        String sourceRef = issueId;
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_admin_asset_issue (id, tenant_id, source_ref, asset_id, asset_no,
                    department_id, custodian_id, custodian_name, status, remark, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?, ?)
                """, issueId, tenantId, sourceRef, assetId,
                OacSupport.optionalText(request.assetNo(), 40, "资产编号"),
                OacSupport.optionalText(request.departmentId(), 40, "部门"),
                OacSupport.optionalText(request.custodianId(), 64, "领用人"),
                OacSupport.optionalText(request.custodianName(), 64, "领用人姓名"),
                OacSupport.optionalText(request.remark(), 500, "备注"), now, now);
        if (!linkageEnabled) {
            jdbc.update("UPDATE oac_admin_asset_issue SET status = 'LOCAL_ONLY'"
                    + " WHERE tenant_id = ? AND id = ?", tenantId, issueId);
            return require(tenantId, issueId);
        }
        if (!eamClient.configured()) {
            throw ApiException.serviceUnavailable("资产领用联动已启用但未配置 EAM 地址");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sourceType", "OAC_ASSET");
        body.put("sourceRef", sourceRef);
        body.put("departmentId", request.departmentId());
        body.put("departmentName", request.departmentName());
        body.put("custodianId", request.custodianId());
        body.put("custodianName", request.custodianName());
        body.put("remark", "OAC 资产领用申请 " + issueId);
        JsonNode data = eamClient.issueAsset(tenantId, assetId, body);
        jdbc.update("""
                UPDATE oac_admin_asset_issue SET status = 'EAM_ISSUED', eam_issue_id = ?,
                    asset_no = COALESCE(asset_no, ?), updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, data.path("issueId").asText(null), data.path("assetNo").asText(null),
                Timestamp.from(Instant.now()), tenantId, issueId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("issueId", issueId);
        payload.put("assetId", assetId);
        payload.put("sourceRef", sourceRef);
        payload.put("issuedAt", Instant.now().toString());
        eventPublisher.publish("fl.oac.admin.asset.issued.v1", "fl.oac.admin.asset.issued.v1",
                payload);
        return require(tenantId, issueId);
    }

    /**
     * 查询列表相关数据。
     *
     * @return 相关数据
     */
    public List<AssetIssue> list() {
        String tenantId = OacSupport.requireTenant();
        return jdbc.query("""
                        SELECT id, asset_id, asset_no, department_id, custodian_id, custodian_name,
                               status, eam_issue_id, created_at
                        FROM oac_admin_asset_issue WHERE tenant_id = ?
                        ORDER BY created_at DESC LIMIT 100
                        """, (rs, i) -> new AssetIssue(rs.getString("id"), rs.getString("asset_id"),
                        rs.getString("asset_no"), rs.getString("department_id"),
                        rs.getString("custodian_id"), rs.getString("custodian_name"),
                        rs.getString("status"), rs.getString("eam_issue_id"),
                        rs.getTimestamp("created_at").toInstant().toString()), tenantId);
    }

    private AssetIssue require(String tenantId, String issueId) {
        return jdbc.query("""
                        SELECT id, asset_id, asset_no, department_id, custodian_id, custodian_name,
                               status, eam_issue_id, created_at
                        FROM oac_admin_asset_issue WHERE tenant_id = ? AND id = ?
                        """, (rs, i) -> new AssetIssue(rs.getString("id"), rs.getString("asset_id"),
                        rs.getString("asset_no"), rs.getString("department_id"),
                        rs.getString("custodian_id"), rs.getString("custodian_name"),
                        rs.getString("status"), rs.getString("eam_issue_id"),
                        rs.getTimestamp("created_at").toInstant().toString()), tenantId, issueId)
                .stream().findFirst().orElseThrow();
    }
}
