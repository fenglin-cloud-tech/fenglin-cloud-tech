package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreatePartnerRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.Partner;
import com.fenglin.cloud.fin.dto.FinArapDtos.PartnerPage;
import com.fenglin.cloud.fin.dto.FinArapDtos.UpdatePartnerRequest;

/**
 * 往来单位主数据：客户与供应商统一维护（编码、名称、税号、信用额度、账期、联系人、状态）。
 *
 * <p>本表是 P1 财务侧往来主数据，{@code source_system} 预留 FIN/CRM/SCM 来源标记；
 * CRM/SCM 主数据上线后可接管并按编码迁移，财务侧保留只读镜像。</p>
 */
@Service
public class FinPartyService {

    private static final Set<String> PARTNER_TYPES = Set.of("CUSTOMER", "SUPPLIER", "BOTH");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final RowMapper<PartnerRow> MAPPER = FinPartyService::map;

    private static final String COLUMNS = """
            id, tenant_id, partner_type, code, name, tax_no, credit_limit, credit_days,
            contact_name, contact_phone, contact_email, status, source_system, external_ref,
            remark, created_at, updated_at
            """;

    record PartnerRow(String id, String tenantId, String type, String code, String name,
                      String taxNo, BigDecimal creditLimit, int creditDays, String contactName,
                      String contactPhone, String contactEmail, String status,
                      String sourceSystem, String externalRef, String remark,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public FinPartyService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    /**
     * 查询列表相关数据，入参依次为类型、检索关键字、状态、页码、每页条数。
     *
     * @param type 类型
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public PartnerPage list(String type, String keyword, String status, String page, String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (type != null && !type.isBlank()) {
            String normalized = normalizeType(type);
            where.append(" AND (partner_type = ? OR partner_type = 'BOTH')");
            args.add(normalized);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ? OR LOWER(COALESCE(tax_no, '')) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_business_partner" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Partner> items = jdbc.query("SELECT " + COLUMNS + " FROM fin_business_partner" + where
                        + " ORDER BY partner_type, code LIMIT ? OFFSET ?",
                MAPPER, pageArgs.toArray()).stream().map(this::toDto).toList();
        return new PartnerPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理明细，入参依次为partnerId 入参。
     *
     * @param partnerId partnerId 入参
     *
     * @return 明细
     */
    public Partner detail(String partnerId) {
        return toDto(requireAny(FinSupport.requireTenant(), partnerId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Partner create(CreatePartnerRequest request) {
        String tenantId = FinSupport.requireTenant();
        String type = normalizeType(request == null ? null : request.type());
        requireWritePermission(type);
        String code = requireText(request.code(), "往来单位编码");
        String name = requireText(request.name(), "往来单位名称");
        String status = request.status() == null || request.status().isBlank()
                ? "ACTIVE" : normalizeStatus(request.status());
        BigDecimal creditLimit = creditLimit(request.creditLimit());
        int creditDays = creditDays(request.creditDays(), 30);
        String id = FinSupport.id("bp");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO fin_business_partner (id, tenant_id, partner_type, code, name,
                        tax_no, credit_limit, credit_days, contact_name, contact_phone,
                        contact_email, status, source_system, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'FIN', ?, ?, ?)
                    """, id, tenantId, type, code.trim(), name.trim(),
                    FinSupport.clip(text(request.taxNo()), 40), creditLimit, creditDays,
                    FinSupport.clip(text(request.contactName()), 64),
                    FinSupport.clip(text(request.contactPhone()), 32),
                    FinSupport.clip(text(request.contactEmail()), 128), status,
                    FinSupport.clip(text(request.remark()), 500), now, now);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("往来单位编码已存在：" + code);
        }
        audit(tenantId, "FIN_PARTNER_CREATE", id, "新增往来单位 " + code + " " + name
                + "，类型=" + type);
        return detail(id);
    }

    /**
     * 更新相关数据，入参依次为partnerId 入参、请求体。
     *
     * @param partnerId partnerId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Partner update(String partnerId, UpdatePartnerRequest request) {
        String tenantId = FinSupport.requireTenant();
        PartnerRow row = requireAny(tenantId, partnerId);
        requireWritePermission(row.type());
        String name = request == null || request.name() == null || request.name().isBlank()
                ? row.name() : request.name().trim();
        String status = request == null || request.status() == null || request.status().isBlank()
                ? row.status() : normalizeStatus(request.status());
        BigDecimal creditLimit = request == null
                ? row.creditLimit() : creditLimit(request.creditLimit());
        int creditDays = request == null || request.creditDays() == null
                ? row.creditDays() : creditDays(request.creditDays(), row.creditDays());
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE fin_business_partner SET name = ?, tax_no = ?, credit_limit = ?,
                    credit_days = ?, contact_name = ?, contact_phone = ?, contact_email = ?,
                    status = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, name,
                request == null || request.taxNo() == null
                        ? row.taxNo() : FinSupport.clip(request.taxNo(), 40),
                creditLimit, creditDays,
                request == null || request.contactName() == null
                        ? row.contactName() : FinSupport.clip(request.contactName(), 64),
                request == null || request.contactPhone() == null
                        ? row.contactPhone() : FinSupport.clip(request.contactPhone(), 32),
                request == null || request.contactEmail() == null
                        ? row.contactEmail() : FinSupport.clip(request.contactEmail(), 128),
                status,
                request == null || request.remark() == null
                        ? row.remark() : FinSupport.clip(request.remark(), 500),
                now, tenantId, partnerId);
        audit(tenantId, "FIN_PARTNER_UPDATE", partnerId, "修改往来单位 " + row.code()
                + "，状态=" + status);
        return detail(partnerId);
    }

    /**
     * 按类型读取启用中的往来单位；财务单据引用时使用。
     */
    PartnerRow require(String tenantId, String partnerId, String expectedType) {
        PartnerRow row = requireAny(tenantId, partnerId);
        if (!"ACTIVE".equals(row.status())) {
            throw ApiException.unprocessable("往来单位已停用：" + row.code() + " " + row.name());
        }
        if (expectedType != null && !expectedType.equals(row.type()) && !"BOTH".equals(row.type())) {
            throw ApiException.unprocessable("往来单位类型不匹配，期望 " + expectedType
                    + "，实际 " + row.type());
        }
        return row;
    }

    PartnerRow requireAny(String tenantId, String partnerId) {
        return jdbc.query("SELECT " + COLUMNS
                                + " FROM fin_business_partner WHERE tenant_id = ? AND id = ?",
                        MAPPER, tenantId, partnerId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("往来单位不存在：" + partnerId));
    }

    /** 按业务编码查找往来单位（CRM/SCM 主数据对齐，不做名称模糊匹配）。 */
    PartnerRow findByCode(String tenantId, String code) {
        return jdbc.query("SELECT " + COLUMNS + " FROM fin_business_partner"
                        + " WHERE tenant_id = ? AND code = ?", MAPPER, tenantId, code)
                .stream().findFirst().orElse(null);
    }

    /** 读取往来单位外部引用（JSON 字符串，例如 {"crmAccountId":"acc_xxx"}）。 */
    String externalRef(String tenantId, String partnerId) {
        if (partnerId == null || partnerId.isBlank()) {
            return null;
        }
        return jdbc.query("SELECT external_ref FROM fin_business_partner WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString(1), tenantId, partnerId).stream()
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    /**
     * 主数据同步（客户/供应商）：按编码 upsert，保存外部引用供跨域反查。
     * 已存在时只更新名称、税号、状态与外部引用，不覆盖信用额度与账期等财务参数。
     */
    @Transactional
    public Partner syncFromMasterData(String tenantId, String type, String code, String name,
                                      String taxNo, String externalRef, String status,
                                      String sourceSystem) {
        PartnerRow existing = findByCode(tenantId, code);
        Timestamp now = Timestamp.from(Instant.now());
        if (existing == null) {
            jdbc.update("""
                    INSERT INTO fin_business_partner (id, tenant_id, partner_type, code, name,
                        tax_no, credit_limit, credit_days, contact_name, contact_phone,
                        contact_email, status, source_system, external_ref, remark,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, NULL, 30, NULL, NULL, NULL, ?, ?, ?, ?, ?, ?)
                    """, FinSupport.id("bp"), tenantId, normalizeType(type), code.trim(),
                    name.trim(), FinSupport.clip(text(taxNo), 40),
                    status == null || status.isBlank() ? "ACTIVE" : normalizeStatus(status),
                    sourceSystem, FinSupport.clip(externalRef, 500),
                    "由 " + sourceSystem + " 主数据同步", now, now);
            audit(tenantId, "FIN_PARTNER_SYNC_CREATE", code, "主数据同步新增往来单位 " + code);
        } else {
            jdbc.update("""
                    UPDATE fin_business_partner SET name = ?, tax_no = COALESCE(?, tax_no),
                        status = ?, source_system = ?, external_ref = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, name.trim(), FinSupport.clip(text(taxNo), 40),
                    status == null || status.isBlank() ? existing.status() : normalizeStatus(status),
                    sourceSystem, FinSupport.clip(externalRef, 500), now, tenantId, existing.id());
            audit(tenantId, "FIN_PARTNER_SYNC_UPDATE", existing.id(),
                    "主数据同步更新往来单位 " + code);
        }
        return detail(findByCode(tenantId, code).id());
    }

    void requireWritePermission(String type) {
        if (TenantContext.isPlatformAdmin()) {
            return;
        }
        boolean allowed = switch (type) {
            case "CUSTOMER" -> TenantContext.hasPermission("fin:ar:write");
            case "SUPPLIER" -> TenantContext.hasPermission("fin:ap:write");
            default -> TenantContext.hasPermission("fin:ar:write")
                    && TenantContext.hasPermission("fin:ap:write");
        };
        if (!allowed) {
            throw ApiException.forbidden("无权限维护该类型往来单位：" + type);
        }
    }

    private Partner toDto(PartnerRow row) {
        return new Partner(row.id(), row.type(), row.code(), row.name(), row.taxNo(),
                row.creditLimit(), row.creditDays(), row.contactName(), row.contactPhone(),
                row.contactEmail(), row.status(), row.sourceSystem(), row.remark(),
                FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action,
                "fin_business_partner", objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static String normalizeType(String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("往来单位类型不能为空");
        }
        String type = value.trim().toUpperCase();
        if (!PARTNER_TYPES.contains(type)) {
            throw ApiException.badRequest("不支持的往来单位类型：" + value);
        }
        return type;
    }

    private static String normalizeStatus(String value) {
        String status = value.trim().toUpperCase();
        if (!STATUSES.contains(status)) {
            throw ApiException.badRequest("不支持的往来单位状态：" + value);
        }
        return status;
    }

    private static BigDecimal creditLimit(BigDecimal value) {
        if (value == null) {
            return null;
        }
        BigDecimal limit = FinSupport.money(value);
        if (limit.signum() < 0) {
            throw ApiException.badRequest("信用额度不能为负数");
        }
        return limit;
    }

    private static int creditDays(Integer value, int fallback) {
        int days = value == null ? fallback : value;
        if (days < 0 || days > 365) {
            throw ApiException.badRequest("账期天数取值范围为 0-365");
        }
        return days;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return value.trim();
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static PartnerRow map(ResultSet rs, int index) throws SQLException {
        return new PartnerRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("partner_type"), rs.getString("code"), rs.getString("name"),
                rs.getString("tax_no"), rs.getBigDecimal("credit_limit"),
                rs.getInt("credit_days"), rs.getString("contact_name"),
                rs.getString("contact_phone"), rs.getString("contact_email"),
                rs.getString("status"), rs.getString("source_system"),
                rs.getString("external_ref"), rs.getString("remark"),
                rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));
    }
}
