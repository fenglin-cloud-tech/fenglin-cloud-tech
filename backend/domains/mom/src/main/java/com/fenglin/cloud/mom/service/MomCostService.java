package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.CostCollectRow;
import com.fenglin.cloud.mom.dao.MomRepository.CostRunRow;
import com.fenglin.cloud.mom.dao.MomRepository.CostSettlementRow;
import com.fenglin.cloud.mom.dao.MomRepository.CostStandardLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.CostStandardRow;
import com.fenglin.cloud.mom.dao.MomRepository.CostVarianceRow;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dao.MomRepository.OrderRow;
import com.fenglin.cloud.mom.dao.MomRepository.WipBalanceRow;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostCollectRequest;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostCollection;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRun;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRunOrder;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRunRequest;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostSettlement;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostVariance;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostVarianceReport;
import com.fenglin.cloud.mom.dto.MomCostDtos.WipBalance;
import com.fenglin.cloud.mom.event.MomTopics;

/**
 * MOM-V01 制造成本核算：实际成本归集、在制品滚动、完工结转、差异分析与跨期结转。
 *
 * <p>结算按「工单 + 期间」滚动：上期期末在制自动转为本期期初；本期归集料/工/费后，
 * 按约当产量（本期完工数量 / 工单数量）在完工与在制之间分摊。只有工单全部完工、
 * 期末在制为 0 的期间才计算价差/量差等差异，避免部分完工时把在制成本误当差异。
 * 结算与差异通过事务性 Outbox 发布，供 FIN 生成生产成本凭证。</p>
 */
@Service
public class MomCostService {

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final MomWorkOrderService workOrders;
    private final MomCostStandardService standardService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public MomCostService(JdbcTemplate jdbc, MomSequence sequence,
                          MomMasterDataService masterData, MomWorkOrderService workOrders,
                          MomCostStandardService standardService,
                          DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.workOrders = workOrders;
        this.standardService = standardService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 实际成本归集

    /**
     * 处理相关数据，入参依次为订单标识、期间。
     *
     * @param orderId 订单标识
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public List<CostCollection> collections(String orderId, String period) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, collect_no, order_id, order_no, material_id, "
                + "material_code, plant_id, period_no, element, source_type, source_ref, component_material_id, "
                + "component_material_code, quantity, unit, rate, amount, currency, collected_by, collected_at, "
                + "remark, created_at FROM mom_cost_collect WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (orderId != null && !orderId.isBlank()) {
            sql.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        if (period != null && !period.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(MomSupport.period(period, "期间", null));
        }
        sql.append(" ORDER BY collected_at DESC, collect_no DESC");
        return jdbc.query(sql.toString(), MomRepository.COST_COLLECT_MAPPER, args.toArray())
                .stream().map(MomCostService::toCollection).toList();
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CostCollection collect(CostCollectRequest request) {
        String tenantId = MomSupport.requireTenant();
        OrderRow order = workOrders.requireOrder(tenantId,
                MomSupport.requireText(request.orderId(), "生产工单"));
        if ("DRAFT".equals(order.status()) || "CANCELLED".equals(order.status())) {
            throw MomSupport.conflict("草稿或已取消工单不能归集成本，当前状态：" + order.status());
        }
        String element = MomSupport.enumValue(request.element(), MomSupport.COST_ELEMENTS,
                "成本要素", null);
        String sourceType = MomSupport.enumValue(request.sourceType(), MomSupport.COST_SOURCES,
                "成本来源", "MANUAL");
        String sourceRef = MomSupport.requireText(request.sourceRef(), "来源单号");
        String period = MomSupport.period(request.period(), "归集期间", MomSupport.currentPeriod());
        BigDecimal quantity = MomSupport.nonNegative(request.quantity(), "数量/工时");
        BigDecimal rate = MomSupport.rate(request.rate());
        if (rate.signum() < 0) {
            throw ApiException.badRequest("费率不能为负数");
        }
        BigDecimal amount = request.amount() == null
                ? MomSupport.money(quantity.multiply(rate))
                : MomSupport.nonNegativeMoney(request.amount(), "归集金额");
        if (quantity.signum() <= 0 && amount.signum() <= 0) {
            throw ApiException.badRequest("归集数量与金额不能同时为 0");
        }
        String componentMaterialId = MomSupport.trimToNull(request.componentMaterialId());
        String componentCode = null;
        String unit = MomSupport.trimToNull(request.unit());
        if (componentMaterialId != null) {
            MaterialRow component = masterData.requireMaterial(tenantId, componentMaterialId);
            componentCode = component.code();
            unit = unit == null ? component.unit() : unit;
        }
        Integer duplicated = jdbc.queryForObject("""
                SELECT COUNT(*) FROM mom_cost_collect
                WHERE tenant_id = ? AND order_id = ? AND element = ? AND source_type = ?
                  AND source_ref = ?
                """, Integer.class, tenantId, order.id(), element, sourceType, sourceRef);
        if (duplicated != null && duplicated > 0) {
            throw MomSupport.conflict("成本已归集，禁止重复：" + order.orderNo() + " / " + element
                    + " / " + sourceRef);
        }
        String id = MomSupport.id("ccol");
        String collectNo = sequence.next(tenantId, "CC");
        Timestamp now = MomSupport.now();
        String currency = request.currency() == null || request.currency().isBlank()
                ? "CNY" : request.currency().trim().toUpperCase();
        jdbc.update("""
                INSERT INTO mom_cost_collect (id, tenant_id, collect_no, order_id, order_no,
                    material_id, material_code, plant_id, period_no, element, source_type,
                    source_ref, component_material_id, component_material_code, quantity, unit,
                    rate, amount, currency, collected_by, collected_at, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, collectNo, order.id(), order.orderNo(), order.materialId(),
                order.materialCode(), order.plantId(), period, element, sourceType, sourceRef,
                componentMaterialId, componentCode, quantity, unit, rate, amount, currency,
                MomSupport.operatorId(), now, MomSupport.trimToNull(request.remark()), now);
        publishCollected(tenantId, id, collectNo, order, period, element, sourceType, sourceRef,
                componentMaterialId, quantity, rate, amount, currency, now);
        audit(tenantId, "MOM_COST_COLLECT", id, "归集成本 " + collectNo + "，金额=" + amount);
        return toCollection(requireCollection(tenantId, id));
    }

    // ---------------------------------------------------------------- 成本结算

    /**
     * 处理相关数据，入参依次为期间。
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public List<CostRun> runs(String period) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, run_no, period_no, plant_id, status, "
                + "order_count, total_actual, total_standard, total_variance, total_transferred, total_closing_wip, "
                + "currency, run_by, run_at, remark FROM mom_cost_run WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (period != null && !period.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(MomSupport.period(period, "期间", null));
        }
        sql.append(" ORDER BY run_at DESC");
        return jdbc.query(sql.toString(), MomRepository.COST_RUN_MAPPER, args.toArray()).stream()
                .map(row -> toRun(tenantId, row)).toList();
    }

    /**
     * 执行相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    public CostRun run(String runId) {
        String tenantId = MomSupport.requireTenant();
        return toRun(tenantId, requireRun(tenantId, runId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CostRun settle(CostRunRequest request) {
        String tenantId = MomSupport.requireTenant();
        String period = MomSupport.period(request.period(), "结算期间", null);
        String plantId = MomSupport.trimToNull(request.plantId());
        if (plantId != null) {
            masterData.requirePlant(tenantId, plantId);
        }
        List<CostRunRow> existing = jdbc.query("SELECT id, tenant_id, run_no, period_no, plant_id, status, "
                + "order_count, total_actual, total_standard, total_variance, total_transferred, total_closing_wip, "
                + "currency, run_by, run_at, remark FROM mom_cost_run"
                + " WHERE tenant_id = ? AND period_no = ?", MomRepository.COST_RUN_MAPPER,
                tenantId, period);
        for (CostRunRow row : existing) {
            if (Objects.equals(plantId, row.plantId()) && "COMPLETED".equals(row.status())) {
                throw MomSupport.conflict("该期间已完成成本结算：" + period
                        + (plantId == null ? "" : " / " + plantId));
            }
        }

        LinkedHashMap<String, BigDecimal> targets = resolveTargets(tenantId, period, plantId,
                request.orders());
        if (targets.isEmpty()) {
            throw ApiException.badRequest("期间 " + period + " 没有可结算的工单成本");
        }

        String runId = MomSupport.id("crun");
        String runNo = sequence.next(tenantId, "CR");
        Timestamp now = MomSupport.now();
        String currency = "CNY";
        String previousPeriod = MomSupport.previousPeriod(period);
        BigDecimal totalActual = BigDecimal.ZERO;
        BigDecimal totalStandard = BigDecimal.ZERO;
        BigDecimal totalVariance = BigDecimal.ZERO;
        BigDecimal totalTransferred = BigDecimal.ZERO;
        BigDecimal totalClosingWip = BigDecimal.ZERO;
        List<Map<String, Object>> settledOrders = new ArrayList<>();
        List<Map<String, Object>> varianceOrders = new ArrayList<>();

        for (Map.Entry<String, BigDecimal> target : targets.entrySet()) {
            String orderId = target.getKey();
            OrderRow order = workOrders.requireOrder(tenantId, orderId);
            if ("CANCELLED".equals(order.status())) {
                throw MomSupport.conflict("已取消工单不能结算成本：" + order.orderNo());
            }
            WipBalanceRow previous = findBalance(tenantId, orderId, previousPeriod).orElse(null);
            BigDecimal openingMaterial = previous == null
                    ? BigDecimal.ZERO : previous.closingMaterial();
            BigDecimal openingLabor = previous == null ? BigDecimal.ZERO : previous.closingLabor();
            BigDecimal openingOverhead = previous == null
                    ? BigDecimal.ZERO : previous.closingOverhead();
            BigDecimal openingMaterialQty = previous == null
                    ? BigDecimal.ZERO : previous.closingMaterialQty();
            BigDecimal openingLaborQty = previous == null
                    ? BigDecimal.ZERO : previous.closingLaborQty();
            BigDecimal openingOverheadQty = previous == null
                    ? BigDecimal.ZERO : previous.closingOverheadQty();
            BigDecimal openingWip = MomSupport.money(openingMaterial.add(openingLabor)
                    .add(openingOverhead));

            List<CostCollectRow> collected = jdbc.query("SELECT id, tenant_id, collect_no, order_id, order_no, "
                    + "material_id, material_code, plant_id, period_no, element, source_type, source_ref, "
                    + "component_material_id, component_material_code, quantity, unit, rate, amount, currency, "
                    + "collected_by, collected_at, remark, created_at FROM mom_cost_collect"
                            + " WHERE tenant_id = ? AND order_id = ? AND period_no = ?",
                    MomRepository.COST_COLLECT_MAPPER, tenantId, orderId, period);
            BigDecimal actualMaterial = sum(collected, "MATERIAL");
            BigDecimal actualLabor = sum(collected, "LABOR");
            BigDecimal actualOverhead = sum(collected, "OVERHEAD");
            BigDecimal actualMaterialQty = sumQty(collected, "MATERIAL");
            BigDecimal actualLaborQty = sumQty(collected, "LABOR");
            BigDecimal actualOverheadQty = sumQty(collected, "OVERHEAD");
            BigDecimal actualTotal = MomSupport.money(actualMaterial.add(actualLabor)
                    .add(actualOverhead));

            BigDecimal completedQty = resolveCompletedQty(order, target.getValue());
            BigDecimal ratio = order.quantity() == null || order.quantity().signum() <= 0
                    ? BigDecimal.ZERO
                    : completedQty.divide(order.quantity(), 8, RoundingMode.HALF_UP)
                            .min(BigDecimal.ONE);
            BigDecimal totalMaterial = openingMaterial.add(actualMaterial);
            BigDecimal totalLabor = openingLabor.add(actualLabor);
            BigDecimal totalOverhead = openingOverhead.add(actualOverhead);
            BigDecimal totalMaterialQty = openingMaterialQty.add(actualMaterialQty);
            BigDecimal totalLaborQty = openingLaborQty.add(actualLaborQty);
            BigDecimal totalOverheadQty = openingOverheadQty.add(actualOverheadQty);
            BigDecimal transferredMaterial = MomSupport.money(totalMaterial.multiply(ratio));
            BigDecimal transferredLabor = MomSupport.money(totalLabor.multiply(ratio));
            BigDecimal transferredOverhead = MomSupport.money(totalOverhead.multiply(ratio));
            BigDecimal transferredCost = MomSupport.money(transferredMaterial
                    .add(transferredLabor).add(transferredOverhead));
            BigDecimal closingMaterial = MomSupport.money(totalMaterial.subtract(transferredMaterial));
            BigDecimal closingLabor = MomSupport.money(totalLabor.subtract(transferredLabor));
            BigDecimal closingOverhead = MomSupport.money(totalOverhead
                    .subtract(transferredOverhead));
            BigDecimal closingMaterialQty = MomSupport.qty(totalMaterialQty
                    .subtract(totalMaterialQty.multiply(ratio)));
            BigDecimal closingLaborQty = MomSupport.qty(totalLaborQty
                    .subtract(totalLaborQty.multiply(ratio)));
            BigDecimal closingOverheadQty = MomSupport.qty(totalOverheadQty
                    .subtract(totalOverheadQty.multiply(ratio)));
            BigDecimal closingWip = MomSupport.money(closingMaterial.add(closingLabor)
                    .add(closingOverhead));

            Optional<CostStandardRow> standard = standardService.latestReleased(tenantId,
                    order.materialId(), order.plantId(), period);
            BigDecimal standardMaterial = BigDecimal.ZERO;
            BigDecimal standardLabor = BigDecimal.ZERO;
            BigDecimal standardOverhead = BigDecimal.ZERO;
            if (standard.isPresent()) {
                BigDecimal base = baseQty(standard.get());
                standardMaterial = MomSupport.money(standard.get().materialCost()
                        .divide(base, 6, RoundingMode.HALF_UP).multiply(completedQty));
                standardLabor = MomSupport.money(standard.get().laborCost()
                        .divide(base, 6, RoundingMode.HALF_UP).multiply(completedQty));
                standardOverhead = MomSupport.money(standard.get().overheadCost()
                        .divide(base, 6, RoundingMode.HALF_UP).multiply(completedQty));
            }
            BigDecimal standardTotal = MomSupport.money(standardMaterial.add(standardLabor)
                    .add(standardOverhead));

            String settlementId = MomSupport.id("cstl");
            List<CostVarianceRow> variances = new ArrayList<>();
            BigDecimal varianceTotal = BigDecimal.ZERO;
            BigDecimal totalToAccount = MomSupport.money(openingWip.add(actualTotal));
            if (standard.isPresent() && closingWip.signum() == 0 && completedQty.signum() > 0) {
                variances = buildVariances(tenantId, settlementId, runId, order, period,
                        standard.get(), completedQty, openingMaterial, openingLabor,
                        openingOverhead, openingMaterialQty, openingLaborQty, openingOverheadQty,
                        actualMaterial, actualLabor, actualOverhead, actualMaterialQty,
                        actualLaborQty, actualOverheadQty, standardMaterial, standardLabor,
                        standardOverhead);
                varianceTotal = MomSupport.money(totalToAccount.subtract(standardTotal));
                totalVariance = totalVariance.add(varianceTotal);
            }
            String status = closingWip.signum() == 0 ? "SETTLED" : "WIP";
            BigDecimal unitCost = completedQty.signum() > 0
                    ? transferredCost.divide(completedQty, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            jdbc.update("""
                    INSERT INTO mom_cost_settlement (id, tenant_id, run_id, order_id, order_no,
                        material_id, material_code, plant_id, period_no, order_qty, completed_qty,
                        opening_wip, opening_material, opening_labor, opening_overhead,
                        opening_material_qty, opening_labor_qty, opening_overhead_qty,
                        actual_material, actual_labor, actual_overhead, actual_material_qty,
                        actual_labor_qty, actual_overhead_qty, actual_total,
                        standard_material, standard_labor, standard_overhead, standard_total,
                        transferred_material, transferred_labor, transferred_overhead,
                        transferred_cost, closing_wip, closing_material, closing_labor,
                        closing_overhead, closing_material_qty, closing_labor_qty,
                        closing_overhead_qty, unit_cost, variance_total, standard_id, status,
                        created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, settlementId, tenantId, runId, order.id(), order.orderNo(),
                    order.materialId(), order.materialCode(), order.plantId(), period,
                    order.quantity(), completedQty, openingWip, openingMaterial, openingLabor,
                    openingOverhead, openingMaterialQty, openingLaborQty, openingOverheadQty,
                    actualMaterial, actualLabor, actualOverhead, actualMaterialQty,
                    actualLaborQty, actualOverheadQty, actualTotal,
                    standardMaterial, standardLabor, standardOverhead, standardTotal,
                    transferredMaterial, transferredLabor, transferredOverhead, transferredCost,
                    closingWip, closingMaterial, closingLabor, closingOverhead,
                    closingMaterialQty, closingLaborQty, closingOverheadQty, unitCost,
                    varianceTotal, standard.map(CostStandardRow::id).orElse(null), status, now);
            for (CostVarianceRow variance : variances) {
                jdbc.update("""
                        INSERT INTO mom_cost_variance (id, tenant_id, settlement_id, run_id, order_id,
                            order_no, period_no, element, variance_type, actual_qty, standard_qty,
                            actual_rate, standard_rate, amount, favorable, remark, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, variance.id(), tenantId, settlementId, runId, order.id(),
                        order.orderNo(), period, variance.element(), variance.varianceType(),
                        variance.actualQty(), variance.standardQty(), variance.actualRate(),
                        variance.standardRate(), variance.amount(), variance.favorable(),
                        variance.remark(), now);
            }
            upsertBalance(tenantId, runId, order, period, openingMaterial, openingLabor,
                    openingOverhead, openingMaterialQty, openingLaborQty, openingOverheadQty,
                    actualMaterial, actualLabor, actualOverhead, actualMaterialQty, actualLaborQty,
                    actualOverheadQty, actualTotal, transferredMaterial, transferredLabor,
                    transferredOverhead, transferredCost, closingMaterial, closingLabor,
                    closingOverhead, closingMaterialQty, closingLaborQty, closingOverheadQty,
                    status, now);

            totalActual = totalActual.add(totalToAccount);
            totalStandard = totalStandard.add(standardTotal);
            totalTransferred = totalTransferred.add(transferredCost);
            totalClosingWip = totalClosingWip.add(closingWip);

            Map<String, Object> settled = new LinkedHashMap<>();
            settled.put("orderId", order.id());
            settled.put("orderNo", order.orderNo());
            settled.put("materialId", order.materialId());
            settled.put("materialCode", order.materialCode());
            settled.put("completedQty", completedQty);
            settled.put("transferredMaterial", transferredMaterial);
            settled.put("transferredLabor", transferredLabor);
            settled.put("transferredOverhead", transferredOverhead);
            settled.put("transferredCost", transferredCost);
            settled.put("closingWip", closingWip);
            settled.put("varianceTotal", varianceTotal);
            settledOrders.add(settled);
            if (variances.stream().anyMatch(v -> v.amount().signum() != 0)) {
                Map<String, Object> varianceOrder = new LinkedHashMap<>();
                varianceOrder.put("orderId", order.id());
                varianceOrder.put("orderNo", order.orderNo());
                varianceOrder.put("varianceTotal", varianceTotal);
                varianceOrders.add(varianceOrder);
            }
        }

        jdbc.update("""
                INSERT INTO mom_cost_run (id, tenant_id, run_no, period_no, plant_id, status,
                    order_count, total_actual, total_standard, total_variance, total_transferred,
                    total_closing_wip, currency, run_by, run_at, remark)
                VALUES (?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, runId, tenantId, runNo, period, plantId, targets.size(),
                MomSupport.money(totalActual), MomSupport.money(totalStandard),
                MomSupport.money(totalVariance), MomSupport.money(totalTransferred),
                MomSupport.money(totalClosingWip), currency, MomSupport.operatorId(), now,
                MomSupport.trimToNull(request.remark()));

        BigDecimal transferredMaterialTotal = BigDecimal.ZERO;
        BigDecimal transferredLaborTotal = BigDecimal.ZERO;
        BigDecimal transferredOverheadTotal = BigDecimal.ZERO;
        for (Map<String, Object> item : settledOrders) {
            transferredMaterialTotal = transferredMaterialTotal.add(
                    (BigDecimal) item.get("transferredMaterial"));
            transferredLaborTotal = transferredLaborTotal.add(
                    (BigDecimal) item.get("transferredLabor"));
            transferredOverheadTotal = transferredOverheadTotal.add(
                    (BigDecimal) item.get("transferredOverhead"));
        }
        if (totalTransferred.signum() > 0) {
            publishSettled(tenantId, runId, runNo, period, plantId, currency, targets.size(),
                    totalActual, totalStandard, totalVariance, totalTransferred,
                    transferredMaterialTotal, transferredLaborTotal, transferredOverheadTotal,
                    settledOrders, now);
        }
        if (varianceOrders.size() > 0) {
            publishVarianceRaised(tenantId, runId, runNo, period, totalVariance, varianceOrders,
                    now);
        }
        audit(tenantId, "MOM_COST_RUN", runId, "成本结算 " + runNo + "，期间=" + period
                + "，结转=" + totalTransferred + "，期末在制=" + totalClosingWip);
        return run(runId);
    }

    // ---------------------------------------------------------------- 查询

    /**
     * 处理相关数据，入参依次为订单标识、期间。
     *
     * @param orderId 订单标识
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public CostVarianceReport varianceReport(String orderId, String period) {
        String tenantId = MomSupport.requireTenant();
        OrderRow order = workOrders.requireOrder(tenantId, orderId);
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, run_id, order_id, order_no, material_id, "
                + "material_code, plant_id, period_no, order_qty, completed_qty, opening_wip, opening_material, "
                + "opening_labor, opening_overhead, opening_material_qty, opening_labor_qty, opening_overhead_qty, "
                + "actual_material, actual_labor, actual_overhead, actual_material_qty, actual_labor_qty, "
                + "actual_overhead_qty, actual_total, standard_material, standard_labor, standard_overhead, "
                + "standard_total, transferred_material, transferred_labor, transferred_overhead, transferred_cost, "
                + "closing_wip, closing_material, closing_labor, closing_overhead, closing_material_qty, "
                + "closing_labor_qty, closing_overhead_qty, unit_cost, variance_total, standard_id, status, "
                + "created_at FROM mom_cost_settlement"
                + " WHERE tenant_id = ? AND order_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(orderId);
        if (period != null && !period.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(MomSupport.period(period, "期间", null));
        }
        sql.append(" ORDER BY period_no DESC, created_at DESC LIMIT 1");
        List<CostSettlementRow> rows = jdbc.query(sql.toString(),
                MomRepository.COST_SETTLEMENT_MAPPER, args.toArray());
        if (rows.isEmpty()) {
            throw ApiException.notFound("工单尚未结算成本：" + order.orderNo());
        }
        CostSettlementRow row = rows.get(0);
        List<CostVariance> variances = variancesOf(tenantId, row.id());
        return new CostVarianceReport(order.id(), order.orderNo(), row.periodNo(),
                row.actualTotal(), row.standardTotal(), row.varianceTotal(), variances);
    }

    /**
     * 处理相关数据，入参依次为期间、plantId 入参、订单标识。
     *
     * @param period 期间
     *
     * @param plantId plantId 入参
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    public List<WipBalance> wipBalances(String period, String plantId, String orderId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, order_id, order_no, material_id, material_code, "
                + "plant_id, period_no, opening_wip, opening_material, opening_labor, opening_overhead, "
                + "opening_material_qty, opening_labor_qty, opening_overhead_qty, current_material, current_labor, "
                + "current_overhead, current_material_qty, current_labor_qty, current_overhead_qty, current_total, "
                + "transferred_material, transferred_labor, transferred_overhead, transferred_cost, closing_wip, "
                + "closing_material, closing_labor, closing_overhead, closing_material_qty, closing_labor_qty, "
                + "closing_overhead_qty, status, run_id, updated_at FROM mom_wip_balance WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (period != null && !period.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(MomSupport.period(period, "期间", null));
        }
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        if (orderId != null && !orderId.isBlank()) {
            sql.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        sql.append(" ORDER BY period_no DESC, order_no");
        return jdbc.query(sql.toString(), MomRepository.WIP_BALANCE_MAPPER, args.toArray())
                .stream().map(MomCostService::toWipBalance).toList();
    }

    // ---------------------------------------------------------------- 差异

    private List<CostVarianceRow> buildVariances(String tenantId, String settlementId,
                                                 String runId, OrderRow order, String period,
                                                 CostStandardRow standard, BigDecimal completedQty,
                                                 BigDecimal openingMaterial, BigDecimal openingLabor,
                                                 BigDecimal openingOverhead,
                                                 BigDecimal openingMaterialQty,
                                                 BigDecimal openingLaborQty,
                                                 BigDecimal openingOverheadQty,
                                                 BigDecimal actualMaterial, BigDecimal actualLabor,
                                                 BigDecimal actualOverhead,
                                                 BigDecimal actualMaterialQty,
                                                 BigDecimal actualLaborQty,
                                                 BigDecimal actualOverheadQty,
                                                 BigDecimal standardMaterial,
                                                 BigDecimal standardLabor,
                                                 BigDecimal standardOverhead) {
        List<CostStandardLineRow> lines = standardService.linesOf(tenantId, standard.id());
        BigDecimal base = baseQty(standard);
        BigDecimal standardMaterialQtyPerUnit = BigDecimal.ZERO;
        BigDecimal standardLaborHoursPerUnit = BigDecimal.ZERO;
        for (CostStandardLineRow line : lines) {
            if ("MATERIAL".equals(line.element())) {
                standardMaterialQtyPerUnit = standardMaterialQtyPerUnit.add(line.quantity());
            } else if ("LABOR".equals(line.element())) {
                standardLaborHoursPerUnit = standardLaborHoursPerUnit.add(line.quantity());
            }
        }
        standardMaterialQtyPerUnit = standardMaterialQtyPerUnit.divide(base, 6,
                RoundingMode.HALF_UP);
        standardLaborHoursPerUnit = standardLaborHoursPerUnit.divide(base, 6,
                RoundingMode.HALF_UP);
        BigDecimal standardMaterialUnitCost = standard.materialCost().divide(base, 6,
                RoundingMode.HALF_UP);
        BigDecimal standardLaborUnitCost = standard.laborCost().divide(base, 6,
                RoundingMode.HALF_UP);
        BigDecimal standardOverheadUnitCost = standard.overheadCost().divide(base, 6,
                RoundingMode.HALF_UP);

        BigDecimal materialStandardQty = standardMaterialQtyPerUnit.multiply(completedQty);
        BigDecimal laborStandardHours = standardLaborHoursPerUnit.multiply(completedQty);
        BigDecimal materialStandardRate = standardMaterialQtyPerUnit.signum() > 0
                ? standardMaterialUnitCost.divide(standardMaterialQtyPerUnit, 6,
                RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal laborStandardRate = standardLaborHoursPerUnit.signum() > 0
                ? standardLaborUnitCost.divide(standardLaborHoursPerUnit, 6,
                RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal overheadStandardRate = standardLaborHoursPerUnit.signum() > 0
                ? standardOverheadUnitCost.divide(standardLaborHoursPerUnit, 6,
                RoundingMode.HALF_UP) : BigDecimal.ZERO;

        // 跨期结转：期初在制数量与本期实际数量合并后分析差异，金额同样合并。
        BigDecimal materialAmount = openingMaterial.add(actualMaterial);
        BigDecimal laborAmount = openingLabor.add(actualLabor);
        BigDecimal overheadAmount = openingOverhead.add(actualOverhead);
        BigDecimal materialQty = openingMaterialQty.add(actualMaterialQty);
        BigDecimal laborHours = openingLaborQty.add(actualLaborQty);
        BigDecimal currentOverheadHours = actualOverheadQty.signum() > 0
                ? actualOverheadQty : actualLaborQty;
        BigDecimal overheadBaseHours = currentOverheadHours.add(openingOverheadQty);

        List<CostVarianceRow> result = new ArrayList<>();
        // 材料价差 = 实际金额 - 实际数量 × 标准单价；量差 = (实际数量 - 标准数量) × 标准单价
        BigDecimal materialPrice;
        BigDecimal materialQtyVariance;
        if (materialQty.signum() > 0 && materialStandardRate.signum() > 0) {
            materialPrice = MomSupport.money(materialAmount.subtract(materialQty
                    .multiply(materialStandardRate)));
            materialQtyVariance = MomSupport.money(materialQty.subtract(materialStandardQty)
                    .multiply(materialStandardRate));
        } else {
            materialPrice = MomSupport.money(materialAmount.subtract(standardMaterial));
            materialQtyVariance = BigDecimal.ZERO;
        }
        result.add(variance(settlementId, runId, order, period, "MATERIAL", "PRICE",
                materialQty, materialStandardQty,
                materialQty.signum() > 0 ? materialAmount.divide(materialQty, 6,
                        RoundingMode.HALF_UP) : BigDecimal.ZERO,
                materialStandardRate, materialPrice, "实际材料金额与标准单价比较"));
        result.add(variance(settlementId, runId, order, period, "MATERIAL", "QUANTITY",
                materialQty, materialStandardQty, materialStandardRate,
                materialStandardRate, materialQtyVariance, "实际耗用与标准耗用比较"));

        // 人工工资率差异 = 实际人工 - 实际工时 × 标准工资率；效率差异 = (实际工时 - 标准工时) × 标准工资率
        BigDecimal laborRate;
        BigDecimal laborEfficiency;
        if (laborHours.signum() > 0 && laborStandardRate.signum() > 0) {
            laborRate = MomSupport.money(laborAmount.subtract(laborHours
                    .multiply(laborStandardRate)));
            laborEfficiency = MomSupport.money(laborHours.subtract(laborStandardHours)
                    .multiply(laborStandardRate));
        } else {
            laborRate = MomSupport.money(laborAmount.subtract(standardLabor));
            laborEfficiency = BigDecimal.ZERO;
        }
        result.add(variance(settlementId, runId, order, period, "LABOR", "RATE",
                laborHours, laborStandardHours,
                laborHours.signum() > 0 ? laborAmount.divide(laborHours, 6,
                        RoundingMode.HALF_UP) : BigDecimal.ZERO,
                laborStandardRate, laborRate, "实际工资率与标准工资率比较"));
        result.add(variance(settlementId, runId, order, period, "LABOR", "EFFICIENCY",
                laborHours, laborStandardHours, laborStandardRate, laborStandardRate,
                laborEfficiency, "实际工时与标准工时比较"));

        // 制造费用耗费差异 = 实际费用 - 实际工时 × 标准分配率；产量差异 = (实际工时 - 标准工时) × 标准分配率
        BigDecimal overheadSpending;
        BigDecimal overheadVolume;
        if (overheadBaseHours.signum() > 0 && overheadStandardRate.signum() > 0) {
            overheadSpending = MomSupport.money(overheadAmount.subtract(overheadBaseHours
                    .multiply(overheadStandardRate)));
            overheadVolume = MomSupport.money(overheadBaseHours.subtract(laborStandardHours)
                    .multiply(overheadStandardRate));
        } else {
            overheadSpending = MomSupport.money(overheadAmount.subtract(standardOverhead));
            overheadVolume = BigDecimal.ZERO;
        }
        result.add(variance(settlementId, runId, order, period, "OVERHEAD", "SPENDING",
                overheadBaseHours, laborStandardHours,
                overheadBaseHours.signum() > 0 ? overheadAmount.divide(overheadBaseHours, 6,
                        RoundingMode.HALF_UP) : BigDecimal.ZERO,
                overheadStandardRate, overheadSpending, "实际制造费用与标准分配比较"));
        result.add(variance(settlementId, runId, order, period, "OVERHEAD", "VOLUME",
                overheadBaseHours, laborStandardHours, overheadStandardRate,
                overheadStandardRate, overheadVolume, "实际工时与标准工时分配比较"));
        return result;
    }

    private CostVarianceRow variance(String settlementId, String runId, OrderRow order,
                                     String period, String element, String type,
                                     BigDecimal actualQty, BigDecimal standardQty,
                                     BigDecimal actualRate, BigDecimal standardRate,
                                     BigDecimal amount, String remark) {
        BigDecimal normalized = MomSupport.money(amount);
        return new CostVarianceRow(MomSupport.id("cvar"), settlementId, runId, order.id(),
                order.orderNo(), period, element, type, MomSupport.qty(actualQty),
                MomSupport.qty(standardQty), MomSupport.rate(actualRate),
                MomSupport.rate(standardRate), normalized, normalized.signum() < 0, remark);
    }

    // ---------------------------------------------------------------- 在制品

    private void upsertBalance(String tenantId, String runId, OrderRow order, String period,
                               BigDecimal openingMaterial, BigDecimal openingLabor,
                               BigDecimal openingOverhead, BigDecimal openingMaterialQty,
                               BigDecimal openingLaborQty, BigDecimal openingOverheadQty,
                               BigDecimal actualMaterial, BigDecimal actualLabor,
                               BigDecimal actualOverhead, BigDecimal actualMaterialQty,
                               BigDecimal actualLaborQty, BigDecimal actualOverheadQty,
                               BigDecimal actualTotal, BigDecimal transferredMaterial,
                               BigDecimal transferredLabor, BigDecimal transferredOverhead,
                               BigDecimal transferredCost, BigDecimal closingMaterial,
                               BigDecimal closingLabor, BigDecimal closingOverhead,
                               BigDecimal closingMaterialQty, BigDecimal closingLaborQty,
                               BigDecimal closingOverheadQty, String status, Timestamp now) {
        BigDecimal openingWip = MomSupport.money(openingMaterial.add(openingLabor)
                .add(openingOverhead));
        BigDecimal closingWip = MomSupport.money(closingMaterial.add(closingLabor)
                .add(closingOverhead));
        Optional<WipBalanceRow> existing = findBalance(tenantId, order.id(), period);
        if (existing.isPresent()) {
            jdbc.update("""
                    UPDATE mom_wip_balance SET opening_wip = ?, opening_material = ?,
                        opening_labor = ?, opening_overhead = ?, opening_material_qty = ?,
                        opening_labor_qty = ?, opening_overhead_qty = ?, current_material = ?,
                        current_labor = ?, current_overhead = ?, current_material_qty = ?,
                        current_labor_qty = ?, current_overhead_qty = ?, current_total = ?,
                        transferred_material = ?, transferred_labor = ?, transferred_overhead = ?,
                        transferred_cost = ?, closing_wip = ?, closing_material = ?,
                        closing_labor = ?, closing_overhead = ?, closing_material_qty = ?,
                        closing_labor_qty = ?, closing_overhead_qty = ?, status = ?, run_id = ?,
                        updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, openingWip, openingMaterial, openingLabor, openingOverhead,
                    openingMaterialQty, openingLaborQty, openingOverheadQty, actualMaterial,
                    actualLabor, actualOverhead, actualMaterialQty, actualLaborQty,
                    actualOverheadQty, actualTotal, transferredMaterial, transferredLabor,
                    transferredOverhead, transferredCost, closingWip, closingMaterial,
                    closingLabor, closingOverhead, closingMaterialQty, closingLaborQty,
                    closingOverheadQty, status, runId, now, tenantId, existing.get().id());
            return;
        }
        jdbc.update("""
                INSERT INTO mom_wip_balance (id, tenant_id, order_id, order_no, material_id,
                    material_code, plant_id, period_no, opening_wip, opening_material,
                    opening_labor, opening_overhead, opening_material_qty, opening_labor_qty,
                    opening_overhead_qty, current_material, current_labor, current_overhead,
                    current_material_qty, current_labor_qty, current_overhead_qty, current_total,
                    transferred_material, transferred_labor, transferred_overhead,
                    transferred_cost, closing_wip, closing_material, closing_labor,
                    closing_overhead, closing_material_qty, closing_labor_qty,
                    closing_overhead_qty, status, run_id, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, MomSupport.id("wipb"), tenantId, order.id(), order.orderNo(),
                order.materialId(), order.materialCode(), order.plantId(), period, openingWip,
                openingMaterial, openingLabor, openingOverhead, openingMaterialQty,
                openingLaborQty, openingOverheadQty, actualMaterial, actualLabor, actualOverhead,
                actualMaterialQty, actualLaborQty, actualOverheadQty, actualTotal,
                transferredMaterial, transferredLabor, transferredOverhead, transferredCost,
                closingWip, closingMaterial, closingLabor, closingOverhead, closingMaterialQty,
                closingLaborQty, closingOverheadQty, status, runId, now);
    }

    // ---------------------------------------------------------------- 目标工单

    private LinkedHashMap<String, BigDecimal> resolveTargets(String tenantId, String period,
                                                             String plantId,
                                                             List<CostRunOrder> orders) {
        LinkedHashMap<String, BigDecimal> targets = new LinkedHashMap<>();
        if (orders != null && !orders.isEmpty()) {
            for (CostRunOrder item : orders) {
                if (item == null || item.orderId() == null || item.orderId().isBlank()) {
                    throw ApiException.badRequest("结算工单不能为空");
                }
                targets.put(item.orderId().trim(), item.completedQty());
            }
            return targets;
        }
        StringBuilder sql = new StringBuilder("SELECT DISTINCT order_id FROM mom_cost_collect"
                + " WHERE tenant_id = ? AND period_no = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(period);
        if (plantId != null) {
            sql.append(" AND plant_id = ?");
            args.add(plantId);
        }
        for (String orderId : jdbc.queryForList(sql.toString(), String.class, args.toArray())) {
            targets.putIfAbsent(orderId, null);
        }
        StringBuilder wipSql = new StringBuilder("SELECT order_id FROM mom_wip_balance"
                + " WHERE tenant_id = ? AND period_no = ? AND closing_wip > 0");
        List<Object> wipArgs = new ArrayList<>();
        wipArgs.add(tenantId);
        wipArgs.add(MomSupport.previousPeriod(period));
        if (plantId != null) {
            wipSql.append(" AND plant_id = ?");
            wipArgs.add(plantId);
        }
        for (String orderId : jdbc.queryForList(wipSql.toString(), String.class,
                wipArgs.toArray())) {
            targets.putIfAbsent(orderId, null);
        }
        return targets;
    }

    private BigDecimal resolveCompletedQty(OrderRow order, BigDecimal input) {
        BigDecimal completed = input == null
                ? ("COMPLETED".equals(order.status()) ? order.quantity() : BigDecimal.ZERO)
                : MomSupport.nonNegative(input, "完工数量");
        if (order.quantity() != null && completed.compareTo(order.quantity()) > 0) {
            completed = order.quantity();
        }
        return MomSupport.qty(completed);
    }

    // ---------------------------------------------------------------- 事件

    private void publishCollected(String tenantId, String collectId, String collectNo,
                                  OrderRow order, String period, String element,
                                  String sourceType, String sourceRef, String componentMaterialId,
                                  BigDecimal quantity, BigDecimal rate, BigDecimal amount,
                                  String currency, Timestamp now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("collectId", collectId);
        payload.put("collectNo", collectNo);
        payload.put("tenantId", tenantId);
        payload.put("orderId", order.id());
        payload.put("orderNo", order.orderNo());
        payload.put("materialId", order.materialId());
        payload.put("materialCode", order.materialCode());
        payload.put("plantId", order.plantId());
        payload.put("period", period);
        payload.put("element", element);
        payload.put("sourceType", sourceType);
        payload.put("sourceRef", sourceRef);
        payload.put("componentMaterialId", componentMaterialId);
        payload.put("quantity", quantity);
        payload.put("rate", rate);
        payload.put("amount", amount);
        payload.put("currency", currency);
        payload.put("collectedAt", now.toInstant().toString());
        eventPublisher.publish(MomTopics.COST_COLLECTED, "COST_COLLECTED", payload);
    }

    private void publishSettled(String tenantId, String runId, String runNo, String period,
                                String plantId, String currency, int orderCount,
                                BigDecimal totalActual, BigDecimal totalStandard,
                                BigDecimal totalVariance, BigDecimal totalTransferred,
                                BigDecimal transferredMaterial, BigDecimal transferredLabor,
                                BigDecimal transferredOverhead,
                                List<Map<String, Object>> orders, Timestamp now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", runId);
        payload.put("runNo", runNo);
        payload.put("tenantId", tenantId);
        payload.put("period", period);
        payload.put("plantId", plantId);
        payload.put("currency", currency);
        payload.put("orderCount", orderCount);
        payload.put("totalActual", totalActual);
        payload.put("totalStandard", totalStandard);
        payload.put("totalVariance", totalVariance);
        payload.put("totalTransferred", MomSupport.money(totalTransferred));
        payload.put("transferredMaterialTotal", MomSupport.money(transferredMaterial));
        payload.put("transferredLaborTotal", MomSupport.money(transferredLabor));
        payload.put("transferredOverheadTotal", MomSupport.money(transferredOverhead));
        payload.put("orders", orders);
        payload.put("settledAt", now.toInstant().toString());
        eventPublisher.publish(MomTopics.COST_SETTLED, "COST_SETTLED", payload);
    }

    private void publishVarianceRaised(String tenantId, String runId, String runNo, String period,
                                       BigDecimal totalVariance,
                                       List<Map<String, Object>> orders, Timestamp now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", runId);
        payload.put("runNo", runNo);
        payload.put("tenantId", tenantId);
        payload.put("period", period);
        payload.put("totalVariance", MomSupport.money(totalVariance));
        payload.put("orders", orders);
        payload.put("raisedAt", now.toInstant().toString());
        eventPublisher.publish(MomTopics.COST_VARIANCE_RAISED, "COST_VARIANCE_RAISED", payload);
    }

    // ---------------------------------------------------------------- 内部

    private CostCollectRow requireCollection(String tenantId, String collectId) {
        List<CostCollectRow> rows = jdbc.query("SELECT id, tenant_id, collect_no, order_id, order_no, material_id, "
                + "material_code, plant_id, period_no, element, source_type, source_ref, component_material_id, "
                + "component_material_code, quantity, unit, rate, amount, currency, collected_by, collected_at, "
                + "remark, created_at FROM mom_cost_collect"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.COST_COLLECT_MAPPER,
                tenantId, collectId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("成本归集记录不存在：" + collectId);
        }
        return rows.get(0);
    }

    private CostRunRow requireRun(String tenantId, String runId) {
        List<CostRunRow> rows = jdbc.query("SELECT id, tenant_id, run_no, period_no, plant_id, status, order_count, "
                + "total_actual, total_standard, total_variance, total_transferred, total_closing_wip, currency, "
                + "run_by, run_at, remark FROM mom_cost_run"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.COST_RUN_MAPPER,
                tenantId, runId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("成本结算批次不存在：" + runId);
        }
        return rows.get(0);
    }

    private Optional<WipBalanceRow> findBalance(String tenantId, String orderId, String period) {
        return jdbc.query("SELECT id, tenant_id, order_id, order_no, material_id, material_code, plant_id, "
                + "period_no, opening_wip, opening_material, opening_labor, opening_overhead, opening_material_qty, "
                + "opening_labor_qty, opening_overhead_qty, current_material, current_labor, current_overhead, "
                + "current_material_qty, current_labor_qty, current_overhead_qty, current_total, "
                + "transferred_material, transferred_labor, transferred_overhead, transferred_cost, closing_wip, "
                + "closing_material, closing_labor, closing_overhead, closing_material_qty, closing_labor_qty, "
                + "closing_overhead_qty, status, run_id, "
                + "updated_at FROM mom_wip_balance WHERE tenant_id = ? AND order_id = ?"
                        + " AND period_no = ?", MomRepository.WIP_BALANCE_MAPPER, tenantId, orderId,
                period).stream().findFirst();
    }

    private List<CostVariance> variancesOf(String tenantId, String settlementId) {
        return jdbc.query("SELECT id, tenant_id, settlement_id, run_id, order_id, order_no, period_no, element, "
                + "variance_type, actual_qty, standard_qty, actual_rate, standard_rate, amount, favorable, remark, "
                + "created_at FROM mom_cost_variance WHERE tenant_id = ? AND settlement_id = ?"
                        + " ORDER BY element, variance_type", MomRepository.COST_VARIANCE_MAPPER,
                tenantId, settlementId).stream().map(MomCostService::toVariance).toList();
    }

    private CostRun toRun(String tenantId, CostRunRow row) {
        List<CostSettlement> settlements = jdbc.query("SELECT id, tenant_id, run_id, order_id, order_no, "
                + "material_id, material_code, plant_id, period_no, order_qty, completed_qty, opening_wip, "
                + "opening_material, opening_labor, opening_overhead, opening_material_qty, opening_labor_qty, "
                + "opening_overhead_qty, actual_material, actual_labor, actual_overhead, actual_material_qty, "
                + "actual_labor_qty, actual_overhead_qty, actual_total, standard_material, standard_labor, "
                + "standard_overhead, standard_total, transferred_material, transferred_labor, transferred_overhead, "
                + "transferred_cost, closing_wip, closing_material, closing_labor, closing_overhead, "
                + "closing_material_qty, closing_labor_qty, closing_overhead_qty, unit_cost, variance_total, "
                + "standard_id, status, created_at FROM mom_cost_settlement"
                                + " WHERE tenant_id = ? AND run_id = ? ORDER BY order_no",
                        MomRepository.COST_SETTLEMENT_MAPPER, tenantId, row.id()).stream()
                .map(settlement -> toSettlement(tenantId, settlement)).toList();
        return new CostRun(row.id(), row.runNo(), row.periodNo(), row.plantId(), row.status(),
                MomSupport.costStatusLabel(row.status()), row.orderCount(), row.totalActual(),
                row.totalStandard(), row.totalVariance(), row.totalTransferred(),
                row.totalClosingWip(), row.currency(), row.runBy(),
                MomSupport.iso(row.runAt()), row.remark(), settlements);
    }

    private CostSettlement toSettlement(String tenantId, CostSettlementRow row) {
        return new CostSettlement(row.id(), row.runId(), row.orderId(), row.orderNo(),
                row.materialId(), row.materialCode(), row.plantId(), row.periodNo(),
                row.orderQty(), row.completedQty(), row.openingWip(), row.openingMaterial(),
                row.openingLabor(), row.openingOverhead(), row.actualMaterial(), row.actualLabor(),
                row.actualOverhead(), row.actualTotal(), row.standardMaterial(),
                row.standardLabor(), row.standardOverhead(), row.standardTotal(),
                row.transferredMaterial(), row.transferredLabor(), row.transferredOverhead(),
                row.transferredCost(), row.closingWip(), row.closingMaterial(), row.closingLabor(),
                row.closingOverhead(), row.unitCost(), row.varianceTotal(), row.standardId(),
                row.status(), MomSupport.costStatusLabel(row.status()),
                MomSupport.iso(row.createdAt()), variancesOf(tenantId, row.id()));
    }

    private static CostCollection toCollection(CostCollectRow row) {
        return new CostCollection(row.id(), row.collectNo(), row.orderId(), row.orderNo(),
                row.materialId(), row.materialCode(), row.plantId(), row.periodNo(),
                row.element(), row.sourceType(), row.sourceRef(), row.componentMaterialId(),
                row.componentMaterialCode(), row.quantity(), row.unit(), row.rate(), row.amount(),
                row.currency(), row.collectedBy(), MomSupport.iso(row.collectedAt()),
                row.remark());
    }

    private static CostVariance toVariance(CostVarianceRow row) {
        return new CostVariance(row.id(), row.settlementId(), row.orderId(), row.orderNo(),
                row.periodNo(), row.element(), row.varianceType(),
                MomSupport.varianceTypeLabel(row.varianceType()), row.actualQty(),
                row.standardQty(), row.actualRate(), row.standardRate(), row.amount(),
                row.favorable(), row.remark());
    }

    private static WipBalance toWipBalance(WipBalanceRow row) {
        return new WipBalance(row.id(), row.orderId(), row.orderNo(), row.materialId(),
                row.materialCode(), row.plantId(), row.periodNo(), row.openingWip(),
                row.openingMaterial(), row.openingLabor(), row.openingOverhead(),
                row.currentMaterial(), row.currentLabor(), row.currentOverhead(),
                row.currentTotal(), row.transferredMaterial(), row.transferredLabor(),
                row.transferredOverhead(), row.transferredCost(), row.closingWip(),
                row.closingMaterial(), row.closingLabor(), row.closingOverhead(), row.status(),
                MomSupport.costStatusLabel(row.status()), row.runId(),
                MomSupport.iso(row.updatedAt()));
    }

    private static BigDecimal sum(List<CostCollectRow> rows, String element) {
        BigDecimal total = BigDecimal.ZERO;
        for (CostCollectRow row : rows) {
            if (element.equals(row.element())) {
                total = total.add(row.amount());
            }
        }
        return MomSupport.money(total);
    }

    private static BigDecimal sumQty(List<CostCollectRow> rows, String element) {
        BigDecimal total = BigDecimal.ZERO;
        for (CostCollectRow row : rows) {
            if (element.equals(row.element())) {
                total = total.add(row.quantity());
            }
        }
        return MomSupport.qty(total);
    }

    private static BigDecimal baseQty(CostStandardRow row) {
        return row.baseQty() == null || row.baseQty().signum() == 0
                ? BigDecimal.ONE : row.baseQty();
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_cost",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
