package com.fenglin.cloud.grc.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.grc.event.GrcTopics;

/**
 * GRC 合同跨域内部服务（C5/C6）：
 * CRM 以 GRC 为合同 SoR 时，通过内部接口创建/提交/签署/生效合同；
 * 合同生效后发布 {@code fl.grc.contract.effective.v1} 驱动 FIN 应收计划与 PM 项目合同。
 *
 * <p>按 {@code crm_contract_id} 幂等，重复创建返回同一 GRC 合同；状态迁移幂等。</p>
 */
@Service
public class GrcInternalService {

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;

    public GrcInternalService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 创建客户，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 客户
     */
    @Transactional
    public Map<String, Object> createFromCrm(Map<String, Object> request) {
        String tenantId = GrcSupport.requireTenant();
        String crmContractId = text(request.get("crmContractId"));
        if (crmContractId.isBlank()) {
            throw ApiException.badRequest("crmContractId 不能为空");
        }
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, contract_no, amount, currency FROM grc_contract
                WHERE tenant_id = ? AND crm_contract_id = ?
                """, tenantId, crmContractId);
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            return Map.of("id", row.get("id"), "contractNo", row.get("contract_no"),
                    "amount", row.get("amount"), "currency", row.get("currency"),
                    "duplicated", true);
        }
        String name = text(request.get("name"));
        BigDecimal amount = money(request.get("amount"));
        if (name.isBlank() || amount.signum() < 0) {
            throw ApiException.badRequest("合同名称与金额不能为空");
        }
        Map<String, Object> type = resolveType(tenantId, text(request.get("typeCode")));
        String counterpartyName = text(request.get("counterpartyName"));
        if (counterpartyName.isBlank()) {
            throw ApiException.badRequest("counterpartyName 不能为空");
        }
        Map<String, Object> counterparty = resolveCounterparty(tenantId, counterpartyName);
        String contractNo = text(request.get("contractNo"));
        if (contractNo.isBlank()) {
            contractNo = nextContractNo(tenantId);
        } else if (existsContractNo(tenantId, contractNo)) {
            contractNo = contractNo + "-" + crmContractId.substring(Math.max(0,
                    crmContractId.length() - 4));
        }
        String id = GrcSupport.id("ctr");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO grc_contract (id, tenant_id, contract_no, name, type_id, type_code,
                    type_name, counterparty_id, counterparty_name, counterparty_type, amount,
                    currency, start_date, end_date, owner_id, owner_name, status, remark,
                    crm_contract_id, project_id, tax_rate, payment_terms, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, contractNo, name, type.get("id"), type.get("code"),
                type.get("name"), counterparty.get("id"), counterparty.get("name"),
                counterparty.get("type"), amount, currency(request.get("currency")),
                date(request.get("startDate"), LocalDate.now()),
                date(request.get("endDate"), LocalDate.now().plusYears(1)),
                GrcSupport.operatorId(), defaultIfBlank(text(request.get("ownerName")),
                        GrcSupport.operatorName()), trim(request.get("remark")), crmContractId,
                trim(request.get("projectId")), rate(request.get("taxRate")),
                trim(request.get("paymentTerms")), now, now);
        publishCreated(id, tenantId, contractNo, name);
        return Map.of("id", id, "contractNo", contractNo, "amount", amount,
                "currency", currency(request.get("currency")), "duplicated", false);
    }

    /**
     * 提交相关数据，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> submit(String contractId) {
        String tenantId = GrcSupport.requireTenant();
        Map<String, Object> row = require(tenantId, contractId);
        if ("DRAFT".equals(row.get("status"))) {
            jdbc.update("""
                    UPDATE grc_contract SET status = 'PENDING', updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                    """, Timestamp.from(Instant.now()), tenantId, contractId);
        }
        return view(tenantId, contractId);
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
    public Map<String, Object> sign(String contractId, Map<String, Object> request) {
        String tenantId = GrcSupport.requireTenant();
        Map<String, Object> row = require(tenantId, contractId);
        if ("SIGNED".equals(row.get("status")) || "PERFORMING".equals(row.get("status"))) {
            return view(tenantId, contractId);
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE grc_contract SET status = 'SIGNED', signed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, contractId);
        jdbc.update("""
                INSERT INTO grc_contract_signature (id, tenant_id, contract_id, sign_type,
                    signer_id, signer_name, signed_at, remark, created_at)
                VALUES (?, ?, ?, 'INTERNAL', ?, ?, ?, ?, ?)
                """, GrcSupport.id("sig"), tenantId, contractId, GrcSupport.operatorId(),
                GrcSupport.operatorName(), now,
                request == null ? null : trim(request.get("remark")), now);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contractId", contractId);
        payload.put("contractNo", row.get("contract_no"));
        payload.put("contractName", row.get("name"));
        payload.put("tenantId", tenantId);
        payload.put("signType", "INTERNAL");
        payload.put("signerName", GrcSupport.operatorName());
        payload.put("signedAt", now.toInstant().toString());
        payload.put("amount", row.get("amount"));
        payload.put("currency", row.get("currency"));
        payload.put("counterpartyName", row.get("counterparty_name"));
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.CONTRACT_SIGNED, GrcTopics.CONTRACT_SIGNED, payload);
        return view(tenantId, contractId);
    }

    /** 合同生效：SIGNED → PERFORMING，并发布生效事件（C6 的支点）。 */
    @Transactional
    public Map<String, Object> effective(String contractId) {
        String tenantId = GrcSupport.requireTenant();
        Map<String, Object> row = require(tenantId, contractId);
        if ("PERFORMING".equals(row.get("status"))) {
            return view(tenantId, contractId);
        }
        if (!"SIGNED".equals(row.get("status"))) {
            throw GrcSupport.conflict("只有已签署合同可以生效，当前状态：" + row.get("status"));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE grc_contract SET status = 'PERFORMING', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SIGNED'
                """, now, tenantId, contractId);
        Map<String, Object> fresh = require(tenantId, contractId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contractId", contractId);
        payload.put("contractNo", fresh.get("contract_no"));
        payload.put("contractName", fresh.get("name"));
        payload.put("tenantId", tenantId);
        payload.put("amount", fresh.get("amount"));
        payload.put("currency", fresh.get("currency"));
        payload.put("taxRate", fresh.get("tax_rate"));
        payload.put("paymentTerms", fresh.get("payment_terms"));
        payload.put("projectId", fresh.get("project_id"));
        payload.put("crmContractId", fresh.get("crm_contract_id"));
        payload.put("counterpartyName", fresh.get("counterparty_name"));
        payload.put("effectiveAt", LocalDate.now().toString());
        payload.put("revision", "1");
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.CONTRACT_EFFECTIVE, GrcTopics.CONTRACT_EFFECTIVE,
                payload);
        return view(tenantId, contractId);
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
    public Map<String, Object> terminate(String contractId, Map<String, Object> request) {
        String tenantId = GrcSupport.requireTenant();
        Map<String, Object> row = require(tenantId, contractId);
        if ("TERMINATED".equals(row.get("status")) || "ARCHIVED".equals(row.get("status"))) {
            return view(tenantId, contractId);
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE grc_contract SET status = 'TERMINATED', terminated_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, contractId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contractId", contractId);
        payload.put("contractNo", row.get("contract_no"));
        payload.put("tenantId", tenantId);
        payload.put("reason", request == null ? null : trim(request.get("reason")));
        payload.put("terminatedAt", now.toInstant().toString());
        payload.put("amount", row.get("amount"));
        payload.put("currency", row.get("currency"));
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.CONTRACT_TERMINATED, GrcTopics.CONTRACT_TERMINATED,
                payload);
        return view(tenantId, contractId);
    }

    // ---------------------------------------------------------------- 内部

    private Map<String, Object> resolveType(String tenantId, String typeCode) {
        List<Map<String, Object>> rows = typeCode.isBlank()
                ? jdbc.queryForList("""
                        SELECT id, code, name FROM grc_contract_type
                        WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY sort_order
                        """, tenantId)
                : jdbc.queryForList("""
                        SELECT id, code, name FROM grc_contract_type
                        WHERE tenant_id = ? AND status = 'ACTIVE' AND code = ?
                        """, tenantId, typeCode);
        if (rows.isEmpty() && !typeCode.isBlank()) {
            // CRM 默认使用 SALES；租户未配置该类型时回退到第一个启用类型，避免阻断合同主链
            rows = jdbc.queryForList("""
                    SELECT id, code, name FROM grc_contract_type
                    WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY sort_order
                    """, tenantId);
        }
        if (rows.isEmpty()) {
            throw ApiException.unprocessable("GRC 未配置可用的合同类型（code=" + typeCode + "）");
        }
        return rows.get(0);
    }

    private Map<String, Object> resolveCounterparty(String tenantId, String name) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, name, type FROM grc_counterparty
                WHERE tenant_id = ? AND name = ? AND status = 'ACTIVE'
                """, tenantId, name);
        if (!rows.isEmpty()) {
            return rows.get(0);
        }
        String id = GrcSupport.id("cp");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO grc_counterparty (id, tenant_id, code, name, type, status, remark,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?, ?, ?)
                """, id, tenantId, "CP-" + id.substring(Math.max(0, id.length() - 8)), name,
                "CRM 合同联动自动建档", now, now);
        return Map.of("id", id, "name", name, "type", "CUSTOMER");
    }

    private Map<String, Object> require(String tenantId, String contractId) {
        return jdbc.queryForList("""
                        SELECT id, contract_no, name, status, amount, currency, tax_rate,
                               payment_terms, project_id, crm_contract_id, counterparty_name,
                               updated_at
                        FROM grc_contract WHERE tenant_id = ? AND id = ?
                        """, tenantId, contractId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("合同不存在：" + contractId));
    }

    private Map<String, Object> view(String tenantId, String contractId) {
        Map<String, Object> row = new LinkedHashMap<>(require(tenantId, contractId));
        row.put("revision", "1");
        return row;
    }

    private void publishCreated(String contractId, String tenantId, String contractNo,
                                String name) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contractId", contractId);
        payload.put("contractNo", contractNo);
        payload.put("contractName", name);
        payload.put("tenantId", tenantId);
        payload.put("createdAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.CONTRACT_CREATED, GrcTopics.CONTRACT_CREATED, payload);
    }

    private boolean existsContractNo(String tenantId, String contractNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ? AND contract_no = ?
                """, Integer.class, tenantId, contractNo);
        return count != null && count > 0;
    }

    private String nextContractNo(String tenantId) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM grc_contract WHERE tenant_id = ?",
                Integer.class, tenantId);
        return "GRC-" + LocalDate.now().getYear() + "-"
                + String.format("%04d", (total == null ? 0 : total) + 1);
    }

    private static BigDecimal money(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(value));
    }

    private static BigDecimal rate(Object value) {
        if (value == null) {
            return new BigDecimal("0.13");
        }
        BigDecimal rate = new BigDecimal(String.valueOf(value));
        return rate.compareTo(BigDecimal.ONE) > 0
                ? rate.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP) : rate;
    }

    private static String currency(Object value) {
        String currency = trim(value);
        return currency == null ? "CNY" : currency;
    }

    private static LocalDate date(Object value, LocalDate fallback) {
        String text = trim(value);
        return text == null ? fallback : LocalDate.parse(text.substring(0, 10));
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String trim(Object value) {
        String text = text(value).trim();
        return text.isEmpty() ? null : text;
    }

    private static String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
