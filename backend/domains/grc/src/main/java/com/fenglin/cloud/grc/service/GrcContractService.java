package com.fenglin.cloud.grc.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.grc.dao.GrcRepository;
import com.fenglin.cloud.grc.dao.GrcRepository.ApprovalRow;
import com.fenglin.cloud.grc.dao.GrcRepository.ChangeRow;
import com.fenglin.cloud.grc.dao.GrcRepository.ContractRow;
import com.fenglin.cloud.grc.dao.GrcRepository.ContractTypeRow;
import com.fenglin.cloud.grc.dao.GrcRepository.CounterpartyRow;
import com.fenglin.cloud.grc.dao.GrcRepository.RenewalRow;
import com.fenglin.cloud.grc.dao.GrcRepository.SignatureRow;
import com.fenglin.cloud.grc.dto.GrcDtos;
import com.fenglin.cloud.grc.dto.GrcDtos.ApprovalRecord;
import com.fenglin.cloud.grc.dto.GrcDtos.ApprovalRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.ArchiveRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.ChangeRecord;
import com.fenglin.cloud.grc.dto.GrcDtos.ChangeRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.Contract;
import com.fenglin.cloud.grc.dto.GrcDtos.ContractDetail;
import com.fenglin.cloud.grc.dto.GrcDtos.ContractPage;
import com.fenglin.cloud.grc.dto.GrcDtos.CreateContractRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.GrcOverview;
import com.fenglin.cloud.grc.dto.GrcDtos.OverviewActivity;
import com.fenglin.cloud.grc.dto.GrcDtos.OverviewStatus;
import com.fenglin.cloud.grc.dto.GrcDtos.OverviewTotals;
import com.fenglin.cloud.grc.dto.GrcDtos.OverviewType;
import com.fenglin.cloud.grc.dto.GrcDtos.RenewRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.RenewalRecord;
import com.fenglin.cloud.grc.dto.GrcDtos.SignRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.SignatureRecord;
import com.fenglin.cloud.grc.dto.GrcDtos.SubmitRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.TerminateRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.TimelineItem;
import com.fenglin.cloud.grc.dto.GrcDtos.UpdateContractRequest;
import com.fenglin.cloud.grc.event.GrcTopics;

/**
 * 合同主档与全生命周期：起草 → 提交审批 → 审批 → 签署 → 履约 → 变更/补充 →
 * 续签/终止 → 归档。状态机不允许非法跳转，关键节点写入审批/签署/变更/续签留痕并发布领域事件。
 */
@Service
public class GrcContractService {

    private static final String CONTRACT_COLUMNS = """
            id, contract_no, name, type_id, type_code, type_name, counterparty_id,
            counterparty_name, counterparty_type, amount, currency, start_date, end_date, owner_id,
            owner_name, department_id, department_name, status, previous_contract_id, signed_at,
            terminated_at, archived_at, remark, created_at, updated_at
            """;

    private static final Set<String> APPROVAL_DECISIONS = Set.of("APPROVE", "REJECT");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final GrcMasterDataService masterDataService;
    private final GrcMilestoneService milestoneService;
    private final GrcReminderService reminderService;

    public GrcContractService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                              AuditClient auditClient, GrcMasterDataService masterDataService,
                              GrcMilestoneService milestoneService,
                              GrcReminderService reminderService) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.masterDataService = masterDataService;
        this.milestoneService = milestoneService;
        this.reminderService = reminderService;
    }

    // ---------------------------------------------------------------- 查询

    public ContractPage contracts(String keyword, String typeId, String counterpartyId,
                                  String status, String ownerId, String departmentId,
                                  String expiringInDays, String page, String size) {
        String tenantId = GrcSupport.requireTenant();
        int currentPage = GrcSupport.page(page);
        int pageSize = GrcSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(contract_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(counterparty_name) LIKE ? OR LOWER(owner_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (typeId != null && !typeId.isBlank()) {
            where.append(" AND type_id = ?");
            args.add(typeId.trim());
        }
        if (counterpartyId != null && !counterpartyId.isBlank()) {
            where.append(" AND counterparty_id = ?");
            args.add(counterpartyId.trim());
        }
        if (status != null && !status.isBlank()) {
            String normalized = status.trim().toUpperCase();
            if ("ACTIVE".equals(normalized)) {
                where.append(" AND status IN ('SIGNED', 'PERFORMING')");
            } else if ("EXPIRED".equals(normalized)) {
                where.append(" AND status IN ('SIGNED', 'PERFORMING') AND end_date < ?");
                args.add(LocalDate.now());
            } else {
                where.append(" AND status = ?");
                args.add(normalized);
            }
        }
        if (ownerId != null && !ownerId.isBlank()) {
            where.append(" AND owner_id = ?");
            args.add(ownerId.trim());
        }
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND department_id = ?");
            args.add(departmentId.trim());
        }
        if (expiringInDays != null && !expiringInDays.isBlank()) {
            int days = GrcSupport.withinDays(expiringInDays);
            where.append(" AND status IN ('SIGNED', 'PERFORMING') AND end_date BETWEEN ? AND ?");
            args.add(LocalDate.now());
            args.add(LocalDate.now().plusDays(days));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM grc_contract" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Contract> items = jdbc.query("SELECT " + CONTRACT_COLUMNS + " FROM grc_contract"
                                + where + " ORDER BY contract_no LIMIT ? OFFSET ?",
                        GrcRepository.CONTRACT_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toContract(row, tenantId))
                .toList();
        return new ContractPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 明细
     */
    public ContractDetail detail(String contractId) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        Contract contract = toContract(row, tenantId);
        List<ApprovalRecord> approvals = approvals(tenantId, contractId);
        List<SignatureRecord> signatures = signatures(tenantId, contractId);
        List<ChangeRecord> changes = changes(tenantId, contractId);
        List<RenewalRecord> renewals = renewals(tenantId, contractId);
        List<GrcDtos.Milestone> milestones = milestoneService.milestones(contractId);
        List<GrcDtos.Reminder> reminders = reminderService.reminders(null, null, contractId, null);
        return new ContractDetail(contract, approvals, signatures, changes, renewals, milestones,
                reminders, timeline(contract, approvals, signatures, changes, renewals));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public GrcOverview overview() {
        String tenantId = GrcSupport.requireTenant();
        int total = count("SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ?", tenantId);
        int active = count("SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ?"
                + " AND status IN ('SIGNED', 'PERFORMING')", tenantId);
        int pending = count("SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ?"
                + " AND status = 'PENDING_APPROVAL'", tenantId);
        int signPending = count("SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ?"
                + " AND status = 'APPROVED'", tenantId);
        int archived = count("SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ?"
                + " AND status = 'ARCHIVED'", tenantId);
        int expiring = count("SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ?"
                + " AND status IN ('SIGNED', 'PERFORMING') AND end_date BETWEEN ? AND ?",
                tenantId, LocalDate.now(), LocalDate.now().plusDays(30));
        BigDecimal amount = jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM grc_contract"
                + " WHERE tenant_id = ?", BigDecimal.class, tenantId);
        OverviewTotals totals = new OverviewTotals(total, active, pending, expiring,
                amount == null ? BigDecimal.ZERO : amount, signPending, archived);

        List<OverviewType> byType = jdbc.query("""
                        SELECT t.category, t.name, COUNT(*) AS total, COALESCE(SUM(k.amount), 0) AS amount
                        FROM grc_contract k
                        JOIN grc_contract_type t
                          ON t.tenant_id = k.tenant_id AND t.id = k.type_id
                        WHERE k.tenant_id = ?
                        GROUP BY t.category, t.name
                        ORDER BY total DESC, t.category
                        """,
                (rs, index) -> new OverviewType(rs.getString("category"), rs.getString("name"),
                        rs.getInt("total"), rs.getBigDecimal("amount"),
                        total == 0 ? 0 : (double) rs.getInt("total") / total), tenantId);

        Map<String, Integer> statusCount = new LinkedHashMap<>();
        jdbc.query("SELECT status, COUNT(*) AS total FROM grc_contract WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    statusCount.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        List<OverviewStatus> byStatus = statusCount.entrySet().stream()
                .map(entry -> new OverviewStatus(entry.getKey(),
                        GrcSupport.statusLabel(entry.getKey()), entry.getValue(),
                        total == 0 ? 0 : (double) entry.getValue() / total))
                .sorted(Comparator.comparingInt(OverviewStatus::count).reversed())
                .toList();

        List<Contract> expiringContracts = jdbc.query("SELECT " + CONTRACT_COLUMNS
                                + " FROM grc_contract WHERE tenant_id = ?"
                                + " AND status IN ('SIGNED', 'PERFORMING')"
                                + " AND end_date BETWEEN ? AND ? ORDER BY end_date LIMIT 10",
                        GrcRepository.CONTRACT_MAPPER, tenantId, LocalDate.now(),
                        LocalDate.now().plusDays(30)).stream()
                .map(item -> toContract(item, tenantId))
                .toList();

        List<OverviewActivity> recentActivities = jdbc.query("SELECT " + CONTRACT_COLUMNS
                                + " FROM grc_contract WHERE tenant_id = ?"
                                + " ORDER BY updated_at DESC LIMIT 6",
                        GrcRepository.CONTRACT_MAPPER, tenantId).stream()
                .map(item -> new OverviewActivity(item.id(), item.contractNo(), item.name(),
                        GrcSupport.iso(item.updatedAt()), "UPDATE", "合同信息更新",
                        item.ownerName(), GrcSupport.statusLabel(item.status())))
                .toList();
        return new GrcOverview(totals, byType, byStatus, expiringContracts, recentActivities);
    }

    // ---------------------------------------------------------------- 起草与修改

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract create(CreateContractRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractTypeRow type = masterDataService.requireType(tenantId, request.typeId());
        CounterpartyRow counterparty = masterDataService.requireCounterparty(tenantId,
                request.counterpartyId());
        String name = GrcSupport.requireText(request.name(), "合同名称");
        BigDecimal amount = GrcSupport.money(request.amount());
        if (amount.signum() < 0) {
            throw ApiException.badRequest("合同金额不能为负数");
        }
        String currency = GrcSupport.currency(request.currency());
        LocalDate startDate = GrcSupport.requireDate(request.startDate(), "合同开始日期");
        LocalDate endDate = GrcSupport.requireDate(request.endDate(), "合同结束日期");
        requireDateRange(startDate, endDate);
        String ownerId = GrcSupport.trimToNull(request.ownerId());
        String ownerName = GrcSupport.trimToNull(request.ownerName());
        if (ownerName == null) {
            ownerName = GrcSupport.operatorName();
        }
        if (ownerId == null) {
            ownerId = GrcSupport.operatorId();
        }
        String requestedNo = GrcSupport.trimToNull(request.contractNo());
        String contractNo = requestedNo == null ? nextContractNo(tenantId, startDate.getYear())
                : requestedNo;
        if (existsContractNo(tenantId, contractNo)) {
            throw GrcSupport.conflict("合同编号已存在：" + contractNo);
        }
        String id = GrcSupport.id("ctr");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO grc_contract (id, tenant_id, contract_no, name, type_id, type_code,
                    type_name, counterparty_id, counterparty_name, counterparty_type, amount,
                    currency, start_date, end_date, owner_id, owner_name, department_id,
                    department_name, status, previous_contract_id, signed_at, terminated_at,
                    archived_at, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', NULL,
                    NULL, NULL, NULL, ?, ?, ?)
                """,
                id, tenantId, contractNo, name, type.id(), type.code(), type.name(),
                counterparty.id(), counterparty.name(), counterparty.type(), amount, currency,
                startDate, endDate, ownerId, ownerName,
                GrcSupport.trimToNull(request.departmentId()),
                GrcSupport.trimToNull(request.departmentName()),
                GrcSupport.trimToNull(request.remark()), now, now);
        ContractRow row = requireContract(tenantId, id);
        publishCreated(row, null);
        audit(tenantId, "GRC_CONTRACT_CREATE", id, "起草合同 " + contractNo + " " + name);
        return toContract(row, tenantId);
    }

    /**
     * 更新相关数据，入参依次为合同、请求体。
     *
     * @param contractId 合同
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract update(String contractId, UpdateContractRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        if (!GrcSupport.STATUS_DRAFT.equals(row.status())) {
            throw GrcSupport.conflict("只有起草中的合同可以修改，当前状态："
                    + GrcSupport.statusLabel(row.status()));
        }
        ContractTypeRow type = request.typeId() == null || request.typeId().isBlank() ? null
                : masterDataService.requireType(tenantId, request.typeId());
        CounterpartyRow counterparty = request.counterpartyId() == null
                || request.counterpartyId().isBlank() ? null
                : masterDataService.requireCounterparty(tenantId, request.counterpartyId());
        BigDecimal amount = request.amount() == null ? row.amount()
                : GrcSupport.money(request.amount());
        if (amount.signum() < 0) {
            throw ApiException.badRequest("合同金额不能为负数");
        }
        LocalDate startDate = request.startDate() == null || request.startDate().isBlank()
                ? row.startDate() : GrcSupport.requireDate(request.startDate(), "合同开始日期");
        LocalDate endDate = request.endDate() == null || request.endDate().isBlank()
                ? row.endDate() : GrcSupport.requireDate(request.endDate(), "合同结束日期");
        requireDateRange(startDate, endDate);
        jdbc.update("""
                        UPDATE grc_contract SET name = ?, type_id = ?, type_code = ?, type_name = ?,
                            counterparty_id = ?, counterparty_name = ?, counterparty_type = ?,
                            amount = ?, currency = ?, start_date = ?, end_date = ?, owner_id = ?,
                            owner_name = ?, department_id = ?, department_name = ?, remark = ?,
                            updated_at = ? WHERE tenant_id = ? AND id = ?
                        """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                type == null ? row.typeId() : type.id(),
                type == null ? row.typeCode() : type.code(),
                type == null ? row.typeName() : type.name(),
                counterparty == null ? row.counterpartyId() : counterparty.id(),
                counterparty == null ? row.counterpartyName() : counterparty.name(),
                counterparty == null ? row.counterpartyType() : counterparty.type(),
                amount,
                request.currency() == null || request.currency().isBlank() ? row.currency()
                        : GrcSupport.currency(request.currency()),
                startDate, endDate,
                request.ownerId() == null ? row.ownerId()
                        : GrcSupport.trimToNull(request.ownerId()),
                request.ownerName() == null ? row.ownerName()
                        : GrcSupport.trimToNull(request.ownerName()),
                request.departmentId() == null ? row.departmentId()
                        : GrcSupport.trimToNull(request.departmentId()),
                request.departmentName() == null ? row.departmentName()
                        : GrcSupport.trimToNull(request.departmentName()),
                request.remark() == null ? row.remark() : GrcSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, contractId);
        audit(tenantId, "GRC_CONTRACT_UPDATE", contractId, "修改合同 " + row.contractNo());
        return toContract(requireContract(tenantId, contractId), tenantId);
    }

    // ---------------------------------------------------------------- 审批

    /**
     * 提交相关数据，入参依次为合同、请求体。
     *
     * @param contractId 合同
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract submit(String contractId, SubmitRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        requireStatus(row, GrcSupport.STATUS_DRAFT, "提交审批");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("UPDATE grc_contract SET status = 'PENDING_APPROVAL', updated_at = ?"
                        + " WHERE tenant_id = ? AND id = ?", now, tenantId, contractId);
        insertApproval(tenantId, contractId, "SUBMIT", null,
                request == null ? null : request.comment(), now);
        audit(tenantId, "GRC_CONTRACT_SUBMIT", contractId, "提交合同审批 " + row.contractNo());
        return toContract(requireContract(tenantId, contractId), tenantId);
    }

    /**
     * 审批通过相关数据，入参依次为合同、请求体。
     *
     * @param contractId 合同
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract approve(String contractId, ApprovalRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        requireStatus(row, GrcSupport.STATUS_PENDING_APPROVAL, "审批");
        String decision = GrcSupport.enumValue(request == null ? null : request.decision(),
                APPROVAL_DECISIONS, "审批决定", "APPROVE");
        boolean approved = "APPROVE".equals(decision);
        String nextStatus = approved ? GrcSupport.STATUS_APPROVED : GrcSupport.STATUS_DRAFT;
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("UPDATE grc_contract SET status = ?, updated_at = ? WHERE tenant_id = ? AND id = ?",
                nextStatus, now, tenantId, contractId);
        insertApproval(tenantId, contractId, approved ? "APPROVE" : "REJECT", decision,
                request == null ? null : request.comment(), now);
        ContractRow updated = requireContract(tenantId, contractId);
        if (approved) {
            publishApproved(updated, request == null ? null : request.comment(), now);
        }
        audit(tenantId, approved ? "GRC_CONTRACT_APPROVE" : "GRC_CONTRACT_REJECT", contractId,
                (approved ? "审批通过 " : "审批驳回 ") + row.contractNo());
        return toContract(updated, tenantId);
    }

    // ---------------------------------------------------------------- 签署与履约

    /**
     * 处理相关数据，入参依次为合同、请求体。
     *
     * @param contractId 合同
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract sign(String contractId, SignRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        requireStatus(row, GrcSupport.STATUS_APPROVED, "签署");
        String signType = GrcSupport.enumValue(request == null ? null : request.signType(),
                GrcSupport.SIGN_TYPES, "签署方式", "INTERNAL");
        String signerName = GrcSupport.trimToNull(request == null ? null : request.signerName());
        if (signerName == null) {
            signerName = GrcSupport.operatorName();
        }
        String fileName = GrcSupport.trimToNull(request == null ? null : request.fileName());
        String fileRef = GrcSupport.trimToNull(request == null ? null : request.fileRef());
        if ("SCAN".equals(signType) && fileName == null && fileRef == null) {
            throw ApiException.badRequest("线下扫描件签署必须提供文件名或文件地址");
        }
        Instant signedAt = GrcSupport.instant(request == null ? null : request.signedAt(),
                Instant.now());
        String signatureId = GrcSupport.id("sig");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_contract_signature (id, tenant_id, contract_id, sign_type,
                            signer_id, signer_name, signed_at, file_name, file_ref, file_hash, remark,
                            created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                signatureId, tenantId, contractId, signType,
                request == null ? null : GrcSupport.trimToNull(request.signerId()), signerName,
                Timestamp.from(signedAt), fileName, fileRef,
                request == null ? null : GrcSupport.trimToNull(request.fileHash()),
                request == null ? null : GrcSupport.trimToNull(request.remark()), now);
        jdbc.update("""
                UPDATE grc_contract SET status = 'SIGNED', signed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, Timestamp.from(signedAt), now, tenantId, contractId);
        ContractRow updated = requireContract(tenantId, contractId);
        publishSigned(updated, signType, signerName, fileName, signedAt);
        audit(tenantId, "GRC_CONTRACT_SIGN", contractId, "签署合同 " + row.contractNo()
                + "，方式=" + GrcSupport.signTypeLabel(signType));
        return toContract(updated, tenantId);
    }

    /**
     * 处理相关数据，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 相关数据
     */
    @Transactional
    public Contract perform(String contractId) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        requireStatus(row, GrcSupport.STATUS_SIGNED, "开始履约");
        jdbc.update("UPDATE grc_contract SET status = 'PERFORMING', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", Timestamp.from(Instant.now()), tenantId,
                contractId);
        audit(tenantId, "GRC_CONTRACT_PERFORM", contractId, "合同进入履约 " + row.contractNo());
        return toContract(requireContract(tenantId, contractId), tenantId);
    }

    // ---------------------------------------------------------------- 变更 / 续签 / 终止 / 归档

    /**
     * 处理相关数据，入参依次为合同、请求体。
     *
     * @param contractId 合同
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract change(String contractId, ChangeRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        requireActive(row, "变更");
        String changeType = GrcSupport.enumValue(request == null ? null : request.changeType(),
                GrcSupport.CHANGE_TYPES, "变更类型", "CHANGE");
        String title = GrcSupport.requireText(request == null ? null : request.title(), "变更标题");
        BigDecimal delta = GrcSupport.money(request == null ? null : request.amountDelta());
        LocalDate effectiveDate = GrcSupport.date(request == null ? null : request.effectiveDate(),
                "生效日期", LocalDate.now());
        String changeNo = nextChangeNo(tenantId, contractId, changeType, effectiveDate.getYear());
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_contract_change (id, tenant_id, contract_id, change_no,
                            change_type, title, description, amount_delta, effective_date, status,
                            operator, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'EFFECTIVE', ?, ?)
                        """,
                GrcSupport.id("chg"), tenantId, contractId, changeNo, changeType, title,
                request == null ? null : GrcSupport.trimToNull(request.description()), delta,
                effectiveDate, GrcSupport.operatorName(), now);
        BigDecimal amount = row.amount().add(delta);
        if (amount.signum() < 0) {
            throw ApiException.badRequest("变更后合同金额不能为负数");
        }
        LocalDate endDate = GrcSupport.date(request == null ? null : request.endDate(),
                "变更后到期日期", row.endDate());
        if (endDate.isBefore(row.startDate())) {
            throw ApiException.badRequest("变更后到期日期不能早于合同开始日期");
        }
        jdbc.update("""
                        UPDATE grc_contract SET amount = ?, end_date = ?,
                            status = CASE WHEN status = 'SIGNED' THEN 'PERFORMING' ELSE status END,
                            updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, amount, endDate, now, tenantId, contractId);
        audit(tenantId, "GRC_CONTRACT_CHANGE", contractId, GrcSupport.changeTypeLabel(changeType)
                + " " + changeNo + "，" + title + "，金额变动=" + delta);
        return toContract(requireContract(tenantId, contractId), tenantId);
    }

    /**
     * 处理相关数据，入参依次为合同、请求体。
     *
     * @param contractId 合同
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract renew(String contractId, RenewRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        if (!GrcSupport.ACTIVE_STATUSES.contains(row.status())) {
            throw GrcSupport.conflict("只有已签署或履约中的合同可以续签，当前状态："
                    + GrcSupport.statusLabel(row.status()));
        }
        ContractTypeRow type = masterDataService.requireType(tenantId, row.typeId());
        LocalDate newStart = GrcSupport.date(request == null ? null : request.newStartDate(),
                "续签开始日期", row.endDate().plusDays(1));
        LocalDate newEnd = GrcSupport.date(request == null ? null : request.newEndDate(),
                "续签结束日期", newStart.plusMonths(type.defaultTermMonths()));
        requireDateRange(newStart, newEnd);
        BigDecimal amount = request == null || request.amount() == null ? row.amount()
                : GrcSupport.money(request.amount());
        if (amount.signum() < 0) {
            throw ApiException.badRequest("续签合同金额不能为负数");
        }
        String newId = GrcSupport.id("ctr");
        String newNo = nextContractNo(tenantId, newStart.getYear());
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_contract (id, tenant_id, contract_no, name, type_id,
                            type_code, type_name, counterparty_id, counterparty_name,
                            counterparty_type, amount, currency, start_date, end_date, owner_id,
                            owner_name, department_id, department_name, status,
                            previous_contract_id, signed_at, terminated_at, archived_at, remark,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?,
                            NULL, NULL, NULL, ?, ?, ?)
                        """,
                newId, tenantId, newNo, row.name(), row.typeId(), row.typeCode(), row.typeName(),
                row.counterpartyId(), row.counterpartyName(), row.counterpartyType(), amount,
                row.currency(), newStart, newEnd, row.ownerId(), row.ownerName(), row.departmentId(),
                row.departmentName(), contractId,
                request == null || request.remark() == null
                        ? "续签自合同 " + row.contractNo()
                        : request.remark().trim(),
                now, now);
        jdbc.update("""
                        INSERT INTO grc_contract_renewal (id, tenant_id, contract_id, new_contract_id,
                            renewal_no, old_end_date, new_start_date, new_end_date, amount, remark,
                            operator, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                GrcSupport.id("ren"), tenantId, contractId, newId,
                nextRenewalNo(tenantId, contractId, newStart.getYear()), row.endDate(), newStart,
                newEnd, amount, request == null ? null : GrcSupport.trimToNull(request.remark()),
                GrcSupport.operatorName(), now);
        jdbc.update("UPDATE grc_contract SET status = 'RENEWED', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, tenantId, contractId);
        ContractRow newRow = requireContract(tenantId, newId);
        publishCreated(newRow, contractId);
        audit(tenantId, "GRC_CONTRACT_RENEW", contractId, "合同续签 " + row.contractNo()
                + " → " + newNo);
        return toContract(newRow, tenantId);
    }

    /**
     * 处理相关数据，入参依次为合同、请求体。
     *
     * @param contractId 合同
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract terminate(String contractId, TerminateRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        if (!Set.of(GrcSupport.STATUS_APPROVED, GrcSupport.STATUS_SIGNED,
                GrcSupport.STATUS_PERFORMING).contains(row.status())) {
            throw GrcSupport.conflict("当前状态不允许终止：" + GrcSupport.statusLabel(row.status()));
        }
        Instant terminatedAt = GrcSupport.instant(request == null ? null : request.terminatedAt(),
                Instant.now());
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_contract SET status = 'TERMINATED', terminated_at = ?,
                            updated_at = ? WHERE tenant_id = ? AND id = ?
                        """, Timestamp.from(terminatedAt), now, tenantId, contractId);
        ContractRow updated = requireContract(tenantId, contractId);
        publishTerminated(updated, request == null ? null : request.reason(), terminatedAt);
        audit(tenantId, "GRC_CONTRACT_TERMINATE", contractId, "终止合同 " + row.contractNo());
        return toContract(updated, tenantId);
    }

    /**
     * 归档相关数据，入参依次为合同、请求体。
     *
     * @param contractId 合同
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract archive(String contractId, ArchiveRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        if (!Set.of(GrcSupport.STATUS_SIGNED, GrcSupport.STATUS_PERFORMING,
                GrcSupport.STATUS_RENEWED, GrcSupport.STATUS_TERMINATED).contains(row.status())) {
            throw GrcSupport.conflict("当前状态不允许归档：" + GrcSupport.statusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_contract SET status = 'ARCHIVED', archived_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, now, now, tenantId, contractId);
        audit(tenantId, "GRC_CONTRACT_ARCHIVE", contractId, "归档合同 " + row.contractNo()
                + (request == null || request.remark() == null ? "" : "，" + request.remark()));
        return toContract(requireContract(tenantId, contractId), tenantId);
    }

    // ---------------------------------------------------------------- 内部查询

    private ContractRow requireContract(String tenantId, String contractId) {
        return jdbc.query("SELECT " + CONTRACT_COLUMNS
                                + " FROM grc_contract WHERE tenant_id = ? AND id = ?",
                        GrcRepository.CONTRACT_MAPPER, tenantId, contractId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("合同不存在：" + contractId));
    }

    private List<ApprovalRecord> approvals(String tenantId, String contractId) {
        return jdbc.query("""
                        SELECT id, contract_id, action, decision, approver_id, approver_name,
                               comment, created_at FROM grc_contract_approval
                        WHERE tenant_id = ? AND contract_id = ? ORDER BY created_at, id
                        """, GrcRepository.APPROVAL_MAPPER, tenantId, contractId).stream()
                .map(this::toApproval)
                .toList();
    }

    private List<SignatureRecord> signatures(String tenantId, String contractId) {
        return jdbc.query("""
                        SELECT id, contract_id, sign_type, signer_id, signer_name, signed_at,
                               file_name, file_ref, file_hash, remark, created_at
                        FROM grc_contract_signature
                        WHERE tenant_id = ? AND contract_id = ? ORDER BY created_at
                        """, GrcRepository.SIGNATURE_MAPPER, tenantId, contractId).stream()
                .map(this::toSignature)
                .toList();
    }

    private List<ChangeRecord> changes(String tenantId, String contractId) {
        return jdbc.query("""
                        SELECT id, contract_id, change_no, change_type, title, description,
                               amount_delta, effective_date, status, operator, created_at
                        FROM grc_contract_change
                        WHERE tenant_id = ? AND contract_id = ? ORDER BY created_at
                        """, GrcRepository.CHANGE_MAPPER, tenantId, contractId).stream()
                .map(this::toChange)
                .toList();
    }

    private List<RenewalRecord> renewals(String tenantId, String contractId) {
        return jdbc.query("""
                        SELECT id, contract_id, new_contract_id, renewal_no, old_end_date,
                               new_start_date, new_end_date, amount, remark, operator, created_at
                        FROM grc_contract_renewal
                        WHERE tenant_id = ? AND contract_id = ? ORDER BY created_at
                        """, GrcRepository.RENEWAL_MAPPER, tenantId, contractId).stream()
                .map(this::toRenewal)
                .toList();
    }

    // ---------------------------------------------------------------- 状态机与校验

    private void requireStatus(ContractRow row, String expected, String action) {
        if (!expected.equals(row.status())) {
            throw GrcSupport.conflict("只有状态为" + GrcSupport.statusLabel(expected) + "的合同可以"
                    + action + "，当前状态：" + GrcSupport.statusLabel(row.status()));
        }
    }

    private void requireActive(ContractRow row, String action) {
        if (!GrcSupport.ACTIVE_STATUSES.contains(row.status())) {
            throw GrcSupport.conflict("只有已签署或履约中的合同可以" + action + "，当前状态："
                    + GrcSupport.statusLabel(row.status()));
        }
    }

    private void requireDateRange(LocalDate startDate, LocalDate endDate) {
        if (endDate.isBefore(startDate)) {
            throw ApiException.badRequest("合同结束日期不能早于开始日期");
        }
    }

    // ---------------------------------------------------------------- 编号

    private String nextContractNo(String tenantId, int year) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        String candidate = "FL-CT-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsContractNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "FL-CT-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsContractNo(String tenantId, String contractNo) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ? AND contract_no = ?",
                Integer.class, tenantId, contractNo);
        return count != null && count > 0;
    }

    private String nextChangeNo(String tenantId, String contractId, String changeType, int year) {
        String prefix = "SUPPLEMENT".equals(changeType) ? "BC" : "BG";
        Integer total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM grc_contract_change WHERE tenant_id = ? AND contract_id = ?
                """, Integer.class, tenantId, contractId);
        int sequence = (total == null ? 0 : total) + 1;
        String candidate = prefix + "-" + year + "-" + String.format("%03d", sequence);
        int guard = 0;
        while (existsChangeNo(tenantId, contractId, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + year + "-" + String.format("%03d", sequence);
        }
        return candidate;
    }

    private boolean existsChangeNo(String tenantId, String contractId, String changeNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM grc_contract_change
                WHERE tenant_id = ? AND contract_id = ? AND change_no = ?
                """, Integer.class, tenantId, contractId, changeNo);
        return count != null && count > 0;
    }

    private String nextRenewalNo(String tenantId, String contractId, int year) {
        Integer total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM grc_contract_renewal WHERE tenant_id = ? AND contract_id = ?
                """, Integer.class, tenantId, contractId);
        int sequence = (total == null ? 0 : total) + 1;
        return "XQ-" + year + "-" + String.format("%03d", sequence);
    }

    // ---------------------------------------------------------------- 事件

    private void publishCreated(ContractRow row, String previousContractId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contractId", row.id());
        payload.put("contractNo", row.contractNo());
        payload.put("contractName", row.name());
        payload.put("tenantId", TenantContext.tenantId());
        payload.put("typeCode", row.typeCode());
        payload.put("typeName", row.typeName());
        payload.put("counterpartyId", row.counterpartyId());
        payload.put("counterpartyName", row.counterpartyName());
        payload.put("counterpartyType", row.counterpartyType());
        payload.put("amount", GrcSupport.money(row.amount()));
        payload.put("currency", row.currency());
        payload.put("startDate", GrcSupport.localDateText(row.startDate()));
        payload.put("endDate", GrcSupport.localDateText(row.endDate()));
        payload.put("ownerName", row.ownerName());
        payload.put("departmentName", row.departmentName());
        payload.put("status", row.status());
        payload.put("previousContractId", previousContractId);
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.CONTRACT_CREATED, GrcTopics.CONTRACT_CREATED, payload);
    }

    private void publishApproved(ContractRow row, String comment, Timestamp approvedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contractId", row.id());
        payload.put("contractNo", row.contractNo());
        payload.put("contractName", row.name());
        payload.put("tenantId", TenantContext.tenantId());
        payload.put("amount", GrcSupport.money(row.amount()));
        payload.put("currency", row.currency());
        payload.put("approverId", GrcSupport.operatorId());
        payload.put("approverName", GrcSupport.operatorName());
        payload.put("comment", comment);
        payload.put("approvedAt", approvedAt.toInstant().toString());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.CONTRACT_APPROVED, GrcTopics.CONTRACT_APPROVED, payload);
    }

    private void publishSigned(ContractRow row, String signType, String signerName,
                               String fileName, Instant signedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contractId", row.id());
        payload.put("contractNo", row.contractNo());
        payload.put("contractName", row.name());
        payload.put("tenantId", TenantContext.tenantId());
        payload.put("signType", signType);
        payload.put("signerName", signerName);
        payload.put("signedAt", signedAt.toString());
        payload.put("amount", GrcSupport.money(row.amount()));
        payload.put("currency", row.currency());
        payload.put("counterpartyName", row.counterpartyName());
        payload.put("fileName", fileName);
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.CONTRACT_SIGNED, GrcTopics.CONTRACT_SIGNED, payload);
    }

    private void publishTerminated(ContractRow row, String reason, Instant terminatedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contractId", row.id());
        payload.put("contractNo", row.contractNo());
        payload.put("contractName", row.name());
        payload.put("tenantId", TenantContext.tenantId());
        payload.put("reason", reason);
        payload.put("terminatedAt", terminatedAt.toString());
        payload.put("amount", GrcSupport.money(row.amount()));
        payload.put("currency", row.currency());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.CONTRACT_TERMINATED, GrcTopics.CONTRACT_TERMINATED,
                payload);
    }

    // ---------------------------------------------------------------- 时间线

    private List<TimelineItem> timeline(Contract contract, List<ApprovalRecord> approvals,
                                        List<SignatureRecord> signatures,
                                        List<ChangeRecord> changes,
                                        List<RenewalRecord> renewals) {
        List<TimelineItem> items = new ArrayList<>();
        items.add(new TimelineItem("tl_create", contract.createdAt(), "CREATE", "合同起草",
                contract.ownerName(), contract.counterpartyName() + " · " + contract.amount()));
        for (ApprovalRecord record : approvals) {
            String type = switch (record.action()) {
                case "APPROVE" -> "APPROVE";
                case "REJECT" -> "REJECT";
                default -> "SUBMIT";
            };
            String title = switch (type) {
                case "APPROVE" -> "审批通过";
                case "REJECT" -> "审批驳回";
                default -> "提交审批";
            };
            items.add(new TimelineItem(record.id(), record.createdAt(), type, title,
                    record.approverName(), record.comment()));
        }
        for (SignatureRecord record : signatures) {
            String detail = record.signTypeLabel()
                    + (record.fileName() == null ? "" : " · " + record.fileName());
            items.add(new TimelineItem(record.id(), record.signedAt(), "SIGN", "签署完成",
                    record.signerName(), detail));
        }
        for (ChangeRecord record : changes) {
            items.add(new TimelineItem(record.id(), record.createdAt(), "CHANGE",
                    record.changeTypeLabel() + " " + record.changeNo(), record.operator(),
                    record.title() + (record.description() == null ? "" : " · " + record.description())));
        }
        for (RenewalRecord record : renewals) {
            items.add(new TimelineItem(record.id(), record.createdAt(), "RENEW", "合同续签",
                    record.operator(), record.renewalNo() + " · 新到期日 " + record.newEndDate()));
        }
        if (contract.terminatedAt() != null) {
            items.add(new TimelineItem("tl_terminate", contract.terminatedAt(), "TERMINATE",
                    "合同终止", contract.ownerName(), "合同提前终止"));
        }
        if (contract.archivedAt() != null) {
            items.add(new TimelineItem("tl_archive", contract.archivedAt(), "ARCHIVE",
                    "合同归档", contract.ownerName(), "合同归档留存"));
        }
        items.sort(Comparator.comparing(TimelineItem::at,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return items;
    }

    // ---------------------------------------------------------------- 映射

    private Contract toContract(ContractRow row, String tenantId) {
        int milestoneCount = count("SELECT COUNT(*) FROM grc_contract_milestone"
                + " WHERE tenant_id = ? AND contract_id = ?", tenantId, row.id());
        int pendingCount = count("SELECT COUNT(*) FROM grc_contract_milestone"
                + " WHERE tenant_id = ? AND contract_id = ? AND status <> 'DONE'", tenantId, row.id());
        return new Contract(row.id(), row.contractNo(), row.name(), row.typeId(), row.typeCode(),
                row.typeName(), row.counterpartyId(), row.counterpartyName(), row.counterpartyType(),
                GrcSupport.counterpartyTypeLabel(row.counterpartyType()), GrcSupport.money(row.amount()),
                row.currency(), GrcSupport.localDateText(row.startDate()),
                GrcSupport.localDateText(row.endDate()), row.ownerId(), row.ownerName(),
                row.departmentId(), row.departmentName(), row.status(),
                GrcSupport.statusLabel(row.status()), row.previousContractId(),
                GrcSupport.iso(row.signedAt()), GrcSupport.iso(row.terminatedAt()),
                GrcSupport.iso(row.archivedAt()), row.remark(), milestoneCount, pendingCount,
                GrcSupport.iso(row.createdAt()), GrcSupport.iso(row.updatedAt()));
    }

    private ApprovalRecord toApproval(ApprovalRow row) {
        return new ApprovalRecord(row.id(), row.contractId(), row.action(), row.decision(),
                row.approverId(), row.approverName(), row.comment(),
                GrcSupport.iso(row.createdAt()));
    }

    private SignatureRecord toSignature(SignatureRow row) {
        return new SignatureRecord(row.id(), row.contractId(), row.signType(),
                GrcSupport.signTypeLabel(row.signType()), row.signerId(), row.signerName(),
                GrcSupport.iso(row.signedAt()), row.fileName(), row.fileRef(), row.fileHash(),
                row.remark(), GrcSupport.iso(row.createdAt()));
    }

    private ChangeRecord toChange(ChangeRow row) {
        return new ChangeRecord(row.id(), row.contractId(), row.changeNo(), row.changeType(),
                GrcSupport.changeTypeLabel(row.changeType()), row.title(), row.description(),
                GrcSupport.money(row.amountDelta()), GrcSupport.localDateText(row.effectiveDate()),
                row.status(), row.operator(), GrcSupport.iso(row.createdAt()));
    }

    private RenewalRecord toRenewal(RenewalRow row) {
        return new RenewalRecord(row.id(), row.contractId(), row.newContractId(), row.renewalNo(),
                GrcSupport.localDateText(row.oldEndDate()), GrcSupport.localDateText(row.newStartDate()),
                GrcSupport.localDateText(row.newEndDate()), GrcSupport.money(row.amount()),
                row.remark(), row.operator(), GrcSupport.iso(row.createdAt()));
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "PENDING_APPROVAL", "APPROVED", "SIGNED",
                "PERFORMING", "RENEWED", "TERMINATED", "ARCHIVED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM grc_contract WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private void insertApproval(String tenantId, String contractId, String action, String decision,
                                String comment, Timestamp now) {
        jdbc.update("""
                INSERT INTO grc_contract_approval (id, tenant_id, contract_id, action, decision,
                    approver_id, approver_name, comment, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, GrcSupport.id("apr"), tenantId, contractId, action, decision,
                GrcSupport.operatorId(), GrcSupport.operatorName(),
                GrcSupport.trimToNull(comment), now);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "grc_contract",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
