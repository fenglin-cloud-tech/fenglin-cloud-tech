package com.fenglin.cloud.crm.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.dao.CrmRepository;
import com.fenglin.cloud.crm.dao.CrmRepository.AccountRow;
import com.fenglin.cloud.crm.dao.CrmRepository.ActivityRow;
import com.fenglin.cloud.crm.dao.CrmRepository.ContactRow;
import com.fenglin.cloud.crm.dto.CrmDtos.Account;
import com.fenglin.cloud.crm.dto.CrmDtos.AccountPage;
import com.fenglin.cloud.crm.dto.CrmDtos.AccountRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Activity;
import com.fenglin.cloud.crm.dto.CrmDtos.ActivityRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Contact;
import com.fenglin.cloud.crm.dto.CrmDtos.ContactRequest;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 客户主数据：客户档案（行业/规模/区域/等级/负责人/上级集团/标签/地址/银行）、联系人、
 * 活动时间线。客户建档发布 {@code fl.crm.account.created.v1}。
 *
 * <p>客户编码在租户内唯一；上级集团只允许引用本租户客户；负责人缺省取当前操作人。
 * 跨域的应收发票与订单仅以只读快照形式在 360 视图展示，本服务不写来源域。</p>
 */
@Service
public class CrmAccountService {

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmAccountService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                             AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 客户

    public AccountPage accounts(String keyword, String level, String status, String industry,
                                String page, String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ? OR LOWER(short_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (level != null && !level.isBlank()) {
            where.append(" AND level = ?");
            args.add(level.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (industry != null && !industry.isBlank()) {
            where.append(" AND industry = ?");
            args.add(industry.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_account" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Account> items = jdbc.query("SELECT id, tenant_id, code, name, short_name, industry, company_scale, "
                + "region, level, status, owner_id, owner_name, parent_account_id, parent_account_name, tags, phone, "
                + "website, tax_no, province, city, address, bank_name, bank_account, bank_branch, source, remark, "
                + "created_by, created_at, updated_at FROM crm_account" + where
                        + " ORDER BY code LIMIT ? OFFSET ?", CrmRepository.ACCOUNT_MAPPER,
                pageArgs.toArray()).stream().map(this::toAccount).toList();
        return new AccountPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Account create(AccountRequest request) {
        String tenantId = CrmSupport.requireTenant();
        String name = CrmSupport.requireText(request.name(), "客户名称");
        String level = CrmSupport.enumValue(request.level(), CrmSupport.ACCOUNT_LEVELS, "客户等级",
                "B");
        String scale = CrmSupport.optionalEnumValue(request.scale(), CrmSupport.ACCOUNT_SCALES,
                "企业规模");
        String status = CrmSupport.enumValue(request.status(), CrmSupport.ACCOUNT_STATUSES,
                "客户状态", "ACTIVE");
        AccountRow parent = resolveParent(tenantId, request.parentAccountId(), null);
        String requestedCode = CrmSupport.trimToNull(request.code());
        String code = requestedCode == null ? nextAccountCode(tenantId) : requestedCode;
        String id = CrmSupport.id("acc");
        String ownerId = defaultIfBlank(request.ownerId(), CrmSupport.operatorId());
        String ownerName = defaultIfBlank(request.ownerName(), CrmSupport.operatorName());
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_account (id, tenant_id, code, name, short_name, industry,
                        company_scale, region, level, status, owner_id, owner_name,
                        parent_account_id, parent_account_name, tags, phone, website, tax_no,
                        province, city, address, bank_name, bank_account, bank_branch, source,
                        remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        ?, ?, ?, ?, ?)
                    """, id, tenantId, code, name, CrmSupport.trimToNull(request.shortName()),
                    CrmSupport.trimToNull(request.industry()), scale,
                    CrmSupport.trimToNull(request.region()), level, status, ownerId, ownerName,
                    parent == null ? null : parent.id(),
                    parent == null ? null : parent.name(),
                    CrmSupport.joinTags(request.tags()), CrmSupport.trimToNull(request.phone()),
                    CrmSupport.trimToNull(request.website()), CrmSupport.trimToNull(request.taxNo()),
                    CrmSupport.trimToNull(request.province()), CrmSupport.trimToNull(request.city()),
                    CrmSupport.trimToNull(request.address()),
                    CrmSupport.trimToNull(request.bankName()),
                    CrmSupport.trimToNull(request.bankAccount()),
                    CrmSupport.trimToNull(request.bankBranch()),
                    CrmSupport.trimToNull(request.source()), CrmSupport.trimToNull(request.remark()),
                    CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("客户编码已存在：" + code);
        }
        audit(tenantId, "CRM_ACCOUNT_CREATE", id, "新增客户 " + code + " " + name);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("accountId", id);
        payload.put("accountCode", code);
        payload.put("accountName", name);
        payload.put("tenantId", tenantId);
        payload.put("level", level);
        payload.put("ownerName", ownerName);
        payload.put("createdBy", CrmSupport.operatorId());
        payload.put("createdAt", CrmSupport.iso(now));
        eventPublisher.publish(CrmTopics.ACCOUNT_CREATED, CrmTopics.ACCOUNT_CREATED, payload);
        publishChanged(tenantId, requireAccount(tenantId, id));
        return toAccount(requireAccount(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为账号、请求体。
     *
     * @param accountId 账号
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Account update(String accountId, AccountRequest request) {
        String tenantId = CrmSupport.requireTenant();
        AccountRow row = requireAccount(tenantId, accountId);
        AccountRow parent = request.parentAccountId() == null ? null
                : resolveParent(tenantId, request.parentAccountId(), accountId);
        jdbc.update("""
                UPDATE crm_account SET name = ?, short_name = ?, industry = ?, company_scale = ?,
                    region = ?, level = ?, status = ?, owner_id = ?, owner_name = ?,
                    parent_account_id = ?, parent_account_name = ?, tags = ?, phone = ?,
                    website = ?, tax_no = ?, province = ?, city = ?, address = ?, bank_name = ?,
                    bank_account = ?, bank_branch = ?, source = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.shortName() == null ? row.shortName()
                        : CrmSupport.trimToNull(request.shortName()),
                request.industry() == null ? row.industry()
                        : CrmSupport.trimToNull(request.industry()),
                request.scale() == null ? row.scale()
                        : CrmSupport.enumValue(request.scale(), CrmSupport.ACCOUNT_SCALES,
                        "企业规模", row.scale()),
                request.region() == null ? row.region()
                        : CrmSupport.trimToNull(request.region()),
                request.level() == null ? row.level()
                        : CrmSupport.enumValue(request.level(), CrmSupport.ACCOUNT_LEVELS,
                        "客户等级", row.level()),
                request.status() == null ? row.status()
                        : CrmSupport.enumValue(request.status(), CrmSupport.ACCOUNT_STATUSES,
                        "客户状态", row.status()),
                request.ownerId() == null ? row.ownerId()
                        : CrmSupport.trimToNull(request.ownerId()),
                request.ownerName() == null ? row.ownerName()
                        : CrmSupport.trimToNull(request.ownerName()),
                request.parentAccountId() == null ? row.parentAccountId()
                        : (parent == null ? null : parent.id()),
                request.parentAccountId() == null ? row.parentAccountName()
                        : (parent == null ? null : parent.name()),
                request.tags() == null ? row.tags() : CrmSupport.joinTags(request.tags()),
                request.phone() == null ? row.phone() : CrmSupport.trimToNull(request.phone()),
                request.website() == null ? row.website() : CrmSupport.trimToNull(request.website()),
                request.taxNo() == null ? row.taxNo() : CrmSupport.trimToNull(request.taxNo()),
                request.province() == null ? row.province()
                        : CrmSupport.trimToNull(request.province()),
                request.city() == null ? row.city() : CrmSupport.trimToNull(request.city()),
                request.address() == null ? row.address()
                        : CrmSupport.trimToNull(request.address()),
                request.bankName() == null ? row.bankName()
                        : CrmSupport.trimToNull(request.bankName()),
                request.bankAccount() == null ? row.bankAccount()
                        : CrmSupport.trimToNull(request.bankAccount()),
                request.bankBranch() == null ? row.bankBranch()
                        : CrmSupport.trimToNull(request.bankBranch()),
                request.source() == null ? row.source()
                        : CrmSupport.trimToNull(request.source()),
                request.remark() == null ? row.remark() : CrmSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, accountId);
        audit(tenantId, "CRM_ACCOUNT_UPDATE", accountId, "修改客户 " + row.code());
        AccountRow updated = requireAccount(tenantId, accountId);
        publishChanged(tenantId, updated);
        return toAccount(updated);
    }

    /**
     * 处理明细，入参依次为账号。
     *
     * @param accountId 账号
     *
     * @return 明细
     */
    public Account detail(String accountId) {
        String tenantId = CrmSupport.requireTenant();
        return toAccount(requireAccount(tenantId, accountId));
    }

    // ---------------------------------------------------------------- 联系人

    /**
     * 处理相关数据，入参依次为账号。
     *
     * @param accountId 账号
     *
     * @return 相关数据
     */
    public List<Contact> contacts(String accountId) {
        String tenantId = CrmSupport.requireTenant();
        requireAccount(tenantId, accountId);
        return jdbc.query("""
                        SELECT id, tenant_id, account_id, name, title, department, phone, mobile, email, wechat,
                               primary_flag, status, remark, created_at,
                               updated_at FROM crm_contact WHERE tenant_id = ? AND account_id = ?
                        ORDER BY primary_flag DESC, created_at
                        """, CrmRepository.CONTACT_MAPPER, tenantId, accountId).stream()
                .map(this::toContact).toList();
    }

    /**
     * 创建相关数据，入参依次为账号、请求体。
     *
     * @param accountId 账号
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contact createContact(String accountId, ContactRequest request) {
        String tenantId = CrmSupport.requireTenant();
        requireAccount(tenantId, accountId);
        String name = CrmSupport.requireText(request.name(), "联系人姓名");
        String status = CrmSupport.enumValue(request.status(), CrmSupport.CONTACT_STATUSES,
                "联系人状态", "ACTIVE");
        boolean primary = Boolean.TRUE.equals(request.primary());
        String id = CrmSupport.id("con");
        Timestamp now = Timestamp.from(Instant.now());
        if (primary) {
            jdbc.update("UPDATE crm_contact SET primary_flag = FALSE, updated_at = ?"
                    + " WHERE tenant_id = ? AND account_id = ?", now, tenantId, accountId);
        }
        jdbc.update("""
                INSERT INTO crm_contact (id, tenant_id, account_id, name, title, department, phone,
                    mobile, email, wechat, primary_flag, status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, accountId, name, CrmSupport.trimToNull(request.title()),
                CrmSupport.trimToNull(request.department()), CrmSupport.trimToNull(request.phone()),
                CrmSupport.trimToNull(request.mobile()), CrmSupport.trimToNull(request.email()),
                CrmSupport.trimToNull(request.wechat()), primary, status,
                CrmSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "CRM_CONTACT_CREATE", id, "新增联系人 " + name + "（客户 " + accountId + "）");
        return requireContact(tenantId, accountId, id);
    }

    /**
     * 更新相关数据，入参依次为账号、contactId 入参、请求体。
     *
     * @param accountId 账号
     *
     * @param contactId contactId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contact updateContact(String accountId, String contactId, ContactRequest request) {
        String tenantId = CrmSupport.requireTenant();
        requireAccount(tenantId, accountId);
        ContactRow row = requireContactRow(tenantId, accountId, contactId);
        boolean primary = request.primary() == null ? row.primary() : request.primary();
        Timestamp now = Timestamp.from(Instant.now());
        if (primary && !row.primary()) {
            jdbc.update("UPDATE crm_contact SET primary_flag = FALSE, updated_at = ?"
                    + " WHERE tenant_id = ? AND account_id = ?", now, tenantId, accountId);
        }
        jdbc.update("""
                UPDATE crm_contact SET name = ?, title = ?, department = ?, phone = ?, mobile = ?,
                    email = ?, wechat = ?, primary_flag = ?, status = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND account_id = ? AND id = ?
                """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.title() == null ? row.title() : CrmSupport.trimToNull(request.title()),
                request.department() == null ? row.department()
                        : CrmSupport.trimToNull(request.department()),
                request.phone() == null ? row.phone() : CrmSupport.trimToNull(request.phone()),
                request.mobile() == null ? row.mobile() : CrmSupport.trimToNull(request.mobile()),
                request.email() == null ? row.email() : CrmSupport.trimToNull(request.email()),
                request.wechat() == null ? row.wechat() : CrmSupport.trimToNull(request.wechat()),
                primary,
                request.status() == null ? row.status()
                        : CrmSupport.enumValue(request.status(), CrmSupport.CONTACT_STATUSES,
                        "联系人状态", row.status()),
                request.remark() == null ? row.remark() : CrmSupport.trimToNull(request.remark()),
                now, tenantId, accountId, contactId);
        audit(tenantId, "CRM_CONTACT_UPDATE", contactId, "修改联系人 " + row.name());
        return requireContact(tenantId, accountId, contactId);
    }

    // ---------------------------------------------------------------- 活动时间线

    /**
     * 处理相关数据，入参依次为账号、limit 入参。
     *
     * @param accountId 账号
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<Activity> activities(String accountId, String limit) {
        String tenantId = CrmSupport.requireTenant();
        requireAccount(tenantId, accountId);
        int size = CrmSupport.intValue(parseInt(limit, 20), 20, "limit", 1, 100);
        return jdbc.query("""
                        SELECT a.id, a.account_id, a.contact_id, c.name AS contact_name,
                               a.opportunity_id, a.type, a.subject, a.content, a.occurred_at,
                               a.operator, a.created_at
                        FROM crm_activity a
                        LEFT JOIN crm_contact c ON c.tenant_id = a.tenant_id AND c.id = a.contact_id
                        WHERE a.tenant_id = ? AND a.account_id = ?
                        ORDER BY a.occurred_at DESC LIMIT ?
                        """, CrmRepository.ACTIVITY_MAPPER, tenantId, accountId, size).stream()
                .map(this::toActivity).toList();
    }

    /**
     * 创建相关数据，入参依次为账号、请求体。
     *
     * @param accountId 账号
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Activity createActivity(String accountId, ActivityRequest request) {
        String tenantId = CrmSupport.requireTenant();
        requireAccount(tenantId, accountId);
        String type = CrmSupport.enumValue(request.type(), CrmSupport.ACTIVITY_TYPES, "活动类型",
                "NOTE");
        String subject = CrmSupport.requireText(request.subject(), "活动主题");
        String contactId = CrmSupport.trimToNull(request.contactId());
        if (contactId != null) {
            requireContactRow(tenantId, accountId, contactId);
        }
        String opportunityId = CrmSupport.trimToNull(request.opportunityId());
        if (opportunityId != null) {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM crm_opportunity"
                            + " WHERE tenant_id = ? AND id = ? AND account_id = ?", Integer.class,
                    tenantId, opportunityId, accountId);
            if (count == null || count == 0) {
                throw ApiException.notFound("商机不存在或不属于该客户：" + opportunityId);
            }
        }
        String id = CrmSupport.id("act");
        Instant occurredAt = CrmSupport.instant(request.occurredAt(), "发生时间", Instant.now());
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO crm_activity (id, tenant_id, account_id, contact_id, opportunity_id,
                    type, subject, content, occurred_at, operator, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, accountId, contactId, opportunityId, type, subject,
                CrmSupport.trimToNull(request.content()), Timestamp.from(occurredAt),
                CrmSupport.operatorName(), now);
        audit(tenantId, "CRM_ACTIVITY_CREATE", id, "新增客户活动 " + subject);
        return jdbc.query("""
                        SELECT a.id, a.account_id, a.contact_id, c.name AS contact_name,
                               a.opportunity_id, a.type, a.subject, a.content, a.occurred_at,
                               a.operator, a.created_at
                        FROM crm_activity a
                        LEFT JOIN crm_contact c ON c.tenant_id = a.tenant_id AND c.id = a.contact_id
                        WHERE a.tenant_id = ? AND a.id = ?
                        """, CrmRepository.ACTIVITY_MAPPER, tenantId, id).stream().findFirst()
                .map(this::toActivity)
                .orElseThrow(() -> ApiException.notFound("活动不存在：" + id));
    }

    // ---------------------------------------------------------------- 内部方法

    /** 客户主数据变更事件：FIN/SCM 按 code + external_ref 对齐，不做名称匹配。 */
    private void publishChanged(String tenantId, AccountRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("accountId", row.id());
        payload.put("accountCode", row.code());
        payload.put("accountName", row.name());
        payload.put("tenantId", tenantId);
        payload.put("level", row.level());
        payload.put("status", row.status());
        payload.put("taxNo", row.taxNo());
        payload.put("ownerId", row.ownerId());
        payload.put("ownerName", row.ownerName());
        payload.put("changedAt", CrmSupport.iso(Instant.now()));
        eventPublisher.publish(CrmTopics.ACCOUNT_CHANGED, CrmTopics.ACCOUNT_CHANGED, payload);
    }

    AccountRow requireAccount(String tenantId, String accountId) {
        return jdbc.query("SELECT id, tenant_id, code, name, short_name, industry, company_scale, region, level, "
                + "status, owner_id, owner_name, parent_account_id, parent_account_name, tags, phone, website, "
                + "tax_no, province, city, address, bank_name, bank_account, bank_branch, source, remark, "
                + "created_by, created_at, updated_at FROM crm_account WHERE tenant_id = ? AND id = ?",
                        CrmRepository.ACCOUNT_MAPPER, tenantId, accountId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("客户不存在：" + accountId));
    }

    private ContactRow requireContactRow(String tenantId, String accountId, String contactId) {
        return jdbc.query("""
                        SELECT id, tenant_id, account_id, name, title, department, phone, mobile, email, wechat,
                               primary_flag, status, remark, created_at, updated_at FROM crm_contact
                        WHERE tenant_id = ? AND account_id = ? AND id = ?
                        """, CrmRepository.CONTACT_MAPPER, tenantId, accountId, contactId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("联系人不存在：" + contactId));
    }

    private Contact requireContact(String tenantId, String accountId, String contactId) {
        return toContact(requireContactRow(tenantId, accountId, contactId));
    }

    private AccountRow resolveParent(String tenantId, String parentAccountId, String selfId) {
        String trimmed = CrmSupport.trimToNull(parentAccountId);
        if (trimmed == null) {
            return null;
        }
        if (trimmed.equals(selfId)) {
            throw ApiException.badRequest("上级集团不能是客户自身");
        }
        return requireAccount(tenantId, trimmed);
    }

    private String nextAccountCode(String tenantId) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_account WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "ACC-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsAccountCode(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "ACC-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsAccountCode(String tenantId, String code) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM crm_account WHERE tenant_id = ? AND code = ?",
                Integer.class, tenantId, code);
        return count != null && count > 0;
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("ACTIVE", 0);
        counts.put("INACTIVE", 0);
        jdbc.query("SELECT status, COUNT(*) total FROM crm_account WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    Account toAccount(AccountRow row) {
        return new Account(row.id(), row.code(), row.name(), row.shortName(), row.industry(),
                row.scale(), CrmSupport.accountScaleLabel(row.scale()), row.region(), row.level(),
                CrmSupport.accountLevelLabel(row.level()), row.status(),
                CrmSupport.accountStatusLabel(row.status()), row.ownerId(), row.ownerName(),
                row.parentAccountId(), row.parentAccountName(), CrmSupport.splitTags(row.tags()),
                row.phone(), row.website(), row.taxNo(), row.province(), row.city(), row.address(),
                row.bankName(), row.bankAccount(), row.bankBranch(), row.source(), row.remark(),
                row.createdBy(), CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private Contact toContact(ContactRow row) {
        return new Contact(row.id(), row.accountId(), row.name(), row.title(), row.department(),
                row.phone(), row.mobile(), row.email(), row.wechat(), row.primary(), row.status(),
                row.remark(), CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private Activity toActivity(ActivityRow row) {
        return new Activity(row.id(), row.accountId(), row.contactId(), row.contactName(),
                row.opportunityId(), row.type(), CrmSupport.activityTypeLabel(row.type()),
                row.subject(), row.content(), CrmSupport.iso(row.occurredAt()), row.operator(),
                CrmSupport.iso(row.createdAt()));
    }

    private static Integer parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("limit 必须为整数：" + value);
        }
    }

    private static String defaultIfBlank(String value, String fallback) {
        String trimmed = CrmSupport.trimToNull(value);
        return trimmed == null ? fallback : trimmed;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_account", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
