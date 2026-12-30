package com.fenglin.cloud.oac.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.oac.dao.OacRepository;
import com.fenglin.cloud.oac.dao.OacRepository.DocumentRow;
import com.fenglin.cloud.oac.dao.OacRepository.DocumentVersionRow;
import com.fenglin.cloud.oac.dao.OacRepository.FolderRow;
import com.fenglin.cloud.oac.dto.OacDtos.Attachment;
import com.fenglin.cloud.oac.dto.OacDtos.DocumentDetail;
import com.fenglin.cloud.oac.dto.OacDtos.DocumentPage;
import com.fenglin.cloud.oac.dto.OacDtos.DocumentRequest;
import com.fenglin.cloud.oac.dto.OacDtos.DocumentSummary;
import com.fenglin.cloud.oac.dto.OacDtos.DocumentVersion;
import com.fenglin.cloud.oac.dto.OacDtos.Folder;
import com.fenglin.cloud.oac.dto.OacDtos.FolderRequest;

/**
 * 文档与知识库：文件夹、文档、版本与可见性（公开/部门/私有）。
 * 可见性在持久层查询与单条读取处双重校验：私有仅所有者可见，部门可见需文档维护权限。
 */
@Service
public class OacDocumentService {

    private static final String DOCUMENT_COLUMNS = """
            d.id, d.folder_id, f.name AS folder_name, d.title, d.summary, d.visibility,
            d.department_id, d.owner_id, d.owner_name, d.current_version, d.status,
            d.created_at, d.updated_at
            """;

    private static final String DOCUMENT_FROM = """
            FROM oac_document d
            LEFT JOIN oac_document_folder f
              ON f.tenant_id = d.tenant_id AND f.id = d.folder_id
            """;

    private static final RowMapper<DocumentRow> DOCUMENT_WITH_FOLDER = (rs, index) ->
            new DocumentRow(rs.getString("id"), rs.getString("folder_id"),
                    rs.getString("folder_name"), rs.getString("title"),
                    rs.getString("summary"), rs.getString("visibility"),
                    rs.getString("department_id"), rs.getString("owner_id"),
                    rs.getString("owner_name"), rs.getInt("current_version"),
                    rs.getString("status"), OacSupport.iso(rs.getTimestamp("created_at")),
                    OacSupport.iso(rs.getTimestamp("updated_at")));

    private final JdbcTemplate jdbc;
    private final OacAttachmentService attachmentService;
    private final OacAudit audit;

    public OacDocumentService(JdbcTemplate jdbc, OacAttachmentService attachmentService,
                              OacAudit audit) {
        this.jdbc = jdbc;
        this.attachmentService = attachmentService;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- 文件夹

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<Folder> folders() {
        String tenantId = OacSupport.requireTenant();
        return jdbc.query("""
                        SELECT f.id, f.parent_id, f.name, f.path, f.sort_order,
                               (SELECT COUNT(*) FROM oac_document d
                                 WHERE d.tenant_id = f.tenant_id AND d.folder_id = f.id
                                   AND d.status = 'ACTIVE') AS document_count,
                               f.created_at
                        FROM oac_document_folder f
                        WHERE f.tenant_id = ?
                        ORDER BY f.sort_order, f.name
                        """, OacRepository.FOLDER_MAPPER, tenantId).stream()
                .map(row -> new Folder(row.id(), row.parentId(), row.name(), row.path(),
                        row.sortOrder(), row.documentCount(), row.createdAt()))
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public Folder createFolder(FolderRequest request) {
        String tenantId = OacSupport.requireTenant();
        String name = OacSupport.requireText(request.name(), "文件夹名称", 128);
        String id = OacSupport.id("fld");
        String parentId = OacSupport.trimToNull(request.parentId());
        String path = "/" + name;
        if (parentId != null) {
            FolderRow parent = jdbc.query("SELECT f.id, f.parent_id, f.name, f.path, f.sort_order,"
                            + " 0 AS document_count, f.created_at FROM oac_document_folder f"
                            + " WHERE f.tenant_id = ? AND f.id = ?",
                    OacRepository.FOLDER_MAPPER, tenantId, parentId).stream().findFirst()
                    .orElseThrow(() -> ApiException.badRequest("上级文件夹不存在：" + parentId));
            path = parent.path() + "/" + name;
        }
        int sortOrder = OacSupport.intValue(request.sortOrder(), 100, "sortOrder", 0, 9999);
        jdbc.update("""
                INSERT INTO oac_document_folder (id, tenant_id, parent_id, name, path, sort_order,
                    created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, parentId, name, path, sortOrder, OacSupport.operatorId(),
                Timestamp.from(Instant.now()));
        audit.record("OAC_DOCUMENT_FOLDER_CREATE", "oac_document_folder", id,
                "新建文件夹：" + path);
        return folders().stream().filter(folder -> folder.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("文件夹创建失败，请重试"));
    }

    // ---------------------------------------------------------------- 文档

    public DocumentPage list(String folderId, String visibility, String keyword, String page,
                             String size) {
        return query(folderId, visibility, keyword, page, size);
    }

    /**
     * 检索相关数据，入参依次为检索关键字、页码、每页条数。
     *
     * @param keyword 检索关键字
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public DocumentPage search(String keyword, String page, String size) {
        String resolved = OacSupport.requireText(keyword, "搜索关键字");
        return query(null, null, resolved, page, size);
    }

    /**
     * 处理明细，入参依次为文档。
     *
     * @param documentId 文档
     *
     * @return 明细
     */
    public DocumentDetail detail(String documentId) {
        String tenantId = OacSupport.requireTenant();
        DocumentRow row = require(tenantId, documentId);
        requireReadable(row);
        DocumentVersionRow version = currentVersion(tenantId, documentId,
                row.currentVersion());
        List<Attachment> attachments = attachmentService.list(tenantId, "DOCUMENT", documentId);
        return new DocumentDetail(row.id(), row.folderId(), row.folderName(), row.title(),
                row.summary(), row.visibility(), OacSupport.visibilityLabel(row.visibility()),
                row.departmentId(), row.ownerId(), row.ownerName(), row.currentVersion(),
                row.status(), version == null ? null : version.content(),
                version == null ? null : version.changeNote(), row.createdAt(), row.updatedAt(),
                attachments);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DocumentDetail create(DocumentRequest request) {
        String tenantId = OacSupport.requireTenant();
        String folderId = resolveFolder(tenantId, request.folderId());
        String visibility = OacSupport.enumValue(request.visibility(), OacSupport.VISIBILITIES,
                "visibility", OacSupport.VISIBILITY_PUBLIC);
        String content = OacSupport.requireText(request.content(), "文档内容", 8000);
        String id = OacSupport.id("doc");
        String title = OacSupport.requireText(request.title(), "文档标题", 200);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_document (id, tenant_id, folder_id, title, summary, visibility,
                    department_id, owner_id, owner_name, current_version, status, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1, 'ACTIVE', ?, ?)
                """, id, tenantId, folderId, title,
                OacSupport.optionalText(request.summary(), 500, "摘要"), visibility,
                OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                OacSupport.operatorId(), OacSupport.operatorName(), now, now);
        insertVersion(tenantId, id, 1, content,
                OacSupport.optionalText(request.changeNote(), 500, "变更说明"), now);
        audit.record("OAC_DOCUMENT_CREATE", "oac_document", id, "新建文档：" + title + "（v1）");
        return detail(id);
    }

    /**
     * 更新相关数据，入参依次为文档、请求体。
     *
     * @param documentId 文档
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DocumentDetail update(String documentId, DocumentRequest request) {
        String tenantId = OacSupport.requireTenant();
        DocumentRow current = require(tenantId, documentId);
        requireEditable(current);
        String visibility = request.visibility() == null ? current.visibility()
                : OacSupport.enumValue(request.visibility(), OacSupport.VISIBILITIES,
                        "visibility", null);
        String folderId = request.folderId() == null ? current.folderId()
                : resolveFolder(tenantId, request.folderId());
        int version = current.currentVersion();
        String title = request.title() == null ? current.title()
                : OacSupport.requireText(request.title(), "文档标题", 200);
        Timestamp now = Timestamp.from(Instant.now());
        String changeNote = OacSupport.optionalText(request.changeNote(), 500, "变更说明");
        if (OacSupport.trimToNull(request.content()) != null) {
            version = version + 1;
            insertVersion(tenantId, documentId, version,
                    OacSupport.requireText(request.content(), "文档内容", 8000), changeNote, now);
        }
        jdbc.update("""
                UPDATE oac_document
                   SET folder_id = ?, title = ?, summary = ?, visibility = ?, department_id = ?,
                       current_version = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, folderId, title,
                request.summary() == null ? current.summary()
                        : OacSupport.optionalText(request.summary(), 500, "摘要"),
                visibility,
                request.departmentId() == null ? current.departmentId()
                        : OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                version, now, tenantId, documentId);
        audit.record("OAC_DOCUMENT_UPDATE", "oac_document", documentId,
                "更新文档：" + title + "（v" + version + "）");
        return detail(documentId);
    }

    /**
     * 处理相关数据，入参依次为文档。
     *
     * @param documentId 文档
     *
     * @return 相关数据
     */
    public List<DocumentVersion> versions(String documentId) {
        String tenantId = OacSupport.requireTenant();
        requireReadable(require(tenantId, documentId));
        return jdbc.query("""
                        SELECT version_no, content, change_note, created_by, created_by_name,
                               created_at
                        FROM oac_document_version
                        WHERE tenant_id = ? AND document_id = ?
                        ORDER BY version_no DESC
                        """, OacRepository.DOCUMENT_VERSION_MAPPER, tenantId, documentId).stream()
                .map(row -> new DocumentVersion(row.versionNo(), row.content(),
                        row.changeNote(), row.createdBy(), row.createdByName(), row.createdAt()))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为文档、versionNo 入参。
     *
     * @param documentId 文档
     *
     * @param versionNo versionNo 入参
     *
     * @return 相关数据
     */
    public DocumentVersion version(String documentId, int versionNo) {
        String tenantId = OacSupport.requireTenant();
        requireReadable(require(tenantId, documentId));
        return jdbc.query("""
                        SELECT version_no, content, change_note, created_by, created_by_name,
                               created_at
                        FROM oac_document_version
                        WHERE tenant_id = ? AND document_id = ? AND version_no = ?
                        """, OacRepository.DOCUMENT_VERSION_MAPPER, tenantId, documentId, versionNo)
                .stream().findFirst()
                .map(row -> new DocumentVersion(row.versionNo(), row.content(),
                        row.changeNote(), row.createdBy(), row.createdByName(), row.createdAt()))
                .orElseThrow(() -> ApiException.notFound("文档版本不存在：" + versionNo));
    }

    // ---------------------------------------------------------------- 内部方法

    private DocumentPage query(String folderId, String visibility, String keyword, String page,
                               String size) {
        String tenantId = OacSupport.requireTenant();
        String userId = OacSupport.operatorId();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE d.tenant_id = ? AND d.status = 'ACTIVE'");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        appendVisibility(where, args, userId);
        if (OacSupport.trimToNull(folderId) != null) {
            where.append(" AND d.folder_id = ?");
            args.add(folderId.trim());
        }
        if (OacSupport.trimToNull(visibility) != null) {
            where.append(" AND d.visibility = ?");
            args.add(OacSupport.enumValue(visibility, OacSupport.VISIBILITIES, "visibility", null));
        }
        if (OacSupport.trimToNull(keyword) != null) {
            where.append(" AND (LOWER(d.title) LIKE ? OR LOWER(d.summary) LIKE ?"
                    + " OR EXISTS (SELECT 1 FROM oac_document_version v"
                    + " WHERE v.tenant_id = d.tenant_id AND v.document_id = d.id"
                    + " AND v.version_no = d.current_version AND LOWER(v.content) LIKE ?))");
            String like = "%" + keyword.trim().toLowerCase() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) " + DOCUMENT_FROM + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        String order = " ORDER BY d.updated_at DESC";
        List<DocumentSummary> items = jdbc.query("SELECT " + DOCUMENT_COLUMNS + DOCUMENT_FROM
                        + where + order + " LIMIT ? OFFSET ?", DOCUMENT_WITH_FOLDER,
                        pageArgs.toArray()).stream()
                .map(this::summary)
                .toList();
        return new DocumentPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    private void appendVisibility(StringBuilder where, List<Object> args, String userId) {
        if (OacSupport.isPlatformAdmin()) {
            return;
        }
        where.append(" AND (d.owner_id = ? OR d.visibility = 'PUBLIC'");
        args.add(userId);
        if (OacSupport.canWrite("oac:document:write")) {
            where.append(" OR d.visibility = 'DEPARTMENT'");
        }
        where.append(")");
    }

    private DocumentRow require(String tenantId, String documentId) {
        return jdbc.query("SELECT " + DOCUMENT_COLUMNS + DOCUMENT_FROM
                                + " WHERE d.tenant_id = ? AND d.id = ?",
                        DOCUMENT_WITH_FOLDER, tenantId, documentId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("文档不存在：" + documentId));
    }

    private void requireReadable(DocumentRow row) {
        if (OacSupport.isPlatformAdmin()) {
            return;
        }
        String userId = OacSupport.operatorId();
        boolean allowed = OacSupport.VISIBILITY_PUBLIC.equals(row.visibility())
                || row.ownerId().equals(userId)
                || (OacSupport.VISIBILITY_DEPARTMENT.equals(row.visibility())
                && OacSupport.canWrite("oac:document:write"));
        if (!allowed) {
            throw ApiException.forbidden("无权访问该文档：" + row.title());
        }
    }

    private void requireEditable(DocumentRow row) {
        if (OacSupport.isPlatformAdmin() || row.ownerId().equals(OacSupport.operatorId())) {
            return;
        }
        if (!OacSupport.VISIBILITY_PRIVATE.equals(row.visibility())
                && OacSupport.canWrite("oac:document:write")) {
            return;
        }
        throw ApiException.forbidden("无权修改该文档：" + row.title());
    }

    private String resolveFolder(String tenantId, String folderId) {
        String resolved = OacSupport.trimToNull(folderId);
        if (resolved == null) {
            return null;
        }
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM oac_document_folder"
                + " WHERE tenant_id = ? AND id = ?", Integer.class, tenantId, resolved);
        if (count == null || count == 0) {
            throw ApiException.badRequest("文件夹不存在：" + resolved);
        }
        return resolved;
    }

    private DocumentVersionRow currentVersion(String tenantId, String documentId, int versionNo) {
        return jdbc.query("""
                        SELECT version_no, content, change_note, created_by, created_by_name,
                               created_at
                        FROM oac_document_version
                        WHERE tenant_id = ? AND document_id = ? AND version_no = ?
                        """, OacRepository.DOCUMENT_VERSION_MAPPER, tenantId, documentId, versionNo)
                .stream().findFirst().orElse(null);
    }

    private void insertVersion(String tenantId, String documentId, int versionNo, String content,
                               String changeNote, Timestamp now) {
        jdbc.update("""
                INSERT INTO oac_document_version (id, tenant_id, document_id, version_no, content,
                    change_note, created_by, created_by_name, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, OacSupport.id("dver"), tenantId, documentId, versionNo, content, changeNote,
                OacSupport.operatorId(), OacSupport.operatorName(), now);
    }

    private DocumentSummary summary(DocumentRow row) {
        return new DocumentSummary(row.id(), row.folderId(), row.folderName(), row.title(),
                row.summary(), row.visibility(), OacSupport.visibilityLabel(row.visibility()),
                row.ownerId(), row.ownerName(), row.currentVersion(), row.status(),
                row.updatedAt());
    }
}
