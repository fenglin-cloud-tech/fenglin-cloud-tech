package com.fenglin.cloud.grc.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.grc.dao.GrcRepository;
import com.fenglin.cloud.grc.dao.GrcRepository.ClauseRow;
import com.fenglin.cloud.grc.dao.GrcRepository.ContractTypeRow;
import com.fenglin.cloud.grc.dao.GrcRepository.CounterpartyRow;
import com.fenglin.cloud.grc.dao.GrcRepository.TemplateRow;
import com.fenglin.cloud.grc.dto.GrcDtos.Clause;
import com.fenglin.cloud.grc.dto.GrcDtos.ClauseRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.ContractType;
import com.fenglin.cloud.grc.dto.GrcDtos.ContractTypeRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.Counterparty;
import com.fenglin.cloud.grc.dto.GrcDtos.CounterpartyRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.MetaOptions;
import com.fenglin.cloud.grc.dto.GrcDtos.Option;
import com.fenglin.cloud.grc.dto.GrcDtos.Template;
import com.fenglin.cloud.grc.dto.GrcDtos.TemplateRequest;

/**
 * 合同主数据：合同类型、条款库、合同模板（含模板条款）与相对方（客户/供应商/其他）。
 *
 * <p>模板是条款库的组合视图，修改模板条款时整组替换，保持模板版本可追溯。</p>
 */
@Service
public class GrcMasterDataService {

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public GrcMasterDataService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 合同类型

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<ContractType> types(String keyword, String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT id, code, name, category, default_term_months, description, status,
                       sort_order FROM grc_contract_type WHERE tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY sort_order, code");
        return jdbc.query(sql.toString(), GrcRepository.TYPE_MAPPER, args.toArray()).stream()
                .map(this::toType)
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
    public ContractType createType(ContractTypeRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String code = GrcSupport.requireText(request.code(), "类型编码");
        String name = GrcSupport.requireText(request.name(), "类型名称");
        String category = GrcSupport.enumValue(request.category(), GrcSupport.TYPE_CATEGORIES,
                "类型分类", "OTHER");
        int termMonths = GrcSupport.intValue(request.defaultTermMonths(), 12, "默认期限（月）", 1, 120);
        String id = GrcSupport.id("ctyp");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO grc_contract_type (id, tenant_id, code, name, category,
                        default_term_months, description, status, sort_order, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id, tenantId, code, name, category, termMonths,
                    GrcSupport.trimToNull(request.description()),
                    GrcSupport.enumValue(request.status(), GrcSupport.TEMPLATE_STATUSES, "状态", "ACTIVE"),
                    GrcSupport.intValue(request.sortOrder(), 100, "排序", 0, 9999), now, now);
        } catch (DuplicateKeyException ex) {
            throw GrcSupport.conflict("合同类型编码已存在：" + code);
        }
        audit(tenantId, "GRC_TYPE_CREATE", id, "新增合同类型 " + code + " " + name);
        return toType(requireType(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为typeId 入参、请求体。
     *
     * @param typeId typeId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ContractType updateType(String typeId, ContractTypeRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractTypeRow row = requireType(tenantId, typeId);
        String code = request.code() == null || request.code().isBlank() ? row.code()
                : request.code().trim();
        String name = request.name() == null || request.name().isBlank() ? row.name()
                : request.name().trim();
        String category = request.category() == null || request.category().isBlank() ? row.category()
                : GrcSupport.enumValue(request.category(), GrcSupport.TYPE_CATEGORIES, "类型分类",
                row.category());
        int termMonths = request.defaultTermMonths() == null ? row.defaultTermMonths()
                : GrcSupport.intValue(request.defaultTermMonths(), row.defaultTermMonths(),
                "默认期限（月）", 1, 120);
        try {
            jdbc.update("""
                    UPDATE grc_contract_type SET code = ?, name = ?, category = ?,
                        default_term_months = ?, description = ?, status = ?, sort_order = ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """,
                    code, name, category, termMonths,
                    request.description() == null ? row.description()
                            : GrcSupport.trimToNull(request.description()),
                    request.status() == null || request.status().isBlank() ? row.status()
                            : GrcSupport.enumValue(request.status(), GrcSupport.TEMPLATE_STATUSES,
                            "状态", row.status()),
                    request.sortOrder() == null ? row.sortOrder()
                            : GrcSupport.intValue(request.sortOrder(), row.sortOrder(), "排序", 0, 9999),
                    Timestamp.from(Instant.now()), tenantId, typeId);
        } catch (DuplicateKeyException ex) {
            throw GrcSupport.conflict("合同类型编码已存在：" + code);
        }
        audit(tenantId, "GRC_TYPE_UPDATE", typeId, "修改合同类型 " + code);
        return toType(requireType(tenantId, typeId));
    }

    // ---------------------------------------------------------------- 条款库

    /**
     * 处理相关数据，入参依次为检索关键字、分类、状态。
     *
     * @param keyword 检索关键字
     *
     * @param category 分类
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Clause> clauses(String keyword, String category, String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT id, code, name, category, risk_level, content, status
                FROM grc_clause WHERE tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (category != null && !category.isBlank()) {
            sql.append(" AND category = ?");
            args.add(category.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY code");
        return jdbc.query(sql.toString(), GrcRepository.CLAUSE_MAPPER, args.toArray()).stream()
                .map(this::toClause)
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
    public Clause createClause(ClauseRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String code = GrcSupport.requireText(request.code(), "条款编码");
        String name = GrcSupport.requireText(request.name(), "条款名称");
        String id = GrcSupport.id("cla");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO grc_clause (id, tenant_id, code, name, category, risk_level, content,
                        status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id, tenantId, code, name,
                    GrcSupport.enumValue(request.category(), GrcSupport.CLAUSE_CATEGORIES,
                            "条款分类", "OTHER"),
                    GrcSupport.enumValue(request.riskLevel(), GrcSupport.RISK_LEVELS, "风险等级",
                            "MEDIUM"),
                    GrcSupport.requireText(request.content(), "条款内容"),
                    GrcSupport.enumValue(request.status(), GrcSupport.TEMPLATE_STATUSES, "状态",
                            "ACTIVE"), now, now);
        } catch (DuplicateKeyException ex) {
            throw GrcSupport.conflict("条款编码已存在：" + code);
        }
        audit(tenantId, "GRC_CLAUSE_CREATE", id, "新增条款 " + code + " " + name);
        return toClause(requireClause(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为clauseId 入参、请求体。
     *
     * @param clauseId clauseId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Clause updateClause(String clauseId, ClauseRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ClauseRow row = requireClause(tenantId, clauseId);
        String code = request.code() == null || request.code().isBlank() ? row.code()
                : request.code().trim();
        String name = request.name() == null || request.name().isBlank() ? row.name()
                : request.name().trim();
        try {
            jdbc.update("""
                    UPDATE grc_clause SET code = ?, name = ?, category = ?, risk_level = ?,
                        content = ?, status = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                    """,
                    code, name,
                    request.category() == null || request.category().isBlank() ? row.category()
                            : GrcSupport.enumValue(request.category(), GrcSupport.CLAUSE_CATEGORIES,
                            "条款分类", row.category()),
                    request.riskLevel() == null || request.riskLevel().isBlank() ? row.riskLevel()
                            : GrcSupport.enumValue(request.riskLevel(), GrcSupport.RISK_LEVELS,
                            "风险等级", row.riskLevel()),
                    request.content() == null || request.content().isBlank() ? row.content()
                            : request.content().trim(),
                    request.status() == null || request.status().isBlank() ? row.status()
                            : GrcSupport.enumValue(request.status(), GrcSupport.TEMPLATE_STATUSES,
                            "状态", row.status()),
                    Timestamp.from(Instant.now()), tenantId, clauseId);
        } catch (DuplicateKeyException ex) {
            throw GrcSupport.conflict("条款编码已存在：" + code);
        }
        audit(tenantId, "GRC_CLAUSE_UPDATE", clauseId, "修改条款 " + code);
        return toClause(requireClause(tenantId, clauseId));
    }

    // ---------------------------------------------------------------- 合同模板

    /**
     * 处理相关数据，入参依次为检索关键字、typeId 入参、状态。
     *
     * @param keyword 检索关键字
     *
     * @param typeId typeId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Template> templates(String keyword, String typeId, String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT id, code, name, type_id, type_code, type_name, version, status, content,
                       remark, created_at, updated_at FROM grc_contract_template WHERE tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (typeId != null && !typeId.isBlank()) {
            sql.append(" AND type_id = ?");
            args.add(typeId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY code");
        return jdbc.query(sql.toString(), GrcRepository.TEMPLATE_MAPPER, args.toArray()).stream()
                .map(row -> toTemplate(row, templateClauses(tenantId, row.id())))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为templateId 入参。
     *
     * @param templateId templateId 入参
     *
     * @return 相关数据
     */
    public Template template(String templateId) {
        String tenantId = GrcSupport.requireTenant();
        TemplateRow row = requireTemplate(tenantId, templateId);
        return toTemplate(row, templateClauses(tenantId, templateId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Template createTemplate(TemplateRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String code = GrcSupport.requireText(request.code(), "模板编码");
        String name = GrcSupport.requireText(request.name(), "模板名称");
        ContractTypeRow type = requireType(tenantId, request.typeId());
        String id = GrcSupport.id("tpl");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO grc_contract_template (id, tenant_id, code, name, type_id, type_code,
                        type_name, version, status, content, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id, tenantId, code, name, type.id(), type.code(), type.name(),
                    GrcSupport.trimToNull(request.version()) == null ? "V1.0"
                            : request.version().trim(),
                    GrcSupport.enumValue(request.status(), GrcSupport.TEMPLATE_STATUSES, "状态",
                            "ACTIVE"),
                    GrcSupport.trimToNull(request.content()), GrcSupport.trimToNull(request.remark()),
                    now, now);
        } catch (DuplicateKeyException ex) {
            throw GrcSupport.conflict("模板编码已存在：" + code);
        }
        replaceTemplateClauses(tenantId, id, request.clauseIds());
        audit(tenantId, "GRC_TEMPLATE_CREATE", id, "新增合同模板 " + code + " " + name);
        return template(id);
    }

    /**
     * 更新相关数据，入参依次为templateId 入参、请求体。
     *
     * @param templateId templateId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Template updateTemplate(String templateId, TemplateRequest request) {
        String tenantId = GrcSupport.requireTenant();
        TemplateRow row = requireTemplate(tenantId, templateId);
        ContractTypeRow type = request.typeId() == null || request.typeId().isBlank()
                ? null : requireType(tenantId, request.typeId());
        String code = request.code() == null || request.code().isBlank() ? row.code()
                : request.code().trim();
        try {
            jdbc.update("""
                    UPDATE grc_contract_template SET code = ?, name = ?, type_id = ?, type_code = ?,
                        type_name = ?, version = ?, status = ?, content = ?, remark = ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """,
                    code,
                    request.name() == null || request.name().isBlank() ? row.name()
                            : request.name().trim(),
                    type == null ? row.typeId() : type.id(),
                    type == null ? row.typeCode() : type.code(),
                    type == null ? row.typeName() : type.name(),
                    request.version() == null || request.version().isBlank() ? row.version()
                            : request.version().trim(),
                    request.status() == null || request.status().isBlank() ? row.status()
                            : GrcSupport.enumValue(request.status(), GrcSupport.TEMPLATE_STATUSES,
                            "状态", row.status()),
                    request.content() == null ? row.content()
                            : GrcSupport.trimToNull(request.content()),
                    request.remark() == null ? row.remark()
                            : GrcSupport.trimToNull(request.remark()),
                    Timestamp.from(Instant.now()), tenantId, templateId);
        } catch (DuplicateKeyException ex) {
            throw GrcSupport.conflict("模板编码已存在：" + code);
        }
        if (request.clauseIds() != null) {
            replaceTemplateClauses(tenantId, templateId, request.clauseIds());
        }
        audit(tenantId, "GRC_TEMPLATE_UPDATE", templateId, "修改合同模板 " + code);
        return template(templateId);
    }

    // ---------------------------------------------------------------- 相对方

    /**
     * 处理相关数据，入参依次为检索关键字、类型、状态。
     *
     * @param keyword 检索关键字
     *
     * @param type 类型
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Counterparty> counterparties(String keyword, String type, String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT c.id, c.code, c.name, c.type, c.credit_code, c.contact, c.phone, c.email,
                       c.address, c.status, c.remark,
                       (SELECT COUNT(*) FROM grc_contract k
                         WHERE k.tenant_id = c.tenant_id AND k.counterparty_id = c.id)
                           AS contract_count
                FROM grc_counterparty c WHERE c.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(c.code) LIKE ? OR LOWER(c.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (type != null && !type.isBlank()) {
            sql.append(" AND c.type = ?");
            args.add(type.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND c.status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY c.code");
        return jdbc.query(sql.toString(), GrcRepository.COUNTERPARTY_MAPPER, args.toArray()).stream()
                .map(this::toCounterparty)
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
    public Counterparty createCounterparty(CounterpartyRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String code = GrcSupport.requireText(request.code(), "相对方编码");
        String name = GrcSupport.requireText(request.name(), "相对方名称");
        String type = GrcSupport.enumValue(request.type(), GrcSupport.COUNTERPARTY_TYPES,
                "相对方类型", null);
        String id = GrcSupport.id("cp");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO grc_counterparty (id, tenant_id, code, name, type, credit_code,
                        contact, phone, email, address, status, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id, tenantId, code, name, type, GrcSupport.trimToNull(request.creditCode()),
                    GrcSupport.trimToNull(request.contact()), GrcSupport.trimToNull(request.phone()),
                    GrcSupport.trimToNull(request.email()), GrcSupport.trimToNull(request.address()),
                    GrcSupport.enumValue(request.status(), GrcSupport.TEMPLATE_STATUSES, "状态",
                            "ACTIVE"),
                    GrcSupport.trimToNull(request.remark()), now, now);
        } catch (DuplicateKeyException ex) {
            throw GrcSupport.conflict("相对方编码已存在：" + code);
        }
        audit(tenantId, "GRC_COUNTERPARTY_CREATE", id, "新增相对方 " + code + " " + name);
        return toCounterparty(requireCounterparty(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为counterpartyId 入参、请求体。
     *
     * @param counterpartyId counterpartyId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Counterparty updateCounterparty(String counterpartyId, CounterpartyRequest request) {
        String tenantId = GrcSupport.requireTenant();
        CounterpartyRow row = requireCounterparty(tenantId, counterpartyId);
        String code = request.code() == null || request.code().isBlank() ? row.code()
                : request.code().trim();
        try {
            jdbc.update("""
                    UPDATE grc_counterparty SET code = ?, name = ?, type = ?, credit_code = ?,
                        contact = ?, phone = ?, email = ?, address = ?, status = ?, remark = ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """,
                    code,
                    request.name() == null || request.name().isBlank() ? row.name()
                            : request.name().trim(),
                    request.type() == null || request.type().isBlank() ? row.type()
                            : GrcSupport.enumValue(request.type(), GrcSupport.COUNTERPARTY_TYPES,
                            "相对方类型", row.type()),
                    request.creditCode() == null ? row.creditCode()
                            : GrcSupport.trimToNull(request.creditCode()),
                    request.contact() == null ? row.contact()
                            : GrcSupport.trimToNull(request.contact()),
                    request.phone() == null ? row.phone() : GrcSupport.trimToNull(request.phone()),
                    request.email() == null ? row.email() : GrcSupport.trimToNull(request.email()),
                    request.address() == null ? row.address()
                            : GrcSupport.trimToNull(request.address()),
                    request.status() == null || request.status().isBlank() ? row.status()
                            : GrcSupport.enumValue(request.status(), GrcSupport.TEMPLATE_STATUSES,
                            "状态", row.status()),
                    request.remark() == null ? row.remark()
                            : GrcSupport.trimToNull(request.remark()),
                    Timestamp.from(Instant.now()), tenantId, counterpartyId);
        } catch (DuplicateKeyException ex) {
            throw GrcSupport.conflict("相对方编码已存在：" + code);
        }
        audit(tenantId, "GRC_COUNTERPARTY_UPDATE", counterpartyId, "修改相对方 " + code);
        return toCounterparty(requireCounterparty(tenantId, counterpartyId));
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    public MetaOptions metaOptions() {
        return new MetaOptions(types(null, "ACTIVE"), counterparties(null, null, "ACTIVE"),
                List.of(new Option("DRAFT", "起草中"), new Option("PENDING_APPROVAL", "审批中"),
                        new Option("APPROVED", "审批通过"), new Option("SIGNED", "已签署"),
                        new Option("PERFORMING", "履约中"), new Option("RENEWED", "已续签"),
                        new Option("TERMINATED", "已终止"), new Option("ARCHIVED", "已归档")),
                List.of(new Option("SALES", "销售类"), new Option("PURCHASE", "采购类"),
                        new Option("SERVICE", "服务类"), new Option("LEASE", "租赁类"),
                        new Option("OTHER", "其他")),
                List.of(new Option("CUSTOMER", "客户"), new Option("SUPPLIER", "供应商"),
                        new Option("OTHER", "其他")),
                List.of(new Option("CHANGE", "变更"), new Option("SUPPLEMENT", "补充协议")),
                List.of(new Option("INTERNAL", "内部电子签署"), new Option("SCAN", "线下扫描件")),
                List.of(new Option("PENDING", "待完成"), new Option("DONE", "已完成"),
                        new Option("OVERDUE", "已逾期")),
                List.of(new Option("EXPIRY", "到期提醒"), new Option("RENEWAL", "续签提醒"),
                        new Option("MILESTONE", "里程碑提醒")),
                List.of(new Option("PENDING", "待处理"), new Option("READ", "已读"),
                        new Option("DISMISSED", "已忽略")),
                List.of(new Option("LOW", "低风险"), new Option("MEDIUM", "中风险"),
                        new Option("HIGH", "高风险")),
                List.of("CNY", "USD", "EUR", "HKD"));
    }

    // ---------------------------------------------------------------- 内部

    ContractTypeRow requireType(String tenantId, String typeId) {
        String id = GrcSupport.trimToNull(typeId);
        if (id == null) {
            throw ApiException.badRequest("合同类型不能为空");
        }
        // 兼容合同类型 ID、类型编码（CTR-SALES）与分类（SALES），便于前端沿用类型下拉值。
        return jdbc.query("""
                        SELECT id, code, name, category, default_term_months, description, status,
                               sort_order FROM grc_contract_type
                        WHERE tenant_id = ? AND (id = ? OR UPPER(code) = UPPER(?) OR UPPER(category) = UPPER(?))
                        ORDER BY CASE WHEN id = ? THEN 0 ELSE 1 END
                        LIMIT 1
                        """, GrcRepository.TYPE_MAPPER, tenantId, id, id, id, id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("合同类型不存在：" + typeId));
    }

    CounterpartyRow requireCounterparty(String tenantId, String counterpartyId) {
        String id = GrcSupport.trimToNull(counterpartyId);
        if (id == null) {
            throw ApiException.badRequest("相对方不能为空");
        }
        return jdbc.query("""
                        SELECT c.id, c.code, c.name, c.type, c.credit_code, c.contact, c.phone,
                               c.email, c.address, c.status, c.remark,
                               (SELECT COUNT(*) FROM grc_contract k
                                 WHERE k.tenant_id = c.tenant_id AND k.counterparty_id = c.id)
                                   AS contract_count
                        FROM grc_counterparty c WHERE c.tenant_id = ? AND c.id = ?
                        """, GrcRepository.COUNTERPARTY_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("相对方不存在：" + counterpartyId));
    }

    private ClauseRow requireClause(String tenantId, String clauseId) {
        return jdbc.query("""
                        SELECT id, code, name, category, risk_level, content, status
                        FROM grc_clause WHERE tenant_id = ? AND id = ?
                        """, GrcRepository.CLAUSE_MAPPER, tenantId, clauseId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("条款不存在：" + clauseId));
    }

    private TemplateRow requireTemplate(String tenantId, String templateId) {
        return jdbc.query("""
                        SELECT id, code, name, type_id, type_code, type_name, version, status,
                               content, remark, created_at, updated_at
                        FROM grc_contract_template WHERE tenant_id = ? AND id = ?
                        """, GrcRepository.TEMPLATE_MAPPER, tenantId, templateId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("合同模板不存在：" + templateId));
    }

    private List<Clause> templateClauses(String tenantId, String templateId) {
        return jdbc.query("""
                        SELECT c.id, c.code, c.name, c.category, c.risk_level, c.content, c.status
                        FROM grc_template_clause tc
                        JOIN grc_clause c ON c.tenant_id = tc.tenant_id AND c.id = tc.clause_id
                        WHERE tc.tenant_id = ? AND tc.template_id = ?
                        ORDER BY tc.sort_order, c.code
                        """, GrcRepository.CLAUSE_MAPPER, tenantId, templateId).stream()
                .map(this::toClause)
                .toList();
    }

    private void replaceTemplateClauses(String tenantId, String templateId, List<String> clauseIds) {
        jdbc.update("DELETE FROM grc_template_clause WHERE tenant_id = ? AND template_id = ?",
                tenantId, templateId);
        if (clauseIds == null) {
            return;
        }
        int order = 10;
        Timestamp now = Timestamp.from(Instant.now());
        for (String clauseId : clauseIds) {
            ClauseRow clause = requireClause(tenantId, clauseId);
            jdbc.update("""
                    INSERT INTO grc_template_clause (id, tenant_id, template_id, clause_id,
                        sort_order, created_at) VALUES (?, ?, ?, ?, ?, ?)
                    """, GrcSupport.id("tpc"), tenantId, templateId, clause.id(), order, now);
            order += 10;
        }
    }

    private ContractType toType(ContractTypeRow row) {
        return new ContractType(row.id(), row.code(), row.name(), row.category(),
                GrcSupport.typeCategoryLabel(row.category()), row.defaultTermMonths(),
                row.description(), row.status(), row.sortOrder());
    }

    private Clause toClause(ClauseRow row) {
        return new Clause(row.id(), row.code(), row.name(), row.category(), row.riskLevel(),
                GrcSupport.riskLevelLabel(row.riskLevel()), row.content(), row.status());
    }

    private Template toTemplate(TemplateRow row, List<Clause> clauses) {
        return new Template(row.id(), row.code(), row.name(), row.typeId(), row.typeCode(),
                row.typeName(), row.version(), row.status(), row.content(), row.remark(), clauses,
                GrcSupport.iso(row.createdAt()), GrcSupport.iso(row.updatedAt()));
    }

    private Counterparty toCounterparty(CounterpartyRow row) {
        return new Counterparty(row.id(), row.code(), row.name(), row.type(),
                GrcSupport.counterpartyTypeLabel(row.type()), row.creditCode(), row.contact(),
                row.phone(), row.email(), row.address(), row.status(), row.remark(),
                row.contractCount());
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "grc_master_data",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
