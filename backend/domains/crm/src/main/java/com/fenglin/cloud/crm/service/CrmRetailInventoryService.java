package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.dao.CrmRetailRepository;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.ReconLineRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.ReconRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.StockRow;
import com.fenglin.cloud.crm.dto.CrmRetailDtos;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Recon;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ReconLine;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ReconLineInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ReconRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Stock;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.StockRequest;

/**
 * 门店可售库存与渠道库存对账。
 *
 * <p>库存扣减/预留全部使用单条带条件的 UPDATE（{@code available_quantity >= ?}），
 * 由数据库保证原子性，避免并发收银与全渠道路由造成超卖；任何一行失败整个事务回滚。</p>
 *
 * <p>本服务只维护门店可售快照，不写入 SCM 库存台账；对账以渠道上报数量与快照差异为准，
 * 确认后按差异回写快照。</p>
 */
@Service
public class CrmRetailInventoryService {

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public CrmRetailInventoryService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 库存查询与维护

    /**
     * 处理相关数据，入参依次为存储、编码。
     *
     * @param storeId 存储
     *
     * @param skuCode 编码
     *
     * @return 相关数据
     */
    public List<Stock> stocks(String storeId, String skuCode) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, store_id, store_name, sku_code, sku_name, "
                + "on_hand_quantity, reserved_quantity, available_quantity, sold_quantity, unit_cost, created_at, "
                + "updated_at FROM crm_retail_inventory WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (storeId != null && !storeId.isBlank()) {
            sql.append(" AND store_id = ?");
            args.add(storeId.trim());
        }
        if (skuCode != null && !skuCode.isBlank()) {
            sql.append(" AND sku_code = ?");
            args.add(skuCode.trim());
        }
        sql.append(" ORDER BY store_id, sku_code");
        return jdbc.query(sql.toString(), CrmRetailRepository.STOCK_MAPPER, args.toArray()).stream()
                .map(this::toStock).toList();
    }

    /**
     * 处理相关数据，入参依次为存储、编码。
     *
     * @param storeId 存储
     *
     * @param skuCode 编码
     *
     * @return 相关数据
     */
    public Stock stock(String storeId, String skuCode) {
        String tenantId = CrmSupport.requireTenant();
        return toStock(requireStock(tenantId, storeId, skuCode));
    }

    /** 初始化或调整门店库存；不允许把在手量调到预留量以下。 */
    @Transactional
    public Stock upsert(StockRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("库存请求不能为空");
        }
        String storeId = CrmSupport.requireText(request.storeId(), "门店");
        String skuCode = CrmSupport.requireText(request.skuCode(), "SKU");
        String storeName = requireStoreName(tenantId, storeId);
        String skuName = CrmSupport.trimToNull(request.skuName());
        BigDecimal onHand = CrmRetailSupport.nonNegativeQty(request.onHandQuantity(), "在手数量");
        BigDecimal unitCost = CrmRetailSupport.nonNegativeQty(request.unitCost(), "单位成本");
        Timestamp now = Timestamp.from(Instant.now());
        List<StockRow> existing = jdbc.query("""
                SELECT id, tenant_id, store_id, store_name, sku_code, sku_name, on_hand_quantity, reserved_quantity,
                       available_quantity, sold_quantity, unit_cost, created_at,
                       updated_at FROM crm_retail_inventory WHERE tenant_id = ? AND store_id = ?
                    AND sku_code = ?
                """, CrmRetailRepository.STOCK_MAPPER, tenantId, storeId, skuCode);
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO crm_retail_inventory (id, tenant_id, store_id, store_name, sku_code,
                        sku_name, on_hand_quantity, reserved_quantity, available_quantity,
                        sold_quantity, unit_cost, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, 0, ?, ?, ?)
                    """, CrmSupport.id("inv"), tenantId, storeId, storeName, skuCode,
                    skuName == null ? skuCode : skuName, onHand, onHand, unitCost, now, now);
        } else {
            StockRow row = existing.get(0);
            if (onHand.compareTo(CrmSupport.qty(row.reservedQuantity())) < 0) {
                throw CrmSupport.conflict("在手数量不能低于已预留数量："
                        + CrmSupport.qty(row.reservedQuantity()));
            }
            jdbc.update("""
                    UPDATE crm_retail_inventory SET on_hand_quantity = ?, available_quantity = ?,
                        sku_name = ?, unit_cost = ?, updated_at = ?
                    WHERE tenant_id = ? AND store_id = ? AND sku_code = ?
                    """, onHand, onHand.subtract(CrmSupport.qty(row.reservedQuantity())),
                    skuName == null ? row.skuName() : skuName, unitCost, now, tenantId, storeId,
                    skuCode);
        }
        audit(tenantId, "CRM_RETAIL_STOCK_UPSERT", storeId + ":" + skuCode,
                "门店 " + storeId + " SKU " + skuCode + " 在手数量调整为 " + onHand);
        return stock(storeId, skuCode);
    }

    // ---------------------------------------------------------------- 库存原子操作

    /** 门店收银扣减库存：available 与 on_hand 同时减少，sold 增加。 */
    public void deductForSale(String tenantId, String storeId, String skuCode, BigDecimal quantity,
                              String skuName) {
        BigDecimal qty = CrmRetailSupport.positiveQty(quantity, "销售数量");
        int updated = jdbc.update("""
                UPDATE crm_retail_inventory SET available_quantity = available_quantity - ?,
                    on_hand_quantity = on_hand_quantity - ?, sold_quantity = sold_quantity + ?,
                    updated_at = ?
                WHERE tenant_id = ? AND store_id = ? AND sku_code = ? AND available_quantity >= ?
                """, qty, qty, qty, Timestamp.from(Instant.now()), tenantId, storeId, skuCode, qty);
        if (updated == 0) {
            throw CrmSupport.conflict("库存不足，无法完成收银：" + (skuName == null ? skuCode : skuName));
        }
    }

    /** 退货冲正：恢复 available 与 on_hand，冲减 sold。 */
    public void restoreForRefund(String tenantId, String storeId, String skuCode, BigDecimal quantity,
                                 String skuName) {
        BigDecimal qty = CrmRetailSupport.positiveQty(quantity, "退货数量");
        int updated = jdbc.update("""
                UPDATE crm_retail_inventory SET available_quantity = available_quantity + ?,
                    on_hand_quantity = on_hand_quantity + ?, sold_quantity = sold_quantity - ?,
                    updated_at = ?
                WHERE tenant_id = ? AND store_id = ? AND sku_code = ? AND sold_quantity >= ?
                """, qty, qty, qty, Timestamp.from(Instant.now()), tenantId, storeId, skuCode, qty);
        if (updated == 0) {
            throw CrmSupport.conflict("退货数量超过门店已售数量："
                    + (skuName == null ? skuCode : skuName));
        }
    }

    /** 全渠道订单锁库存：available 减少、reserved 增加。 */
    public void reserve(String tenantId, String storeId, String skuCode, BigDecimal quantity,
                        String skuName) {
        BigDecimal qty = CrmRetailSupport.positiveQty(quantity, "锁库数量");
        int updated = jdbc.update("""
                UPDATE crm_retail_inventory SET available_quantity = available_quantity - ?,
                    reserved_quantity = reserved_quantity + ?, updated_at = ?
                WHERE tenant_id = ? AND store_id = ? AND sku_code = ? AND available_quantity >= ?
                """, qty, qty, Timestamp.from(Instant.now()), tenantId, storeId, skuCode, qty);
        if (updated == 0) {
            throw CrmSupport.conflict("门店可用库存不足：" + (skuName == null ? skuCode : skuName));
        }
    }

    /** 释放预留（订单取消/改派）。 */
    public void release(String tenantId, String storeId, String skuCode, BigDecimal quantity,
                        String skuName) {
        BigDecimal qty = CrmRetailSupport.positiveQty(quantity, "释放数量");
        int updated = jdbc.update("""
                UPDATE crm_retail_inventory SET available_quantity = available_quantity + ?,
                    reserved_quantity = reserved_quantity - ?, updated_at = ?
                WHERE tenant_id = ? AND store_id = ? AND sku_code = ? AND reserved_quantity >= ?
                """, qty, qty, Timestamp.from(Instant.now()), tenantId, storeId, skuCode, qty);
        if (updated == 0) {
            throw CrmSupport.conflict("预留数量不足，无法释放：" + (skuName == null ? skuCode : skuName));
        }
    }

    /** 履约出库：reserved 减少、on_hand 减少、sold 增加。 */
    public void commitReservation(String tenantId, String storeId, String skuCode,
                                  BigDecimal quantity, String skuName) {
        BigDecimal qty = CrmRetailSupport.positiveQty(quantity, "出库数量");
        int updated = jdbc.update("""
                UPDATE crm_retail_inventory SET reserved_quantity = reserved_quantity - ?,
                    on_hand_quantity = on_hand_quantity - ?, sold_quantity = sold_quantity + ?,
                    updated_at = ?
                WHERE tenant_id = ? AND store_id = ? AND sku_code = ? AND reserved_quantity >= ?
                    AND on_hand_quantity >= ?
                """, qty, qty, qty, Timestamp.from(Instant.now()), tenantId, storeId, skuCode, qty,
                qty);
        if (updated == 0) {
            throw CrmSupport.conflict("预留库存不足，无法履约出库："
                    + (skuName == null ? skuCode : skuName));
        }
    }

    /**
     * 查询相关数据，入参依次为租户标识、存储、编码。
     *
     * @param tenantId 租户标识
     *
     * @param storeId 存储
     *
     * @param skuCode 编码
     *
     * @return 相关数据
     */
    public Optional<StockRow> findStock(String tenantId, String storeId, String skuCode) {
        return jdbc.query("""
                SELECT id, tenant_id, store_id, store_name, sku_code, sku_name, on_hand_quantity, reserved_quantity,
                       available_quantity, sold_quantity, unit_cost, created_at,
                       updated_at FROM crm_retail_inventory WHERE tenant_id = ? AND store_id = ?
                    AND sku_code = ?
                """, CrmRetailRepository.STOCK_MAPPER, tenantId, storeId, skuCode).stream().findFirst();
    }

    /**
     * 为全渠道订单选择履约门店：优先指定门店；否则选择「所有行可用量最小值」最大的门店。
     * 返回门店 id，调用方负责锁库。
     */
    public String selectFulfillmentStore(String tenantId, String preferredStoreId,
                                         List<CrmRetailDtos.OmniLineInput> lines) {
        if (lines == null || lines.isEmpty()) {
            throw ApiException.badRequest("订单至少包含一行明细");
        }
        if (preferredStoreId != null && !preferredStoreId.isBlank()) {
            for (CrmRetailDtos.OmniLineInput line : lines) {
                StockRow stock = findStock(tenantId, preferredStoreId.trim(), line.skuCode())
                        .orElseThrow(() -> CrmSupport.conflict("门店无该 SKU 库存："
                                + preferredStoreId + " / " + line.skuCode()));
                if (CrmSupport.qty(stock.availableQuantity())
                        .compareTo(CrmSupport.qty(line.quantity())) < 0) {
                    throw CrmSupport.conflict("门店可用库存不足：" + line.skuName());
                }
            }
            return preferredStoreId.trim();
        }
        List<String> storeIds = jdbc.queryForList("""
                SELECT DISTINCT store_id FROM crm_retail_inventory WHERE tenant_id = ?
                """, String.class, tenantId);
        String bestStore = null;
        BigDecimal bestScore = null;
        for (String storeId : storeIds) {
            BigDecimal score = null;
            boolean fits = true;
            for (CrmRetailDtos.OmniLineInput line : lines) {
                Optional<StockRow> stock = findStock(tenantId, storeId, line.skuCode());
                if (stock.isEmpty()
                        || CrmSupport.qty(stock.get().availableQuantity())
                        .compareTo(CrmSupport.qty(line.quantity())) < 0) {
                    fits = false;
                    break;
                }
                BigDecimal available = CrmSupport.qty(stock.get().availableQuantity());
                score = score == null || available.compareTo(score) < 0 ? available : score;
            }
            if (fits && (bestScore == null || score.compareTo(bestScore) > 0)) {
                bestStore = storeId;
                bestScore = score;
            }
        }
        if (bestStore == null) {
            throw CrmSupport.conflict("没有门店可满足订单全部 SKU 的库存");
        }
        return bestStore;
    }

    // ---------------------------------------------------------------- 渠道库存对账

    /**
     * 处理相关数据，入参依次为存储。
     *
     * @param storeId 存储
     *
     * @return 相关数据
     */
    public List<Recon> recons(String storeId) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder sql = new StringBuilder(
                "SELECT id, tenant_id, recon_no, store_id, store_name, business_date, status, line_count, "
                        + "system_quantity, channel_quantity, diff_quantity, diff_amount, remark, created_by, "
                        + "created_at, updated_at, confirmed_at, "
                        + "confirmed_by FROM crm_retail_inventory_recon WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (storeId != null && !storeId.isBlank()) {
            sql.append(" AND store_id = ?");
            args.add(storeId.trim());
        }
        sql.append(" ORDER BY business_date DESC, recon_no DESC");
        return jdbc.query(sql.toString(), CrmRetailRepository.RECON_MAPPER, args.toArray()).stream()
                .map(row -> toRecon(row, List.of())).toList();
    }

    /**
     * 处理相关数据，入参依次为reconId 入参。
     *
     * @param reconId reconId 入参
     *
     * @return 相关数据
     */
    public Recon recon(String reconId) {
        String tenantId = CrmSupport.requireTenant();
        ReconRow row = requireRecon(tenantId, reconId);
        return toRecon(row, reconLines(tenantId, reconId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Recon reconcile(ReconRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null || request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("对账至少包含一行明细");
        }
        String storeId = CrmSupport.requireText(request.storeId(), "门店");
        String storeName = requireStoreName(tenantId, storeId);
        LocalDate businessDate = CrmSupport.date(request.businessDate(), "营业日期", LocalDate.now());
        Timestamp now = Timestamp.from(Instant.now());
        String reconId = CrmSupport.id("recon");
        String reconNo = CrmRetailSupport.nextNo(jdbc, tenantId, "crm_retail_inventory_recon",
                "recon_no", "RC");
        List<PreparedReconLine> prepared = new ArrayList<>();
        BigDecimal totalSystem = BigDecimal.ZERO;
        BigDecimal totalChannel = BigDecimal.ZERO;
        BigDecimal totalDiffAmount = BigDecimal.ZERO;
        for (ReconLineInput input : request.lines()) {
            String skuCode = CrmSupport.requireText(input.skuCode(), "SKU");
            Optional<StockRow> stock = findStock(tenantId, storeId, skuCode);
            BigDecimal systemQty = stock.map(row -> CrmSupport.qty(row.onHandQuantity()))
                    .orElse(CrmSupport.ZERO_QTY);
            String skuName = CrmSupport.trimToNull(input.skuName());
            if (skuName == null) {
                skuName = stock.map(StockRow::skuName).orElse(skuCode);
            }
            BigDecimal channelQty = CrmRetailSupport.nonNegativeQty(input.channelQuantity(),
                    "渠道数量");
            BigDecimal unitCost = input.unitCost() == null
                    ? stock.map(row -> CrmSupport.qty(row.unitCost())).orElse(CrmSupport.ZERO_QTY)
                    : CrmRetailSupport.nonNegativeQty(input.unitCost(), "单位成本");
            BigDecimal diff = channelQty.subtract(systemQty);
            BigDecimal diffAmount = CrmSupport.amount(diff.multiply(unitCost));
            prepared.add(new PreparedReconLine(skuCode, skuName, systemQty, channelQty, diff,
                    unitCost, diffAmount, CrmSupport.trimToNull(input.reason())));
            totalSystem = totalSystem.add(systemQty);
            totalChannel = totalChannel.add(channelQty);
            totalDiffAmount = totalDiffAmount.add(diffAmount);
        }
        BigDecimal totalDiff = totalChannel.subtract(totalSystem);
        jdbc.update("""
                INSERT INTO crm_retail_inventory_recon (id, tenant_id, recon_no, store_id,
                    store_name, business_date, status, line_count, system_quantity,
                    channel_quantity, diff_quantity, diff_amount, remark, created_by, created_at,
                    updated_at, confirmed_at, confirmed_by)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL)
                """, reconId, tenantId, reconNo, storeId, storeName, businessDate,
                prepared.size(), totalSystem, totalChannel, totalDiff, totalDiffAmount,
                CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        for (PreparedReconLine line : prepared) {
            jdbc.update("""
                    INSERT INTO crm_retail_inventory_recon_line (id, tenant_id, recon_id, sku_code,
                        sku_name, system_quantity, channel_quantity, diff_quantity, unit_cost,
                        diff_amount, reason, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, CrmSupport.id("reconl"), tenantId, reconId, line.skuCode(), line.skuName(),
                    line.systemQty(), line.channelQty(), line.diffQty(), line.unitCost(),
                    line.diffAmount(), line.reason(), now);
        }
        audit(tenantId, "CRM_RETAIL_RECON_CREATE", reconId,
                "门店 " + storeId + " 营业日 " + businessDate + " 对账差异 " + totalDiff);
        if (Boolean.TRUE.equals(request.applyAdjustment())) {
            applyReconAdjustment(tenantId, reconId, prepared, now);
            markReconConfirmed(tenantId, reconId, now);
        }
        return recon(reconId);
    }

    /** 确认对账：按差异回写在手数量，确认后不可重复确认。 */
    @Transactional
    public Recon confirm(String reconId) {
        String tenantId = CrmSupport.requireTenant();
        ReconRow row = requireRecon(tenantId, reconId);
        if (!"DRAFT".equals(row.status())) {
            throw CrmSupport.conflict("对账单不是待确认状态，当前状态："
                    + CrmRetailSupport.reconStatusLabel(row.status()));
        }
        List<ReconLineRow> lines = reconLines(tenantId, reconId);
        List<PreparedReconLine> prepared = lines.stream()
                .map(line -> new PreparedReconLine(line.skuCode(), line.skuName(),
                        line.systemQuantity(), line.channelQuantity(), line.diffQuantity(),
                        line.unitCost(), line.diffAmount(), line.reason()))
                .toList();
        Timestamp now = Timestamp.from(Instant.now());
        applyReconAdjustment(tenantId, reconId, prepared, now);
        markReconConfirmed(tenantId, reconId, now);
        audit(tenantId, "CRM_RETAIL_RECON_CONFIRM", reconId,
                "确认门店 " + row.storeId() + " 库存对账 " + row.reconNo());
        return recon(reconId);
    }

    private void applyReconAdjustment(String tenantId, String reconId,
                                      List<PreparedReconLine> lines, Timestamp now) {
        ReconRow row = requireRecon(tenantId, reconId);
        for (PreparedReconLine line : lines) {
            Optional<StockRow> stock = findStock(tenantId, row.storeId(), line.skuCode());
            if (stock.isEmpty()) {
                continue;
            }
            StockRow current = stock.get();
            if (line.channelQty().compareTo(CrmSupport.qty(current.reservedQuantity())) < 0) {
                throw CrmSupport.conflict("渠道数量低于已预留数量，不能回写：" + line.skuName());
            }
            jdbc.update("""
                    UPDATE crm_retail_inventory SET on_hand_quantity = ?,
                        available_quantity = ?, updated_at = ?
                    WHERE tenant_id = ? AND store_id = ? AND sku_code = ?
                    """, line.channelQty(),
                    line.channelQty().subtract(CrmSupport.qty(current.reservedQuantity())), now,
                    tenantId, row.storeId(), line.skuCode());
        }
    }

    private void markReconConfirmed(String tenantId, String reconId, Timestamp now) {
        jdbc.update("""
                UPDATE crm_retail_inventory_recon SET status = 'CONFIRMED', confirmed_at = ?,
                    confirmed_by = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, now, CrmSupport.operatorId(), now, tenantId, reconId);
    }

    // ---------------------------------------------------------------- 内部工具

    private StockRow requireStock(String tenantId, String storeId, String skuCode) {
        return findStock(tenantId, storeId, skuCode)
                .orElseThrow(() -> ApiException.notFound("门店库存不存在"));
    }

    private ReconRow requireRecon(String tenantId, String reconId) {
        return jdbc.query("SELECT id, tenant_id, recon_no, store_id, store_name, business_date, status, line_count, "
                + "system_quantity, channel_quantity, diff_quantity, diff_amount, remark, created_by, created_at, "
                + "updated_at, confirmed_at, "
                + "confirmed_by FROM crm_retail_inventory_recon WHERE tenant_id = ? AND id = ?",
                        CrmRetailRepository.RECON_MAPPER, tenantId, reconId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("库存对账单不存在"));
    }

    private List<ReconLineRow> reconLines(String tenantId, String reconId) {
        return jdbc.query("""
                SELECT id, tenant_id, recon_id, sku_code, sku_name, system_quantity, channel_quantity, diff_quantity,
                       unit_cost, diff_amount, reason,
                       created_at FROM crm_retail_inventory_recon_line WHERE tenant_id = ? AND recon_id = ?
                ORDER BY sku_code
                """, CrmRetailRepository.RECON_LINE_MAPPER, tenantId, reconId);
    }

    private String requireStoreName(String tenantId, String storeId) {
        return jdbc.query("SELECT name FROM crm_retail_store WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString("name"), tenantId, storeId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("门店不存在：" + storeId));
    }

    private Stock toStock(StockRow row) {
        return new Stock(row.id(), row.storeId(), row.storeName(), row.skuCode(), row.skuName(),
                CrmSupport.qty(row.onHandQuantity()), CrmSupport.qty(row.reservedQuantity()),
                CrmSupport.qty(row.availableQuantity()), CrmSupport.qty(row.soldQuantity()),
                CrmSupport.qty(row.unitCost()), CrmSupport.iso(row.updatedAt()));
    }

    private Recon toRecon(ReconRow row, List<ReconLineRow> lines) {
        List<ReconLine> items = lines.stream()
                .map(line -> new ReconLine(line.id(), line.skuCode(), line.skuName(),
                        CrmSupport.qty(line.systemQuantity()),
                        CrmSupport.qty(line.channelQuantity()),
                        CrmSupport.qty(line.diffQuantity()), CrmSupport.qty(line.unitCost()),
                        CrmSupport.amount(line.diffAmount()), line.reason()))
                .toList();
        return new Recon(row.id(), row.reconNo(), row.storeId(), row.storeName(),
                CrmSupport.dateText(row.businessDate()), row.status(),
                CrmRetailSupport.reconStatusLabel(row.status()), row.lineCount(),
                CrmSupport.qty(row.systemQuantity()), CrmSupport.qty(row.channelQuantity()),
                CrmSupport.qty(row.diffQuantity()), CrmSupport.amount(row.diffAmount()),
                row.remark(), row.createdBy(), CrmSupport.iso(row.createdAt()),
                CrmSupport.iso(row.confirmedAt()), row.confirmedBy(), items);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action,
                "crm_retail_inventory", objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private record PreparedReconLine(String skuCode, String skuName, BigDecimal systemQty,
                                     BigDecimal channelQty, BigDecimal diffQty, BigDecimal unitCost,
                                     BigDecimal diffAmount, String reason) {
    }
}
