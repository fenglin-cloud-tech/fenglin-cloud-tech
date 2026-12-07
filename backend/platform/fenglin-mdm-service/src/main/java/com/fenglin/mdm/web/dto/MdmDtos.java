package com.fenglin.mdm.web.dto;

import java.time.Instant;
import java.util.List;

/**
 * MDM 往来单位接口 DTO（JSON 输出 SNAKE_CASE，ID 以字符串传输）。
 */
public final class MdmDtos {

    private MdmDtos() {
    }

    public record PartnerCreateRequest(String name, String shortName, String unifiedCreditCode,
                                       String legalRep, String contactName, String contactPhone,
                                       String contactEmail, String partnerType, String sourceDomain,
                                       String sourceRef, String remark) {
    }

    public record PartnerView(long id, String partnerCode, String name, String shortName,
                              String unifiedCreditCode, String partnerType, String status,
                              String sourceDomain, String sourceRef, String normalizedName,
                              Long mergedInto, Instant createdAt) {
    }

    public record PartnerCandidate(long id, String partnerCode, String name, String normalizedName,
                                   String status) {
    }

    public record PartnerCreateResult(PartnerView partner, boolean duplicated,
                                      List<PartnerCandidate> candidates) {
    }

    public record MergeRequest(Long sourceId, Long targetId, String reason) {
    }

    public record MergeView(long id, long sourcePartnerId, long targetPartnerId, String status,
                            String reason, Instant mergedAt) {
    }

    public record ResolveView(long requestedId, long partnerId, String partnerCode, String name,
                              boolean merged) {
    }

    public record AliasView(long id, String aliasType, String aliasValue, boolean active) {
    }

    /**
     * FIN-16 存量导入条目：由各业务域抽取后传入，MDM 只做比对，不跨库查询。
     * existingPartnerId：业务域已绑定的主数据 ID，传入时优先判为绑定而非新建，避免重复主数据。
     */
    public record PartnerImportItem(String sourceDomain, String sourceRef, String name,
                                    String shortName, String unifiedCreditCode, String partnerType,
                                    String remark, Long existingPartnerId) {
    }

    public record PartnerImportRequest(List<PartnerImportItem> items) {
    }

    /**
     * 单条导入计划。action：CREATE/UPDATE/SKIP/CONFLICT；reason 说明判定依据。
     */
    public record PartnerImportPlanItem(String sourceDomain, String sourceRef, String name,
                                        String action, String reason, Long matchedPartnerId,
                                        String matchedPartnerCode, String matchedPartnerName,
                                        String matchedSourceDomain, String matchedSourceRef,
                                        List<String> changedFields) {
    }

    public record PartnerImportSummaryView(int total, int createCount, int updateCount,
                                           int skipCount, int conflictCount,
                                           List<PartnerImportPlanItem> items) {
    }
}
