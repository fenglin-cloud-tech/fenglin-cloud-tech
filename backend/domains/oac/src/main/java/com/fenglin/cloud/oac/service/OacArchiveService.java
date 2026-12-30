package com.fenglin.cloud.oac.service;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dao.OacArchiveRepository;
import com.fenglin.cloud.oac.dao.OacArchiveRepository.ArchiveCategoryRow;
import com.fenglin.cloud.oac.dao.OacArchiveRepository.ArchiveRecordRow;
import com.fenglin.cloud.oac.dao.OacArchiveRepository.BorrowRow;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.AccessLog;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveCategory;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveCategoryRequest;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveMetaOptions;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchivePage;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveRecordDetail;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveRecordSummary;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveRequest;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveVersion;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.Borrow;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.BorrowPage;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.BorrowRejectRequest;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.BorrowRequest;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.Option;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.RetentionReminder;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.RetentionRenewRequest;
import com.fenglin.cloud.oac.event.OacTopics;

/**
 * 档案管理：分类、案卷/文件元数据、版本、保管期限与到期提醒、借阅审批与归还、
 * 访问日志与检索。归档与借阅审批是事件源，重复操作被状态机拒绝，事件经事务性 Outbox 投递。
 */
@Service
public class OacArchiveService {

    private static final String RECORD_COLUMNS = """
            r.id, r.category_id, c.name AS category_name, r.parent_id, r.archive_no, r.title,
            r.description, r.archive_level, r.security_level, r.department_id, r.custodian_id,
            r.custodian_name, r.storage_location, r.retention_years, r.retention_until,
            r.status, r.current_version, r.archived_at, r.created_at, r.updated_at
            """;

    private static final String RECORD_FROM = """
            FROM oac_archive_record r
            LEFT JOIN oac_archive_category c
              ON c.tenant_id = r.tenant_id AND c.id = r.category_id
            """;

    private static final String BORROW_COLUMNS = """
            b.id, b.record_id, r.title AS record_title, r.archive_no, b.borrower_id,
            b.borrower_name, b.department_id, b.reason, b.status, b.requested_at, b.approver_id,
            b.approver_name, b.approved_at, b.due_date, b.returned_at, b.reject_reason
            """;

    private static final String BORROW_FROM = """
            FROM oac_archive_borrow b
            LEFT JOIN oac_archive_record r
              ON r.tenant_id = b.tenant_id AND r.id = b.record_id
            """;

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final OacAudit audit;

    public OacArchiveService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher, OacAudit audit) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.audit = audit;
    }

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    public ArchiveMetaOptions metaOptions() {
        return new ArchiveMetaOptions(
                options(OacSupport.ARCHIVE_LEVELS, OacSupport::archiveLevelLabel),
                options(OacSupport.SECURITY_LEVELS, OacSupport::securityLevelLabel),
                options(OacSupport.ARCHIVE_STATUSES, OacSupport::archiveStatusLabel),
                options(OacSupport.BORROW_STATUSES, OacSupport::borrowStatusLabel));
    }

    // ---------------------------------------------------------------- 分类

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<ArchiveCategory> categories() {
        String tenantId = OacSupport.requireTenant();
        return jdbc.query("SELECT id, code, name, retention_years, sort_order"
                        + " FROM oac_archive_category WHERE tenant_id = ? ORDER BY sort_order, code",
                OacArchiveRepository.CATEGORY_MAPPER, tenantId).stream()
                .map(row -> new ArchiveCategory(row.id(), row.code(), row.name(),
                        row.retentionYears(), row.sortOrder()))
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ArchiveCategory createCategory(ArchiveCategoryRequest request) {
        String tenantId = OacSupport.requireTenant();
        String code = OacSupport.requireText(request.code(), "分类编码", 32).toUpperCase();
        String name = OacSupport.requireText(request.name(), "分类名称", 64);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_archive_category"
                + " WHERE tenant_id = ? AND code = ?", Integer.class, tenantId, code);
        if (exists != null && exists > 0) {
            throw OacSupport.conflict("档案分类编码已存在：" + code);
        }
        String id = OacSupport.id("acat");
        jdbc.update("""
                INSERT INTO oac_archive_category (id, tenant_id, code, name, retention_years,
                    sort_order, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, code, name,
                OacSupport.intValue(request.retentionYears(), 10, "retentionYears", 1, 100),
                OacSupport.intValue(request.sortOrder(), 100, "sortOrder", 0, 9999),
                Timestamp.from(Instant.now()));
        audit.record("OAC_ARCHIVE_CATEGORY_CREATE", "oac_archive_category", id,
                "新建档案分类：" + code + " " + name);
        return categories().stream().filter(category -> category.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("档案分类创建失败，请重试"));
    }

    // ---------------------------------------------------------------- 档案

    public ArchivePage list(String categoryId, String status, String archiveLevel,
                            String securityLevel, String keyword, String page, String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE r.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(categoryId) != null) {
            where.append(" AND r.category_id = ?");
            args.add(categoryId.trim());
        }
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND r.status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ARCHIVE_STATUSES, "status", null));
        }
        if (OacSupport.trimToNull(archiveLevel) != null) {
            where.append(" AND r.archive_level = ?");
            args.add(OacSupport.enumValue(archiveLevel, OacSupport.ARCHIVE_LEVELS,
                    "archiveLevel", null));
        }
        if (OacSupport.trimToNull(securityLevel) != null) {
            where.append(" AND r.security_level = ?");
            args.add(OacSupport.enumValue(securityLevel, OacSupport.SECURITY_LEVELS,
                    "securityLevel", null));
        }
        appendKeyword(where, args, keyword);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) " + RECORD_FROM + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ArchiveRecordSummary> items = jdbc.query("SELECT " + RECORD_COLUMNS + RECORD_FROM
                        + where + " ORDER BY r.updated_at DESC LIMIT ? OFFSET ?",
                OacArchiveRepository.RECORD_MAPPER, pageArgs.toArray()).stream()
                .map(this::summary)
                .toList();
        return new ArchivePage(items, total == null ? 0 : total, currentPage, pageSize);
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
    public ArchivePage search(String keyword, String page, String size) {
        String resolved = OacSupport.requireText(keyword, "搜索关键字");
        return list(null, null, null, null, resolved, page, size);
    }

    /**
     * 处理明细，入参依次为recordId 入参。
     *
     * @param recordId recordId 入参
     *
     * @return 明细
     */
    @Transactional
    public ArchiveRecordDetail detail(String recordId) {
        ArchiveRecordRow row = require(OacSupport.requireTenant(), recordId);
        log(row.id(), "VIEW", "查看档案详情");
        return toDetail(row);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ArchiveRecordDetail create(ArchiveRequest request) {
        String tenantId = OacSupport.requireTenant();
        ArchiveCategoryRow category = requireCategory(tenantId, request.categoryId());
        String archiveNo = OacSupport.requireText(request.archiveNo(), "档案号", 64);
        requireArchiveNoFree(tenantId, archiveNo, null);
        String parentId = resolveParent(tenantId, request.parentId());
        String archiveLevel = OacSupport.enumValue(request.archiveLevel(),
                OacSupport.ARCHIVE_LEVELS, "archiveLevel", OacSupport.ARCHIVE_LEVEL_DOCUMENT);
        String securityLevel = OacSupport.enumValue(request.securityLevel(),
                OacSupport.SECURITY_LEVELS, "securityLevel", OacSupport.SECURITY_INTERNAL);
        int retentionYears = OacSupport.intValue(request.retentionYears(),
                category.retentionYears(), "retentionYears", 1, 100);
        String id = OacSupport.id("arc");
        String title = OacSupport.requireText(request.title(), "档案题名", 200);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_archive_record (id, tenant_id, category_id, parent_id, archive_no,
                    title, description, archive_level, security_level, department_id,
                    custodian_id, custodian_name, storage_location, retention_years,
                    retention_until, status, current_version, archived_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, 'DRAFT', 1, NULL, ?, ?)
                """, id, tenantId, category.id(), parentId, archiveNo, title,
                OacSupport.optionalText(request.description(), 4000, "档案说明"), archiveLevel,
                securityLevel, OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                OacSupport.trimToNull(request.custodianId()) == null ? OacSupport.operatorId()
                        : request.custodianId().trim(),
                OacSupport.optionalText(request.custodianName(), 64, "custodianName") == null
                        ? OacSupport.operatorName() : request.custodianName().trim(),
                OacSupport.optionalText(request.storageLocation(), 200, "存放位置"),
                retentionYears, now, now);
        insertVersion(tenantId, id, 1, request.title(), request.description(),
                OacSupport.optionalText(request.changeNote(), 500, "变更说明"), now);
        log(id, "CREATE", "新建档案：" + archiveNo);
        audit.record("OAC_ARCHIVE_RECORD_CREATE", "oac_archive_record", id,
                "新建档案：" + archiveNo + " " + title);
        return detail(id);
    }

    /**
     * 更新相关数据，入参依次为recordId 入参、请求体。
     *
     * @param recordId recordId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ArchiveRecordDetail update(String recordId, ArchiveRequest request) {
        String tenantId = OacSupport.requireTenant();
        ArchiveRecordRow current = require(tenantId, recordId);
        if (OacSupport.ARCHIVE_DESTROYED.equals(current.status())) {
            throw OacSupport.conflict("已销毁档案不可编辑");
        }
        String title = request.title() == null ? current.title()
                : OacSupport.requireText(request.title(), "档案题名", 200);
        String description = request.description() == null ? current.description()
                : OacSupport.optionalText(request.description(), 4000, "档案说明");
        String securityLevel = request.securityLevel() == null ? current.securityLevel()
                : OacSupport.enumValue(request.securityLevel(), OacSupport.SECURITY_LEVELS,
                        "securityLevel", null);
        int retentionYears = request.retentionYears() == null ? current.retentionYears()
                : OacSupport.intValue(request.retentionYears(), current.retentionYears(),
                        "retentionYears", 1, 100);
        LocalDate retentionUntil = current.retentionUntil();
        if (OacSupport.ARCHIVE_ARCHIVED.equals(current.status())
                && retentionYears != current.retentionYears()) {
            LocalDate base = current.archivedAt() == null ? LocalDate.now()
                    : Instant.parse(current.archivedAt())
                    .atZone(ZoneOffset.UTC).toLocalDate();
            retentionUntil = base.plusYears(retentionYears);
        }
        int version = current.currentVersion();
        Timestamp now = Timestamp.from(Instant.now());
        String changeNote = OacSupport.optionalText(request.changeNote(), 500, "变更说明");
        boolean contentChanged = !title.equals(current.title())
                || !Objects.equals(description, current.description());
        if (contentChanged) {
            version = version + 1;
            insertVersion(tenantId, recordId, version, title, description, changeNote, now);
        }
        jdbc.update("""
                UPDATE oac_archive_record
                   SET title = ?, description = ?, security_level = ?, department_id = ?,
                       custodian_id = ?, custodian_name = ?, storage_location = ?,
                       retention_years = ?, retention_until = ?, current_version = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, title, description, securityLevel,
                request.departmentId() == null ? current.departmentId()
                        : OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                request.custodianId() == null ? current.custodianId()
                        : OacSupport.requireText(request.custodianId(), "custodianId", 32),
                request.custodianName() == null ? current.custodianName()
                        : OacSupport.optionalText(request.custodianName(), 64, "custodianName"),
                request.storageLocation() == null ? current.storageLocation()
                        : OacSupport.optionalText(request.storageLocation(), 200, "存放位置"),
                retentionYears, retentionUntil == null ? null : Date.valueOf(retentionUntil),
                version, now, tenantId, recordId);
        log(recordId, "UPDATE", contentChanged ? "更新元数据并升版至 v" + version : "更新档案元数据");
        audit.record("OAC_ARCHIVE_RECORD_UPDATE", "oac_archive_record", recordId,
                "更新档案：" + current.archiveNo() + "（v" + version + "）");
        return detail(recordId);
    }

    /**
     * 归档相关数据，入参依次为recordId 入参。
     *
     * @param recordId recordId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ArchiveRecordDetail archive(String recordId) {
        String tenantId = OacSupport.requireTenant();
        ArchiveRecordRow current = require(tenantId, recordId);
        if (OacSupport.ARCHIVE_ARCHIVED.equals(current.status())) {
            throw OacSupport.conflict("档案已归档，请勿重复归档");
        }
        if (!OacSupport.ARCHIVE_DRAFT.equals(current.status())) {
            throw OacSupport.conflict("当前状态不可归档：" + OacSupport.archiveStatusLabel(
                    current.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        LocalDate retentionUntil = now.toInstant().atZone(ZoneOffset.UTC).toLocalDate()
                .plusYears(current.retentionYears());
        jdbc.update("""
                UPDATE oac_archive_record
                   SET status = 'ARCHIVED', archived_at = ?, retention_until = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, Date.valueOf(retentionUntil), now, tenantId, recordId);
        log(recordId, "ARCHIVE", "归档，保管期 " + current.retentionYears() + " 年至 "
                + retentionUntil);
        publishArchived(tenantId, current, retentionUntil, now);
        audit.record("OAC_ARCHIVE_RECORD_ARCHIVE", "oac_archive_record", recordId,
                "档案归档：" + current.archiveNo() + "，保管期至 " + retentionUntil);
        return detail(recordId);
    }

    /**
     * 处理相关数据，入参依次为recordId 入参、请求体。
     *
     * @param recordId recordId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ArchiveRecordDetail renewRetention(String recordId, RetentionRenewRequest request) {
        String tenantId = OacSupport.requireTenant();
        ArchiveRecordRow current = require(tenantId, recordId);
        if (!OacSupport.ARCHIVE_ARCHIVED.equals(current.status())) {
            throw OacSupport.conflict("只有已归档档案可以办理保管期续期");
        }
        int additionalYears = OacSupport.intValue(request.additionalYears(), 1,
                "additionalYears", 1, 50);
        LocalDate base = current.retentionUntil() == null ? LocalDate.now()
                : current.retentionUntil();
        LocalDate retentionUntil = base.plusYears(additionalYears);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE oac_archive_record
                   SET retention_years = retention_years + ?, retention_until = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, additionalYears, Date.valueOf(retentionUntil), now, tenantId,
                recordId);
        log(recordId, "RENEW", "保管期续期 " + additionalYears + " 年至 " + retentionUntil
                + (OacSupport.trimToNull(request.reason()) == null ? ""
                : "：" + request.reason().trim()));
        audit.record("OAC_ARCHIVE_RETENTION_RENEW", "oac_archive_record", recordId,
                "保管期续期：" + current.archiveNo() + "，续期 " + additionalYears + " 年至 "
                        + retentionUntil);
        return detail(recordId);
    }

    /**
     * 处理相关数据，入参依次为withinDays 入参。
     *
     * @param withinDays withinDays 入参
     *
     * @return 相关数据
     */
    public List<RetentionReminder> retentionReminders(int withinDays) {
        if (withinDays < 1 || withinDays > 3650) {
            throw ApiException.badRequest("withinDays 取值范围为 1-3650");
        }
        String tenantId = OacSupport.requireTenant();
        LocalDate today = LocalDate.now();
        LocalDate threshold = today.plusDays(withinDays);
        return jdbc.query("SELECT " + RECORD_COLUMNS + RECORD_FROM
                        + " WHERE r.tenant_id = ? AND r.status = 'ARCHIVED'"
                        + " AND r.retention_until IS NOT NULL AND r.retention_until <= ?"
                        + " ORDER BY r.retention_until",
                OacArchiveRepository.RECORD_MAPPER, tenantId, Date.valueOf(threshold))
                .stream()
                .map(row -> new RetentionReminder(row.id(), row.archiveNo(), row.title(),
                        row.categoryName(), OacSupport.text(row.retentionUntil()),
                        OacSupport.retentionState(row.status(), row.retentionUntil(), today,
                                withinDays),
                        OacSupport.retentionStateLabel(OacSupport.retentionState(row.status(),
                                row.retentionUntil(), today, withinDays)),
                        OacSupport.daysUntil(row.retentionUntil(), today)))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为recordId 入参。
     *
     * @param recordId recordId 入参
     *
     * @return 相关数据
     */
    public List<ArchiveVersion> versions(String recordId) {
        String tenantId = OacSupport.requireTenant();
        require(tenantId, recordId);
        return jdbc.query("""
                        SELECT version_no, title, description, change_note, created_by,
                               created_by_name, created_at
                        FROM oac_archive_version
                        WHERE tenant_id = ? AND record_id = ?
                        ORDER BY version_no DESC
                        """, OacArchiveRepository.VERSION_MAPPER, tenantId, recordId).stream()
                .map(row -> new ArchiveVersion(row.versionNo(), row.title(), row.description(),
                        row.changeNote(), row.createdBy(), row.createdByName(), row.createdAt()))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为recordId 入参。
     *
     * @param recordId recordId 入参
     *
     * @return 相关数据
     */
    public List<AccessLog> accessLogs(String recordId) {
        String tenantId = OacSupport.requireTenant();
        require(tenantId, recordId);
        return jdbc.query("""
                        SELECT id, record_id, user_id, user_name, action, detail, occurred_at
                        FROM oac_archive_access_log
                        WHERE tenant_id = ? AND record_id = ?
                        ORDER BY occurred_at DESC
                        """, OacArchiveRepository.ACCESS_LOG_MAPPER, tenantId, recordId).stream()
                .map(row -> new AccessLog(row.id(), row.recordId(), row.userId(), row.userName(),
                        row.action(), OacSupport.accessActionLabel(row.action()), row.detail(),
                        row.occurredAt()))
                .toList();
    }

    // ---------------------------------------------------------------- 借阅

    public BorrowPage borrows(String status, String recordId, String borrowerId, String page,
                              String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE b.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND b.status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.BORROW_STATUSES, "status", null));
        }
        if (OacSupport.trimToNull(recordId) != null) {
            where.append(" AND b.record_id = ?");
            args.add(recordId.trim());
        }
        String borrower = OacSupport.trimToNull(borrowerId);
        if (borrower != null) {
            where.append(" AND b.borrower_id = ?");
            args.add(borrower);
        }
        if (!OacSupport.isPlatformAdmin() && !OacSupport.canWrite("oac:archive:write")) {
            where.append(" AND b.borrower_id = ?");
            args.add(OacSupport.operatorId());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) " + BORROW_FROM + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Borrow> items = jdbc.query("SELECT " + BORROW_COLUMNS + BORROW_FROM + where
                        + " ORDER BY b.requested_at DESC LIMIT ? OFFSET ?",
                OacArchiveRepository.BORROW_MAPPER, pageArgs.toArray()).stream()
                .map(this::toBorrow)
                .toList();
        return new BorrowPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理请求体，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @Transactional
    public Borrow requestBorrow(BorrowRequest request) {
        String tenantId = OacSupport.requireTenant();
        ArchiveRecordRow record = require(tenantId, OacSupport.requireText(request.recordId(),
                "recordId"));
        if (!OacSupport.ARCHIVE_ARCHIVED.equals(record.status())) {
            throw OacSupport.conflict("只有已归档档案可以借阅");
        }
        Integer active = jdbc.queryForObject("SELECT COUNT(*) FROM oac_archive_borrow"
                        + " WHERE tenant_id = ? AND record_id = ? AND status IN ('PENDING','APPROVED')",
                Integer.class, tenantId, record.id());
        if (active != null && active > 0) {
            throw OacSupport.conflict("该档案存在待审批或借阅中的记录，请先归还或等待审批");
        }
        String reason = OacSupport.requireText(request.reason(), "借阅事由", 500);
        LocalDate dueDate = OacSupport.dateOrNull(request.dueDate(), "dueDate");
        String id = OacSupport.id("bor");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_archive_borrow (id, tenant_id, record_id, borrower_id,
                    borrower_name, department_id, reason, status, requested_at, approver_id,
                    approver_name, approved_at, due_date, returned_at, reject_reason)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, NULL, NULL, NULL, ?, NULL, NULL)
                """, id, tenantId, record.id(), OacSupport.operatorId(), OacSupport.operatorName(),
                OacSupport.optionalText(request.departmentId(), 32, "departmentId"), reason, now,
                dueDate);
        log(record.id(), "BORROW_REQUEST", "提交借阅申请：" + reason);
        audit.record("OAC_ARCHIVE_BORROW_REQUEST", "oac_archive_borrow", id,
                "提交借阅申请：" + record.archiveNo());
        return requireBorrow(tenantId, id);
    }

    /**
     * 审批通过相关数据，入参依次为borrowId 入参。
     *
     * @param borrowId borrowId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Borrow approveBorrow(String borrowId) {
        String tenantId = OacSupport.requireTenant();
        BorrowRow current = requireBorrowRow(tenantId, borrowId);
        if (!OacSupport.BORROW_PENDING.equals(current.status())) {
            throw OacSupport.conflict("只有待审批借阅可以审批，当前状态："
                    + OacSupport.borrowStatusLabel(current.status()));
        }
        LocalDate dueDate = current.dueDate() == null ? LocalDate.now().plusDays(30)
                : current.dueDate();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE oac_archive_borrow
                   SET status = 'APPROVED', approver_id = ?, approver_name = ?, approved_at = ?,
                       due_date = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now,
                Date.valueOf(dueDate), tenantId, borrowId);
        log(current.recordId(), "BORROW_APPROVE", "批准借阅，约定 " + dueDate + " 前归还");
        publishBorrowed(tenantId, current, dueDate, now);
        audit.record("OAC_ARCHIVE_BORROW_APPROVE", "oac_archive_borrow", borrowId,
                "批准借阅：" + current.archiveNo() + "，约定 " + dueDate + " 前归还");
        return requireBorrow(tenantId, borrowId);
    }

    /**
     * 驳回相关数据，入参依次为borrowId 入参、请求体。
     *
     * @param borrowId borrowId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Borrow rejectBorrow(String borrowId, BorrowRejectRequest request) {
        String tenantId = OacSupport.requireTenant();
        BorrowRow current = requireBorrowRow(tenantId, borrowId);
        if (!OacSupport.BORROW_PENDING.equals(current.status())) {
            throw OacSupport.conflict("只有待审批借阅可以驳回，当前状态："
                    + OacSupport.borrowStatusLabel(current.status()));
        }
        String reason = OacSupport.requireText(request == null ? null : request.reason(),
                "驳回原因", 500);
        jdbc.update("""
                UPDATE oac_archive_borrow
                   SET status = 'REJECTED', approver_id = ?, approver_name = ?, approved_at = ?,
                       reject_reason = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(),
                Timestamp.from(Instant.now()), reason, tenantId, borrowId);
        log(current.recordId(), "BORROW_REJECT", "驳回借阅：" + reason);
        audit.record("OAC_ARCHIVE_BORROW_REJECT", "oac_archive_borrow", borrowId,
                "驳回借阅：" + current.archiveNo());
        return requireBorrow(tenantId, borrowId);
    }

    /**
     * 处理相关数据，入参依次为borrowId 入参。
     *
     * @param borrowId borrowId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Borrow returnBorrow(String borrowId) {
        String tenantId = OacSupport.requireTenant();
        BorrowRow current = requireBorrowRow(tenantId, borrowId);
        if (!OacSupport.BORROW_APPROVED.equals(current.status())) {
            throw OacSupport.conflict("只有借阅中的记录可以归还，当前状态："
                    + OacSupport.borrowStatusLabel(current.status()));
        }
        if (!OacSupport.isPlatformAdmin()
                && !OacSupport.canWrite("oac:archive:write")
                && !OacSupport.operatorId().equals(current.borrowerId())) {
            throw ApiException.forbidden("只有借阅人、档案管理员可以办理归还");
        }
        jdbc.update("""
                UPDATE oac_archive_borrow SET status = 'RETURNED', returned_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'APPROVED'
                """, Timestamp.from(Instant.now()), tenantId, borrowId);
        log(current.recordId(), "RETURN", "归还档案");
        audit.record("OAC_ARCHIVE_BORROW_RETURN", "oac_archive_borrow", borrowId,
                "归还档案：" + current.archiveNo());
        return requireBorrow(tenantId, borrowId);
    }

    // ---------------------------------------------------------------- 内部方法

    private void appendKeyword(StringBuilder where, List<Object> args, String keyword) {
        if (OacSupport.trimToNull(keyword) == null) {
            return;
        }
        where.append(" AND (LOWER(r.title) LIKE ? OR LOWER(r.archive_no) LIKE ?"
                + " OR LOWER(r.description) LIKE ?)");
        String like = "%" + keyword.trim().toLowerCase() + "%";
        args.add(like);
        args.add(like);
        args.add(like);
    }

    private ArchiveRecordRow require(String tenantId, String recordId) {
        return jdbc.query("SELECT " + RECORD_COLUMNS + RECORD_FROM
                                + " WHERE r.tenant_id = ? AND r.id = ?",
                        OacArchiveRepository.RECORD_MAPPER, tenantId, recordId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("档案不存在：" + recordId));
    }

    private ArchiveCategoryRow requireCategory(String tenantId, String categoryId) {
        String resolved = OacSupport.requireText(categoryId, "档案分类");
        return jdbc.query("SELECT id, code, name, retention_years, sort_order"
                                + " FROM oac_archive_category WHERE tenant_id = ? AND id = ?",
                        OacArchiveRepository.CATEGORY_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("档案分类不存在：" + resolved));
    }

    private String resolveParent(String tenantId, String parentId) {
        String resolved = OacSupport.trimToNull(parentId);
        if (resolved == null) {
            return null;
        }
        ArchiveRecordRow parent = require(tenantId, resolved);
        if (!OacSupport.ARCHIVE_LEVEL_CASE_FILE.equals(parent.archiveLevel())) {
            throw ApiException.badRequest("上级档案必须为案卷：" + resolved);
        }
        return resolved;
    }

    private void requireArchiveNoFree(String tenantId, String archiveNo, String excludeId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM oac_archive_record"
                        + " WHERE tenant_id = ? AND archive_no = ?"
                        + (excludeId == null ? "" : " AND id <> ?"),
                Integer.class, excludeId == null ? new Object[]{tenantId, archiveNo}
                        : new Object[]{tenantId, archiveNo, excludeId});
        if (count != null && count > 0) {
            throw OacSupport.conflict("档案号已存在：" + archiveNo);
        }
    }

    private BorrowRow requireBorrowRow(String tenantId, String borrowId) {
        return jdbc.query("SELECT " + BORROW_COLUMNS + BORROW_FROM
                                + " WHERE b.tenant_id = ? AND b.id = ?",
                        OacArchiveRepository.BORROW_MAPPER, tenantId, borrowId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("借阅记录不存在：" + borrowId));
    }

    private Borrow requireBorrow(String tenantId, String borrowId) {
        return toBorrow(requireBorrowRow(tenantId, borrowId));
    }

    private ArchiveRecordDetail toDetail(ArchiveRecordRow row) {
        Borrow activeBorrow = jdbc.query("SELECT " + BORROW_COLUMNS + BORROW_FROM
                        + " WHERE b.tenant_id = ? AND b.record_id = ?"
                        + " AND b.status = 'APPROVED' ORDER BY b.requested_at DESC LIMIT 1",
                OacArchiveRepository.BORROW_MAPPER, OacSupport.requireTenant(), row.id()).stream()
                .findFirst().map(this::toBorrow).orElse(null);
        Integer attachments = jdbc.queryForObject("SELECT COUNT(*) FROM oac_attachment"
                        + " WHERE tenant_id = ? AND biz_type = 'ARCHIVE_RECORD' AND biz_id = ?",
                Integer.class, OacSupport.requireTenant(), row.id());
        return new ArchiveRecordDetail(row.id(), row.categoryId(), row.categoryName(),
                row.parentId(), row.archiveNo(), row.title(), row.description(),
                row.archiveLevel(), OacSupport.archiveLevelLabel(row.archiveLevel()),
                row.securityLevel(), OacSupport.securityLevelLabel(row.securityLevel()),
                row.departmentId(), row.custodianId(), row.custodianName(), row.storageLocation(),
                row.retentionYears(), OacSupport.text(row.retentionUntil()),
                OacSupport.retentionState(row.status(), row.retentionUntil(), LocalDate.now(),
                        OacSupport.RETENTION_WARNING_DAYS),
                OacSupport.retentionStateLabel(OacSupport.retentionState(row.status(),
                        row.retentionUntil(), LocalDate.now(), OacSupport.RETENTION_WARNING_DAYS)),
                row.status(), OacSupport.archiveStatusLabel(row.status()), row.currentVersion(),
                row.archivedAt(), row.createdAt(), row.updatedAt(),
                attachments == null ? 0 : attachments, activeBorrow, versions(row.id()));
    }

    private ArchiveRecordSummary summary(ArchiveRecordRow row) {
        String state = OacSupport.retentionState(row.status(), row.retentionUntil(),
                LocalDate.now(), OacSupport.RETENTION_WARNING_DAYS);
        return new ArchiveRecordSummary(row.id(), row.categoryId(), row.categoryName(),
                row.parentId(), row.archiveNo(), row.title(), row.archiveLevel(),
                OacSupport.archiveLevelLabel(row.archiveLevel()), row.securityLevel(),
                OacSupport.securityLevelLabel(row.securityLevel()), row.custodianId(),
                row.custodianName(), row.retentionYears(), OacSupport.text(row.retentionUntil()),
                state, OacSupport.retentionStateLabel(state), row.status(),
                OacSupport.archiveStatusLabel(row.status()), row.currentVersion(),
                row.archivedAt(), row.updatedAt());
    }

    private Borrow toBorrow(BorrowRow row) {
        boolean overdue = OacSupport.BORROW_APPROVED.equals(row.status())
                && row.dueDate() != null && row.dueDate().isBefore(LocalDate.now());
        return new Borrow(row.id(), row.recordId(), row.recordTitle(), row.archiveNo(),
                row.borrowerId(), row.borrowerName(), row.departmentId(), row.reason(),
                row.status(), OacSupport.borrowStatusLabel(row.status()), row.requestedAt(),
                row.approverId(), row.approverName(), row.approvedAt(),
                OacSupport.text(row.dueDate()), row.returnedAt(), row.rejectReason(), overdue);
    }

    private void insertVersion(String tenantId, String recordId, int versionNo, String title,
                               String description, String changeNote, Timestamp now) {
        jdbc.update("""
                INSERT INTO oac_archive_version (id, tenant_id, record_id, version_no, title,
                    description, change_note, created_by, created_by_name, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, OacSupport.id("aver"), tenantId, recordId, versionNo,
                OacSupport.requireText(title, "档案题名", 200),
                OacSupport.optionalText(description, 4000, "档案说明"), changeNote,
                OacSupport.operatorId(), OacSupport.operatorName(), now);
    }

    private void log(String recordId, String action, String detail) {
        jdbc.update("""
                INSERT INTO oac_archive_access_log (id, tenant_id, record_id, user_id, user_name,
                    action, detail, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, OacSupport.id("alog"), OacSupport.requireTenant(), recordId,
                OacSupport.operatorId(), OacSupport.operatorName(), action,
                OacSupport.optionalText(detail, 500, "detail"), Timestamp.from(Instant.now()));
    }

    private void publishArchived(String tenantId, ArchiveRecordRow row, LocalDate retentionUntil,
                                 Timestamp archivedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("recordId", row.id());
        payload.put("tenantId", tenantId);
        payload.put("archiveNo", row.archiveNo());
        payload.put("title", row.title());
        payload.put("categoryId", row.categoryId());
        payload.put("categoryName", row.categoryName());
        payload.put("archiveLevel", row.archiveLevel());
        payload.put("retentionYears", row.retentionYears());
        payload.put("retentionUntil", retentionUntil.toString());
        payload.put("custodianId", row.custodianId());
        payload.put("archivedAt", archivedAt.toInstant().toString());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(OacTopics.ARCHIVE_ARCHIVED, OacTopics.ARCHIVE_ARCHIVED, payload);
    }

    private void publishBorrowed(String tenantId, BorrowRow row, LocalDate dueDate,
                                 Timestamp approvedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("borrowId", row.id());
        payload.put("recordId", row.recordId());
        payload.put("tenantId", tenantId);
        payload.put("archiveNo", row.archiveNo());
        payload.put("title", row.recordTitle());
        payload.put("borrowerId", row.borrowerId());
        payload.put("borrowerName", row.borrowerName());
        payload.put("approverId", OacSupport.operatorId());
        payload.put("approverName", OacSupport.operatorName());
        payload.put("dueDate", dueDate.toString());
        payload.put("approvedAt", approvedAt.toInstant().toString());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(OacTopics.ARCHIVE_BORROWED, OacTopics.ARCHIVE_BORROWED, payload);
    }

    private static List<Option> options(Set<String> codes,
                                        Function<String, String> labeler) {
        return codes.stream().sorted().map(code -> new Option(code, labeler.apply(code))).toList();
    }
}
