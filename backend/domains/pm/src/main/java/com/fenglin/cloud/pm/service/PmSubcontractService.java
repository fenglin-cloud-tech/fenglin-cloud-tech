package com.fenglin.cloud.pm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.pm.dao.PmConstructionRepository;
import com.fenglin.cloud.pm.dao.PmConstructionRepository.SubcontractMeasurementRow;
import com.fenglin.cloud.pm.dao.PmConstructionRepository.SubcontractRow;
import com.fenglin.cloud.pm.dao.PmConstructionRepository.SubcontractSettlementRow;
import com.fenglin.cloud.pm.dao.PmRepository.ProjectRow;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.Subcontract;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractMeasurement;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractMeasurementRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractSettlement;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractSettlementRequest;
import com.fenglin.cloud.pm.event.PmTopics;

/**
 * 分包计量与结算：分包合同台账、按计量期计量、结算与质保金，结算确认后发布应付请求事件。
 *
 * <p>关键控制：</p>
 * <ul>
 *   <li>分包合同累计金额不得超过项目预算与主合同金额；</li>
 *   <li>同一分包合同同一计量期只允许一次计量，累计计量不得超过分包合同金额；</li>
 *   <li>累计结算不得超过已确认计量金额，且不得超过分包合同金额；</li>
 *   <li>结算确认同事务发布 {@code fl.pm.settlement.confirmed.v1}，由财务应付域幂等生成应付发票。</li>
 * </ul>
 */
@Service
public class PmSubcontractService {

    private static final BigDecimal DEFAULT_RETENTION = new BigDecimal("0.05");
    private static final BigDecimal MAX_RETENTION = new BigDecimal("0.20");
    private static final BigDecimal DEFAULT_TAX_RATE = new BigDecimal("0.13");

    private final JdbcTemplate jdbc;
    private final PmProjectService projectService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public PmSubcontractService(JdbcTemplate jdbc, PmProjectService projectService,
                                DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.projectService = projectService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 分包合同

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<Subcontract> subcontracts(String projectId) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, subcontract_no, contract_id, supplier_id, supplier_name,
                               name, contract_amount, retention_rate, measured_amount, settled_amount, signed_on,
                               status, remark, created_by, created_at,
                               updated_at FROM pm_subcontract WHERE tenant_id = ? AND project_id = ?
                        ORDER BY subcontract_no
                        """, PmConstructionRepository.SUBCONTRACT_MAPPER, tenantId, projectId)
                .stream().map(this::toSubcontract).toList();
    }

    /**
     * 创建相关数据，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Subcontract createSubcontract(String projectId, SubcontractRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String name = PmSupport.requireText(request.name(), "分包合同名称");
        String supplierName = PmSupport.requireText(request.supplierName(), "分包供应商");
        BigDecimal contractAmount = PmSupport.requirePositiveAmount(request.contractAmount(),
                "分包合同金额");
        BigDecimal retentionRate = request.retentionRate() == null ? DEFAULT_RETENTION
                : PmSupport.ratio(request.retentionRate(), "质保金比例");
        if (retentionRate.compareTo(MAX_RETENTION) > 0) {
            throw ApiException.badRequest("分包质保金比例不得超过 20%");
        }
        BigDecimal committed = jdbc.queryForObject("""
                SELECT COALESCE(SUM(contract_amount), 0) FROM pm_subcontract
                WHERE tenant_id = ? AND project_id = ? AND status = 'ACTIVE'
                """, BigDecimal.class, tenantId, projectId);
        BigDecimal used = committed == null ? PmSupport.ZERO_AMOUNT : committed;
        if (project.budgetAmount().signum() > 0
                && used.add(contractAmount).compareTo(project.budgetAmount()) > 0) {
            throw PmSupport.conflict("分包合同累计金额超过项目预算 " + project.budgetAmount()
                    + "，已签订 " + PmSupport.amount(used));
        }
        if (project.contractAmount().signum() > 0
                && used.add(contractAmount).compareTo(project.contractAmount()) > 0) {
            throw PmSupport.conflict("分包合同累计金额超过主合同金额 " + project.contractAmount());
        }
        String subcontractNo = PmSupport.trimToNull(request.subcontractNo());
        if (subcontractNo == null) {
            subcontractNo = nextNo("pm_subcontract", "subcontract_no", "SUB", tenantId);
        }
        String contractId = PmSupport.trimToNull(request.contractId());
        if (contractId != null) {
            List<Map<String, Object>> contracts = jdbc.queryForList("""
                    SELECT project_id, status FROM pm_project_contract
                    WHERE tenant_id = ? AND contract_id = ?
                    """, tenantId, contractId);
            if (contracts.isEmpty()) {
                throw ApiException.badRequest("合同不存在或尚未同步到项目域：" + contractId);
            }
            Object contractProject = contracts.get(0).get("project_id");
            if (contractProject != null
                    && !projectId.equals(String.valueOf(contractProject))) {
                throw ApiException.badRequest("合同不属于该项目：" + contractId);
            }
        }
        String id = PmSupport.id("sub");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_subcontract (id, tenant_id, project_id, subcontract_no,
                        contract_id, supplier_id, supplier_name, name, contract_amount,
                        retention_rate, measured_amount, settled_amount, signed_on, status, remark,
                        created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, 'ACTIVE', ?, ?, ?, ?)
                    """, id, tenantId, projectId, subcontractNo, contractId,
                    PmSupport.trimToNull(request.supplierId()), supplierName, name, contractAmount,
                    retentionRate, PmSupport.date(request.signedOn(), "签订日期", LocalDate.now()),
                    PmSupport.trimToNull(request.remark()), PmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("分包合同编号已存在：" + subcontractNo);
        }
        audit(tenantId, "PM_SUBCONTRACT_CREATE", id,
                "项目 " + project.projectNo() + " 新增分包合同 " + subcontractNo);
        return toSubcontract(requireSubcontractRow(tenantId, id));
    }

    // ---------------------------------------------------------------- 分包计量

    /**
     * 处理相关数据，入参依次为subcontractId 入参。
     *
     * @param subcontractId subcontractId 入参
     *
     * @return 相关数据
     */
    public List<SubcontractMeasurement> measurements(String subcontractId) {
        String tenantId = PmSupport.requireTenant();
        SubcontractRow subcontract = requireSubcontractRow(tenantId, subcontractId);
        projectService.requireProject(tenantId, subcontract.projectId());
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, subcontract_id, measure_no, period_no, quantity, amount,
                               retention_amount, payable_amount, status, measured_on, remark, created_by, created_at,
                               updated_at FROM pm_subcontract_measurement
                        WHERE tenant_id = ? AND subcontract_id = ? ORDER BY period_no DESC
                        """, PmConstructionRepository.SUBCONTRACT_MEASUREMENT_MAPPER, tenantId,
                        subcontractId).stream().map(this::toMeasurement).toList();
    }

    @Transactional
    public SubcontractMeasurement createMeasurement(String subcontractId,
                                                     SubcontractMeasurementRequest request) {
        String tenantId = PmSupport.requireTenant();
        SubcontractRow subcontract = requireActiveSubcontract(tenantId, subcontractId);
        String period = PmSupport.period(request.period(), "计量期");
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_subcontract_measurement
                WHERE tenant_id = ? AND subcontract_id = ? AND period_no = ?
                """, Integer.class, tenantId, subcontractId, period);
        if (existing != null && existing > 0) {
            throw PmSupport.conflict("分包合同 " + subcontract.subcontractNo() + " 在 " + period
                    + " 已计量，请勿重复计量");
        }
        BigDecimal amount = PmSupport.requirePositiveAmount(request.amount(), "分包计量金额");
        BigDecimal quantity = PmSupport.nonNegativeQuantity(request.quantity(), "分包工程量");
        assertMeasuredCap(tenantId, subcontract, amount);
        BigDecimal retentionRate = subcontract.retentionRate();
        BigDecimal retentionAmount = PmSupport.amount(amount.multiply(retentionRate));
        BigDecimal payableAmount = PmSupport.amount(amount.subtract(retentionAmount));
        String id = PmSupport.id("sme");
        String measureNo = nextNo("pm_subcontract_measurement", "measure_no", "SM", tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_subcontract_measurement (id, tenant_id, project_id,
                        subcontract_id, measure_no, period_no, quantity, amount, retention_amount,
                        payable_amount, status, measured_on, remark, created_by, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?)
                    """, id, tenantId, subcontract.projectId(), subcontractId, measureNo, period,
                    quantity, amount, retentionAmount, payableAmount,
                    PmSupport.date(request.measuredOn(), "计量日期", LocalDate.now()),
                    PmSupport.trimToNull(request.remark()), PmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("分包合同 " + subcontract.subcontractNo() + " 在 " + period
                    + " 已计量，请勿重复计量");
        }
        audit(tenantId, "PM_SUBCONTRACT_MEASURE_CREATE", id,
                "分包合同 " + subcontract.subcontractNo() + " 新增计量 " + measureNo);
        return toMeasurement(requireMeasurementRow(tenantId, id));
    }

    /**
     * 确认相关数据，入参依次为measurementId 入参。
     *
     * @param measurementId measurementId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public SubcontractMeasurement confirmMeasurement(String measurementId) {
        String tenantId = PmSupport.requireTenant();
        SubcontractMeasurementRow row = requireMeasurementRow(tenantId, measurementId);
        if (!"DRAFT".equals(row.status())) {
            throw PmSupport.conflict("只有草稿分包计量可以确认，当前状态："
                    + PmSupport.confirmationStatusLabel(row.status()));
        }
        SubcontractRow subcontract = requireActiveSubcontract(tenantId, row.subcontractId());
        assertMeasuredCap(tenantId, subcontract, row.amount());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_subcontract_measurement SET status = 'CONFIRMED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, tenantId, measurementId);
        if (updated == 0) {
            throw PmSupport.conflict("分包计量状态已变化，请刷新后重试");
        }
        jdbc.update("""
                UPDATE pm_subcontract SET measured_amount = measured_amount + ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, row.amount(), now, tenantId, row.subcontractId());
        SubcontractMeasurementRow confirmed = requireMeasurementRow(tenantId, measurementId);
        publishSubcontractMeasured(tenantId, subcontract, confirmed);
        audit(tenantId, "PM_SUBCONTRACT_MEASURE_CONFIRM", measurementId,
                "分包计量确认 " + confirmed.measureNo() + "，金额 " + confirmed.amount());
        return toMeasurement(confirmed);
    }

    // ---------------------------------------------------------------- 分包结算

    /**
     * 处理相关数据，入参依次为subcontractId 入参。
     *
     * @param subcontractId subcontractId 入参
     *
     * @return 相关数据
     */
    public List<SubcontractSettlement> settlements(String subcontractId) {
        String tenantId = PmSupport.requireTenant();
        SubcontractRow subcontract = requireSubcontractRow(tenantId, subcontractId);
        projectService.requireProject(tenantId, subcontract.projectId());
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, subcontract_id, settlement_no, period_no, amount,
                               deduction_amount, retention_rate, retention_amount, payable_amount, status,
                               confirmed_by, confirmed_at, remark, created_by, created_at,
                               updated_at FROM pm_subcontract_settlement
                        WHERE tenant_id = ? AND subcontract_id = ? ORDER BY period_no DESC
                        """, PmConstructionRepository.SUBCONTRACT_SETTLEMENT_MAPPER, tenantId,
                        subcontractId).stream().map(this::toSettlement).toList();
    }

    @Transactional
    public SubcontractSettlement createSettlement(String subcontractId,
                                                  SubcontractSettlementRequest request) {
        String tenantId = PmSupport.requireTenant();
        SubcontractRow subcontract = requireActiveSubcontract(tenantId, subcontractId);
        String period = PmSupport.period(request.period(), "结算期");
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_subcontract_settlement
                WHERE tenant_id = ? AND subcontract_id = ? AND period_no = ?
                """, Integer.class, tenantId, subcontractId, period);
        if (existing != null && existing > 0) {
            throw PmSupport.conflict("分包合同 " + subcontract.subcontractNo() + " 在 " + period
                    + " 已结算，请勿重复结算");
        }
        BigDecimal measured = confirmedMeasured(tenantId, subcontractId);
        BigDecimal settled = settledAmount(tenantId, subcontractId);
        BigDecimal amount = request.amount() == null
                ? PmSupport.amount(measured.subtract(settled))
                : PmSupport.requirePositiveAmount(request.amount(), "结算金额");
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("当前没有可结算的已确认计量金额");
        }
        BigDecimal deduction = PmSupport.nonNegativeAmount(request.deductionAmount(), "扣款金额");
        BigDecimal retentionRate = request.retentionRate() == null ? subcontract.retentionRate()
                : PmSupport.ratio(request.retentionRate(), "质保金比例");
        if (retentionRate.compareTo(MAX_RETENTION) > 0) {
            throw ApiException.badRequest("分包质保金比例不得超过 20%");
        }
        BigDecimal retention = PmSupport.amount(amount.multiply(retentionRate));
        BigDecimal payable = PmSupport.amount(amount.subtract(deduction).subtract(retention));
        if (payable.signum() < 0) {
            throw ApiException.badRequest("扣款与质保金合计超过结算金额");
        }
        if (settled.add(amount).compareTo(measured) > 0) {
            throw PmSupport.conflict("结算金额超过已确认计量金额 " + measured + "，已结算 "
                    + settled + "，本次 " + amount);
        }
        if (settled.add(amount).compareTo(subcontract.contractAmount()) > 0) {
            throw PmSupport.conflict("累计结算超过分包合同金额 " + subcontract.contractAmount());
        }
        String id = PmSupport.id("sst");
        String settlementNo = nextNo("pm_subcontract_settlement", "settlement_no", "ST", tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_subcontract_settlement (id, tenant_id, project_id, subcontract_id,
                        settlement_no, period_no, amount, deduction_amount, retention_rate,
                        retention_amount, payable_amount, status, confirmed_by, confirmed_at,
                        remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', NULL, NULL, ?, ?, ?, ?)
                    """, id, tenantId, subcontract.projectId(), subcontractId, settlementNo, period,
                    amount, deduction, retentionRate, retention, payable,
                    PmSupport.trimToNull(request.remark()), PmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("分包合同 " + subcontract.subcontractNo() + " 在 " + period
                    + " 已结算，请勿重复结算");
        }
        audit(tenantId, "PM_SUBCONTRACT_SETTLE_CREATE", id,
                "分包合同 " + subcontract.subcontractNo() + " 新增结算 " + settlementNo);
        return toSettlement(requireSettlementRow(tenantId, id));
    }

    /**
     * 确认相关数据，入参依次为settlementId 入参。
     *
     * @param settlementId settlementId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public SubcontractSettlement confirmSettlement(String settlementId) {
        String tenantId = PmSupport.requireTenant();
        SubcontractSettlementRow row = requireSettlementRow(tenantId, settlementId);
        if (!"DRAFT".equals(row.status())) {
            throw PmSupport.conflict("只有草稿分包结算可以确认，当前状态："
                    + PmSupport.confirmationStatusLabel(row.status()));
        }
        SubcontractRow subcontract = requireActiveSubcontract(tenantId, row.subcontractId());
        BigDecimal measured = confirmedMeasured(tenantId, row.subcontractId());
        BigDecimal settled = settledAmount(tenantId, row.subcontractId());
        if (settled.add(row.amount()).compareTo(measured) > 0) {
            throw PmSupport.conflict("结算金额超过已确认计量金额 " + measured + "，已结算 " + settled);
        }
        if (settled.add(row.amount()).compareTo(subcontract.contractAmount()) > 0) {
            throw PmSupport.conflict("累计结算超过分包合同金额 " + subcontract.contractAmount());
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_subcontract_settlement SET status = 'CONFIRMED', confirmed_by = ?,
                    confirmed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, PmSupport.operatorId(), now, now, tenantId, settlementId);
        if (updated == 0) {
            throw PmSupport.conflict("分包结算状态已变化，请刷新后重试");
        }
        jdbc.update("""
                UPDATE pm_subcontract SET settled_amount = settled_amount + ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, row.amount(), now, tenantId, row.subcontractId());
        SubcontractSettlementRow confirmed = requireSettlementRow(tenantId, settlementId);
        publishSettlementConfirmed(tenantId, subcontract, confirmed);
        audit(tenantId, "PM_SUBCONTRACT_SETTLE_CONFIRM", settlementId,
                "分包结算确认 " + confirmed.settlementNo() + "，应付 "
                        + confirmed.payableAmount());
        return toSettlement(confirmed);
    }

    // ---------------------------------------------------------------- 内部方法

    private void assertMeasuredCap(String tenantId, SubcontractRow subcontract,
                                   BigDecimal current) {
        BigDecimal confirmed = confirmedMeasured(tenantId, subcontract.id());
        if (confirmed.add(current).compareTo(subcontract.contractAmount()) > 0) {
            throw PmSupport.conflict("分包累计计量超过分包合同金额 " + subcontract.contractAmount()
                    + "，已确认 " + confirmed + "，本次 " + current);
        }
    }

    private BigDecimal confirmedMeasured(String tenantId, String subcontractId) {
        BigDecimal value = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM pm_subcontract_measurement
                WHERE tenant_id = ? AND subcontract_id = ? AND status = 'CONFIRMED'
                """, BigDecimal.class, tenantId, subcontractId);
        return PmSupport.amount(value);
    }

    private BigDecimal settledAmount(String tenantId, String subcontractId) {
        BigDecimal value = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM pm_subcontract_settlement
                WHERE tenant_id = ? AND subcontract_id = ? AND status = 'CONFIRMED'
                """, BigDecimal.class, tenantId, subcontractId);
        return PmSupport.amount(value);
    }

    private SubcontractRow requireActiveSubcontract(String tenantId, String subcontractId) {
        SubcontractRow row = requireSubcontractRow(tenantId, subcontractId);
        if (!"ACTIVE".equals(row.status())) {
            throw PmSupport.conflict("分包合同不是履约中状态："
                    + PmSupport.subcontractStatusLabel(row.status()));
        }
        return row;
    }

    private SubcontractRow requireSubcontractRow(String tenantId, String subcontractId) {
        return jdbc.query("SELECT id, tenant_id, project_id, subcontract_no, contract_id, supplier_id, "
                + "supplier_name, name, contract_amount, retention_rate, measured_amount, settled_amount, signed_on, "
                + "status, remark, created_by, created_at, "
                + "updated_at FROM pm_subcontract WHERE tenant_id = ? AND id = ?",
                        PmConstructionRepository.SUBCONTRACT_MAPPER, tenantId, subcontractId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("分包合同不存在：" + subcontractId));
    }

    private SubcontractMeasurementRow requireMeasurementRow(String tenantId, String measurementId) {
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, subcontract_id, measure_no, period_no, quantity, amount,
                               retention_amount, payable_amount, status, measured_on, remark, created_by, created_at,
                               updated_at FROM pm_subcontract_measurement WHERE tenant_id = ? AND id = ?
                        """, PmConstructionRepository.SUBCONTRACT_MEASUREMENT_MAPPER, tenantId,
                        measurementId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("分包计量不存在：" + measurementId));
    }

    private SubcontractSettlementRow requireSettlementRow(String tenantId, String settlementId) {
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, subcontract_id, settlement_no, period_no, amount,
                               deduction_amount, retention_rate, retention_amount, payable_amount, status,
                               confirmed_by, confirmed_at, remark, created_by, created_at,
                               updated_at FROM pm_subcontract_settlement WHERE tenant_id = ? AND id = ?
                        """, PmConstructionRepository.SUBCONTRACT_SETTLEMENT_MAPPER, tenantId,
                        settlementId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("分包结算不存在：" + settlementId));
    }

    private String nextNo(String table, String column, String prefix, String tenantId) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsNo(table, column, tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsNo(String table, String column, String tenantId, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?"
                + " AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private void publishSubcontractMeasured(String tenantId, SubcontractRow subcontract,
                                            SubcontractMeasurementRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", subcontract.projectId());
        payload.put("subcontractId", subcontract.id());
        payload.put("subcontractNo", subcontract.subcontractNo());
        payload.put("measurementId", row.id());
        payload.put("measureNo", row.measureNo());
        payload.put("tenantId", tenantId);
        payload.put("period", row.period());
        payload.put("amount", PmSupport.amount(row.amount()));
        payload.put("retentionAmount", PmSupport.amount(row.retentionAmount()));
        payload.put("payableAmount", PmSupport.amount(row.payableAmount()));
        payload.put("currency", PmSupport.CURRENCY);
        payload.put("measuredOn", PmSupport.dateText(row.measuredOn()));
        eventPublisher.publish(PmTopics.SUBCONTRACT_MEASUREMENT_CONFIRMED,
                PmTopics.SUBCONTRACT_MEASUREMENT_CONFIRMED, payload);
    }

    /**
     * 结算确认事件：载荷同时携带财务应付建单所需字段（供应商、含税/不含税金额、税率），
     * FIN 以 source=PM_SUBCONTRACT_SETTLEMENT、source_ref=settlementId 幂等生成应付发票。
     */
    private void publishSettlementConfirmed(String tenantId, SubcontractRow subcontract,
                                             SubcontractSettlementRow row) {
        BigDecimal payable = PmSupport.amount(row.payableAmount());
        BigDecimal amountNet = payable.divide(BigDecimal.ONE.add(DEFAULT_TAX_RATE), 2,
                RoundingMode.HALF_UP);
        BigDecimal taxAmount = payable.subtract(amountNet);
        LocalDate confirmedOn = row.confirmedAt() == null ? LocalDate.now()
                : row.confirmedAt().toInstant().atZone(ZoneOffset.UTC).toLocalDate();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", subcontract.projectId());
        payload.put("subcontractId", subcontract.id());
        payload.put("subcontractNo", subcontract.subcontractNo());
        payload.put("settlementId", row.id());
        payload.put("settlementNo", row.settlementNo());
        payload.put("tenantId", tenantId);
        payload.put("period", row.period());
        payload.put("amount", PmSupport.amount(row.amount()));
        payload.put("deductionAmount", PmSupport.amount(row.deductionAmount()));
        payload.put("retentionRate", row.retentionRate());
        payload.put("retentionAmount", PmSupport.amount(row.retentionAmount()));
        payload.put("payableAmount", payable);
        payload.put("amountNet", amountNet);
        payload.put("taxRate", DEFAULT_TAX_RATE);
        payload.put("taxAmount", taxAmount);
        payload.put("currency", PmSupport.CURRENCY);
        payload.put("supplierId", subcontract.supplierId());
        payload.put("supplierName", subcontract.supplierName());
        payload.put("confirmedBy", row.confirmedBy());
        payload.put("confirmedAt", PmSupport.iso(row.confirmedAt()));
        payload.put("payableOn", PmSupport.dateText(confirmedOn));
        eventPublisher.publish(PmTopics.SETTLEMENT_CONFIRMED, PmTopics.SETTLEMENT_CONFIRMED,
                payload);
    }

    private Subcontract toSubcontract(SubcontractRow row) {
        BigDecimal remaining = row.contractAmount().subtract(row.measuredAmount());
        return new Subcontract(row.id(), row.projectId(), row.subcontractNo(), row.contractId(),
                row.supplierId(), row.supplierName(), row.name(),
                PmSupport.amount(row.contractAmount()), row.retentionRate(),
                PmSupport.amount(row.measuredAmount()), PmSupport.amount(row.settledAmount()),
                PmSupport.amount(remaining), PmSupport.dateText(row.signedOn()), row.status(),
                PmSupport.subcontractStatusLabel(row.status()), row.remark(),
                PmSupport.iso(row.createdAt()), PmSupport.iso(row.updatedAt()));
    }

    private SubcontractMeasurement toMeasurement(SubcontractMeasurementRow row) {
        return new SubcontractMeasurement(row.id(), row.projectId(), row.subcontractId(),
                row.measureNo(), row.period(), row.quantity(), PmSupport.amount(row.amount()),
                PmSupport.amount(row.retentionAmount()), PmSupport.amount(row.payableAmount()),
                row.status(), PmSupport.confirmationStatusLabel(row.status()),
                PmSupport.dateText(row.measuredOn()), row.remark(),
                PmSupport.iso(row.createdAt()), PmSupport.iso(row.updatedAt()));
    }

    private SubcontractSettlement toSettlement(SubcontractSettlementRow row) {
        return new SubcontractSettlement(row.id(), row.projectId(), row.subcontractId(),
                row.settlementNo(), row.period(), PmSupport.amount(row.amount()),
                PmSupport.amount(row.deductionAmount()), PmSupport.amount(row.retentionAmount()),
                PmSupport.amount(row.payableAmount()), row.status(),
                PmSupport.confirmationStatusLabel(row.status()), row.confirmedBy(),
                PmSupport.iso(row.confirmedAt()), row.remark(),
                PmSupport.iso(row.createdAt()), PmSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "pm_subcontract",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
