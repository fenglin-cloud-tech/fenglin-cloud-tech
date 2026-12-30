package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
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
import com.fenglin.cloud.mom.dao.MomRepository.InventoryRow;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dao.MomRepository.MpsLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.MpsRow;
import com.fenglin.cloud.mom.dao.MomRepository.MrpDemandRow;
import com.fenglin.cloud.mom.dao.MomRepository.MrpRunRow;
import com.fenglin.cloud.mom.dao.MomRepository.PlannedOrderRow;
import com.fenglin.cloud.mom.dto.MomDtos.MrpDemand;
import com.fenglin.cloud.mom.dto.MomDtos.MrpRun;
import com.fenglin.cloud.mom.dto.MomDtos.MrpRunDetail;
import com.fenglin.cloud.mom.dto.MomDtos.MrpRunRequest;
import com.fenglin.cloud.mom.dto.MomDtos.PlannedOrder;

/**
 * MOM-01 MRP：按 BOM 逐层展开毛需求，扣减库存与在途得到净需求，生成计划订单。
 *
 * <p>展开遵循低层码（low-level code）：同一物料在多条 BOM 路径中出现时，以其最深层级为准，
 * 保证所有上层需求汇总后只净算一次。自制件继续按生效 BOM 展开，外购件生成采购类计划订单。</p>
 */
@Service
public class MomMrpService {

    private static final int MAX_LEVEL = 10;

    /** 锁等待兜底上限（秒）：正常排队在秒级，这里只防异常长事务。 */
    private static final long LOCK_TIMEOUT = 60L;

    /** 批量写入的批大小：单批 500 行可把 1,000+ 次 INSERT 往返压到个位数。 */
    private static final int BATCH_SIZE = 500;

    /** 单号一次分配多少个：MRP 计划订单数在千级，按 256 一段分配即可。 */
    private static final int NUMBER_BLOCK = 256;

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final MomBomService bomService;
    private final MomPlanningService planningService;
    private final AuditClient auditClient;
    private final boolean postgres;

    public MomMrpService(JdbcTemplate jdbc, MomSequence sequence, MomMasterDataService masterData,
                         MomBomService bomService, MomPlanningService planningService,
                         AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.bomService = bomService;
        this.planningService = planningService;
        this.auditClient = auditClient;
        this.postgres = isPostgres(jdbc);
    }

    /** 方言判定：`SET LOCAL lock_timeout` 等语句只在 PostgreSQL 下执行（H2 单测不认）。 */
    private static boolean isPostgres(JdbcTemplate jdbc) {
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            return connection.getMetaData().getDatabaseProductName().toLowerCase()
                    .contains("postgresql");
        } catch (SQLException ex) {
            return false;
        }
    }

    /**
     * 处理相关数据，入参依次为mpsId 入参。
     *
     * @param mpsId mpsId 入参
     *
     * @return 相关数据
     */
    public List<MrpRun> runs(String mpsId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, run_no, mps_id, plant_id, status, run_at, "
                + "run_by, demand_count, planned_order_count, remark FROM mom_mrp_run WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (mpsId != null && !mpsId.isBlank()) {
            sql.append(" AND mps_id = ?");
            args.add(mpsId.trim());
        }
        sql.append(" ORDER BY run_at DESC");
        return jdbc.query(sql.toString(), MomRepository.MRP_RUN_MAPPER, args.toArray()).stream()
                .map(MomMrpService::toRun)
                .toList();
    }

    /**
     * 执行明细，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 明细
     */
    public MrpRunDetail runDetail(String runId) {
        String tenantId = MomSupport.requireTenant();
        MrpRunRow run = requireRun(tenantId, runId);
        return new MrpRunDetail(toRun(run), demands(tenantId, runId), plannedOrders(tenantId, runId));
    }

    MrpRunRow requireRun(String tenantId, String runId) {
        List<MrpRunRow> rows = jdbc.query("SELECT id, tenant_id, run_no, mps_id, plant_id, status, run_at, run_by, "
                + "demand_count, planned_order_count, remark FROM mom_mrp_run WHERE tenant_id = ? AND id = ?",
                MomRepository.MRP_RUN_MAPPER, tenantId, runId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("MRP 运行记录不存在：" + runId);
        }
        return rows.get(0);
    }

    List<MrpDemandRow> demandRows(String tenantId, String runId) {
        return jdbc.query("SELECT id, tenant_id, run_id, level, material_id, material_code, material_name, unit, "
                + "gross_requirement, on_hand_qty, in_transit_qty, safety_stock, net_requirement, planned_order_qty, "
                + "planned_start_date, planned_release_date, source_type, parent_material_code, bom_id, "
                + "created_at FROM mom_mrp_demand WHERE tenant_id = ? AND run_id = ?"
                + " ORDER BY level, material_code", MomRepository.MRP_DEMAND_MAPPER, tenantId, runId);
    }

    List<PlannedOrderRow> plannedOrderRows(String tenantId, String runId) {
        return jdbc.query("SELECT id, tenant_id, run_id, order_no, material_id, material_code, material_name, unit, "
                + "order_type, quantity, start_date, due_date, status, source_type, source_ref, "
                + "created_at FROM mom_planned_order WHERE tenant_id = ? AND run_id = ?"
                + " ORDER BY due_date, material_code", MomRepository.PLANNED_ORDER_MAPPER, tenantId,
                runId);
    }

    private List<MrpDemand> demands(String tenantId, String runId) {
        return demandRows(tenantId, runId).stream()
                .map(row -> new MrpDemand(row.id(), row.level(), row.materialId(), row.materialCode(),
                        row.materialName(), row.unit(), row.grossRequirement(), row.onHandQty(),
                        row.inTransitQty(), row.safetyStock(), row.netRequirement(),
                        row.plannedOrderQty(), MomSupport.dateText(row.plannedStartDate()),
                        MomSupport.dateText(row.plannedReleaseDate()), row.sourceType(),
                        row.parentMaterialCode(), row.bomId()))
                .toList();
    }

    /**
     * 同一租户的 MRP 串行执行：锁定本租户一行（非全表），并发请求排队；
     * 拿锁失败（锁等待超时/死锁）返回 409，由调用方稍后重试。
     *
     * <p>压测定位（P4）：6 并发下 P95 4.2s 中约 80% 是锁等待而非计算——
     * 同租户串行是业务正确性要求（库存抵扣/展开必须基于一致快照），不能取消。
     * 因此本章的优化目标是「把单次运行成本降下来，让串行队列快速排空」，
     * 这里只加 {@value #LOCK_TIMEOUT} 秒的 {@code lock_timeout} 作为兜底：
     * 防止异常长事务把请求线程无限拖住，正常排队（数秒级）不受影响。</p>
     */
    private void acquireTenantLock(String tenantId) {
        try {
            jdbc.update("""
                    INSERT INTO mom_mrp_run_lock (tenant_id, locked_at) VALUES (?, ?)
                    ON CONFLICT DO NOTHING
                    """, tenantId, MomSupport.now());
            if (postgres) {
                // 仅 PostgreSQL 支持 SET LOCAL；H2（本地/单测）跳过，不影响串行语义
                jdbc.execute("SET LOCAL lock_timeout = '" + LOCK_TIMEOUT + "s'");
            }
            jdbc.queryForObject("""
                    SELECT tenant_id FROM mom_mrp_run_lock WHERE tenant_id = ? FOR UPDATE
                    """, String.class, tenantId);
        } catch (ConcurrencyFailureException ex) {
            throw MomSupport.conflict("同租户 MRP 正在执行，请稍后重试");
        } catch (DataAccessException ex) {
            if (isLockTimeout(ex)) {
                throw MomSupport.conflict("同租户 MRP 正在执行，请稍后重试");
            }
            throw ex;
        }
    }

    private static boolean isLockTimeout(Throwable error) {
        Throwable current = error;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.contains("lock timeout")) {
                return true;
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return false;
    }

    private List<PlannedOrder> plannedOrders(String tenantId, String runId) {
        return plannedOrderRows(tenantId, runId).stream()
                .map(row -> new PlannedOrder(row.id(), row.runId(), row.orderNo(), row.materialId(),
                        row.materialCode(), row.materialName(), row.unit(), row.orderType(),
                        row.quantity(), MomSupport.dateText(row.startDate()),
                        MomSupport.dateText(row.dueDate()), row.status(),
                        MomSupport.statusLabel(row.status()), row.sourceType(), row.sourceRef()))
                .toList();
    }

    /**
     * 执行一次 MRP：MPS 独立需求 → BOM 逐层展开 → 净需求 → 计划订单。
     */
    @Transactional
    public MrpRunDetail run(MrpRunRequest request) {
        String tenantId = MomSupport.requireTenant();
        acquireTenantLock(tenantId);
        MpsRow mps = planningService.requireMps(tenantId,
                MomSupport.requireText(request.mpsId(), "主生产计划"));
        if (!"RELEASED".equals(mps.status())) {
            throw MomSupport.conflict("只有已发布的主生产计划可以运行 MRP，当前状态：" + mps.status());
        }
        List<MpsLineRow> mpsLines = planningService.linesOf(tenantId, mps.id());
        if (mpsLines.isEmpty()) {
            throw ApiException.badRequest("主生产计划没有独立需求，无法运行 MRP");
        }

        Map<String, BomRow> bomByMaterial = releasedBoms(tenantId);
        // 一次取回本租户全部 BOM 行（压测数据 253 个 BOM / 1,159 行），替代 250+ 次逐 BOM 查询
        Map<String, List<BomLineRow>> bomLines = new HashMap<>(bomService.linesByBom(tenantId));
        Map<String, Integer> lowLevelCodes = lowLevelCodes(tenantId, mpsLines, bomByMaterial,
                bomLines);

        Map<String, Demand> pending = new LinkedHashMap<>();
        for (MpsLineRow line : mpsLines) {
            if ("CANCELLED".equals(line.status())) {
                continue;
            }
            pending.computeIfAbsent(line.materialId(), key -> new Demand(line.materialId(),
                            line.materialCode(), line.materialName(), line.unit()))
                    .add(line.quantity(), line.demandDate(), "MPS", null);
        }

        String runId = MomSupport.id("mrp");
        String runNo = sequence.next(tenantId, "MRP");
        Timestamp now = MomSupport.now();
        int demandCount = 0;
        int plannedOrderCount = 0;
        int maxLevel = lowLevelCodes.values().stream().max(Comparator.naturalOrder()).orElse(0);

        Map<String, BigDecimal> onHandBalance = new HashMap<>();
        Map<String, BigDecimal> inTransitBalance = new HashMap<>();
        for (InventoryRow row : masterData.inventoryRows(tenantId, mps.plantId())) {
            onHandBalance.merge(row.materialId(), row.onHandQty(), BigDecimal::add);
            inTransitBalance.merge(row.materialId(), row.inTransitQty(), BigDecimal::add);
        }

        // 一次预加载本租户物料主数据，替代展开过程中逐物料回查（N+1）
        Map<String, MaterialRow> materialIndex = masterData.materialIndex(tenantId);

        List<String> processed = new ArrayList<>();
        List<Object[]> demandBatch = new ArrayList<>(BATCH_SIZE);
        List<Object[]> orderBatch = new ArrayList<>(BATCH_SIZE);
        // 直接累积响应视图：原实现落库后再把 1,000+ 需求行与 1,000+ 计划订单整表读回并映射，
        // 单次运行多出两次大结果集往返（6 VU 下 P95 598ms 的主要可压缩项之一）。
        List<MrpDemand> demandViews = new ArrayList<>();
        List<PlannedOrder> orderViews = new ArrayList<>();
        OrderNumbers orderNumbers = new OrderNumbers(tenantId, "PLO");
        for (int level = 0; level <= Math.min(MAX_LEVEL, maxLevel); level++) {
            for (String materialId : new ArrayList<>(pending.keySet())) {
                int materialLevel = lowLevelCodes.getOrDefault(materialId, level);
                if (materialLevel != level) {
                    continue;
                }
                Demand demand = pending.get(materialId);
                processed.add(materialId);
                MaterialRow material = materialIndex.get(materialId);
                if (material == null) {
                    throw ApiException.notFound("物料不存在：" + materialId);
                }
                BigDecimal gross = MomSupport.qty(demand.gross);
                BigDecimal onHand = MomSupport.qty(onHandBalance.getOrDefault(materialId,
                        BigDecimal.ZERO));
                BigDecimal inTransit = MomSupport.qty(inTransitBalance.getOrDefault(materialId,
                        BigDecimal.ZERO));
                BigDecimal safety = MomSupport.qty(material.safetyStock());
                BigDecimal net = gross.add(safety).subtract(onHand).subtract(inTransit);
                if (net.signum() < 0) {
                    net = BigDecimal.ZERO;
                }
                net = MomSupport.qty(net);
                LocalDate dueDate = demand.dueDate == null ? LocalDate.now() : demand.dueDate;
                LocalDate startDate = dueDate.minusDays(material.leadDays());
                String sourceType = level == 0 ? "MPS" : "BOM";
                // 需求行先入批，满 BATCH_SIZE 再落库（原实现每行一次 INSERT，单次运行 1,000+ 次往返）
                String demandId = MomSupport.id("mrpd");
                String startText = MomSupport.dateText(startDate);
                demandBatch.add(new Object[]{demandId, tenantId, runId, level,
                        material.id(), material.code(), material.name(), material.unit(), gross,
                        onHand, inTransit, safety, net, net, Date.valueOf(startDate),
                        Date.valueOf(startDate), sourceType,
                        demand.parentCodes.isEmpty() ? null : demand.parentCodes.iterator().next(),
                        null, now});
                demandViews.add(new MrpDemand(demandId, level, material.id(), material.code(),
                        material.name(), material.unit(), gross, onHand, inTransit, safety, net, net,
                        startText, startText, sourceType,
                        demand.parentCodes.isEmpty() ? null : demand.parentCodes.iterator().next(),
                        null));
                demandCount++;
                if (demandBatch.size() >= BATCH_SIZE) {
                    flushDemands(demandBatch);
                }

                if (net.signum() <= 0) {
                    continue;
                }
                // 库存与在途先被本次净需求消耗，避免同物料多轮重复抵扣
                BigDecimal used = onHand.add(inTransit).min(gross.add(safety));
                BigDecimal remainingOnHand = onHand.subtract(used.min(onHand));
                onHandBalance.put(materialId, remainingOnHand.max(BigDecimal.ZERO));
                inTransitBalance.put(materialId,
                        inTransit.subtract(used.subtract(onHand).max(BigDecimal.ZERO))
                                .max(BigDecimal.ZERO));

                BomRow bom = bomByMaterial.get(materialId);
                boolean make = "MAKE".equals(material.materialType()) && bom != null;
                String orderType = make ? "MAKE" : "BUY";
                // 单号改为按段批量取号（每段 256 个，1 条 UPDATE ... RETURNING），
                // 原实现每个计划订单 3 条 SQL，是单次运行最大的一笔语句开销
                String orderNo = orderNumbers.next();
                String orderId = MomSupport.id("plo");
                orderBatch.add(new Object[]{orderId, tenantId, runId,
                        orderNo, material.id(), material.code(), material.name(),
                        material.unit(), orderType, net, Date.valueOf(startDate),
                        Date.valueOf(dueDate), sourceType, mps.id(), now});
                orderViews.add(new PlannedOrder(orderId, runId, orderNo, material.id(),
                        material.code(), material.name(), material.unit(), orderType, net,
                        startText, MomSupport.dateText(dueDate), "PLANNED",
                        MomSupport.statusLabel("PLANNED"), sourceType, mps.id()));
                plannedOrderCount++;
                if (orderBatch.size() >= BATCH_SIZE) {
                    flushOrders(orderBatch);
                }

                if (!make) {
                    continue;
                }
                List<BomLineRow> lines = bomLines.computeIfAbsent(bom.id(),
                        key -> bomService.linesOf(tenantId, key));
                for (BomLineRow line : lines) {
                    if (line.substituteRank() > 0) {
                        continue;
                    }
                    BigDecimal childQty = MomBomService.explodeQuantity(net, bom.baseQty(),
                            line.quantity(), line.lossRate());
                    pending.computeIfAbsent(line.componentMaterialId(),
                                    key -> new Demand(line.componentMaterialId(),
                                            line.componentCode(), line.componentName(), line.unit()))
                            .add(childQty, dueDate, "BOM", material.code());
                }
            }
            processed.forEach(pending::remove);
            processed.clear();
        }
        if (!pending.isEmpty()) {
            throw ApiException.unprocessable("MRP 展开存在未能定层的物料（可能 BOM 存在循环）："
                    + pending.keySet());
        }
        flushDemands(demandBatch);
        flushOrders(orderBatch);

        jdbc.update("""
                INSERT INTO mom_mrp_run (id, tenant_id, run_no, mps_id, plant_id, status, run_at,
                    run_by, demand_count, planned_order_count, remark)
                VALUES (?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?, ?)
                """, runId, tenantId, runNo, mps.id(), mps.plantId(), now, MomSupport.operatorId(),
                demandCount, plannedOrderCount, MomSupport.trimToNull(request.remark()));
        audit(tenantId, "MOM_MRP_RUN", runId, "运行 MRP " + runNo + "，计划订单 " + plannedOrderCount);
        // 响应直接用本次内存结果组装，保持与 runDetail 一致的排序口径（层级/物料、到期日/物料），
        // 不再回表读取 2,000+ 行。
        demandViews.sort(Comparator.comparingInt(MrpDemand::level)
                .thenComparing(MrpDemand::materialCode));
        orderViews.sort(Comparator.comparing(PlannedOrder::dueDate)
                .thenComparing(PlannedOrder::materialCode));
        MrpRun run = new MrpRun(runId, runNo, mps.id(), mps.plantId(), "COMPLETED",
                MomSupport.iso(now.toInstant()), MomSupport.operatorId(), demandCount,
                plannedOrderCount, MomSupport.trimToNull(request.remark()));
        return new MrpRunDetail(run, demandViews, orderViews);
    }

    /** 需求行批量落库（同事务，批间不提交）。 */
    private void flushDemands(List<Object[]> batch) {
        if (batch.isEmpty()) {
            return;
        }
        jdbc.batchUpdate("""
                INSERT INTO mom_mrp_demand (id, tenant_id, run_id, level, material_id,
                    material_code, material_name, unit, gross_requirement, on_hand_qty,
                    in_transit_qty, safety_stock, net_requirement, planned_order_qty,
                    planned_start_date, planned_release_date, source_type,
                    parent_material_code, bom_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, batch);
        batch.clear();
    }

    /** 计划订单批量落库（同事务）。 */
    private void flushOrders(List<Object[]> batch) {
        if (batch.isEmpty()) {
            return;
        }
        jdbc.batchUpdate("""
                INSERT INTO mom_planned_order (id, tenant_id, run_id, order_no, material_id,
                    material_code, material_name, unit, order_type, quantity, start_date,
                    due_date, status, source_type, source_ref, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PLANNED', ?, ?, ?)
                """, batch);
        batch.clear();
    }

    /**
     * 计划订单号分配器：按 {@value #NUMBER_BLOCK} 个一段向数据库取号，段内内存下发。
     * 取号仍走 {@link MomSequence} 的行锁递增，跨实例/跨事务都不会重号。
     */
    private final class OrderNumbers {
        private final String tenantId;
        private final String prefix;
        private int[] block = new int[0];
        private int cursor;

        private OrderNumbers(String tenantId, String prefix) {
            this.tenantId = tenantId;
            this.prefix = prefix;
        }

        private String next() {
            if (cursor >= block.length) {
                block = sequence.nextRange(tenantId, prefix, NUMBER_BLOCK);
                cursor = 0;
            }
            return MomSequence.format(prefix, block[cursor++]);
        }
    }

    private Map<String, BomRow> releasedBoms(String tenantId) {
        List<BomRow> rows = jdbc.query("SELECT id, tenant_id, bom_no, material_id, material_code, material_name, "
                + "version, status, base_qty, plant_id, effective_from, effective_to, description, created_by, "
                + "released_by, released_at, created_at, updated_at FROM mom_bom WHERE tenant_id = ?"
                + " AND status = 'RELEASED' ORDER BY version", MomRepository.BOM_MAPPER, tenantId);
        Map<String, BomRow> map = new HashMap<>();
        rows.forEach(row -> map.put(row.materialId(), row));
        return map;
    }

    /**
     * 低层码：物料在多条 BOM 路径中出现时取最深层级。
     */
    private Map<String, Integer> lowLevelCodes(String tenantId, List<MpsLineRow> mpsLines,
                                               Map<String, BomRow> bomByMaterial,
                                               Map<String, List<BomLineRow>> bomLines) {
        Map<String, Integer> levels = new HashMap<>();
        for (MpsLineRow line : mpsLines) {
            walk(tenantId, line.materialId(), 0, bomByMaterial, bomLines, levels,
                    new HashSet<>());
        }
        return levels;
    }

    private void walk(String tenantId, String materialId, int depth,
                      Map<String, BomRow> bomByMaterial, Map<String, List<BomLineRow>> bomLines,
                      Map<String, Integer> levels, Set<String> path) {
        levels.merge(materialId, depth, Math::max);
        BomRow bom = bomByMaterial.get(materialId);
        if (bom == null || depth >= MAX_LEVEL || path.contains(materialId)) {
            return;
        }
        path.add(materialId);
        List<BomLineRow> lines = bomLines.computeIfAbsent(bom.id(),
                key -> bomService.linesOf(tenantId, key));
        for (BomLineRow line : lines) {
            if (line.substituteRank() > 0) {
                continue;
            }
            walk(tenantId, line.componentMaterialId(), depth + 1, bomByMaterial, bomLines, levels,
                    path);
        }
        path.remove(materialId);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_mrp", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }

    static MrpRun toRun(MrpRunRow row) {
        return new MrpRun(row.id(), row.runNo(), row.mpsId(), row.plantId(), row.status(),
                MomSupport.iso(row.runAt()), row.runBy(), row.demandCount(), row.plannedOrderCount(),
                row.remark());
    }

    /** 单个物料的汇总需求（展开过程中的中间态）。 */
    private static final class Demand {
        private final String materialId;
        private final String materialCode;
        private final String materialName;
        private final String unit;
        private BigDecimal gross = BigDecimal.ZERO;
        private LocalDate dueDate;
        private final Set<String> parentCodes = new LinkedHashSet<>();

        private Demand(String materialId, String materialCode, String materialName, String unit) {
            this.materialId = materialId;
            this.materialCode = materialCode;
            this.materialName = materialName;
            this.unit = unit;
        }

        private void add(BigDecimal quantity, LocalDate date, String sourceType, String parentCode) {
            gross = gross.add(quantity == null ? BigDecimal.ZERO : quantity);
            if (date != null && (dueDate == null || date.isAfter(dueDate))) {
                dueDate = date;
            }
            if (parentCode != null) {
                parentCodes.add(parentCode);
            }
        }
    }
}
