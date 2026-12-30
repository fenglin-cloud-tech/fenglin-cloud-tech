package com.fenglin.cloud.oac.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.oac.dao.OacRepository;
import com.fenglin.cloud.oac.dao.OacRepository.AttachmentRow;
import com.fenglin.cloud.oac.dto.OacDtos.Attachment;
import com.fenglin.cloud.oac.dto.OacDtos.AttachmentRequest;

/**
 * 附件元数据：公告、文档、会议与任务共用一张元数据表，文件本体由对象存储承载。
 */
@Service
public class OacAttachmentService {

    private final JdbcTemplate jdbc;

    public OacAttachmentService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、bizType 入参、bizId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param bizType bizType 入参
     *
     * @param bizId bizId 入参
     *
     * @return 相关数据
     */
    public List<Attachment> list(String tenantId, String bizType, String bizId) {
        return jdbc.query("""
                        SELECT id, biz_type, biz_id, file_name, file_url, file_size, content_type,
                               uploaded_by, uploaded_at
                        FROM oac_attachment
                        WHERE tenant_id = ? AND biz_type = ? AND biz_id = ?
                        ORDER BY uploaded_at
                        """, OacRepository.ATTACHMENT_MAPPER, tenantId, bizType, bizId).stream()
                .map(this::toDto)
                .toList();
    }

    /**
     * 查询列表相关数据，入参依次为bizType 入参、bizId 入参。
     *
     * @param bizType bizType 入参
     *
     * @param bizId bizId 入参
     *
     * @return 相关数据
     */
    public List<Attachment> list(String bizType, String bizId) {
        return list(OacSupport.requireTenant(),
                OacSupport.enumValue(bizType, OacSupport.ATTACHMENT_BIZ_TYPES, "bizType", null),
                OacSupport.requireText(bizId, "bizId"));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public Attachment create(AttachmentRequest request) {
        String tenantId = OacSupport.requireTenant();
        String bizType = OacSupport.enumValue(request.bizType(), OacSupport.ATTACHMENT_BIZ_TYPES,
                "bizType", null);
        String bizId = OacSupport.requireText(request.bizId(), "bizId");
        requireBizExists(tenantId, bizType, bizId);
        long fileSize = request.fileSize() == null ? 0L : request.fileSize();
        if (fileSize < 0) {
            throw ApiException.badRequest("fileSize 不能为负数");
        }
        String id = OacSupport.id("att");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_attachment (id, tenant_id, biz_type, biz_id, file_name, file_url,
                    file_size, content_type, uploaded_by, uploaded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, bizType, bizId,
                OacSupport.requireText(request.fileName(), "文件名", 200),
                OacSupport.requireText(request.fileUrl(), "文件地址", 500), fileSize,
                OacSupport.optionalText(request.contentType(), 100, "contentType"),
                OacSupport.operatorId(), now);
        return list(tenantId, bizType, bizId).stream()
                .filter(item -> item.id().equals(id))
                .findFirst()
                .orElseThrow(() -> ApiException.conflict("附件写入失败，请重试"));
    }

    private void requireBizExists(String tenantId, String bizType, String bizId) {
        String table = switch (bizType) {
            case "ANNOUNCEMENT" -> "oac_announcement";
            case "DOCUMENT" -> "oac_document";
            case "MEETING" -> "oac_meeting";
            case "TASK" -> "oac_task";
            case "ARCHIVE_RECORD" -> "oac_archive_record";
            case "KNOWLEDGE_ARTICLE" -> "oac_knowledge_article";
            default -> throw ApiException.badRequest("bizType 取值非法：" + bizType);
        };
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND id = ?", Integer.class, tenantId, bizId);
        if (count == null || count == 0) {
            throw ApiException.notFound("附件关联的业务对象不存在：" + bizId);
        }
    }

    private Attachment toDto(AttachmentRow row) {
        return new Attachment(row.id(), row.bizType(), row.bizId(), row.fileName(), row.fileUrl(),
                row.fileSize(), row.contentType(), row.uploadedBy(), row.uploadedAt());
    }
}
