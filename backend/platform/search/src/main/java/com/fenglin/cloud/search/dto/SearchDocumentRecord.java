package com.fenglin.cloud.search.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * 索引文档（三索引族共用骨架）。docId = {type}:{业务主键}，tenantId 为过滤第一道。
 * version 为业务版本，写入按 max(version) 收敛，用于外部版本控制与幂等。
 */
public record SearchDocumentRecord(
                                   String tenantId,
                                   String docId,
                                   String type,
                                   String indexFamily,
                                   String appId,
                                   String appName,
                                   String unitCode,
                                   String permissionCode,
                                   String ownerId,
                                   String orgId,
                                   String orgPath,
                                   String status,
                                   List<String> tags,
                                   String title,
                                   String summary,
                                   String body,
                                   List<String> keywords,
                                   String url,
                                   BigDecimal amount,
                                   String currency,
                                   long version,
                                   Instant updatedAt,
                                   Instant createdAt,
                                   boolean deleted,
                                   boolean truncated,
                                   String extraJson) {

    public SearchDocumentRecord {
        tags = tags == null ? List.of() : List.copyOf(tags);
        keywords = keywords == null ? List.of() : List.copyOf(keywords);
    }

    /** 部分更新事件缺字段时，用已索引文档补齐（文档存在性以业务库为准）。 */
    public SearchDocumentRecord mergeFrom(SearchDocumentRecord existing) {
        return new SearchDocumentRecord(
                tenantId,
                docId,
                type == null || type.isBlank() ? existing.type : type,
                indexFamily == null || indexFamily.isBlank() ? existing.indexFamily : indexFamily,
                appId == null ? existing.appId : appId,
                appName == null ? existing.appName : appName,
                unitCode == null ? existing.unitCode : unitCode,
                permissionCode == null ? existing.permissionCode : permissionCode,
                ownerId == null ? existing.ownerId : ownerId,
                orgId == null ? existing.orgId : orgId,
                orgPath == null ? existing.orgPath : orgPath,
                status == null ? existing.status : status,
                tags.isEmpty() ? existing.tags : tags,
                title == null || title.isBlank() ? existing.title : title,
                summary == null ? existing.summary : summary,
                body == null ? existing.body : body,
                keywords.isEmpty() ? existing.keywords : keywords,
                url == null || url.isBlank() ? existing.url : url,
                amount == null ? existing.amount : amount,
                currency == null ? existing.currency : currency,
                version,
                updatedAt == null ? existing.updatedAt : updatedAt,
                createdAt == null ? existing.createdAt : createdAt,
                deleted,
                truncated,
                extraJson == null ? existing.extraJson : extraJson);
    }
}
