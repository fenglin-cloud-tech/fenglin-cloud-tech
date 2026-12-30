package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.BomLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.BomRow;
import com.fenglin.cloud.mom.dao.MomRepository.CostStandardLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.CostStandardRow;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dao.MomRepository.OperationRow;
import com.fenglin.cloud.mom.dao.MomRepository.OrderRow;
import com.fenglin.cloud.mom.dao.MomRepository.RoutingRow;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRestoration;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRestorationLine;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRollupRequest;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostStandard;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostStandardLine;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostStandardLineRequest;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostStandardRequest;

/**
 * MOM-V01 标准成本：手工维护与按 BOM + 工艺路线逐层卷积（成本卷积），发布后供结算与成本还原使用。
 *
 * <p>卷积口径：材料按生效已发布 BOM 展开，组件优先取本期间已发布标准成本，
 * 自制件无标准成本时递归卷积其 BOM；人工与制造费用按已发布工艺路线的
 * （准备工时 + 单件加工工时）/ 60 小时 × 费率计入。所有金额保留 4 位小数。</p>
 */
@Service
public class MomCostStandardService {

    private static final BigDecimal MINUTES_PER_HOUR = new BigDecimal("60");

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final MomBomService bomService;
    private final MomWorkOrderService workOrders;
    private final AuditClient auditClient;

    public MomCostStandardService(JdbcTemplate jdbc, MomSequence sequence,
                                  MomMasterDataService masterData, MomBomService bomService,
                                  MomWorkOrderService workOrders, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.bomService = bomService;
        this.workOrders = workOrders;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 查询

    public List<CostStandard> standards(String materialId, String plantId, String period,
                                        String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, standard_no, material_id, material_code, "
                + "material_name, plant_id, period_no, version, status, source, base_qty, material_cost, labor_cost, "
                + "overhead_cost, total_cost, currency, description, created_by, released_by, released_at, "
                + "created_at, updated_at FROM mom_cost_standard WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (materialId != null && !materialId.isBlank()) {
            sql.append(" AND material_id = ?");
            args.add(materialId.trim());
        }
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        if (period != null && !period.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(MomSupport.period(period, "期间", null));
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(MomSupport.enumValue(status, MomSupport.COST_STANDARD_STATUSES, "标准成本状态",
                    null));
        }
        sql.append(" ORDER BY period_no DESC, material_code, version DESC");
        return jdbc.query(sql.toString(), MomRepository.COST_STANDARD_MAPPER, args.toArray())
                .stream().map(this::toStandard).toList();
    }

    /**
     * 处理相关数据，入参依次为standardId 入参。
     *
     * @param standardId standardId 入参
     *
     * @return 相关数据
     */
    public CostStandard standard(String standardId) {
        String tenantId = MomSupport.requireTenant();
        return toStandard(requireStandard(tenantId, standardId));
    }

    // ---------------------------------------------------------------- 手工维护

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CostStandard create(CostStandardRequest request) {
        String tenantId = MomSupport.requireTenant();
        MaterialRow material = masterData.requireMaterial(tenantId,
                MomSupport.requireText(request.materialId(), "标准成本物料"));
        var plant = masterData.requirePlant(tenantId,
                MomSupport.requireText(request.plantId(), "标准成本工厂"));
        String period = MomSupport.period(request.period(), "标准成本期间", null);
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("标准成本至少需要一条成本行");
        }
        List<CostStandardLineRow> lines = new ArrayList<>();
        int lineNo = 1;
        for (CostStandardLineRequest line : request.lines()) {
            lines.add(buildLine(tenantId, lineNo++, line));
        }
        return persist(tenantId, material, plant.id(), period, "MANUAL",
                request.currency(), request.description(), lines);
    }

    // ---------------------------------------------------------------- 成本卷积

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CostStandard rollup(CostRollupRequest request) {
        String tenantId = MomSupport.requireTenant();
        MaterialRow material = masterData.requireMaterial(tenantId,
                MomSupport.requireText(request.materialId(), "卷积物料"));
        var plant = masterData.requirePlant(tenantId,
                MomSupport.requireText(request.plantId(), "卷积工厂"));
        String period = MomSupport.period(request.period(), "卷积期间", null);
        BigDecimal laborRate = request.laborRate() == null
                ? new BigDecimal("100") : MomSupport.rate(request.laborRate());
        BigDecimal overheadRate = request.overheadRate() == null
                ? new BigDecimal("80") : MomSupport.rate(request.overheadRate());
        if (laborRate.signum() < 0 || overheadRate.signum() < 0) {
            throw ApiException.badRequest("人工费率与制造费用费率不能为负数");
        }
        RollupResult result = rollupUnitCost(tenantId, material.id(), plant.id(), period,
                laborRate, overheadRate, new HashSet<>(), 0);
        return persist(tenantId, material, plant.id(), period, "ROLLUP", request.currency(),
                request.description(), result.lines());
    }

    /**
     * 递归卷积单件标准成本：组件标准成本 / 递归 BOM + 工艺路线人工与制造费用。
     */
    private RollupResult rollupUnitCost(String tenantId, String materialId, String plantId,
                                        String period, BigDecimal laborRate,
                                        BigDecimal overheadRate, Set<String> path, int level) {
        if (level > 20) {
            throw ApiException.unprocessable("BOM 层级超过 20 层，疑似循环引用：" + materialId);
        }
        if (!path.add(materialId)) {
            throw MomSupport.conflict("BOM 存在循环引用，无法卷积标准成本：" + materialId);
        }
        try {
            MaterialRow material = masterData.requireMaterial(tenantId, materialId);
            LocalDate effectiveDate = YearMonth.parse(period).atEndOfMonth();
            List<CostStandardLineRow> lines = new ArrayList<>();
            BigDecimal materialCost = BigDecimal.ZERO;
            BigDecimal laborCost = BigDecimal.ZERO;
            BigDecimal overheadCost = BigDecimal.ZERO;
            int[] lineNo = {1};

            Optional<BomRow> bom = bomService.effectiveBom(tenantId, materialId, effectiveDate);
            if (bom.isPresent()) {
                for (BomLineRow bomLine : bomService.linesOf(tenantId, bom.get().id())) {
                    if (bomLine.substituteRank() > 0) {
                        continue;
                    }
                    MaterialRow component = masterData.requireMaterial(tenantId,
                            bomLine.componentMaterialId());
                    BigDecimal required = MomBomService.explodeQuantity(BigDecimal.ONE,
                            bom.get().baseQty(), bomLine.quantity(), bomLine.lossRate());
                    BigDecimal unitCost = componentUnitCost(tenantId, component,
                            plantId, period, laborRate, overheadRate, path, level + 1);
                    BigDecimal amount = MomSupport.money(required.multiply(unitCost));
                    materialCost = materialCost.add(amount);
                    lines.add(new CostStandardLineRow(MomSupport.id("csl"), null, lineNo[0]++,
                            "MATERIAL", "COMPONENT", component.id(), component.code(), null, null,
                            null, required, unitCost, amount, component.unit(),
                            "BOM 行 " + bomLine.lineNo()));
                }
            }

            Optional<RoutingRow> routing = effectiveRouting(tenantId, materialId, plantId,
                    effectiveDate);
            if (routing.isPresent()) {
                for (OperationRow operation : operationsOf(tenantId, routing.get().id())) {
                    BigDecimal setup = operation.setupMinutes() == null
                            ? BigDecimal.ZERO : operation.setupMinutes();
                    BigDecimal run = operation.runMinutesPerUnit() == null
                            ? BigDecimal.ZERO : operation.runMinutesPerUnit();
                    BigDecimal hours = setup.add(run).divide(MINUTES_PER_HOUR, 6,
                            RoundingMode.HALF_UP);
                    if (hours.signum() <= 0) {
                        continue;
                    }
                    BigDecimal laborAmount = MomSupport.money(hours.multiply(laborRate));
                    laborCost = laborCost.add(laborAmount);
                    lines.add(new CostStandardLineRow(MomSupport.id("csl"), null, lineNo[0]++,
                            "LABOR", "OPERATION", null, null, operation.seqNo(),
                            operation.operationCode(), operation.workCenterId(), hours, laborRate,
                            laborAmount, "HOUR", "工序 " + operation.operationCode()));
                    BigDecimal overheadAmount = MomSupport.money(hours.multiply(overheadRate));
                    overheadCost = overheadCost.add(overheadAmount);
                    lines.add(new CostStandardLineRow(MomSupport.id("csl"), null, lineNo[0]++,
                            "OVERHEAD", "OPERATION", null, null, operation.seqNo(),
                            operation.operationCode(), operation.workCenterId(), hours,
                            overheadRate, overheadAmount, "HOUR",
                            "工序 " + operation.operationCode()));
                }
            }
            return new RollupResult(lines, MomSupport.money(materialCost),
                    MomSupport.money(laborCost), MomSupport.money(overheadCost));
        } finally {
            path.remove(materialId);
        }
    }

    private BigDecimal componentUnitCost(String tenantId, MaterialRow component, String plantId,
                                         String period, BigDecimal laborRate,
                                         BigDecimal overheadRate, Set<String> path, int level) {
        Optional<CostStandardRow> standard = latestReleased(tenantId, component.id(), plantId,
                period);
        if (standard.isPresent()) {
            BigDecimal base = standard.get().baseQty() == null
                    || standard.get().baseQty().signum() == 0
                    ? BigDecimal.ONE : standard.get().baseQty();
            return standard.get().totalCost().divide(base, 6, RoundingMode.HALF_UP);
        }
        Optional<BomRow> childBom = bomService.effectiveBom(tenantId, component.id(),
                YearMonth.parse(period).atEndOfMonth());
        if (childBom.isPresent()) {
            RollupResult result = rollupUnitCost(tenantId, component.id(), plantId, period,
                    laborRate, overheadRate, path, level);
            BigDecimal base = childBom.get().baseQty() == null
                    || childBom.get().baseQty().signum() == 0
                    ? BigDecimal.ONE : childBom.get().baseQty();
            return result.total().divide(base, 6, RoundingMode.HALF_UP);
        }
        throw ApiException.unprocessable("组件 " + component.code()
                + " 缺少已发布标准成本且无 BOM，无法卷积");
    }

    // ---------------------------------------------------------------- 发布

    /**
     * 处理相关数据，入参依次为standardId 入参。
     *
     * @param standardId standardId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public CostStandard release(String standardId) {
        String tenantId = MomSupport.requireTenant();
        CostStandardRow row = requireStandard(tenantId, standardId);
        if ("RELEASED".equals(row.status())) {
            throw MomSupport.conflict("标准成本已发布：" + row.standardNo());
        }
        if ("OBSOLETE".equals(row.status())) {
            throw MomSupport.conflict("标准成本已失效，不能发布：" + row.standardNo());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_cost_standard SET status = 'OBSOLETE', updated_at = ?
                WHERE tenant_id = ? AND material_id = ? AND plant_id = ? AND period_no = ?
                  AND status = 'RELEASED'
                """, now, tenantId, row.materialId(), row.plantId(), row.periodNo());
        jdbc.update("""
                UPDATE mom_cost_standard SET status = 'RELEASED', released_by = ?, released_at = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, MomSupport.operatorId(), now, now, tenantId, standardId);
        audit(tenantId, "MOM_COST_STANDARD_RELEASE", standardId,
                "发布标准成本 " + row.standardNo());
        return toStandard(requireStandard(tenantId, standardId));
    }

    // ---------------------------------------------------------------- 成本还原

    /**
     * 处理相关数据，入参依次为订单标识、期间、quantity 入参。
     *
     * @param orderId 订单标识
     *
     * @param period 期间
     *
     * @param quantity quantity 入参
     *
     * @return 相关数据
     */
    public CostRestoration restoration(String orderId, String period, BigDecimal quantity) {
        String tenantId = MomSupport.requireTenant();
        OrderRow order = workOrders.requireOrder(tenantId, orderId);
        String resolvedPeriod = MomSupport.period(period, "期间", MomSupport.currentPeriod());
        MaterialRow material = masterData.requireMaterial(tenantId, order.materialId());
        CostStandardRow standard = latestReleased(tenantId, order.materialId(), order.plantId(),
                resolvedPeriod).orElseThrow(() -> ApiException.unprocessable(
                        "物料 " + material.code() + " 在期间 " + resolvedPeriod
                                + " 没有已发布标准成本，无法成本还原"));
        BigDecimal base = standard.baseQty() == null || standard.baseQty().signum() == 0
                ? BigDecimal.ONE : standard.baseQty();
        BigDecimal qty = quantity == null ? order.quantity() : MomSupport.nonNegative(quantity,
                "还原数量");
        BigDecimal unitCost = standard.totalCost().divide(base, 6, RoundingMode.HALF_UP);
        BigDecimal factor = qty.divide(base, 8, RoundingMode.HALF_UP);
        List<CostRestorationLine> lines = new ArrayList<>();
        restore(tenantId, standard, factor, 0, new HashSet<>(), lines);
        BigDecimal materialCost = BigDecimal.ZERO;
        BigDecimal laborCost = BigDecimal.ZERO;
        BigDecimal overheadCost = BigDecimal.ZERO;
        for (CostRestorationLine line : lines) {
            switch (line.element()) {
                case "LABOR" -> laborCost = laborCost.add(line.amount());
                case "OVERHEAD" -> overheadCost = overheadCost.add(line.amount());
                default -> materialCost = materialCost.add(line.amount());
            }
        }
        return new CostRestoration(order.id(), order.orderNo(), order.materialId(),
                order.materialCode(), resolvedPeriod, MomSupport.qty(qty), unitCost,
                MomSupport.money(unitCost.multiply(qty)), MomSupport.money(materialCost),
                MomSupport.money(laborCost), MomSupport.money(overheadCost), standard.id(), lines);
    }

    private void restore(String tenantId, CostStandardRow standard, BigDecimal factor, int level,
                         Set<String> path, List<CostRestorationLine> out) {
        if (level > 20) {
            throw ApiException.unprocessable("成本还原层级超过 20 层，疑似循环引用");
        }
        if (!path.add(standard.id())) {
            throw MomSupport.conflict("BOM 存在循环引用，无法成本还原：" + standard.standardNo());
        }
        try {
            for (CostStandardLineRow line : linesOf(tenantId, standard.id())) {
                BigDecimal amount = MomSupport.money(line.amount().multiply(factor));
                if ("MATERIAL".equals(line.element()) && line.componentMaterialId() != null) {
                    Optional<CostStandardRow> child = latestReleased(tenantId,
                            line.componentMaterialId(), standard.plantId(), standard.periodNo());
                    if (child.isPresent()) {
                        BigDecimal childBase = child.get().baseQty() == null
                                || child.get().baseQty().signum() == 0
                                ? BigDecimal.ONE : child.get().baseQty();
                        BigDecimal childFactor = factor.multiply(line.quantity())
                                .divide(childBase, 8, RoundingMode.HALF_UP);
                        restore(tenantId, child.get(), childFactor, level + 1, path, out);
                        continue;
                    }
                }
                MaterialRow component = line.componentMaterialId() == null ? null
                        : masterData.requireMaterial(tenantId, line.componentMaterialId());
                String materialId = line.componentMaterialId() == null ? standard.materialId()
                        : line.componentMaterialId();
                String materialCode = line.componentMaterialCode() == null
                        ? standard.materialCode() : line.componentMaterialCode();
                out.add(new CostRestorationLine(level, materialId, materialCode,
                        component == null ? standard.materialName() : component.name(),
                        line.element(), MomSupport.costElementLabel(line.element()),
                        MomSupport.qty(line.quantity().multiply(factor)), line.rate(), amount,
                        line.remark()));
            }
        } finally {
            path.remove(standard.id());
        }
    }

    // ---------------------------------------------------------------- 内部

    Optional<CostStandardRow> latestReleased(String tenantId, String materialId, String plantId,
                                             String period) {
        List<CostStandardRow> exact = jdbc.query("""
                SELECT id, tenant_id, standard_no, material_id, material_code, material_name, plant_id, period_no,
                       version, status, source, base_qty, material_cost, labor_cost, overhead_cost, total_cost,
                       currency, description, created_by, released_by, released_at, created_at,
                       updated_at FROM mom_cost_standard
                WHERE tenant_id = ? AND material_id = ? AND plant_id = ? AND period_no = ?
                  AND status = 'RELEASED'
                ORDER BY version DESC LIMIT 1
                """, MomRepository.COST_STANDARD_MAPPER, tenantId, materialId, plantId, period);
        if (!exact.isEmpty()) {
            return Optional.of(exact.get(0));
        }
        List<CostStandardRow> fallback = jdbc.query("""
                SELECT id, tenant_id, standard_no, material_id, material_code, material_name, plant_id, period_no,
                       version, status, source, base_qty, material_cost, labor_cost, overhead_cost, total_cost,
                       currency, description, created_by, released_by, released_at, created_at,
                       updated_at FROM mom_cost_standard
                WHERE tenant_id = ? AND material_id = ? AND plant_id = ? AND period_no <= ?
                  AND status = 'RELEASED'
                ORDER BY period_no DESC, version DESC LIMIT 1
                """, MomRepository.COST_STANDARD_MAPPER, tenantId, materialId, plantId, period);
        return fallback.stream().findFirst();
    }

    CostStandardRow requireStandard(String tenantId, String standardId) {
        List<CostStandardRow> rows = jdbc.query("SELECT id, tenant_id, standard_no, material_id, material_code, "
                + "material_name, plant_id, period_no, version, status, source, base_qty, material_cost, labor_cost, "
                + "overhead_cost, total_cost, currency, description, created_by, released_by, released_at, "
                + "created_at, updated_at FROM mom_cost_standard"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.COST_STANDARD_MAPPER,
                tenantId, standardId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("标准成本不存在：" + standardId);
        }
        return rows.get(0);
    }

    List<CostStandardLineRow> linesOf(String tenantId, String standardId) {
        return jdbc.query("SELECT id, tenant_id, standard_id, line_no, element, cost_object, component_material_id, "
                + "component_material_code, operation_seq, operation_code, work_center_id, quantity, rate, amount, "
                + "unit, remark, created_at FROM mom_cost_standard_line WHERE tenant_id = ?"
                        + " AND standard_id = ? ORDER BY line_no",
                MomRepository.COST_STANDARD_LINE_MAPPER, tenantId, standardId);
    }

    private CostStandardLineRow buildLine(String tenantId, int lineNo,
                                          CostStandardLineRequest request) {
        String element = MomSupport.enumValue(request.element(), MomSupport.COST_ELEMENTS,
                "成本要素", null);
        String costObject = "MATERIAL".equals(element) ? "COMPONENT" : "OPERATION";
        BigDecimal quantity = MomSupport.nonNegative(request.quantity(), "数量/工时");
        BigDecimal rate = MomSupport.rate(request.rate());
        if (rate.signum() < 0) {
            throw ApiException.badRequest("费率不能为负数");
        }
        BigDecimal amount = request.amount() == null
                ? MomSupport.money(quantity.multiply(rate))
                : MomSupport.nonNegativeMoney(request.amount(), "金额");
        if (quantity.signum() <= 0 && amount.signum() <= 0) {
            throw ApiException.badRequest("标准成本行数量与金额不能同时为 0");
        }
        String componentMaterialId = MomSupport.trimToNull(request.componentMaterialId());
        String componentCode = null;
        String unit = MomSupport.trimToNull(request.unit());
        if (componentMaterialId != null) {
            MaterialRow component = masterData.requireMaterial(tenantId, componentMaterialId);
            componentCode = component.code();
            unit = unit == null ? component.unit() : unit;
        }
        return new CostStandardLineRow(MomSupport.id("csl"), null, lineNo, element, costObject,
                componentMaterialId, componentCode, request.operationSeq(),
                MomSupport.trimToNull(request.operationCode()), null, quantity, rate, amount, unit,
                MomSupport.trimToNull(request.remark()));
    }

    private CostStandard persist(String tenantId, MaterialRow material, String plantId,
                                 String period, String source, String currency,
                                 String description, List<CostStandardLineRow> lines) {
        Integer maxVersion = jdbc.queryForObject("""
                SELECT COALESCE(MAX(version), 0) FROM mom_cost_standard
                WHERE tenant_id = ? AND material_id = ? AND plant_id = ? AND period_no = ?
                """, Integer.class, tenantId, material.id(), plantId, period);
        int version = (maxVersion == null ? 0 : maxVersion) + 1;
        BigDecimal materialCost = BigDecimal.ZERO;
        BigDecimal laborCost = BigDecimal.ZERO;
        BigDecimal overheadCost = BigDecimal.ZERO;
        for (CostStandardLineRow line : lines) {
            switch (line.element()) {
                case "MATERIAL" -> materialCost = materialCost.add(line.amount());
                case "LABOR" -> laborCost = laborCost.add(line.amount());
                default -> overheadCost = overheadCost.add(line.amount());
            }
        }
        BigDecimal total = MomSupport.money(materialCost.add(laborCost).add(overheadCost));
        String id = MomSupport.id("cstd");
        String standardNo = sequence.next(tenantId, "CSTD");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_cost_standard (id, tenant_id, standard_no, material_id,
                    material_code, material_name, plant_id, period_no, version, status, source,
                    base_qty, material_cost, labor_cost, overhead_cost, total_cost, currency,
                    description, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, 1, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, standardNo, material.id(), material.code(), material.name(),
                plantId, period, version, source, MomSupport.money(materialCost),
                MomSupport.money(laborCost), MomSupport.money(overheadCost), total,
                currency == null || currency.isBlank() ? "CNY" : currency.trim().toUpperCase(),
                MomSupport.trimToNull(description), MomSupport.operatorId(), now, now);
        int lineNo = 1;
        for (CostStandardLineRow line : lines) {
            jdbc.update("""
                    INSERT INTO mom_cost_standard_line (id, tenant_id, standard_id, line_no,
                        element, cost_object, component_material_id, component_material_code,
                        operation_seq, operation_code, work_center_id, quantity, rate, amount, unit,
                        remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, MomSupport.id("csl"), tenantId, id, lineNo++, line.element(),
                    line.costObject(), line.componentMaterialId(), line.componentMaterialCode(),
                    line.operationSeq(), line.operationCode(), line.workCenterId(), line.quantity(),
                    line.rate(), line.amount(), line.unit(), line.remark(), now);
        }
        audit(tenantId, "MOM_COST_STANDARD_CREATE", id,
                "创建标准成本 " + standardNo + "，总额=" + total);
        return toStandard(requireStandard(tenantId, id));
    }

    private Optional<RoutingRow> effectiveRouting(String tenantId, String materialId,
                                                  String plantId, LocalDate date) {
        List<RoutingRow> rows = jdbc.query("""
                SELECT id, tenant_id, routing_no, material_id, material_code, material_name, version, status,
                       plant_id, effective_from, effective_to, description, created_by, released_by, released_at,
                       created_at, updated_at FROM mom_routing
                WHERE tenant_id = ? AND material_id = ? AND plant_id = ? AND status = 'RELEASED'
                  AND (effective_from IS NULL OR effective_from <= ?)
                  AND (effective_to IS NULL OR effective_to >= ?)
                ORDER BY version DESC LIMIT 1
                """, MomRepository.ROUTING_MAPPER, tenantId, materialId, plantId,
                Date.valueOf(date), Date.valueOf(date));
        return rows.stream().findFirst();
    }

    private List<OperationRow> operationsOf(String tenantId, String routingId) {
        return jdbc.query("SELECT id, tenant_id, routing_id, seq_no, operation_code, name, work_center_id, "
                + "work_center_code, work_center_name, setup_minutes, run_minutes_per_unit, queue_minutes, "
                + "description, created_at, updated_at FROM mom_routing_operation WHERE tenant_id = ?"
                        + " AND routing_id = ? ORDER BY seq_no", MomRepository.OPERATION_MAPPER,
                tenantId, routingId);
    }

    private CostStandard toStandard(CostStandardRow row) {
        List<CostStandardLine> lines = linesOf(MomSupport.requireTenant(), row.id())
                .stream().map(line -> new CostStandardLine(line.id(), line.lineNo(), line.element(),
                        line.costObject(), line.componentMaterialId(), line.componentMaterialCode(),
                        line.operationSeq(), line.operationCode(), line.workCenterId(),
                        line.quantity(), line.rate(), line.amount(), line.unit(), line.remark()))
                .toList();
        return new CostStandard(row.id(), row.standardNo(), row.materialId(), row.materialCode(),
                row.materialName(), row.plantId(), row.periodNo(), row.version(), row.status(),
                MomSupport.costStatusLabel(row.status()), row.source(), row.baseQty(),
                row.materialCost(), row.laborCost(), row.overheadCost(), row.totalCost(),
                row.currency(), row.description(), row.createdBy(), row.releasedBy(),
                MomSupport.iso(row.releasedAt()), MomSupport.iso(row.createdAt()), lines);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_cost_standard",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private record RollupResult(List<CostStandardLineRow> lines, BigDecimal materialCost,
                                BigDecimal laborCost, BigDecimal overheadCost) {
        BigDecimal total() {
            return MomSupport.money(materialCost.add(laborCost).add(overheadCost));
        }
    }
}
