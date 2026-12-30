package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.scm.dao.ScmRepository;
import com.fenglin.cloud.scm.dao.ScmRepository.EvaluationRow;
import com.fenglin.cloud.scm.dao.ScmRepository.QualificationRow;
import com.fenglin.cloud.scm.dao.ScmRepository.SupplierCategoryRow;
import com.fenglin.cloud.scm.dao.ScmRepository.SupplierRow;
import com.fenglin.cloud.scm.dto.ScmDtos.Evaluation;
import com.fenglin.cloud.scm.dto.ScmDtos.EvaluationRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Qualification;
import com.fenglin.cloud.scm.dto.ScmDtos.QualificationRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.ScmActionRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Supplier;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierCategory;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierCategoryRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierDetail;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierPage;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierRequest;
import com.fenglin.cloud.scm.event.ScmTopics;

/**
 * 供应商管理：供应商主数据（分类/等级/联系人/银行/资质附件元数据）、准入与审核、
 * 冻结与黑名单、绩效评估（交付/质量/价格/服务评分与评级）。
 *
 * <p>状态机：草稿 → 待审核 → 已准入；已准入可冻结、解冻、拉黑，黑名单可恢复准入。
 * 只有已准入供应商可以参与采购下单；准入通过发布 {@code fl.scm.supplier.approved.v1}。</p>
 */
@Service
public class ScmSupplierService {

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public ScmSupplierService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                              AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 分类

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<SupplierCategory> categories(String keyword, String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT c.id, c.code, c.name, c.status, c.sort_order,
                       (SELECT COUNT(*) FROM scm_supplier s
                         WHERE s.tenant_id = c.tenant_id AND s.category_id = c.id) AS supplier_count
                FROM scm_supplier_category c WHERE c.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(c.code) LIKE ? OR LOWER(c.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND c.status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY c.sort_order, c.code");
        return jdbc.query(sql.toString(), ScmRepository.CATEGORY_MAPPER, args.toArray()).stream()
                .map(this::toCategory)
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
    public SupplierCategory createCategory(SupplierCategoryRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String code = ScmSupport.requireText(request.code(), "分类编码");
        String name = ScmSupport.requireText(request.name(), "分类名称");
        String id = ScmSupport.id("supcat");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO scm_supplier_category (id, tenant_id, code, name, status, sort_order,
                        created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, code, name,
                    ScmSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"), "状态",
                            "ACTIVE"),
                    ScmSupport.intValue(request.sortOrder(), 100, "排序", 0, 9999), now, now);
        } catch (DuplicateKeyException ex) {
            throw ScmSupport.conflict("供应商分类编码已存在：" + code);
        }
        audit(tenantId, "SCM_SUPPLIER_CATEGORY_CREATE", id, "新增供应商分类 " + code + " " + name);
        return requireCategoryView(tenantId, id);
    }

    // ---------------------------------------------------------------- 供应商查询

    public SupplierPage suppliers(String keyword, String categoryId, String status, String level,
                                  String page, String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ? OR LOWER(contact_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (categoryId != null && !categoryId.isBlank()) {
            where.append(" AND category_id = ?");
            args.add(categoryId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (level != null && !level.isBlank()) {
            where.append(" AND level = ?");
            args.add(level.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_supplier" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Supplier> items = jdbc.query("SELECT id, tenant_id, code, name, category_id, category_code, "
                + "category_name, level, status, tax_no, contact_name, contact_phone, contact_email, address, "
                + "bank_name, bank_account, payment_terms, currency, remark, created_by, submitted_by, submitted_at, "
                + "approved_by, approved_at, reject_reason, freeze_reason, blacklist_reason, created_at, "
                + "updated_at FROM scm_supplier" + where
                        + " ORDER BY code LIMIT ? OFFSET ?", ScmRepository.SUPPLIER_MAPPER,
                pageArgs.toArray()).stream().map(this::toSupplier).toList();
        return new SupplierPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为供应商标识。
     *
     * @param supplierId 供应商标识
     *
     * @return 明细
     */
    public SupplierDetail detail(String supplierId) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow row = requireSupplier(tenantId, supplierId);
        return new SupplierDetail(toSupplier(row), qualifications(supplierId),
                evaluations(supplierId));
    }

    // ---------------------------------------------------------------- 供应商主数据

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Supplier create(SupplierRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierCategoryRow category = resolveCategory(tenantId, request.categoryId());
        String name = ScmSupport.requireText(request.name(), "供应商名称");
        String level = ScmSupport.enumValue(request.level(), ScmSupport.SUPPLIER_LEVELS, "供应商等级",
                "GENERAL");
        String id = ScmSupport.id("sup");
        String requestedCode = ScmSupport.trimToNull(request.code());
        String code = requestedCode == null ? nextSupplierCode(tenantId) : requestedCode;
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO scm_supplier (id, tenant_id, code, name, category_id, category_code,
                        category_name, level, status, tax_no, contact_name, contact_phone,
                        contact_email, address, bank_name, bank_account, payment_terms, currency,
                        remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, code, name,
                    category == null ? null : category.id(),
                    category == null ? null : category.code(),
                    category == null ? null : category.name(), level,
                    ScmSupport.trimToNull(request.taxNo()),
                    ScmSupport.trimToNull(request.contactName()),
                    ScmSupport.trimToNull(request.contactPhone()),
                    ScmSupport.trimToNull(request.contactEmail()),
                    ScmSupport.trimToNull(request.address()),
                    ScmSupport.trimToNull(request.bankName()),
                    ScmSupport.trimToNull(request.bankAccount()),
                    ScmSupport.trimToNull(request.paymentTerms()), ScmSupport.CURRENCY,
                    ScmSupport.trimToNull(request.remark()), ScmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw ScmSupport.conflict("供应商编码已存在：" + code);
        }
        audit(tenantId, "SCM_SUPPLIER_CREATE", id, "新增供应商 " + code + " " + name);
        SupplierRow created = requireSupplier(tenantId, id);
        publishChanged(tenantId, created);
        return toSupplier(created);
    }

    /**
     * 更新相关数据，入参依次为供应商标识、请求体。
     *
     * @param supplierId 供应商标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Supplier update(String supplierId, SupplierRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow row = requireSupplier(tenantId, supplierId);
        if ("BLACKLISTED".equals(row.status())) {
            throw ScmSupport.conflict("黑名单供应商不允许修改，请先恢复准入");
        }
        SupplierCategoryRow category = request.categoryId() == null
                ? null : resolveCategory(tenantId, request.categoryId());
        jdbc.update("""
                UPDATE scm_supplier SET name = ?, category_id = ?, category_code = ?,
                    category_name = ?, level = ?, tax_no = ?, contact_name = ?, contact_phone = ?,
                    contact_email = ?, address = ?, bank_name = ?, bank_account = ?,
                    payment_terms = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                category == null ? row.categoryId() : category.id(),
                category == null ? row.categoryCode() : category.code(),
                category == null ? row.categoryName() : category.name(),
                request.level() == null || request.level().isBlank() ? row.level()
                        : ScmSupport.enumValue(request.level(), ScmSupport.SUPPLIER_LEVELS,
                        "供应商等级", row.level()),
                request.taxNo() == null ? row.taxNo() : ScmSupport.trimToNull(request.taxNo()),
                request.contactName() == null ? row.contactName()
                        : ScmSupport.trimToNull(request.contactName()),
                request.contactPhone() == null ? row.contactPhone()
                        : ScmSupport.trimToNull(request.contactPhone()),
                request.contactEmail() == null ? row.contactEmail()
                        : ScmSupport.trimToNull(request.contactEmail()),
                request.address() == null ? row.address() : ScmSupport.trimToNull(request.address()),
                request.bankName() == null ? row.bankName()
                        : ScmSupport.trimToNull(request.bankName()),
                request.bankAccount() == null ? row.bankAccount()
                        : ScmSupport.trimToNull(request.bankAccount()),
                request.paymentTerms() == null ? row.paymentTerms()
                        : ScmSupport.trimToNull(request.paymentTerms()),
                request.remark() == null ? row.remark() : ScmSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, supplierId);
        audit(tenantId, "SCM_SUPPLIER_UPDATE", supplierId, "修改供应商 " + row.code());
        SupplierRow updated = requireSupplier(tenantId, supplierId);
        publishChanged(tenantId, updated);
        return toSupplier(updated);
    }

    /** 供应商主数据变更：FIN 按 supplierCode + external_ref 对齐客商。 */
    private void publishChanged(String tenantId, SupplierRow supplier) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("supplierId", supplier.id());
        payload.put("supplierCode", supplier.code());
        payload.put("supplierName", supplier.name());
        payload.put("tenantId", tenantId);
        payload.put("taxNo", supplier.taxNo());
        payload.put("status", supplier.status());
        payload.put("categoryCode", supplier.categoryCode());
        payload.put("changedAt", ScmSupport.iso(Instant.now()));
        eventPublisher.publish(ScmTopics.SUPPLIER_CHANGED, ScmTopics.SUPPLIER_CHANGED, payload);
    }

    // ---------------------------------------------------------------- 准入与状态机

    /**
     * 提交相关数据，入参依次为供应商标识、请求体。
     *
     * @param supplierId 供应商标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Supplier submit(String supplierId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow row = requireSupplier(tenantId, supplierId);
        if (!"DRAFT".equals(row.status()) && !"REJECTED".equals(row.status())) {
            throw ScmSupport.conflict("只有草稿或已驳回供应商可以提交准入，当前状态："
                    + ScmSupport.supplierStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_supplier SET status = 'PENDING', submitted_by = ?, submitted_at = ?,
                    reject_reason = NULL, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('DRAFT', 'REJECTED')
                """, ScmSupport.operatorId(), now, now, tenantId, supplierId);
        if (updated == 0) {
            throw ScmSupport.conflict("供应商状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_SUPPLIER_SUBMIT", supplierId, "提交供应商准入 " + row.code());
        return toSupplier(requireSupplier(tenantId, supplierId));
    }

    /**
     * 准入审核通过：PENDING → APPROVED，发布 {@code fl.scm.supplier.approved.v1}。
     * 重复审核返回 409，不重复投递事件。
     */
    @Transactional
    public Supplier approve(String supplierId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow row = requireSupplier(tenantId, supplierId);
        if (!"PENDING".equals(row.status())) {
            throw ScmSupport.conflict("只有待审核供应商可以审核通过，当前状态："
                    + ScmSupport.supplierStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_supplier SET status = 'APPROVED', approved_by = ?, approved_at = ?,
                    reject_reason = NULL, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, ScmSupport.operatorId(), now, now, tenantId, supplierId);
        if (updated == 0) {
            throw ScmSupport.conflict("供应商状态已变化，请刷新后重试");
        }
        SupplierRow approved = requireSupplier(tenantId, supplierId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("supplierId", approved.id());
        payload.put("supplierCode", approved.code());
        payload.put("supplierName", approved.name());
        payload.put("tenantId", tenantId);
        payload.put("categoryCode", approved.categoryCode());
        payload.put("level", approved.level());
        payload.put("approvedBy", approved.approvedBy());
        payload.put("approvedAt", ScmSupport.iso(approved.approvedAt()));
        eventPublisher.publish(ScmTopics.SUPPLIER_APPROVED, ScmTopics.SUPPLIER_APPROVED, payload);
        publishChanged(tenantId, approved);
        audit(tenantId, "SCM_SUPPLIER_APPROVE", supplierId,
                "供应商准入通过 " + approved.code()
                        + (request == null || request.comment() == null ? ""
                        : "，意见：" + request.comment()));
        return toSupplier(approved);
    }

    /**
     * 驳回相关数据，入参依次为供应商标识、请求体。
     *
     * @param supplierId 供应商标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Supplier reject(String supplierId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow row = requireSupplier(tenantId, supplierId);
        if (!"PENDING".equals(row.status())) {
            throw ScmSupport.conflict("只有待审核供应商可以驳回，当前状态："
                    + ScmSupport.supplierStatusLabel(row.status()));
        }
        String reason = request == null ? null : ScmSupport.trimToNull(request.reason());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_supplier SET status = 'REJECTED', reject_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, reason == null ? "准入资料不符合要求" : reason, now, tenantId, supplierId);
        if (updated == 0) {
            throw ScmSupport.conflict("供应商状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_SUPPLIER_REJECT", supplierId, "驳回供应商准入 " + row.code());
        return toSupplier(requireSupplier(tenantId, supplierId));
    }

    /**
     * 处理相关数据，入参依次为供应商标识、请求体。
     *
     * @param supplierId 供应商标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Supplier freeze(String supplierId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow row = requireSupplier(tenantId, supplierId);
        if (!"APPROVED".equals(row.status())) {
            throw ScmSupport.conflict("只有已准入供应商可以冻结，当前状态："
                    + ScmSupport.supplierStatusLabel(row.status()));
        }
        String reason = request == null ? null : ScmSupport.trimToNull(request.reason());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_supplier SET status = 'FROZEN', freeze_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'APPROVED'
                """, reason == null ? "业务整改暂停合作" : reason, now, tenantId, supplierId);
        if (updated == 0) {
            throw ScmSupport.conflict("供应商状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_SUPPLIER_FREEZE", supplierId, "冻结供应商 " + row.code());
        return toSupplier(requireSupplier(tenantId, supplierId));
    }

    /**
     * 处理相关数据，入参依次为供应商标识、请求体。
     *
     * @param supplierId 供应商标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Supplier unfreeze(String supplierId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow row = requireSupplier(tenantId, supplierId);
        if (!"FROZEN".equals(row.status())) {
            throw ScmSupport.conflict("只有已冻结供应商可以解冻，当前状态："
                    + ScmSupport.supplierStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_supplier SET status = 'APPROVED', freeze_reason = NULL, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'FROZEN'
                """, now, tenantId, supplierId);
        if (updated == 0) {
            throw ScmSupport.conflict("供应商状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_SUPPLIER_UNFREEZE", supplierId, "解冻供应商 " + row.code());
        return toSupplier(requireSupplier(tenantId, supplierId));
    }

    /**
     * 处理相关数据，入参依次为供应商标识、请求体。
     *
     * @param supplierId 供应商标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Supplier blacklist(String supplierId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow row = requireSupplier(tenantId, supplierId);
        if (!"APPROVED".equals(row.status()) && !"FROZEN".equals(row.status())) {
            throw ScmSupport.conflict("只有已准入或已冻结供应商可以拉黑，当前状态："
                    + ScmSupport.supplierStatusLabel(row.status()));
        }
        String reason = request == null ? null : ScmSupport.trimToNull(request.reason());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_supplier SET status = 'BLACKLISTED', blacklist_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('APPROVED', 'FROZEN')
                """, reason == null ? "重大质量或合规事故" : reason, now, tenantId, supplierId);
        if (updated == 0) {
            throw ScmSupport.conflict("供应商状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_SUPPLIER_BLACKLIST", supplierId, "拉黑供应商 " + row.code());
        return toSupplier(requireSupplier(tenantId, supplierId));
    }

    /**
     * 处理相关数据，入参依次为供应商标识、请求体。
     *
     * @param supplierId 供应商标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Supplier reinstate(String supplierId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow row = requireSupplier(tenantId, supplierId);
        if (!"BLACKLISTED".equals(row.status())) {
            throw ScmSupport.conflict("只有黑名单供应商可以恢复准入，当前状态："
                    + ScmSupport.supplierStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_supplier SET status = 'APPROVED', blacklist_reason = NULL,
                    approved_by = ?, approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'BLACKLISTED'
                """, ScmSupport.operatorId(), now, now, tenantId, supplierId);
        if (updated == 0) {
            throw ScmSupport.conflict("供应商状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_SUPPLIER_REINSTATE", supplierId, "恢复供应商准入 " + row.code());
        return toSupplier(requireSupplier(tenantId, supplierId));
    }

    // ---------------------------------------------------------------- 资质附件元数据

    /**
     * 处理相关数据，入参依次为供应商标识。
     *
     * @param supplierId 供应商标识
     *
     * @return 相关数据
     */
    public List<Qualification> qualifications(String supplierId) {
        String tenantId = ScmSupport.requireTenant();
        requireSupplier(tenantId, supplierId);
        return jdbc.query("""
                        SELECT id, supplier_id, type, name, file_ref, file_name, issued_at, expires_at,
                               status, remark, created_at
                        FROM scm_supplier_qualification WHERE tenant_id = ? AND supplier_id = ?
                        ORDER BY created_at
                        """, ScmRepository.QUALIFICATION_MAPPER, tenantId, supplierId).stream()
                .map(this::toQualification).toList();
    }

    /**
     * 新增相关数据，入参依次为供应商标识、请求体。
     *
     * @param supplierId 供应商标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Qualification addQualification(String supplierId, QualificationRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow supplier = requireSupplier(tenantId, supplierId);
        String type = ScmSupport.enumValue(request.type(), ScmSupport.QUALIFICATION_TYPES,
                "资质类型", "OTHER");
        String name = ScmSupport.requireText(request.name(), "资质名称");
        String fileRef = ScmSupport.requireText(request.fileRef(), "资质文件引用");
        LocalDate issuedAt = ScmSupport.date(request.issuedAt(), "发证日期", null);
        LocalDate expiresAt = ScmSupport.date(request.expiresAt(), "有效期至", null);
        if (issuedAt != null && expiresAt != null && expiresAt.isBefore(issuedAt)) {
            throw ApiException.badRequest("有效期不能早于发证日期");
        }
        String status = ScmSupport.enumValue(request.status(), Set.of("VALID", "EXPIRED", "REVOKED"),
                "资质状态", "VALID");
        String id = ScmSupport.id("supq");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_supplier_qualification (id, tenant_id, supplier_id, type, name,
                    file_ref, file_name, issued_at, expires_at, status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, supplierId, type, name, fileRef,
                ScmSupport.trimToNull(request.fileName()), issuedAt, expiresAt, status,
                ScmSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "SCM_SUPPLIER_QUALIFICATION_CREATE", supplierId,
                "新增供应商资质 " + name + "（" + supplier.code() + "）");
        return requireQualificationView(tenantId, supplierId, id);
    }

    // ---------------------------------------------------------------- 绩效评估

    /**
     * 处理相关数据，入参依次为供应商标识。
     *
     * @param supplierId 供应商标识
     *
     * @return 相关数据
     */
    public List<Evaluation> evaluations(String supplierId) {
        String tenantId = ScmSupport.requireTenant();
        requireSupplier(tenantId, supplierId);
        return jdbc.query("""
                        SELECT id, supplier_id, period_no, delivery_score, quality_score, price_score,
                               service_score, total_score, grade, evaluator, evaluated_at, remark
                        FROM scm_supplier_evaluation WHERE tenant_id = ? AND supplier_id = ?
                        ORDER BY evaluated_at DESC
                        """, ScmRepository.EVALUATION_MAPPER, tenantId, supplierId).stream()
                .map(this::toEvaluation).toList();
    }

    /**
     * 绩效评估：交付 30% + 质量 30% + 价格 20% + 服务 20%，同供应商同期间只允许一条。
     */
    @Transactional
    public Evaluation evaluate(String supplierId, EvaluationRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow supplier = requireSupplier(tenantId, supplierId);
        if ("BLACKLISTED".equals(supplier.status())) {
            throw ScmSupport.conflict("黑名单供应商不参与绩效评估");
        }
        String periodNo = ScmSupport.requireText(request.periodNo(), "评估期间");
        BigDecimal delivery = ScmSupport.score(request.deliveryScore(), "交付评分");
        BigDecimal quality = ScmSupport.score(request.qualityScore(), "质量评分");
        BigDecimal price = ScmSupport.score(request.priceScore(), "价格评分");
        BigDecimal service = ScmSupport.score(request.serviceScore(), "服务评分");
        BigDecimal total = delivery.multiply(new BigDecimal("0.3"))
                .add(quality.multiply(new BigDecimal("0.3")))
                .add(price.multiply(new BigDecimal("0.2")))
                .add(service.multiply(new BigDecimal("0.2")))
                .setScale(2, RoundingMode.HALF_UP);
        String grade = ScmSupport.grade(total);
        String id = ScmSupport.id("supe");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO scm_supplier_evaluation (id, tenant_id, supplier_id, period_no,
                        delivery_score, quality_score, price_score, service_score, total_score, grade,
                        evaluator, evaluated_at, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, supplierId, periodNo, delivery, quality, price, service,
                    total, grade, ScmSupport.operatorName(), now,
                    ScmSupport.trimToNull(request.remark()), now);
        } catch (DuplicateKeyException ex) {
            throw ScmSupport.conflict("该供应商在期间 " + periodNo + " 已有评估记录");
        }
        audit(tenantId, "SCM_SUPPLIER_EVALUATE", supplierId,
                "评估供应商 " + supplier.code() + "，期间=" + periodNo + "，总分=" + total
                        + "，评级=" + grade);
        return jdbc.query("""
                        SELECT id, supplier_id, period_no, delivery_score, quality_score, price_score,
                               service_score, total_score, grade, evaluator, evaluated_at, remark
                        FROM scm_supplier_evaluation WHERE tenant_id = ? AND id = ?
                        """, ScmRepository.EVALUATION_MAPPER, tenantId, id).stream()
                .findFirst().map(this::toEvaluation)
                .orElseThrow(() -> ApiException.notFound("评估记录不存在：" + id));
    }

    // ---------------------------------------------------------------- 内部方法

    SupplierRow requireSupplier(String tenantId, String supplierId) {
        return jdbc.query("SELECT id, tenant_id, code, name, category_id, category_code, category_name, level, "
                + "status, tax_no, contact_name, contact_phone, contact_email, address, bank_name, bank_account, "
                + "payment_terms, currency, remark, created_by, submitted_by, submitted_at, approved_by, "
                + "approved_at, reject_reason, freeze_reason, blacklist_reason, created_at, "
                + "updated_at FROM scm_supplier WHERE tenant_id = ? AND id = ?",
                        ScmRepository.SUPPLIER_MAPPER, tenantId, supplierId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("供应商不存在：" + supplierId));
    }

    /** 采购下单时校验供应商可用状态（已准入且未冻结/拉黑）。 */
    SupplierRow requireUsableSupplier(String tenantId, String supplierId) {
        SupplierRow row = requireSupplier(tenantId, supplierId);
        if (!"APPROVED".equals(row.status())) {
            throw ApiException.unprocessable("供应商当前状态不可下单："
                    + ScmSupport.supplierStatusLabel(row.status()));
        }
        return row;
    }

    private SupplierCategoryRow resolveCategory(String tenantId, String categoryId) {
        if (ScmSupport.trimToNull(categoryId) == null) {
            return null;
        }
        return jdbc.query("""
                        SELECT c.id, c.code, c.name, c.status, c.sort_order,
                               (SELECT COUNT(*) FROM scm_supplier s
                                 WHERE s.tenant_id = c.tenant_id AND s.category_id = c.id)
                                   AS supplier_count
                        FROM scm_supplier_category c WHERE c.tenant_id = ? AND c.id = ?
                        """, ScmRepository.CATEGORY_MAPPER, tenantId, categoryId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("供应商分类不存在：" + categoryId));
    }

    private SupplierCategory requireCategoryView(String tenantId, String categoryId) {
        return jdbc.query("""
                        SELECT c.id, c.code, c.name, c.status, c.sort_order,
                               (SELECT COUNT(*) FROM scm_supplier s
                                 WHERE s.tenant_id = c.tenant_id AND s.category_id = c.id)
                                   AS supplier_count
                        FROM scm_supplier_category c WHERE c.tenant_id = ? AND c.id = ?
                        """, ScmRepository.CATEGORY_MAPPER, tenantId, categoryId).stream()
                .findFirst().map(this::toCategory)
                .orElseThrow(() -> ApiException.notFound("供应商分类不存在：" + categoryId));
    }

    private Qualification requireQualificationView(String tenantId, String supplierId,
                                                   String qualificationId) {
        return jdbc.query("""
                        SELECT id, supplier_id, type, name, file_ref, file_name, issued_at, expires_at,
                               status, remark, created_at
                        FROM scm_supplier_qualification
                        WHERE tenant_id = ? AND supplier_id = ? AND id = ?
                        """, ScmRepository.QUALIFICATION_MAPPER, tenantId, supplierId, qualificationId)
                .stream().findFirst().map(this::toQualification)
                .orElseThrow(() -> ApiException.notFound("供应商资质不存在：" + qualificationId));
    }

    private String nextSupplierCode(String tenantId) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_supplier WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "SUP-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsSupplierCode(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "SUP-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsSupplierCode(String tenantId, String code) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM scm_supplier WHERE tenant_id = ? AND code = ?",
                Integer.class, tenantId, code);
        return count != null && count > 0;
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "PENDING", "APPROVED", "FROZEN", "BLACKLISTED",
                "REJECTED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM scm_supplier WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Optional<EvaluationRow> latestEvaluation(String tenantId, String supplierId) {
        return jdbc.query("""
                        SELECT id, supplier_id, period_no, delivery_score, quality_score, price_score,
                               service_score, total_score, grade, evaluator, evaluated_at, remark
                        FROM scm_supplier_evaluation WHERE tenant_id = ? AND supplier_id = ?
                        ORDER BY evaluated_at DESC LIMIT 1
                        """, ScmRepository.EVALUATION_MAPPER, tenantId, supplierId).stream().findFirst();
    }

    private SupplierCategory toCategory(SupplierCategoryRow row) {
        return new SupplierCategory(row.id(), row.code(), row.name(), row.status(), row.sortOrder(),
                row.supplierCount());
    }

    private Supplier toSupplier(SupplierRow row) {
        String tenantId = ScmSupport.requireTenant();
        EvaluationRow latest = latestEvaluation(tenantId, row.id()).orElse(null);
        return new Supplier(row.id(), row.code(), row.name(), row.categoryId(), row.categoryCode(),
                row.categoryName(), row.level(), ScmSupport.supplierLevelLabel(row.level()),
                row.status(), ScmSupport.supplierStatusLabel(row.status()), row.taxNo(),
                row.contactName(), row.contactPhone(), row.contactEmail(), row.address(),
                row.bankName(), row.bankAccount(), row.paymentTerms(), row.currency(), row.remark(),
                row.createdBy(), row.submittedBy(), ScmSupport.iso(row.submittedAt()),
                row.approvedBy(), ScmSupport.iso(row.approvedAt()), row.rejectReason(),
                row.freezeReason(), row.blacklistReason(),
                latest == null ? null : ScmSupport.score(latest.totalScore(), "总分"),
                latest == null ? null : latest.grade(),
                latest == null ? null : ScmSupport.gradeLabel(latest.grade()),
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private Qualification toQualification(QualificationRow row) {
        return new Qualification(row.id(), row.type(), row.name(), row.fileRef(), row.fileName(),
                ScmSupport.dateText(row.issuedAt()), ScmSupport.dateText(row.expiresAt()),
                row.status(), row.remark(), ScmSupport.iso(row.createdAt()));
    }

    private Evaluation toEvaluation(EvaluationRow row) {
        return new Evaluation(row.id(), row.supplierId(), row.periodNo(),
                ScmSupport.score(row.deliveryScore(), "交付评分"),
                ScmSupport.score(row.qualityScore(), "质量评分"),
                ScmSupport.score(row.priceScore(), "价格评分"),
                ScmSupport.score(row.serviceScore(), "服务评分"),
                ScmSupport.score(row.totalScore(), "总分"), row.grade(),
                ScmSupport.gradeLabel(row.grade()), row.evaluator(),
                ScmSupport.iso(row.evaluatedAt()), row.remark());
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "scm_supplier", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
