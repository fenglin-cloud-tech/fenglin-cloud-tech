package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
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
import com.fenglin.cloud.crm.dao.CrmRepository.ContractRow;
import com.fenglin.cloud.crm.dao.CrmRepository.InstallmentRow;
import com.fenglin.cloud.crm.dao.CrmRepository.OpportunityRow;
import com.fenglin.cloud.crm.dao.CrmRepository.QuoteRow;
import com.fenglin.cloud.crm.dao.CrmRepository.TermRow;
import com.fenglin.cloud.crm.dto.CrmDtos.Contract;
import com.fenglin.cloud.crm.dto.CrmDtos.ContractPage;
import com.fenglin.cloud.crm.dto.CrmDtos.ContractRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.CrmActionRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Installment;
import com.fenglin.cloud.crm.dto.CrmDtos.InstallmentInput;
import com.fenglin.cloud.crm.dto.CrmDtos.Term;
import com.fenglin.cloud.crm.dto.CrmDtos.TermInput;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 销售合同：条款、金额、分期与状态，可选关联 GRC 合同（仅保存 {@code grcContractId}）。
 *
 * <p>状态机：{@code DRAFT → PENDING → SIGNED → PERFORMING → COMPLETED}，
 * 未完成合同可终止为 {@code TERMINATED}。签署发布 {@code fl.crm.contract.signed.v1}；
 * 重复签署返回 409，不重复投递事件。分期金额合计必须等于合同金额。</p>
 */
@Service
public class CrmContractService {

    private final JdbcTemplate jdbc;
    private final CrmAccountService accountService;
    private final CrmOpportunityService opportunityService;
    private final CrmQuoteService quoteService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final CrmIntegrationClient integration;
    private final boolean grcMode;
    private final boolean budgetCheckEnabled;
    private final String budgetAccountCode;
    private final String grcTypeCode;

    public CrmContractService(JdbcTemplate jdbc, CrmAccountService accountService,
                              CrmOpportunityService opportunityService,
                              CrmQuoteService quoteService, DomainEventPublisher eventPublisher,
                              AuditClient auditClient, CrmIntegrationClient integration,
                              @Value(
                                      "${fl.crm.contract-mode:LOCAL}") String contractMode,
                              @Value(
                                      "${fl.crm.budget-check-enabled:false}") boolean budgetCheckEnabled,
                              @Value(
                                      "${fl.crm.budget-account-code:6001}") String budgetAccountCode,
                              @Value(
                                      "${fl.crm.grc-type-code:SALES}") String grcTypeCode) {
        this.jdbc = jdbc;
        this.accountService = accountService;
        this.opportunityService = opportunityService;
        this.quoteService = quoteService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.integration = integration;
        this.grcMode = contractMode != null && "GRC".equalsIgnoreCase(contractMode.trim());
        this.budgetCheckEnabled = budgetCheckEnabled;
        this.budgetAccountCode = budgetAccountCode;
        this.grcTypeCode = grcTypeCode;
    }

    // ---------------------------------------------------------------- 查询

    public ContractPage contracts(String keyword, String status, String accountId, String page,
                                  String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(contract_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(account_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (accountId != null && !accountId.isBlank()) {
            where.append(" AND account_id = ?");
            args.add(accountId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_sales_contract" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Contract> items = jdbc.query("SELECT id, tenant_id, contract_no, name, account_id, account_name, "
                + "opportunity_id, quote_id, grc_contract_id, amount, currency, status, owner_id, owner_name, "
                + "sign_date, start_date, end_date, signed_by, signed_at, terminated_reason, remark, created_by, "
                + "created_at, updated_at, grc_sync_status FROM crm_sales_contract" + where
                        + " ORDER BY contract_no DESC LIMIT ? OFFSET ?",
                CrmRepository.CONTRACT_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toContract(row, null, null)).toList();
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
    public Contract detail(String contractId) {
        String tenantId = CrmSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        return toContract(row, terms(tenantId, contractId), installments(tenantId, contractId));
    }

    // ---------------------------------------------------------------- 建档

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Contract create(ContractRequest request) {
        String tenantId = CrmSupport.requireTenant();
        String quoteId = CrmSupport.trimToNull(request.quoteId());
        if (quoteId != null) {
            return createFromQuote(quoteId, request);
        }
        return createInternal(tenantId, request, null);
    }

    /** 由已审批报价转销售合同：以报价金额与客户为准，并回写报价的已转合同引用。 */
    @Transactional
    public Contract createFromQuote(String quoteId, ContractRequest request) {
        String tenantId = CrmSupport.requireTenant();
        QuoteRow quote = quoteService.requireConvertible(tenantId, quoteId);
        Contract contract = createInternal(tenantId, request == null
                ? new ContractRequest(null, null, null, quoteId, null, null, null, null, null, null,
                null, null, null, null, null) : request, quote);
        quoteService.markConverted(tenantId, quoteId, contract.id());
        audit(tenantId, "CRM_CONTRACT_FROM_QUOTE", contract.id(),
                "由报价单 " + quote.quoteNo() + " v" + quote.quoteVersion() + " 转销售合同 "
                        + contract.contractNo());
        return detail(contract.id());
    }

    private Contract createInternal(String tenantId, ContractRequest request, QuoteRow quote) {
        AccountRow account = quote == null
                ? accountService.requireAccount(tenantId, request.accountId())
                : accountService.requireAccount(tenantId, quote.accountId());
        String opportunityId = quote == null ? CrmSupport.trimToNull(request.opportunityId())
                : quote.opportunityId();
        OpportunityRow opportunity = null;
        if (opportunityId != null) {
            opportunity = opportunityService.requireOpportunity(tenantId, opportunityId);
            if (!account.id().equals(opportunity.accountId())) {
                throw ApiException.badRequest("商机不属于该客户，请检查客户与商机关联");
            }
        }
        List<PreparedTerm> preparedTerms = prepareTerms(request.terms());
        List<PreparedInstallment> preparedInstallments = prepareInstallments(request.installments());
        BigDecimal amount = request.amount() == null
                ? (quote == null ? sumInstallments(preparedInstallments) : quote.totalAmount())
                : CrmSupport.amount(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("合同金额必须大于 0");
        }
        validateInstallmentTotal(preparedInstallments, amount);
        String name = CrmSupport.trimToNull(request.name());
        if (name == null) {
            name = (quote == null ? account.name() : quote.name()) + " 销售合同";
        }
        String id = CrmSupport.id("ctr");
        String contractNo = nextContractNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        String grcContractId = CrmSupport.trimToNull(request.grcContractId());
        if (grcMode) {
            grcContractId = createGrcContract(tenantId, id, contractNo, name, account, amount,
                    request);
        }
        try {
            jdbc.update("""
                    INSERT INTO crm_sales_contract (id, tenant_id, contract_no, name, account_id,
                        account_name, opportunity_id, quote_id, grc_contract_id, amount, currency,
                        status, owner_id, owner_name, sign_date, start_date, end_date, signed_by,
                        signed_at, terminated_reason, remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, NULL, NULL,
                        NULL, ?, ?, ?, ?)
                    """, id, tenantId, contractNo, name, account.id(), account.name(), opportunityId,
                    quote == null ? CrmSupport.trimToNull(request.quoteId()) : quote.id(),
                    grcContractId, amount,
                    request.currency() == null || request.currency().isBlank()
                            ? CrmSupport.CURRENCY : request.currency().trim().toUpperCase(),
                    defaultIfBlank(request.ownerId(), CrmSupport.operatorId()),
                    defaultIfBlank(request.ownerName(), CrmSupport.operatorName()),
                    CrmSupport.date(request.signDate(), "签署日期", null),
                    CrmSupport.date(request.startDate(), "生效日期", null),
                    CrmSupport.date(request.endDate(), "到期日期", null),
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("合同编号已存在：" + contractNo);
        }
        insertTerms(tenantId, id, preparedTerms, now);
        insertInstallments(tenantId, id, preparedInstallments, now);
        audit(tenantId, "CRM_CONTRACT_CREATE", id, "新建销售合同 " + contractNo + "，金额 " + amount);
        return toContract(requireContract(tenantId, id), terms(tenantId, id),
                installments(tenantId, id));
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
    public Contract update(String contractId, ContractRequest request) {
        String tenantId = CrmSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        if (!"DRAFT".equals(row.status())) {
            throw CrmSupport.conflict("只有草稿合同可以修改，当前状态："
                    + CrmSupport.contractStatusLabel(row.status()));
        }
        AccountRow account = request.accountId() == null || request.accountId().isBlank() ? null
                : accountService.requireAccount(tenantId, request.accountId());
        BigDecimal amount = request.amount() == null ? row.amount()
                : CrmSupport.amount(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("合同金额必须大于 0");
        }
        List<PreparedTerm> preparedTerms = request.terms() == null ? null
                : prepareTerms(request.terms());
        List<PreparedInstallment> preparedInstallments = request.installments() == null ? null
                : prepareInstallments(request.installments());
        List<InstallmentRow> existing = preparedInstallments == null
                ? installments(tenantId, contractId) : List.of();
        if (preparedInstallments != null) {
            validateInstallmentTotal(preparedInstallments, amount);
        } else if (!existing.isEmpty()) {
            BigDecimal total = existing.stream().map(InstallmentRow::amount)
                    .reduce(CrmSupport.ZERO_AMOUNT, BigDecimal::add);
            if (CrmSupport.amount(total).compareTo(CrmSupport.amount(amount)) != 0) {
                throw ApiException.badRequest("分期金额合计必须等于合同金额");
            }
        }
        String opportunityId = request.opportunityId() == null ? row.opportunityId()
                : CrmSupport.trimToNull(request.opportunityId());
        if (opportunityId != null) {
            OpportunityRow opportunity = opportunityService.requireOpportunity(tenantId,
                    opportunityId);
            if (!opportunity.accountId().equals(account == null ? row.accountId() : account.id())) {
                throw ApiException.badRequest("商机不属于该客户，请检查客户与商机关联");
            }
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_sales_contract SET name = ?, account_id = ?, account_name = ?,
                    opportunity_id = ?, grc_contract_id = ?, amount = ?, currency = ?, owner_id = ?,
                    owner_name = ?, sign_date = ?, start_date = ?, end_date = ?, remark = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                account == null ? row.accountId() : account.id(),
                account == null ? row.accountName() : account.name(),
                opportunityId,
                request.grcContractId() == null ? row.grcContractId()
                        : CrmSupport.trimToNull(request.grcContractId()),
                amount,
                request.currency() == null || request.currency().isBlank() ? row.currency()
                        : request.currency().trim().toUpperCase(),
                request.ownerId() == null ? row.ownerId()
                        : CrmSupport.trimToNull(request.ownerId()),
                request.ownerName() == null ? row.ownerName()
                        : CrmSupport.trimToNull(request.ownerName()),
                request.signDate() == null ? row.signDate()
                        : CrmSupport.date(request.signDate(), "签署日期", row.signDate()),
                request.startDate() == null ? row.startDate()
                        : CrmSupport.date(request.startDate(), "生效日期", row.startDate()),
                request.endDate() == null ? row.endDate()
                        : CrmSupport.date(request.endDate(), "到期日期", row.endDate()),
                request.remark() == null ? row.remark() : CrmSupport.trimToNull(request.remark()),
                now, tenantId, contractId);
        if (preparedTerms != null) {
            jdbc.update("DELETE FROM crm_contract_term WHERE tenant_id = ? AND contract_id = ?",
                    tenantId, contractId);
            insertTerms(tenantId, contractId, preparedTerms, now);
        }
        if (preparedInstallments != null) {
            jdbc.update("DELETE FROM crm_contract_installment"
                    + " WHERE tenant_id = ? AND contract_id = ?", tenantId, contractId);
            insertInstallments(tenantId, contractId, preparedInstallments, now);
        }
        audit(tenantId, "CRM_CONTRACT_UPDATE", contractId, "修改销售合同 " + row.contractNo());
        return toContract(requireContract(tenantId, contractId), terms(tenantId, contractId),
                installments(tenantId, contractId));
    }

    // ---------------------------------------------------------------- 状态机

    /**
     * 提交相关数据，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 相关数据
     */
    @Transactional
    public Contract submit(String contractId) {
        String tenantId = CrmSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        commitBudget(tenantId, row);
        return transit(contractId, "DRAFT", "PENDING", "提交签署", "CRM_CONTRACT_SUBMIT");
    }

    /**
     * 签署：PENDING → SIGNED，发布 {@code fl.crm.contract.signed.v1}。
     */
    @Transactional
    public Contract sign(String contractId, CrmActionRequest request) {
        String tenantId = CrmSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        if (!"PENDING".equals(row.status())) {
            throw CrmSupport.conflict("只有待签署合同可以签署，当前状态："
                    + CrmSupport.contractStatusLabel(row.status()));
        }
        if (grcMode) {
            if (row.grcContractId() == null) {
                throw CrmSupport.conflict("GRC 模式下合同必须关联 GRC 合同（grcContractId 为空）");
            }
            integration.grcSubmitContract(tenantId, row.grcContractId());
            integration.grcSignContract(tenantId, row.grcContractId());
        }
        Timestamp now = Timestamp.from(Instant.now());
        LocalDate signDate = row.signDate() == null ? LocalDate.now() : row.signDate();
        int updated = jdbc.update("""
                UPDATE crm_sales_contract SET status = 'SIGNED', sign_date = ?, signed_by = ?,
                    signed_at = ?, grc_sync_status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, signDate, CrmSupport.operatorId(), now, grcMode ? "SIGNED" : null, now,
                tenantId, contractId);
        if (updated == 0) {
            throw CrmSupport.conflict("合同状态已变化，请刷新后重试");
        }
        ContractRow signed = requireContract(tenantId, contractId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contractId", signed.id());
        payload.put("contractNo", signed.contractNo());
        payload.put("name", signed.name());
        payload.put("accountId", signed.accountId());
        payload.put("accountName", signed.accountName());
        payload.put("opportunityId", signed.opportunityId());
        payload.put("grcContractId", signed.grcContractId());
        payload.put("tenantId", tenantId);
        payload.put("amount", CrmSupport.amount(signed.amount()));
        payload.put("currency", signed.currency());
        payload.put("signedBy", signed.signedBy());
        payload.put("signedAt", CrmSupport.iso(signed.signedAt()));
        eventPublisher.publish(CrmTopics.CONTRACT_SIGNED, CrmTopics.CONTRACT_SIGNED, payload);
        audit(tenantId, "CRM_CONTRACT_SIGN", contractId, "销售合同签署 " + signed.contractNo()
                + (request == null || request.comment() == null ? "" : "，备注：" + request.comment()));
        return toContract(signed, terms(tenantId, contractId), installments(tenantId, contractId));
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
        return transit(contractId, "SIGNED", "PERFORMING", "开始履约", "CRM_CONTRACT_PERFORM");
    }

    /**
     * 处理相关数据，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 相关数据
     */
    @Transactional
    public Contract complete(String contractId) {
        return transit(contractId, "PERFORMING", "COMPLETED", "完成履约", "CRM_CONTRACT_COMPLETE");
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
    public Contract terminate(String contractId, CrmActionRequest request) {
        String tenantId = CrmSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        if ("COMPLETED".equals(row.status()) || "TERMINATED".equals(row.status())) {
            throw CrmSupport.conflict("合同已结束（" + CrmSupport.contractStatusLabel(row.status())
                    + "），不允许终止");
        }
        String reason = CrmSupport.requireText(request == null ? null : request.reason(), "终止原因");
        int updated = jdbc.update("""
                UPDATE crm_sales_contract SET status = 'TERMINATED', terminated_reason = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('DRAFT', 'PENDING', 'SIGNED',
                    'PERFORMING')
                """, reason, Timestamp.from(Instant.now()), tenantId, contractId);
        if (updated == 0) {
            throw CrmSupport.conflict("合同状态已变化，请刷新后重试");
        }
        if (budgetCheckEnabled) {
            integration.releaseBudget(tenantId, Map.of("businessType", "CRM_CONTRACT",
                    "businessId", contractId, "reason", "合同终止释放预算"));
        }
        if (grcMode && row.grcContractId() != null) {
            integration.grcTerminateContract(tenantId, row.grcContractId(), reason);
        }
        audit(tenantId, "CRM_CONTRACT_TERMINATE", contractId,
                "终止销售合同 " + row.contractNo() + "，原因：" + reason);
        return toContract(requireContract(tenantId, contractId), terms(tenantId, contractId),
                installments(tenantId, contractId));
    }

    private String createGrcContract(String tenantId, String crmContractId, String contractNo,
                                      String name, AccountRow account, BigDecimal amount,
                                      ContractRequest request) {
        if (!integration.grcConfigured()) {
            throw ApiException.serviceUnavailable("GRC 合同模式已启用但未配置 GRC 地址");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("crmContractId", crmContractId);
        body.put("contractNo", contractNo);
        body.put("name", name);
        body.put("typeCode", grcTypeCode);
        body.put("counterpartyName", account.name());
        body.put("amount", amount);
        body.put("currency", request.currency() == null || request.currency().isBlank()
                ? CrmSupport.CURRENCY : request.currency().trim().toUpperCase());
        body.put("startDate", CrmSupport.dateText(
                CrmSupport.date(request.startDate(), "生效日期", LocalDate.now())));
        body.put("endDate", CrmSupport.dateText(CrmSupport.date(request.endDate(), "到期日期",
                LocalDate.now().plusYears(1))));
        body.put("ownerName", defaultIfBlank(request.ownerName(), CrmSupport.operatorName()));
        body.put("remark", CrmSupport.trimToNull(request.remark()));
        JsonNode data = integration.grcCreateContract(tenantId, body);
        String grcContractId = data.path("id").asText(null);
        if (grcContractId == null) {
            throw CrmSupport.conflict("GRC 合同创建失败：未返回合同 ID");
        }
        BigDecimal grcAmount = data.path("amount").isNumber()
                ? data.path("amount").decimalValue() : amount;
        if (CrmSupport.amount(grcAmount).compareTo(CrmSupport.amount(amount)) != 0) {
            throw CrmSupport.conflict("CRM 合同金额与 GRC 合同金额不一致（FL110605）");
        }
        return grcContractId;
    }

    private void commitBudget(String tenantId, ContractRow row) {
        if (!budgetCheckEnabled) {
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("businessType", "CRM_CONTRACT");
        body.put("businessId", row.id());
        body.put("businessNo", row.contractNo());
        body.put("accountCode", budgetAccountCode);
        body.put("periodNo", YearMonth.now().toString());
        body.put("amount", CrmSupport.amount(row.amount()));
        body.put("description", "销售合同提交占用预算 " + row.contractNo());
        integration.commitBudget(tenantId, body);
    }

    private Contract transit(String contractId, String fromStatus, String toStatus, String action,
                             String auditAction) {
        String tenantId = CrmSupport.requireTenant();
        ContractRow row = requireContract(tenantId, contractId);
        if (!fromStatus.equals(row.status())) {
            throw CrmSupport.conflict("合同当前状态为 " + CrmSupport.contractStatusLabel(row.status())
                    + "，不允许" + action);
        }
        int updated = jdbc.update("""
                UPDATE crm_sales_contract SET status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, Timestamp.from(Instant.now()), tenantId, contractId, fromStatus);
        if (updated == 0) {
            throw CrmSupport.conflict("合同状态已变化，请刷新后重试");
        }
        audit(tenantId, auditAction, contractId,
                "销售合同 " + row.contractNo() + " " + action);
        return toContract(requireContract(tenantId, contractId), terms(tenantId, contractId),
                installments(tenantId, contractId));
    }

    // ---------------------------------------------------------------- 内部方法

    ContractRow requireContract(String tenantId, String contractId) {
        return jdbc.query("SELECT id, tenant_id, contract_no, name, account_id, account_name, opportunity_id, "
                + "quote_id, grc_contract_id, amount, currency, status, owner_id, owner_name, sign_date, start_date, "
                + "end_date, signed_by, signed_at, terminated_reason, remark, created_by, created_at, updated_at, "
                + "grc_sync_status FROM crm_sales_contract WHERE tenant_id = ? AND id = ?",
                        CrmRepository.CONTRACT_MAPPER, tenantId, contractId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("销售合同不存在：" + contractId));
    }

    private List<TermRow> terms(String tenantId, String contractId) {
        return jdbc.query("""
                        SELECT id, term_no, title, content FROM crm_contract_term
                        WHERE tenant_id = ? AND contract_id = ? ORDER BY term_no
                        """, CrmRepository.TERM_MAPPER, tenantId, contractId);
    }

    private List<InstallmentRow> installments(String tenantId, String contractId) {
        return jdbc.query("""
                        SELECT id, tenant_id, contract_id, seq_no, name, amount, due_date, status, paid_at, remark,
                               created_at FROM crm_contract_installment
                        WHERE tenant_id = ? AND contract_id = ? ORDER BY seq_no
                        """, CrmRepository.INSTALLMENT_MAPPER, tenantId, contractId);
    }

    private List<PreparedTerm> prepareTerms(List<TermInput> inputs) {
        List<PreparedTerm> prepared = new ArrayList<>();
        if (inputs == null) {
            return prepared;
        }
        int termNo = 1;
        for (TermInput input : inputs) {
            prepared.add(new PreparedTerm(termNo++,
                    CrmSupport.requireText(input.title(), "条款标题"),
                    CrmSupport.requireText(input.content(), "条款内容")));
        }
        return prepared;
    }

    private List<PreparedInstallment> prepareInstallments(List<InstallmentInput> inputs) {
        List<PreparedInstallment> prepared = new ArrayList<>();
        if (inputs == null) {
            return prepared;
        }
        int seqNo = 1;
        for (InstallmentInput input : inputs) {
            BigDecimal amount = CrmSupport.amount(input.amount());
            if (amount.signum() <= 0) {
                throw ApiException.badRequest("分期金额必须大于 0");
            }
            prepared.add(new PreparedInstallment(seqNo++,
                    CrmSupport.requireText(input.name(), "分期名称"), amount,
                    CrmSupport.date(input.dueDate(), "分期到期日", null)));
        }
        return prepared;
    }

    private BigDecimal sumInstallments(List<PreparedInstallment> installments) {
        BigDecimal total = CrmSupport.ZERO_AMOUNT;
        for (PreparedInstallment installment : installments) {
            total = total.add(installment.amount());
        }
        return CrmSupport.amount(total);
    }

    private void validateInstallmentTotal(List<PreparedInstallment> installments,
                                          BigDecimal amount) {
        if (installments.isEmpty()) {
            return;
        }
        if (sumInstallments(installments).compareTo(CrmSupport.amount(amount)) != 0) {
            throw ApiException.badRequest("分期金额合计必须等于合同金额");
        }
    }

    private void insertTerms(String tenantId, String contractId, List<PreparedTerm> terms,
                             Timestamp now) {
        for (PreparedTerm term : terms) {
            jdbc.update("""
                    INSERT INTO crm_contract_term (id, tenant_id, contract_id, term_no, title,
                        content, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, CrmSupport.id("cterm"), tenantId, contractId, term.termNo(), term.title(),
                    term.content(), now);
        }
    }

    private void insertInstallments(String tenantId, String contractId,
                                    List<PreparedInstallment> installments, Timestamp now) {
        for (PreparedInstallment installment : installments) {
            jdbc.update("""
                    INSERT INTO crm_contract_installment (id, tenant_id, contract_id, seq_no, name,
                        amount, due_date, status, paid_at, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', NULL, NULL, ?)
                    """, CrmSupport.id("cins"), tenantId, contractId, installment.seqNo(),
                    installment.name(), installment.amount(), installment.dueDate(), now);
        }
    }

    private String nextContractNo(String tenantId) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM crm_sales_contract WHERE tenant_id = ?", Integer.class,
                tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "CT-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsContractNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "CT-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsContractNo(String tenantId, String contractNo) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM crm_sales_contract"
                + " WHERE tenant_id = ? AND contract_no = ?", Integer.class, tenantId, contractNo);
        return count != null && count > 0;
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "PENDING", "SIGNED", "PERFORMING", "COMPLETED",
                "TERMINATED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM crm_sales_contract WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    Contract toContract(ContractRow row, List<TermRow> terms, List<InstallmentRow> installments) {
        List<Term> termViews = terms == null ? null : terms.stream()
                .map(term -> new Term(term.id(), term.termNo(), term.title(), term.content()))
                .toList();
        List<Installment> installmentViews = installments == null ? null : installments.stream()
                .map(installment -> new Installment(installment.id(), installment.seqNo(),
                        installment.name(), CrmSupport.amount(installment.amount()),
                        CrmSupport.dateText(installment.dueDate()), installment.status(),
                        CrmSupport.iso(installment.paidAt()), installment.remark()))
                .toList();
        return new Contract(row.id(), row.contractNo(), row.name(), row.accountId(),
                row.accountName(), row.opportunityId(), row.quoteId(), row.grcContractId(),
                CrmSupport.amount(row.amount()), row.currency(), row.status(),
                CrmSupport.contractStatusLabel(row.status()), row.ownerId(), row.ownerName(),
                CrmSupport.dateText(row.signDate()), CrmSupport.dateText(row.startDate()),
                CrmSupport.dateText(row.endDate()), row.signedBy(), CrmSupport.iso(row.signedAt()),
                row.terminatedReason(), row.remark(), termViews, installmentViews,
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private static String defaultIfBlank(String value, String fallback) {
        String trimmed = CrmSupport.trimToNull(value);
        return trimmed == null ? fallback : trimmed;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_sales_contract",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private record PreparedTerm(int termNo, String title, String content) {
    }

    private record PreparedInstallment(int seqNo, String name, BigDecimal amount,
                                       LocalDate dueDate) {
    }
}
