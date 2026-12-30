package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.crm.dao.CrmRepository;
import com.fenglin.cloud.crm.dao.CrmRepository.AccountRow;
import com.fenglin.cloud.crm.dao.CrmRepository.ContractRow;
import com.fenglin.cloud.crm.dao.CrmRepository.InvoiceSnapshotRow;
import com.fenglin.cloud.crm.dao.CrmRepository.OpportunityRow;
import com.fenglin.cloud.crm.dao.CrmRepository.OrderSnapshotRow;
import com.fenglin.cloud.crm.dao.CrmRepository.QuoteRow;
import com.fenglin.cloud.crm.dto.CrmDtos.Account360;
import com.fenglin.cloud.crm.dto.CrmDtos.Account360Stats;
import com.fenglin.cloud.crm.dto.CrmDtos.Contract;
import com.fenglin.cloud.crm.dto.CrmDtos.InvoiceSnapshot;
import com.fenglin.cloud.crm.dto.CrmDtos.Opportunity;
import com.fenglin.cloud.crm.dto.CrmDtos.OrderSnapshot;
import com.fenglin.cloud.crm.dto.CrmDtos.Quote;

/**
 * 客户 360 视图：聚合本域商机、报价、销售合同、销售订单与活动时间线，
 * 只读展示由 FIN 事件投影的应收发票快照（C1），不跨域写入来源系统。
 * 订单区直接按本域 {@code crm_sales_order} 派生（C2），不再读取跨域订单快照。
 */
@Service
public class CrmAccount360Service {

    private static final Set<String> OPEN_STAGES =
            Set.of("QUALIFICATION", "SOLUTION", "NEGOTIATION");
    private static final Set<String> SIGNED_CONTRACT_STATUSES =
            Set.of("SIGNED", "PERFORMING", "COMPLETED");

    private final JdbcTemplate jdbc;
    private final CrmAccountService accountService;
    private final CrmOpportunityService opportunityService;
    private final CrmQuoteService quoteService;
    private final CrmContractService contractService;

    public CrmAccount360Service(JdbcTemplate jdbc, CrmAccountService accountService,
                                CrmOpportunityService opportunityService,
                                CrmQuoteService quoteService, CrmContractService contractService) {
        this.jdbc = jdbc;
        this.accountService = accountService;
        this.opportunityService = opportunityService;
        this.quoteService = quoteService;
        this.contractService = contractService;
    }

    /**
     * 处理视图，入参依次为账号。
     *
     * @param accountId 账号
     *
     * @return 视图
     */
    public Account360 view(String accountId) {
        String tenantId = CrmSupport.requireTenant();
        AccountRow account = accountService.requireAccount(tenantId, accountId);
        List<Opportunity> opportunities = opportunityRows(tenantId, accountId).stream()
                .map(opportunityService::toOpportunity).toList();
        List<Quote> quotes = quoteRows(tenantId, accountId).stream()
                .map(row -> quoteService.toQuote(row, null)).toList();
        List<Contract> contracts = contractRows(tenantId, accountId).stream()
                .map(row -> contractService.toContract(row, null, null)).toList();

        int openOpportunityCount = 0;
        BigDecimal openAmount = CrmSupport.ZERO_AMOUNT;
        BigDecimal wonAmount = CrmSupport.ZERO_AMOUNT;
        for (Opportunity opportunity : opportunities) {
            if (OPEN_STAGES.contains(opportunity.stage())) {
                openOpportunityCount++;
                openAmount = openAmount.add(opportunity.amount());
            } else if ("WON".equals(opportunity.stage())) {
                wonAmount = wonAmount.add(opportunity.amount());
            }
        }
        BigDecimal approvedQuoteAmount = CrmSupport.ZERO_AMOUNT;
        for (Quote quote : quotes) {
            if ("APPROVED".equals(quote.status())) {
                approvedQuoteAmount = approvedQuoteAmount.add(quote.totalAmount());
            }
        }
        BigDecimal signedContractAmount = CrmSupport.ZERO_AMOUNT;
        for (Contract contract : contracts) {
            if (SIGNED_CONTRACT_STATUSES.contains(contract.status())) {
                signedContractAmount = signedContractAmount.add(contract.amount());
            }
        }
        Account360Stats stats = new Account360Stats(opportunities.size(), openOpportunityCount,
                CrmSupport.amount(openAmount), CrmSupport.amount(wonAmount), quotes.size(),
                CrmSupport.amount(approvedQuoteAmount), contracts.size(),
                CrmSupport.amount(signedContractAmount));

        return new Account360(accountService.toAccount(account),
                accountService.contacts(accountId), accountService.activities(accountId, "50"),
                stats, opportunities, quotes, contracts, invoiceSnapshots(tenantId, accountId),
                orderSnapshots(tenantId, accountId));
    }

    private List<OpportunityRow> opportunityRows(String tenantId, String accountId) {
        if (CrmSupport.trimToNull(accountId) == null) {
            throw ApiException.badRequest("客户 ID 不能为空");
        }
        return jdbc.query("""
                        SELECT id, tenant_id, opportunity_no, name, account_id, account_name, lead_id, stage, amount,
                               probability, forecast_amount, currency, expected_close_date, owner_id, owner_name,
                               competitor, win_reason, loss_reason, closed_at, remark, created_by, created_at,
                               updated_at FROM crm_opportunity WHERE tenant_id = ? AND account_id = ?
                        ORDER BY opportunity_no
                        """, CrmRepository.OPPORTUNITY_MAPPER, tenantId, accountId);
    }

    private List<QuoteRow> quoteRows(String tenantId, String accountId) {
        return jdbc.query("""
                        SELECT id, tenant_id, quote_no, quote_version, latest, name, account_id, account_name,
                               opportunity_id, opportunity_name, status, currency, subtotal_amount, discount_rate,
                               discount_amount, total_amount, valid_until, owner_id, owner_name, approval_note,
                               approved_by, approved_at, reject_reason, converted_contract_id, remark, created_by,
                               created_at,
                               updated_at FROM crm_quote WHERE tenant_id = ? AND account_id = ? AND latest = TRUE
                        ORDER BY quote_no
                        """, CrmRepository.QUOTE_MAPPER, tenantId, accountId);
    }

    private List<ContractRow> contractRows(String tenantId, String accountId) {
        return jdbc.query("""
                        SELECT id, tenant_id, contract_no, name, account_id, account_name, opportunity_id, quote_id,
                               grc_contract_id, amount, currency, status, owner_id, owner_name, sign_date,
                               start_date, end_date, signed_by, signed_at, terminated_reason, remark, created_by,
                               created_at, updated_at,
                               grc_sync_status FROM crm_sales_contract WHERE tenant_id = ? AND account_id = ?
                        ORDER BY contract_no
                        """, CrmRepository.CONTRACT_MAPPER, tenantId, accountId);
    }

    private List<InvoiceSnapshot> invoiceSnapshots(String tenantId, String accountId) {
        return jdbc.query("""
                        SELECT id, tenant_id, account_id, invoice_no, invoice_date, amount, paid_amount, currency,
                               status, source_system, synced_at, source_id, source_event_id, source_revision,
                               updated_at FROM crm_account_invoice_snapshot
                        WHERE tenant_id = ? AND account_id = ? ORDER BY invoice_date DESC
                        """, CrmRepository.INVOICE_MAPPER, tenantId, accountId).stream()
                .map(this::toInvoice).toList();
    }

    /**
     * 订单来自本域销售订单（SoR = CRM），履约状态汇总自发货/签收；不再读取 SCM 假快照。
     */
    private List<OrderSnapshot> orderSnapshots(String tenantId, String accountId) {
        return jdbc.query("""
                        SELECT id, order_no, order_date, total_amount, currency, status, updated_at
                        FROM crm_sales_order
                        WHERE tenant_id = ? AND account_id = ?
                        ORDER BY order_date DESC, order_no DESC
                        """, (rs, index) -> new OrderSnapshotRow(rs.getString("id"),
                        rs.getString("order_no"), rs.getDate("order_date") == null ? null
                        : rs.getDate("order_date").toLocalDate(),
                        rs.getBigDecimal("total_amount"), rs.getString("currency"),
                        rs.getString("status"), "CRM", rs.getTimestamp("updated_at")),
                tenantId, accountId).stream()
                .map(this::toOrder).toList();
    }

    private InvoiceSnapshot toInvoice(InvoiceSnapshotRow row) {
        return new InvoiceSnapshot(row.id(), row.invoiceNo(),
                CrmSupport.dateText(row.invoiceDate()), CrmSupport.amount(row.amount()),
                CrmSupport.amount(row.paidAmount()), row.currency(), row.status(),
                row.sourceSystem(), CrmSupport.iso(row.syncedAt()));
    }

    private OrderSnapshot toOrder(OrderSnapshotRow row) {
        return new OrderSnapshot(row.id(), row.orderNo(), CrmSupport.dateText(row.orderDate()),
                CrmSupport.amount(row.amount()), row.currency(), row.status(), row.sourceSystem(),
                CrmSupport.iso(row.syncedAt()));
    }
}
