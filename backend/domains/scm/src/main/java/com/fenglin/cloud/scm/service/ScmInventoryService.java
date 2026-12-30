package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.scm.dao.ScmRepository;
import com.fenglin.cloud.scm.dao.ScmRepository.AlertRow;
import com.fenglin.cloud.scm.dao.ScmRepository.LocationRow;
import com.fenglin.cloud.scm.dao.ScmRepository.MaterialRow;
import com.fenglin.cloud.scm.dao.ScmRepository.MovementRow;
import com.fenglin.cloud.scm.dao.ScmRepository.ReservationRow;
import com.fenglin.cloud.scm.dao.ScmRepository.StockRow;
import com.fenglin.cloud.scm.dao.ScmRepository.StocktakeLineRow;
import com.fenglin.cloud.scm.dao.ScmRepository.StocktakeRow;
import com.fenglin.cloud.scm.dao.ScmRepository.WarehouseRow;
import com.fenglin.cloud.scm.dto.ScmCrossDomainDtos;
import com.fenglin.cloud.scm.dto.ScmDtos;
import com.fenglin.cloud.scm.dto.ScmDtos.CountRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.IssueRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Location;
import com.fenglin.cloud.scm.dto.ScmDtos.LocationRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Material;
import com.fenglin.cloud.scm.dto.ScmDtos.MaterialRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Reservation;
import com.fenglin.cloud.scm.dto.ScmDtos.ReserveRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.ScmActionRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Stock;
import com.fenglin.cloud.scm.dto.ScmDtos.StockAlert;
import com.fenglin.cloud.scm.dto.ScmDtos.StockMovement;
import com.fenglin.cloud.scm.dto.ScmDtos.StockPage;
import com.fenglin.cloud.scm.dto.ScmDtos.Stocktake;
import com.fenglin.cloud.scm.dto.ScmDtos.StocktakeLine;
import com.fenglin.cloud.scm.dto.ScmDtos.StocktakePage;
import com.fenglin.cloud.scm.dto.ScmDtos.StocktakeRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.TransferRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Warehouse;
import com.fenglin.cloud.scm.dto.ScmDtos.WarehouseRequest;
import com.fenglin.cloud.scm.event.ScmTopics;

/**
 * 库存与仓储：仓库/库位、物料（SKU/单位/批次）、入库/出库/调拨/盘点、预留、
 * 安全库存预警与移动加权平均成本。
 *
 * <p>成本口径：移动加权平均。入库时按
 * {@code (原数量 × 原成本 + 入库数量 × 入库单价) ÷ (原数量 + 入库数量)} 重算该仓库该物料成本；
 * 出库/调拨出/退货按当前平均成本计价且不改变平均成本；盘盈按账面成本入库，盘亏按账面成本出库。
 * 库存低于物料安全库存时发布 {@code fl.scm.stock.low.v1}，同一物料同一仓库同一预警周期只投递一次。</p>
 */
@Service
public class ScmInventoryService {

    private static final BigDecimal ZERO = ScmSupport.ZERO_QTY;

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public ScmInventoryService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                               AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 仓库与库位

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Warehouse> warehouses(String keyword, String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT w.id, w.code, w.name, w.address, w.manager, w.status, w.created_at,
                       w.updated_at,
                       (SELECT COUNT(*) FROM scm_location l
                         WHERE l.tenant_id = w.tenant_id AND l.warehouse_id = w.id)
                           AS location_count,
                       (SELECT COALESCE(SUM(s.quantity * s.avg_cost), 0) FROM scm_stock s
                         WHERE s.tenant_id = w.tenant_id AND s.warehouse_id = w.id) AS stock_value
                FROM scm_warehouse w WHERE w.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(w.code) LIKE ? OR LOWER(w.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND w.status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY w.code");
        return jdbc.query(sql.toString(), ScmRepository.WAREHOUSE_MAPPER, args.toArray()).stream()
                .map(this::toWarehouse).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Warehouse createWarehouse(WarehouseRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String code = ScmSupport.requireText(request.code(), "仓库编码");
        String name = ScmSupport.requireText(request.name(), "仓库名称");
        String id = ScmSupport.id("wh");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO scm_warehouse (id, tenant_id, code, name, address, manager, status,
                        created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, code, name, ScmSupport.trimToNull(request.address()),
                    ScmSupport.trimToNull(request.manager()),
                    ScmSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"), "状态",
                            "ACTIVE"), now, now);
        } catch (DuplicateKeyException ex) {
            throw ScmSupport.conflict("仓库编码已存在：" + code);
        }
        audit(tenantId, "SCM_WAREHOUSE_CREATE", id, "新增仓库 " + code + " " + name);
        return requireWarehouseView(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为仓库标识、请求体。
     *
     * @param warehouseId 仓库标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Warehouse updateWarehouse(String warehouseId, WarehouseRequest request) {
        String tenantId = ScmSupport.requireTenant();
        WarehouseRow row = requireWarehouseRow(tenantId, warehouseId);
        jdbc.update("""
                UPDATE scm_warehouse SET code = ?, name = ?, address = ?, manager = ?, status = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, request.code() == null || request.code().isBlank() ? row.code()
                        : request.code().trim(),
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.address() == null ? row.address() : ScmSupport.trimToNull(request.address()),
                request.manager() == null ? row.manager() : ScmSupport.trimToNull(request.manager()),
                request.status() == null || request.status().isBlank() ? row.status()
                        : ScmSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"),
                        "状态", row.status()),
                Timestamp.from(Instant.now()), tenantId, warehouseId);
        audit(tenantId, "SCM_WAREHOUSE_UPDATE", warehouseId, "修改仓库 " + row.code());
        return requireWarehouseView(tenantId, warehouseId);
    }

    /**
     * 处理相关数据，入参依次为仓库标识。
     *
     * @param warehouseId 仓库标识
     *
     * @return 相关数据
     */
    public List<Location> locations(String warehouseId) {
        String tenantId = ScmSupport.requireTenant();
        requireWarehouseRow(tenantId, warehouseId);
        return jdbc.query("SELECT id, tenant_id, warehouse_id, code, name, status, created_at, "
                + "updated_at FROM scm_location WHERE tenant_id = ? AND warehouse_id = ?"
                        + " ORDER BY code", ScmRepository.LOCATION_MAPPER, tenantId, warehouseId)
                .stream().map(this::toLocation).toList();
    }

    /**
     * 创建相关数据，入参依次为仓库标识、请求体。
     *
     * @param warehouseId 仓库标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Location createLocation(String warehouseId, LocationRequest request) {
        String tenantId = ScmSupport.requireTenant();
        requireWarehouseRow(tenantId, warehouseId);
        String code = ScmSupport.requireText(request.code(), "库位编码");
        String name = ScmSupport.requireText(request.name(), "库位名称");
        String id = ScmSupport.id("loc");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO scm_location (id, tenant_id, warehouse_id, code, name, status,
                        created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, warehouseId, code, name,
                    ScmSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"), "状态",
                            "ACTIVE"), now, now);
        } catch (DuplicateKeyException ex) {
            throw ScmSupport.conflict("库位编码已存在：" + code);
        }
        audit(tenantId, "SCM_LOCATION_CREATE", id, "新增库位 " + code + " " + name);
        return toLocation(jdbc.query("SELECT id, tenant_id, warehouse_id, code, name, status, created_at, "
                + "updated_at FROM scm_location WHERE tenant_id = ? AND id = ?",
                ScmRepository.LOCATION_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("库位不存在：" + id)));
    }

    /**
     * 更新相关数据，入参依次为仓库标识、locationId 入参、请求体。
     *
     * @param warehouseId 仓库标识
     *
     * @param locationId locationId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Location updateLocation(String warehouseId, String locationId, LocationRequest request) {
        String tenantId = ScmSupport.requireTenant();
        requireWarehouseRow(tenantId, warehouseId);
        LocationRow row = requireLocationRow(tenantId, warehouseId, locationId);
        jdbc.update("""
                UPDATE scm_location SET code = ?, name = ?, status = ?, updated_at = ?
                WHERE tenant_id = ? AND warehouse_id = ? AND id = ?
                """, request.code() == null || request.code().isBlank() ? row.code()
                        : request.code().trim(),
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.status() == null || request.status().isBlank() ? row.status()
                        : ScmSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"),
                        "状态", row.status()),
                Timestamp.from(Instant.now()), tenantId, warehouseId, locationId);
        audit(tenantId, "SCM_LOCATION_UPDATE", locationId, "修改库位 " + row.code());
        return toLocation(requireLocationRow(tenantId, warehouseId, locationId));
    }

    // ---------------------------------------------------------------- 物料

    /**
     * 处理相关数据，入参依次为检索关键字、分类、状态。
     *
     * @param keyword 检索关键字
     *
     * @param category 分类
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Material> materials(String keyword, String category, String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT m.id, m.sku, m.name, m.spec, m.unit, m.category, m.batch_managed,
                       m.safety_stock, m.status, m.created_at, m.updated_at,
                       COALESCE(SUM(s.quantity), 0) AS quantity,
                       COALESCE(SUM(s.quantity - s.reserved_quantity), 0) AS available_quantity,
                       CASE WHEN COALESCE(SUM(s.quantity), 0) > 0
                            THEN SUM(s.quantity * s.avg_cost) / SUM(s.quantity) ELSE 0 END AS avg_cost
                FROM scm_material m
                LEFT JOIN scm_stock s ON s.tenant_id = m.tenant_id AND s.material_id = m.id
                WHERE m.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(m.sku) LIKE ? OR LOWER(m.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (category != null && !category.isBlank()) {
            sql.append(" AND m.category = ?");
            args.add(category.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND m.status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" GROUP BY m.id, m.sku, m.name, m.spec, m.unit, m.category, m.batch_managed,")
                .append(" m.safety_stock, m.status, m.created_at, m.updated_at")
                .append(" ORDER BY m.sku");
        return jdbc.query(sql.toString(), ScmRepository.MATERIAL_MAPPER, args.toArray()).stream()
                .map(this::toMaterial).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Material createMaterial(MaterialRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String sku = ScmSupport.requireText(request.sku(), "SKU");
        String name = ScmSupport.requireText(request.name(), "物料名称");
        BigDecimal safetyStock = ScmSupport.qty(request.safetyStock());
        if (safetyStock.signum() < 0) {
            throw ApiException.badRequest("安全库存不能为负");
        }
        String id = ScmSupport.id("mat");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO scm_material (id, tenant_id, sku, name, spec, unit, category,
                        batch_managed, safety_stock, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, sku, name, ScmSupport.trimToNull(request.spec()),
                    ScmSupport.trimToNull(request.unit()) == null ? "个" : request.unit().trim(),
                    ScmSupport.trimToNull(request.category()),
                    request.batchManaged() != null && request.batchManaged(), safetyStock,
                    ScmSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"), "状态",
                            "ACTIVE"), now, now);
        } catch (DuplicateKeyException ex) {
            throw ScmSupport.conflict("物料 SKU 已存在：" + sku);
        }
        audit(tenantId, "SCM_MATERIAL_CREATE", id, "新增物料 " + sku + " " + name);
        MaterialRow created = requireMaterialRow(tenantId, id);
        publishMaterialChanged(tenantId, created);
        return toMaterial(created);
    }

    /**
     * 更新相关数据，入参依次为materialId 入参、请求体。
     *
     * @param materialId materialId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Material updateMaterial(String materialId, MaterialRequest request) {
        String tenantId = ScmSupport.requireTenant();
        MaterialRow row = requireMaterialRow(tenantId, materialId);
        BigDecimal safetyStock = request.safetyStock() == null ? row.safetyStock()
                : ScmSupport.qty(request.safetyStock());
        if (safetyStock.signum() < 0) {
            throw ApiException.badRequest("安全库存不能为负");
        }
        try {
            jdbc.update("""
                    UPDATE scm_material SET sku = ?, name = ?, spec = ?, unit = ?, category = ?,
                        batch_managed = ?, safety_stock = ?, status = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, request.sku() == null || request.sku().isBlank() ? row.sku()
                            : request.sku().trim(),
                    request.name() == null || request.name().isBlank() ? row.name()
                            : request.name().trim(),
                    request.spec() == null ? row.spec() : ScmSupport.trimToNull(request.spec()),
                    request.unit() == null || request.unit().isBlank() ? row.unit()
                            : request.unit().trim(),
                    request.category() == null ? row.category()
                            : ScmSupport.trimToNull(request.category()),
                    request.batchManaged() == null ? row.batchManaged() : request.batchManaged(),
                    safetyStock,
                    request.status() == null || request.status().isBlank() ? row.status()
                            : ScmSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"),
                            "状态", row.status()),
                    Timestamp.from(Instant.now()), tenantId, materialId);
        } catch (DuplicateKeyException ex) {
            throw ScmSupport.conflict("物料 SKU 已存在：" + request.sku());
        }
        audit(tenantId, "SCM_MATERIAL_UPDATE", materialId, "修改物料 " + row.sku());
        MaterialRow updated = requireMaterialRow(tenantId, materialId);
        publishMaterialChanged(tenantId, updated);
        return toMaterial(updated);
    }

    // ---------------------------------------------------------------- 库存查询

    public StockPage stocks(String warehouseId, String materialId, String keyword, String page,
                            String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder("""
                FROM scm_stock s
                JOIN scm_warehouse w ON w.tenant_id = s.tenant_id AND w.id = s.warehouse_id
                LEFT JOIN scm_location l ON l.tenant_id = s.tenant_id AND l.id = s.location_id
                WHERE s.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (warehouseId != null && !warehouseId.isBlank()) {
            where.append(" AND s.warehouse_id = ?");
            args.add(warehouseId.trim());
        }
        if (materialId != null && !materialId.isBlank()) {
            where.append(" AND s.material_id = ?");
            args.add(materialId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(s.material_code) LIKE ? OR LOWER(s.material_name) LIKE ?"
                    + " OR LOWER(s.batch_no) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) " + where, Integer.class,
                args.toArray());
        int totalRows = total == null ? 0 : total;
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Stock> items = jdbc.query("""
                        SELECT s.id, s.warehouse_id, s.location_id, s.material_id, s.material_code,
                               s.material_name, s.unit, s.batch_no, s.quantity, s.reserved_quantity,
                               s.avg_cost, s.updated_at, w.name AS warehouse_name,
                               l.name AS location_name
                        """ + where
                        + " ORDER BY s.warehouse_id, s.material_code, s.batch_no LIMIT ? OFFSET ?",
                ScmRepository.STOCK_MAPPER, pageArgs.toArray()).stream()
                .map(this::toStock).toList();
        int pages = totalRows == 0 ? 0 : (totalRows + pageSize - 1) / pageSize;
        return new StockPage(items, totalRows, currentPage, pageSize, pages);
    }

    /**
     * 处理相关数据，入参依次为仓库标识、materialId 入参、limit 入参。
     *
     * @param warehouseId 仓库标识
     *
     * @param materialId materialId 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<StockMovement> movements(String warehouseId, String materialId, String limit) {
        String tenantId = ScmSupport.requireTenant();
        int size = Math.min(Math.max(ScmSupport.size(limit == null ? null : limit), 1), 200);
        StringBuilder sql = new StringBuilder("""
                SELECT m.id, m.movement_type, m.warehouse_id, m.location_id, m.material_id,
                       m.material_code, m.material_name, m.unit, m.batch_no, m.quantity,
                       m.unit_cost, m.amount, m.balance_after, m.source_type, m.source_ref,
                       m.operator, m.occurred_at, m.remark, w.name AS warehouse_name,
                       l.name AS location_name
                FROM scm_stock_movement m
                JOIN scm_warehouse w ON w.tenant_id = m.tenant_id AND w.id = m.warehouse_id
                LEFT JOIN scm_location l ON l.tenant_id = m.tenant_id AND l.id = m.location_id
                WHERE m.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (warehouseId != null && !warehouseId.isBlank()) {
            sql.append(" AND m.warehouse_id = ?");
            args.add(warehouseId.trim());
        }
        if (materialId != null && !materialId.isBlank()) {
            sql.append(" AND m.material_id = ?");
            args.add(materialId.trim());
        }
        sql.append(" ORDER BY m.occurred_at DESC LIMIT ?");
        args.add(size);
        return jdbc.query(sql.toString(), ScmRepository.MOVEMENT_MAPPER, args.toArray()).stream()
                .map(this::toMovement).toList();
    }

    // ---------------------------------------------------------------- 出库 / 调拨 / 预留

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public StockMovement issue(IssueRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String warehouseId = ScmSupport.requireText(request.warehouseId(), "出库仓库");
        BigDecimal quantity = requireQuantity(request.quantity(), "出库数量");
        MaterialRow material = requireMaterial(tenantId, request.materialId(), null);
        BigDecimal unitCost = stockOut(tenantId, warehouseId,
                ScmSupport.trimToNull(request.locationId()), material.id(), material.sku(),
                ScmSupport.trimToNull(request.batchNo()), quantity, null, "ISSUE",
                ScmSupport.trimToNull(request.sourceType()) == null ? "MANUAL"
                        : request.sourceType().trim(),
                ScmSupport.trimToNull(request.sourceRef()),
                ScmSupport.trimToNull(request.remark()) == null ? "领用出库"
                        : request.remark().trim());
        audit(tenantId, "SCM_STOCK_ISSUE", material.id(),
                "领用出库 " + material.sku() + "，数量=" + quantity + "，成本=" + unitCost);
        return latestMovement(tenantId, "ISSUE", material.id());
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public List<StockMovement> transfer(TransferRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String fromWarehouseId = ScmSupport.requireText(request.fromWarehouseId(), "调出仓库");
        String toWarehouseId = ScmSupport.requireText(request.toWarehouseId(), "调入仓库");
        BigDecimal quantity = requireQuantity(request.quantity(), "调拨数量");
        MaterialRow material = requireMaterial(tenantId, request.materialId(), null);
        String toLocationId = ScmSupport.trimToNull(request.toLocationId());
        if (toLocationId != null) {
            requireLocation(tenantId, toWarehouseId, toLocationId);
        }
        BigDecimal unitCost = stockOut(tenantId, fromWarehouseId,
                ScmSupport.trimToNull(request.fromLocationId()), material.id(), material.sku(),
                ScmSupport.trimToNull(request.batchNo()), quantity, null, "TRANSFER_OUT", "TRANSFER",
                null, "调拨出库 → " + toWarehouseId);
        stockIn(tenantId, toWarehouseId, toLocationId, material.id(), material.sku(), material.name(),
                material.unit(), ScmSupport.trimToNull(request.batchNo()), quantity, unitCost,
                "TRANSFER_IN", "TRANSFER", null,
                ScmSupport.trimToNull(request.remark()) == null ? "调拨入库" : request.remark().trim());
        audit(tenantId, "SCM_STOCK_TRANSFER", material.id(),
                "调拨 " + material.sku() + "，" + quantity + "，成本=" + unitCost);
        List<StockMovement> result = new ArrayList<>();
        result.add(latestMovement(tenantId, "TRANSFER_IN", material.id()));
        result.add(latestMovement(tenantId, "TRANSFER_OUT", material.id()));
        return result;
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Reservation reserve(ReserveRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String warehouseId = ScmSupport.requireText(request.warehouseId(), "预留仓库");
        BigDecimal quantity = requireQuantity(request.quantity(), "预留数量");
        MaterialRow material = requireMaterial(tenantId, request.materialId(), null);
        requireWarehouseRow(tenantId, warehouseId);
        BigDecimal available = availableQuantity(tenantId, warehouseId, material.id(), null, null);
        if (quantity.compareTo(available) > 0) {
            throw ApiException.unprocessable("可用库存不足，当前可用 " + available.toPlainString());
        }
        allocateReserved(tenantId, warehouseId, material.id(), quantity, true);
        String id = ScmSupport.id("rsv");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_stock_reservation (id, tenant_id, material_id, material_code,
                    material_name, warehouse_id, quantity, status, source_type, source_ref, remark,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?, ?, ?)
                """, id, tenantId, material.id(), material.sku(), material.name(), warehouseId,
                quantity, ScmSupport.trimToNull(request.sourceType()), ScmSupport.trimToNull(request.sourceRef()),
                ScmSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "SCM_STOCK_RESERVE", material.id(),
                "预留库存 " + material.sku() + "，数量=" + quantity);
        return requireReservationView(tenantId, id);
    }

    /**
     * 处理相关数据，入参依次为reservationId 入参、请求体。
     *
     * @param reservationId reservationId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Reservation releaseReservation(String reservationId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        ReservationRow row = requireReservation(tenantId, reservationId);
        if (!"ACTIVE".equals(row.status())) {
            throw ScmSupport.conflict("只有生效中的预留可以释放，当前状态：" + row.status());
        }
        allocateReserved(tenantId, row.warehouseId(), row.materialId(), row.quantity(), false);
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_stock_reservation SET status = 'RELEASED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE'
                """, now, tenantId, reservationId);
        if (updated == 0) {
            throw ScmSupport.conflict("预留状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_STOCK_RESERVE_RELEASE", row.materialId(),
                "释放预留 " + row.materialCode() + "，数量=" + row.quantity());
        return requireReservationView(tenantId, reservationId);
    }

    // ---------------------------------------------------------------- 跨域预留与出库（C3）

    /**
     * 按来源批量预留库存：{@code reservationKey} 为业务幂等键。
     * 已存在 ACTIVE/PARTIAL 预留时直接返回；已释放/已消耗的预留允许按新数量重新激活。
     */
    @Transactional
    public Map<String, Object> reserveForSource(ScmCrossDomainDtos.ReserveBatch request) {
        String tenantId = ScmSupport.requireTenant();
        String warehouseId = ScmSupport.requireText(request.warehouseId(), "预留仓库");
        requireWarehouseRow(tenantId, warehouseId);
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("预留明细不能为空");
        }
        String sourceType = ScmSupport.trimToNull(request.sourceType()) == null
                ? "MANUAL" : request.sourceType().trim();
        Timestamp expiresAt = ScmSupport.trimToNull(request.expiresAt()) == null ? null
                : Timestamp.from(Instant.parse(request.expiresAt()));
        List<Map<String, Object>> result = new ArrayList<>();
        for (ScmCrossDomainDtos.ReserveLine line : request.lines()) {
            String key = ScmSupport.requireText(line.reservationKey(), "预留幂等键");
            String materialCode = ScmSupport.requireText(line.materialCode(), "物料编码");
            BigDecimal quantity = requireQuantity(line.quantity(), "预留数量");
            MaterialRow material = requireMaterial(tenantId, null, materialCode);
            ReservationRow existing = jdbc.query("""
                            SELECT id, tenant_id, material_id, material_code, material_name, warehouse_id, quantity,
                                   status, source_type, source_ref, remark, created_at, updated_at,
                                   consumed_quantity, expires_at FROM scm_stock_reservation
                            WHERE tenant_id = ? AND source_type = ? AND source_ref = ?
                            """, ScmRepository.RESERVATION_MAPPER, tenantId, sourceType, key)
                    .stream().findFirst().orElse(null);
            if (existing != null && ("ACTIVE".equals(existing.status())
                    || "PARTIAL".equals(existing.status()))) {
                result.add(reservationEventPayload(existing));
                continue;
            }
            BigDecimal available = availableQuantity(tenantId, warehouseId, material.id(), null, null);
            if (quantity.compareTo(available) > 0) {
                throw ApiException.unprocessable("可用库存不足，物料 " + materialCode
                        + " 当前可用 " + available.toPlainString());
            }
            allocateReserved(tenantId, warehouseId, material.id(), quantity, true);
            Timestamp now = Timestamp.from(Instant.now());
            if (existing == null) {
                jdbc.update("""
                        INSERT INTO scm_stock_reservation (id, tenant_id, material_id, material_code,
                            material_name, warehouse_id, quantity, consumed_quantity, status,
                            source_type, source_ref, remark, expires_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, 0, 'ACTIVE', ?, ?, ?, ?, ?, ?)
                        """, ScmSupport.id("rsv"), tenantId, material.id(), material.sku(),
                        material.name(), warehouseId, quantity, sourceType, key,
                        ScmSupport.trimToNull(request.orderId()), expiresAt, now, now);
            } else {
                jdbc.update("""
                        UPDATE scm_stock_reservation SET quantity = ?, consumed_quantity = 0,
                            status = 'ACTIVE', warehouse_id = ?, expires_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, quantity, warehouseId, expiresAt, now, tenantId, existing.id());
            }
            ReservationRow saved = jdbc.query("""
                            SELECT id, tenant_id, material_id, material_code, material_name, warehouse_id, quantity,
                                   status, source_type, source_ref, remark, created_at, updated_at,
                                   consumed_quantity, expires_at FROM scm_stock_reservation
                            WHERE tenant_id = ? AND source_type = ? AND source_ref = ?
                            """, ScmRepository.RESERVATION_MAPPER, tenantId, sourceType, key)
                    .stream().findFirst().orElseThrow();
            eventPublisher.publish(ScmTopics.STOCK_RESERVED, ScmTopics.STOCK_RESERVED,
                    reservationEventPayload(saved));
            result.add(reservationEventPayload(saved));
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sourceRef", ScmSupport.trimToNull(request.sourceRef()));
        response.put("reservations", result);
        return response;
    }

    /**
     * 按预留出库：先扣减预占再出库，保证同一预留在并发下不会被重复消耗。
     * 以库存流水 source_ref = reservationKey 幂等，重复调用直接返回已出库结果。
     */
    @Transactional
    public Map<String, Object> issueFromReservation(ScmCrossDomainDtos.IssueBatch request) {
        String tenantId = ScmSupport.requireTenant();
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("出库明细不能为空");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (ScmCrossDomainDtos.IssueLine line : request.lines()) {
            String key = ScmSupport.requireText(line.reservationKey(), "预留幂等键");
            String materialCode = ScmSupport.requireText(line.materialCode(), "物料编码");
            BigDecimal quantity = requireQuantity(line.quantity(), "出库数量");
            ReservationRow reservation = jdbc.query("""
                            SELECT id, tenant_id, material_id, material_code, material_name, warehouse_id, quantity,
                                   status, source_type, source_ref, remark, created_at, updated_at,
                                   consumed_quantity, expires_at FROM scm_stock_reservation
                            WHERE tenant_id = ? AND source_ref = ?
                            """, ScmRepository.RESERVATION_MAPPER, tenantId, key)
                    .stream().findFirst()
                    .orElseThrow(() -> ScmSupport.conflict("预留不存在或已失效：" + key));
            boolean alreadyIssued = !jdbc.query("""
                            SELECT id FROM scm_stock_movement
                            WHERE tenant_id = ? AND movement_type = 'ISSUE' AND source_ref = ?
                            """, (rs, i) -> rs.getString(1), tenantId, key).isEmpty();
            if (alreadyIssued) {
                result.add(reservationEventPayload(reservation));
                continue;
            }
            if (!"ACTIVE".equals(reservation.status()) && !"PARTIAL".equals(reservation.status())) {
                throw ScmSupport.conflict("预留状态不可出库：" + reservation.status());
            }
            BigDecimal consumed = ScmSupport.qty(reservation.consumedQuantity());
            BigDecimal remaining = ScmSupport.qty(reservation.quantity()).subtract(consumed);
            if (quantity.compareTo(remaining) > 0) {
                throw ScmSupport.conflict("出库数量超过预留剩余量 " + remaining.toPlainString()
                        + "（FL110603）");
            }
            allocateReserved(tenantId, reservation.warehouseId(), reservation.materialId(),
                    quantity, false);
            stockOut(tenantId, reservation.warehouseId(), null, reservation.materialId(),
                    reservation.materialCode(), null, quantity, null, "ISSUE",
                    ScmSupport.trimToNull(request.sourceType()) == null
                            ? "CRM_ORDER" : request.sourceType().trim(),
                    key, "销售发货出库 " + reservation.materialCode());
            BigDecimal consumedAfter = consumed.add(quantity);
            String status = consumedAfter.compareTo(ScmSupport.qty(reservation.quantity())) >= 0
                    ? "CONSUMED" : "PARTIAL";
            jdbc.update("""
                    UPDATE scm_stock_reservation SET consumed_quantity = ?, status = ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, consumedAfter, status, Timestamp.from(Instant.now()), tenantId,
                    reservation.id());
            ReservationRow updated = jdbc.query("SELECT id, tenant_id, material_id, material_code, material_name, "
                    + "warehouse_id, quantity, status, source_type, source_ref, remark, created_at, updated_at, "
                    + "consumed_quantity, expires_at FROM scm_stock_reservation"
                            + " WHERE tenant_id = ? AND id = ?", ScmRepository.RESERVATION_MAPPER,
                    tenantId, reservation.id()).stream().findFirst().orElseThrow();
            Map<String, Object> payload = reservationEventPayload(updated);
            payload.put("quantity", ScmSupport.qty(quantity));
            payload.put("orderId", ScmSupport.trimToNull(request.sourceRef()));
            eventPublisher.publish(ScmTopics.STOCK_ISSUED, ScmTopics.STOCK_ISSUED, payload);
            result.add(payload);
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sourceRef", ScmSupport.trimToNull(request.sourceRef()));
        response.put("issues", result);
        return response;
    }

    /** 销售退货入库：按 {@code sourceRef:materialCode} 幂等，重复调用不重复入库。 */
    @Transactional
    public Map<String, Object> stockReturn(ScmCrossDomainDtos.ReturnBatch request) {
        String tenantId = ScmSupport.requireTenant();
        String warehouseId = ScmSupport.requireText(request.warehouseId(), "退货入库仓库");
        requireWarehouseRow(tenantId, warehouseId);
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("退货明细不能为空");
        }
        String sourceRef = ScmSupport.requireText(request.sourceRef(), "退货来源");
        List<Map<String, Object>> result = new ArrayList<>();
        for (ScmCrossDomainDtos.ReturnLine line : request.lines()) {
            String materialCode = ScmSupport.requireText(line.materialCode(), "物料编码");
            BigDecimal quantity = requireQuantity(line.quantity(), "退货数量");
            String key = sourceRef + ":" + materialCode;
            boolean exists = !jdbc.query("""
                            SELECT id FROM scm_stock_movement
                            WHERE tenant_id = ? AND movement_type = 'RETURN_IN' AND source_ref = ?
                            """, (rs, i) -> rs.getString(1), tenantId, key).isEmpty();
            if (exists) {
                result.add(Map.of("materialCode", materialCode, "duplicated", true));
                continue;
            }
            MaterialRow material = requireMaterial(tenantId, null, materialCode);
            BigDecimal unitCost = line.unitPrice() == null ? material.avgCost() : line.unitPrice();
            stockIn(tenantId, warehouseId, null, material.id(), material.sku(), material.name(),
                    material.unit(), null, quantity, unitCost, "RETURN_IN", "CRM_ORDER_RETURN",
                    key, "销售退货入库 " + materialCode);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("tenantId", tenantId);
            payload.put("materialId", material.id());
            payload.put("materialCode", material.sku());
            payload.put("warehouseId", warehouseId);
            payload.put("quantity", ScmSupport.qty(quantity));
            payload.put("unitCost", unitCost);
            payload.put("sourceRef", sourceRef);
            payload.put("returnedAt", ScmSupport.iso(Instant.now()));
            eventPublisher.publish(ScmTopics.STOCK_RETURNED, ScmTopics.STOCK_RETURNED, payload);
            result.add(payload);
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sourceRef", sourceRef);
        response.put("lines", result);
        return response;
    }

    /**
     * 按来源前缀释放未消耗预留（订单取消/超时）：只释放 remaining，已出库部分不回补。
     */
    @Transactional
    public Map<String, Object> releaseBySource(ScmCrossDomainDtos.ReleaseRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String sourceRef = ScmSupport.requireText(request.sourceRef(), "预留来源");
        List<ReservationRow> rows = jdbc.query("""
                        SELECT id, tenant_id, material_id, material_code, material_name, warehouse_id, quantity,
                               status, source_type, source_ref, remark, created_at, updated_at, consumed_quantity,
                               expires_at FROM scm_stock_reservation
                        WHERE tenant_id = ? AND source_ref LIKE ?
                          AND status IN ('ACTIVE', 'PARTIAL')
                        """, ScmRepository.RESERVATION_MAPPER, tenantId, sourceRef + "%");
        for (ReservationRow row : rows) {
            BigDecimal remaining = ScmSupport.qty(row.quantity())
                    .subtract(ScmSupport.qty(row.consumedQuantity()));
            if (remaining.signum() > 0) {
                allocateReserved(tenantId, row.warehouseId(), row.materialId(), remaining, false);
            }
            jdbc.update("""
                    UPDATE scm_stock_reservation SET status = 'RELEASED', updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status IN ('ACTIVE', 'PARTIAL')
                    """, Timestamp.from(Instant.now()), tenantId, row.id());
            eventPublisher.publish(ScmTopics.STOCK_RELEASED, ScmTopics.STOCK_RELEASED,
                    reservationEventPayload(row));
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sourceRef", sourceRef);
        response.put("released", rows.size());
        return response;
    }

    private Map<String, Object> reservationEventPayload(ReservationRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reservationId", row.id());
        payload.put("tenantId", ScmSupport.requireTenant());
        payload.put("materialId", row.materialId());
        payload.put("materialCode", row.materialCode());
        payload.put("warehouseId", row.warehouseId());
        payload.put("quantity", ScmSupport.qty(row.quantity()));
        payload.put("consumedQuantity", ScmSupport.qty(row.consumedQuantity()));
        payload.put("status", row.status());
        payload.put("sourceType", row.sourceType());
        payload.put("sourceRef", row.sourceRef());
        payload.put("reservedAt", ScmSupport.iso(row.createdAt()));
        return payload;
    }

    /**
     * 处理相关数据，入参依次为materialId 入参、状态。
     *
     * @param materialId materialId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Reservation> reservations(String materialId, String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, material_id, material_code, material_name, "
                + "warehouse_id, quantity, status, source_type, source_ref, remark, created_at, updated_at, "
                + "consumed_quantity, expires_at FROM scm_stock_reservation WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (materialId != null && !materialId.isBlank()) {
            sql.append(" AND material_id = ?");
            args.add(materialId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), ScmRepository.RESERVATION_MAPPER, args.toArray()).stream()
                .map(this::toReservation).toList();
    }

    // ---------------------------------------------------------------- 盘点

    /**
     * 处理相关数据，入参依次为状态、检索关键字、页码、每页条数。
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public StocktakePage stocktakes(String status, String keyword, String page, String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(stocktake_no) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_stocktake" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Stocktake> items = jdbc.query("SELECT id, tenant_id, stocktake_no, warehouse_id, warehouse_name, name, "
                + "status, planned_date, completed_at, adjusted_at, operator, remark, created_at, "
                + "updated_at FROM scm_stocktake" + where
                        + " ORDER BY stocktake_no DESC LIMIT ? OFFSET ?",
                ScmRepository.STOCKTAKE_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toStocktake(row, false)).toList();
        return new StocktakePage(items, total == null ? 0 : total, currentPage, pageSize,
                stocktakeStatusCounts(tenantId));
    }

    /**
     * 处理相关数据，入参依次为stocktakeId 入参。
     *
     * @param stocktakeId stocktakeId 入参
     *
     * @return 相关数据
     */
    public Stocktake stocktake(String stocktakeId) {
        String tenantId = ScmSupport.requireTenant();
        return toStocktake(requireStocktake(tenantId, stocktakeId), true);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Stocktake createStocktake(StocktakeRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String warehouseId = ScmSupport.requireText(request.warehouseId(), "盘点仓库");
        WarehouseRow warehouse = requireWarehouseRow(tenantId, warehouseId);
        List<StockRow> stocks = jdbc.query("""
                        SELECT s.id, s.warehouse_id, s.location_id, s.material_id, s.material_code,
                               s.material_name, s.unit, s.batch_no, s.quantity, s.reserved_quantity,
                               s.avg_cost, s.updated_at, w.name AS warehouse_name,
                               l.name AS location_name
                        FROM scm_stock s
                        JOIN scm_warehouse w ON w.tenant_id = s.tenant_id AND w.id = s.warehouse_id
                        LEFT JOIN scm_location l ON l.tenant_id = s.tenant_id AND l.id = s.location_id
                        WHERE s.tenant_id = ? AND s.warehouse_id = ?
                        ORDER BY s.material_code, s.batch_no
                        """, ScmRepository.STOCK_MAPPER, tenantId, warehouseId);
        if (stocks.isEmpty()) {
            throw ApiException.unprocessable("仓库没有库存记录，无需盘点");
        }
        String id = ScmSupport.id("st");
        String no = nextNo(tenantId, "scm_stocktake", "stocktake_no", "ST");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_stocktake (id, tenant_id, stocktake_no, warehouse_id,
                    warehouse_name, name, status, planned_date, operator, remark, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?)
                """, id, tenantId, no, warehouseId, warehouse.name(),
                request.name() == null || request.name().isBlank()
                        ? warehouse.name() + " 盘点" : request.name().trim(),
                ScmSupport.date(request.plannedDate(), "计划盘点日期", LocalDate.now()),
                ScmSupport.operatorName(), ScmSupport.trimToNull(request.remark()), now, now);
        for (StockRow stock : stocks) {
            jdbc.update("""
                    INSERT INTO scm_stocktake_line (id, tenant_id, stocktake_id, material_id,
                        material_code, material_name, unit, location_id, location_name, batch_no,
                        book_quantity, counted_quantity, difference_quantity, unit_cost,
                        difference_amount, adjusted, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 0, FALSE, ?, ?)
                    """, ScmSupport.id("stl"), tenantId, id, stock.materialId(), stock.materialCode(),
                    stock.materialName(), stock.unit(), stock.locationId(), stock.locationName(),
                    stock.batchNo(), ScmSupport.qty(stock.quantity()),
                    ScmSupport.qty(stock.quantity()), ScmSupport.price(stock.avgCost()), now, now);
        }
        audit(tenantId, "SCM_STOCKTAKE_CREATE", id, "新建盘点单 " + no);
        return toStocktake(requireStocktake(tenantId, id), true);
    }

    /**
     * 启动相关数据，入参依次为stocktakeId 入参。
     *
     * @param stocktakeId stocktakeId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Stocktake startStocktake(String stocktakeId) {
        String tenantId = ScmSupport.requireTenant();
        StocktakeRow row = requireStocktake(tenantId, stocktakeId);
        if (!"DRAFT".equals(row.status())) {
            throw ScmSupport.conflict("只有草稿盘点单可以开始盘点，当前状态："
                    + ScmSupport.stocktakeStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_stocktake SET status = 'COUNTING', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, tenantId, stocktakeId);
        if (updated == 0) {
            throw ScmSupport.conflict("盘点单状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_STOCKTAKE_START", stocktakeId, "开始盘点 " + row.stocktakeNo());
        return toStocktake(requireStocktake(tenantId, stocktakeId), true);
    }

    /**
     * 统计相关数据，入参依次为stocktakeId 入参、lineId 入参、请求体。
     *
     * @param stocktakeId stocktakeId 入参
     *
     * @param lineId lineId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Stocktake countLine(String stocktakeId, String lineId, CountRequest request) {
        String tenantId = ScmSupport.requireTenant();
        StocktakeRow take = requireStocktake(tenantId, stocktakeId);
        if (!"COUNTING".equals(take.status())) {
            throw ScmSupport.conflict("只有盘点中的盘点单可以录入实盘数量，当前状态："
                    + ScmSupport.stocktakeStatusLabel(take.status()));
        }
        StocktakeLineRow line = requireStocktakeLine(tenantId, stocktakeId, lineId);
        BigDecimal counted = parseQuantity(request == null ? null
                : request.countedQuantity(), line.bookQuantity());
        if (counted.signum() < 0) {
            throw ApiException.badRequest("实盘数量不能为负数");
        }
        BigDecimal difference = counted.subtract(line.bookQuantity());
        BigDecimal differenceAmount = ScmSupport.amount(difference, line.unitCost());
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE scm_stocktake_line SET counted_quantity = ?, difference_quantity = ?,
                    difference_amount = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND stocktake_id = ? AND id = ?
                """, counted, difference, differenceAmount,
                request == null ? line.remark() : ScmSupport.trimToNull(request.remark()), now,
                tenantId, stocktakeId, lineId);
        audit(tenantId, "SCM_STOCKTAKE_COUNT", stocktakeId,
                "录入实盘 " + line.materialCode() + "，账面=" + line.bookQuantity()
                        + "，实盘=" + counted);
        return toStocktake(requireStocktake(tenantId, stocktakeId), true);
    }

    /**
     * 处理相关数据，入参依次为stocktakeId 入参。
     *
     * @param stocktakeId stocktakeId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Stocktake completeStocktake(String stocktakeId) {
        String tenantId = ScmSupport.requireTenant();
        StocktakeRow row = requireStocktake(tenantId, stocktakeId);
        if (!"COUNTING".equals(row.status())) {
            throw ScmSupport.conflict("只有盘点中的盘点单可以完成盘点，当前状态："
                    + ScmSupport.stocktakeStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_stocktake SET status = 'COMPLETED', completed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'COUNTING'
                """, now, now, tenantId, stocktakeId);
        if (updated == 0) {
            throw ScmSupport.conflict("盘点单状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_STOCKTAKE_COMPLETE", stocktakeId, "完成盘点 " + row.stocktakeNo());
        return toStocktake(requireStocktake(tenantId, stocktakeId), true);
    }

    /**
     * 盘点差异调整：按差异方向生成盘盈/盘亏库存流水并同步库存余额，重复调整返回 409。
     */
    @Transactional
    public Stocktake adjustStocktake(String stocktakeId) {
        String tenantId = ScmSupport.requireTenant();
        StocktakeRow row = requireStocktake(tenantId, stocktakeId);
        if (!"COMPLETED".equals(row.status())) {
            throw ScmSupport.conflict("只有已完成盘点可以调整差异，当前状态："
                    + ScmSupport.stocktakeStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_stocktake SET status = 'ADJUSTED', adjusted_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'COMPLETED'
                """, now, now, tenantId, stocktakeId);
        if (updated == 0) {
            throw ScmSupport.conflict("盘点单状态已变化，请刷新后重试");
        }
        List<StocktakeLineRow> lines = stocktakeLines(tenantId, stocktakeId);
        int adjustedCount = 0;
        for (StocktakeLineRow line : lines) {
            if (line.differenceQuantity().signum() == 0) {
                jdbc.update("UPDATE scm_stocktake_line SET adjusted = TRUE, updated_at = ?"
                        + " WHERE tenant_id = ? AND id = ?", now, tenantId, line.id());
                continue;
            }
            if (line.differenceQuantity().signum() > 0) {
                stockIn(tenantId, row.warehouseId(), line.locationId(), line.materialId(),
                        line.materialCode(), line.materialName(), line.unit(), line.batchNo(),
                        line.differenceQuantity(), line.unitCost(), "STOCKTAKE_GAIN", "STOCKTAKE",
                        stocktakeId, "盘点盘盈调整");
            } else {
                stockOut(tenantId, row.warehouseId(), line.locationId(), line.materialId(),
                        line.materialCode(), line.batchNo(), line.differenceQuantity().abs(),
                        line.unitCost(), "STOCKTAKE_LOSS", "STOCKTAKE", stocktakeId,
                        "盘点盘亏调整");
            }
            jdbc.update("UPDATE scm_stocktake_line SET adjusted = TRUE, updated_at = ?"
                    + " WHERE tenant_id = ? AND id = ?", now, tenantId, line.id());
            adjustedCount++;
        }
        audit(tenantId, "SCM_STOCKTAKE_ADJUST", stocktakeId,
                "盘点差异调整 " + row.stocktakeNo() + "，调整行数=" + adjustedCount);
        return toStocktake(requireStocktake(tenantId, stocktakeId), true);
    }

    // ---------------------------------------------------------------- 安全库存预警

    /**
     * 处理相关数据，入参依次为状态。
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<StockAlert> alerts(String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, material_id, material_code, material_name, "
                + "warehouse_id, warehouse_name, unit, quantity, safety_stock, status, event_id, detected_at, "
                + "resolved_at, last_detected_at, created_at, updated_at FROM scm_stock_alert WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY detected_at DESC");
        return jdbc.query(sql.toString(), ScmRepository.ALERT_MAPPER, args.toArray()).stream()
                .map(this::toAlert).toList();
    }

    // ---------------------------------------------------------------- 库存变更（内部）

    /**
     * 入库：按移动加权平均重算仓库物料成本，写入库存流水，并处理安全库存预警解除。
     */
    void stockIn(String tenantId, String warehouseId, String locationId, String materialId,
                 String materialCode, String materialName, String unit, String batchNo,
                 BigDecimal quantity, BigDecimal unitPrice, String movementType, String sourceType,
                 String sourceRef, String remark) {
        MaterialRow material = requireMaterial(tenantId, materialId, materialCode);
        requireWarehouseRow(tenantId, warehouseId);
        if (locationId != null) {
            requireLocationRow(tenantId, warehouseId, locationId);
        }
        String batch = batchNo == null ? "" : batchNo.trim();
        BigDecimal qty = ScmSupport.qty(quantity);
        BigDecimal price = ScmSupport.price(unitPrice);
        BigDecimal oldQty = totalQuantity(tenantId, warehouseId, material.id());
        BigDecimal oldValue = totalValue(tenantId, warehouseId, material.id());
        BigDecimal oldAvg = oldQty.signum() > 0 ? oldValue.divide(oldQty, 4, RoundingMode.HALF_UP)
                : price;
        BigDecimal newAvg = ScmSupport.weightedAverage(oldQty, oldAvg, qty, price);
        Timestamp now = Timestamp.from(Instant.now());
        StockRow existing = findStock(tenantId, warehouseId, locationId, material.id(), batch);
        if (existing == null) {
            jdbc.update("""
                    INSERT INTO scm_stock (id, tenant_id, warehouse_id, location_id, material_id,
                        material_code, material_name, unit, batch_no, quantity, reserved_quantity,
                        avg_cost, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                    """, ScmSupport.id("stk"), tenantId, warehouseId, locationId, material.id(),
                    material.sku(), material.name(), material.unit(), batch, qty, newAvg, now, now);
        } else {
            jdbc.update("""
                    UPDATE scm_stock SET quantity = quantity + ?, avg_cost = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, qty, newAvg, now, tenantId, existing.id());
        }
        jdbc.update("""
                UPDATE scm_stock SET avg_cost = ?, updated_at = ?
                WHERE tenant_id = ? AND warehouse_id = ? AND material_id = ?
                """, newAvg, now, tenantId, warehouseId, material.id());
        BigDecimal balanceAfter = totalQuantity(tenantId, warehouseId, material.id());
        insertMovement(tenantId, movementType, warehouseId, locationId, material, batch, qty,
                price, ScmSupport.amount(qty, price), balanceAfter, sourceType, sourceRef, remark,
                now);
        evaluateLowStock(tenantId, warehouseId, material, balanceAfter, now);
    }

    /**
     * 出库：按当前移动加权平均成本计价，扣减可用库存（保留量不可占用），写入负向流水。
     *
     * @return 本次出库采用的平均成本单价
     */
    BigDecimal stockOut(String tenantId, String warehouseId, String locationId, String materialId,
                        String materialCode, String batchNo, BigDecimal quantity,
                        BigDecimal unitCostOverride, String movementType, String sourceType,
                        String sourceRef, String remark) {
        MaterialRow material = requireMaterial(tenantId, materialId, materialCode);
        requireWarehouseRow(tenantId, warehouseId);
        BigDecimal qty = ScmSupport.qty(quantity);
        if (qty.signum() <= 0) {
            throw ApiException.badRequest("出库数量必须大于 0");
        }
        List<StockRow> rows = findStockRows(tenantId, warehouseId, material.id(), locationId, batchNo);
        BigDecimal available = ZERO;
        for (StockRow row : rows) {
            BigDecimal rowAvailable = row.quantity().subtract(row.reservedQuantity());
            if (rowAvailable.signum() > 0) {
                available = available.add(rowAvailable);
            }
        }
        if (qty.compareTo(available) > 0) {
            throw ApiException.unprocessable("可用库存不足，物料 " + material.sku() + " 当前可用 "
                    + available.toPlainString());
        }
        BigDecimal avgCost = totalQuantity(tenantId, warehouseId, material.id()).signum() > 0
                ? totalValue(tenantId, warehouseId, material.id())
                .divide(totalQuantity(tenantId, warehouseId, material.id()), 4, RoundingMode.HALF_UP)
                : ScmSupport.price(unitCostOverride);
        BigDecimal unitCost = unitCostOverride == null ? avgCost : ScmSupport.price(unitCostOverride);
        BigDecimal remaining = qty;
        Timestamp now = Timestamp.from(Instant.now());
        for (StockRow row : rows) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal rowAvailable = row.quantity().subtract(row.reservedQuantity());
            if (rowAvailable.signum() <= 0) {
                continue;
            }
            BigDecimal take = remaining.min(rowAvailable);
            jdbc.update("UPDATE scm_stock SET quantity = quantity - ?, updated_at = ?"
                    + " WHERE tenant_id = ? AND id = ?", take, now, tenantId, row.id());
            remaining = remaining.subtract(take);
        }
        if (remaining.signum() > 0) {
            throw ApiException.unprocessable("可用库存不足，物料 " + material.sku() + " 缺少 "
                    + remaining.toPlainString());
        }
        BigDecimal balanceAfter = totalQuantity(tenantId, warehouseId, material.id());
        String batch = batchNo == null ? "" : batchNo.trim();
        insertMovement(tenantId, movementType, warehouseId, locationId, material, batch, qty.negate(),
                unitCost, ScmSupport.amount(qty.negate(), unitCost), balanceAfter, sourceType,
                sourceRef, remark, now);
        evaluateLowStock(tenantId, warehouseId, material, balanceAfter, now);
        return unitCost;
    }

    // ---------------------------------------------------------------- 内部查询

    WarehouseRow requireWarehouseRow(String tenantId, String warehouseId) {
        return jdbc.query("""
                        SELECT w.id, w.code, w.name, w.address, w.manager, w.status, w.created_at,
                               w.updated_at,
                               (SELECT COUNT(*) FROM scm_location l
                                 WHERE l.tenant_id = w.tenant_id AND l.warehouse_id = w.id)
                                   AS location_count,
                               (SELECT COALESCE(SUM(s.quantity * s.avg_cost), 0) FROM scm_stock s
                                 WHERE s.tenant_id = w.tenant_id AND s.warehouse_id = w.id)
                                   AS stock_value
                        FROM scm_warehouse w WHERE w.tenant_id = ? AND w.id = ?
                        """, ScmRepository.WAREHOUSE_MAPPER, tenantId, warehouseId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("仓库不存在：" + warehouseId));
    }

    void requireWarehouse(String tenantId, String warehouseId) {
        requireWarehouseRow(tenantId, warehouseId);
    }

    void requireLocation(String tenantId, String warehouseId, String locationId) {
        requireLocationRow(tenantId, warehouseId, locationId);
    }

    private Warehouse requireWarehouseView(String tenantId, String warehouseId) {
        return toWarehouse(requireWarehouseRow(tenantId, warehouseId));
    }

    private LocationRow requireLocationRow(String tenantId, String warehouseId, String locationId) {
        return jdbc.query("SELECT id, tenant_id, warehouse_id, code, name, status, created_at, "
                + "updated_at FROM scm_location"
                        + " WHERE tenant_id = ? AND warehouse_id = ? AND id = ?",
                ScmRepository.LOCATION_MAPPER, tenantId, warehouseId, locationId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("库位不存在：" + locationId));
    }

    private MaterialRow requireMaterialRow(String tenantId, String materialId) {
        return jdbc.query("""
                        SELECT m.id, m.sku, m.name, m.spec, m.unit, m.category, m.batch_managed,
                               m.safety_stock, m.status, m.created_at, m.updated_at,
                               COALESCE((SELECT SUM(s.quantity) FROM scm_stock s
                                          WHERE s.tenant_id = m.tenant_id AND s.material_id = m.id), 0)
                                   AS quantity,
                               COALESCE((SELECT SUM(s.quantity - s.reserved_quantity)
                                          FROM scm_stock s WHERE s.tenant_id = m.tenant_id
                                            AND s.material_id = m.id), 0) AS available_quantity,
                               COALESCE((SELECT SUM(s.quantity * s.avg_cost) / NULLIF(SUM(s.quantity), 0)
                                          FROM scm_stock s WHERE s.tenant_id = m.tenant_id
                                            AND s.material_id = m.id), 0) AS avg_cost
                        FROM scm_material m WHERE m.tenant_id = ? AND m.id = ?
                        """, ScmRepository.MATERIAL_MAPPER, tenantId, materialId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("物料不存在：" + materialId));
    }

    private MaterialRow requireMaterial(String tenantId, String materialId, String materialCode) {
        String id = ScmSupport.trimToNull(materialId);
        if (id != null) {
            return requireMaterialRow(tenantId, id);
        }
        String code = ScmSupport.trimToNull(materialCode);
        if (code == null) {
            throw ApiException.badRequest("物料不能为空");
        }
        return jdbc.query("SELECT id FROM scm_material WHERE tenant_id = ? AND sku = ?",
                        (rs, i) -> rs.getString("id"), tenantId, code).stream().findFirst()
                .map(found -> requireMaterialRow(tenantId, found))
                .orElseThrow(() -> ApiException.unprocessable("物料未建档：" + code));
    }

    private StockRow findStock(String tenantId, String warehouseId, String locationId,
                               String materialId, String batchNo) {
        StringBuilder sql = new StringBuilder("""
                SELECT s.id, s.warehouse_id, s.location_id, s.material_id, s.material_code,
                       s.material_name, s.unit, s.batch_no, s.quantity, s.reserved_quantity,
                       s.avg_cost, s.updated_at, w.name AS warehouse_name,
                       l.name AS location_name
                FROM scm_stock s
                JOIN scm_warehouse w ON w.tenant_id = s.tenant_id AND w.id = s.warehouse_id
                LEFT JOIN scm_location l ON l.tenant_id = s.tenant_id AND l.id = s.location_id
                WHERE s.tenant_id = ? AND s.warehouse_id = ? AND s.material_id = ? AND s.batch_no = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(warehouseId);
        args.add(materialId);
        args.add(batchNo);
        if (locationId == null) {
            sql.append(" AND s.location_id IS NULL");
        } else {
            sql.append(" AND s.location_id = ?");
            args.add(locationId);
        }
        return jdbc.query(sql.toString(), ScmRepository.STOCK_MAPPER, args.toArray()).stream()
                .findFirst().orElse(null);
    }

    private List<StockRow> findStockRows(String tenantId, String warehouseId, String materialId,
                                         String locationId, String batchNo) {
        StringBuilder sql = new StringBuilder("""
                SELECT s.id, s.warehouse_id, s.location_id, s.material_id, s.material_code,
                       s.material_name, s.unit, s.batch_no, s.quantity, s.reserved_quantity,
                       s.avg_cost, s.updated_at, w.name AS warehouse_name,
                       l.name AS location_name
                FROM scm_stock s
                JOIN scm_warehouse w ON w.tenant_id = s.tenant_id AND w.id = s.warehouse_id
                LEFT JOIN scm_location l ON l.tenant_id = s.tenant_id AND l.id = s.location_id
                WHERE s.tenant_id = ? AND s.warehouse_id = ? AND s.material_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(warehouseId);
        args.add(materialId);
        if (locationId != null && !locationId.isBlank()) {
            sql.append(" AND s.location_id = ?");
            args.add(locationId.trim());
        }
        if (batchNo != null && !batchNo.isBlank()) {
            sql.append(" AND s.batch_no = ?");
            args.add(batchNo.trim());
        }
        sql.append(" ORDER BY s.updated_at, s.id");
        return jdbc.query(sql.toString(), ScmRepository.STOCK_MAPPER, args.toArray());
    }

    private BigDecimal totalQuantity(String tenantId, String warehouseId, String materialId) {
        BigDecimal value = jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM scm_stock"
                        + " WHERE tenant_id = ? AND warehouse_id = ? AND material_id = ?",
                BigDecimal.class, tenantId, warehouseId, materialId);
        return value == null ? ZERO : value;
    }

    private BigDecimal totalValue(String tenantId, String warehouseId, String materialId) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(quantity * avg_cost), 0) FROM scm_stock"
                        + " WHERE tenant_id = ? AND warehouse_id = ? AND material_id = ?",
                BigDecimal.class, tenantId, warehouseId, materialId);
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal availableQuantity(String tenantId, String warehouseId, String materialId,
                                         String locationId, String batchNo) {
        List<StockRow> rows = findStockRows(tenantId, warehouseId, materialId, locationId, batchNo);
        BigDecimal available = ZERO;
        for (StockRow row : rows) {
            BigDecimal rowAvailable = row.quantity().subtract(row.reservedQuantity());
            if (rowAvailable.signum() > 0) {
                available = available.add(rowAvailable);
            }
        }
        return available;
    }

    private void allocateReserved(String tenantId, String warehouseId, String materialId,
                                  BigDecimal quantity, boolean reserve) {
        List<StockRow> rows = findStockRows(tenantId, warehouseId, materialId, null, null);
        BigDecimal remaining = quantity;
        Timestamp now = Timestamp.from(Instant.now());
        for (StockRow row : rows) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal capacity = reserve
                    ? row.quantity().subtract(row.reservedQuantity())
                    : row.reservedQuantity();
            if (capacity.signum() <= 0) {
                continue;
            }
            BigDecimal take = remaining.min(capacity);
            if (reserve) {
                jdbc.update("UPDATE scm_stock SET reserved_quantity = reserved_quantity + ?,"
                        + " updated_at = ? WHERE tenant_id = ? AND id = ?", take, now, tenantId,
                        row.id());
            } else {
                jdbc.update("UPDATE scm_stock SET reserved_quantity = reserved_quantity - ?,"
                        + " updated_at = ? WHERE tenant_id = ? AND id = ?", take, now, tenantId,
                        row.id());
            }
            remaining = remaining.subtract(take);
        }
        if (remaining.signum() > 0) {
            throw ApiException.unprocessable("预留库存不足，剩余 " + remaining.toPlainString());
        }
    }

    private ReservationRow requireReservation(String tenantId, String reservationId) {
        return jdbc.query("SELECT id, tenant_id, material_id, material_code, material_name, warehouse_id, quantity, "
                + "status, source_type, source_ref, remark, created_at, updated_at, consumed_quantity, "
                + "expires_at FROM scm_stock_reservation WHERE tenant_id = ? AND id = ?",
                        ScmRepository.RESERVATION_MAPPER, tenantId, reservationId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("预留记录不存在：" + reservationId));
    }

    private Reservation requireReservationView(String tenantId, String reservationId) {
        return toReservation(requireReservation(tenantId, reservationId));
    }

    private StocktakeRow requireStocktake(String tenantId, String stocktakeId) {
        return jdbc.query("SELECT id, tenant_id, stocktake_no, warehouse_id, warehouse_name, name, status, "
                + "planned_date, completed_at, adjusted_at, operator, remark, created_at, "
                + "updated_at FROM scm_stocktake WHERE tenant_id = ? AND id = ?",
                        ScmRepository.STOCKTAKE_MAPPER, tenantId, stocktakeId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("盘点单不存在：" + stocktakeId));
    }

    private StocktakeLineRow requireStocktakeLine(String tenantId, String stocktakeId, String lineId) {
        return jdbc.query("SELECT id, tenant_id, stocktake_id, material_id, material_code, material_name, unit, "
                + "location_id, location_name, batch_no, book_quantity, counted_quantity, difference_quantity, "
                + "unit_cost, difference_amount, adjusted, remark, created_at, updated_at FROM scm_stocktake_line"
                        + " WHERE tenant_id = ? AND stocktake_id = ? AND id = ?",
                ScmRepository.STOCKTAKE_LINE_MAPPER, tenantId, stocktakeId, lineId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("盘点明细不存在：" + lineId));
    }

    private List<StocktakeLineRow> stocktakeLines(String tenantId, String stocktakeId) {
        return jdbc.query("SELECT id, tenant_id, stocktake_id, material_id, material_code, material_name, unit, "
                + "location_id, location_name, batch_no, book_quantity, counted_quantity, difference_quantity, "
                + "unit_cost, difference_amount, adjusted, remark, created_at, "
                + "updated_at FROM scm_stocktake_line WHERE tenant_id = ? AND stocktake_id = ?"
                        + " ORDER BY material_code, batch_no", ScmRepository.STOCKTAKE_LINE_MAPPER,
                tenantId, stocktakeId);
    }

    private StockMovement latestMovement(String tenantId, String type, String materialId) {
        return jdbc.query("""
                        SELECT m.id, m.movement_type, m.warehouse_id, m.location_id, m.material_id,
                               m.material_code, m.material_name, m.unit, m.batch_no, m.quantity,
                               m.unit_cost, m.amount, m.balance_after, m.source_type, m.source_ref,
                               m.operator, m.occurred_at, m.remark, w.name AS warehouse_name,
                               l.name AS location_name
                        FROM scm_stock_movement m
                        JOIN scm_warehouse w ON w.tenant_id = m.tenant_id AND w.id = m.warehouse_id
                        LEFT JOIN scm_location l ON l.tenant_id = m.tenant_id AND l.id = m.location_id
                        WHERE m.tenant_id = ? AND m.movement_type = ? AND m.material_id = ?
                        ORDER BY m.occurred_at DESC, m.id DESC LIMIT 1
                        """, ScmRepository.MOVEMENT_MAPPER, tenantId, type, materialId).stream()
                .findFirst().map(this::toMovement)
                .orElseThrow(() -> ApiException.notFound("库存流水不存在"));
    }

    private void insertMovement(String tenantId, String movementType, String warehouseId,
                                String locationId, MaterialRow material, String batchNo,
                                BigDecimal quantity, BigDecimal unitCost, BigDecimal amount,
                                BigDecimal balanceAfter, String sourceType, String sourceRef,
                                String remark, Timestamp now) {
        jdbc.update("""
                INSERT INTO scm_stock_movement (id, tenant_id, movement_type, warehouse_id,
                    location_id, material_id, material_code, material_name, unit, batch_no, quantity,
                    unit_cost, amount, balance_after, source_type, source_ref, operator, occurred_at,
                    remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ScmSupport.id("mov"), tenantId, movementType, warehouseId, locationId,
                material.id(), material.sku(), material.name(), material.unit(), batchNo, quantity,
                unitCost, amount, balanceAfter, sourceType, sourceRef, ScmSupport.operatorName(), now,
                remark, now);
    }

    /**
     * 安全库存检查：低于安全库存时创建/激活预警并发布一次事件；恢复后自动解除。
     */
    private void evaluateLowStock(String tenantId, String warehouseId, MaterialRow material,
                                  BigDecimal quantity, Timestamp now) {
        boolean low = quantity.compareTo(material.safetyStock()) < 0;
        AlertRow existing = jdbc.query("SELECT id, tenant_id, material_id, material_code, material_name, "
                + "warehouse_id, warehouse_name, unit, quantity, safety_stock, status, event_id, detected_at, "
                + "resolved_at, last_detected_at, created_at, updated_at FROM scm_stock_alert"
                        + " WHERE tenant_id = ? AND material_id = ? AND warehouse_id = ?",
                ScmRepository.ALERT_MAPPER, tenantId, material.id(), warehouseId).stream()
                .findFirst().orElse(null);
        if (!low) {
            if (existing != null && "ACTIVE".equals(existing.status())) {
                jdbc.update("""
                        UPDATE scm_stock_alert SET status = 'RESOLVED', resolved_at = ?,
                            updated_at = ? WHERE tenant_id = ? AND id = ?
                        """, now, now, tenantId, existing.id());
                audit(tenantId, "SCM_STOCK_ALERT_RESOLVE", material.id(),
                        "库存恢复安全线，解除预警 " + material.sku());
            }
            return;
        }
        if (existing == null) {
            String alertId = ScmSupport.id("alert");
            String eventId = publishLowStock(tenantId, warehouseId, material, quantity, now);
            jdbc.update("""
                    INSERT INTO scm_stock_alert (id, tenant_id, material_id, material_code,
                        material_name, warehouse_id, warehouse_name, unit, quantity, safety_stock,
                        status, event_id, detected_at, last_detected_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?, ?, ?)
                    """, alertId, tenantId, material.id(), material.sku(), material.name(),
                    warehouseId, warehouseName(tenantId, warehouseId), material.unit(), quantity,
                    material.safetyStock(), eventId, now, now, now, now);
            audit(tenantId, "SCM_STOCK_ALERT", material.id(),
                    "库存低于安全库存 " + material.sku() + "，当前=" + quantity + "，安全="
                            + material.safetyStock());
        } else if ("RESOLVED".equals(existing.status())) {
            String eventId = publishLowStock(tenantId, warehouseId, material, quantity, now);
            jdbc.update("""
                    UPDATE scm_stock_alert SET status = 'ACTIVE', event_id = ?, quantity = ?,
                        safety_stock = ?, detected_at = ?, last_detected_at = ?, resolved_at = NULL,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, eventId, quantity, material.safetyStock(), now, now, now, tenantId,
                    existing.id());
        } else {
            jdbc.update("""
                    UPDATE scm_stock_alert SET quantity = ?, safety_stock = ?,
                        last_detected_at = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, quantity, material.safetyStock(), now, now, tenantId, existing.id());
        }
    }

    private String publishLowStock(String tenantId, String warehouseId, MaterialRow material,
                                   BigDecimal quantity, Timestamp now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("materialId", material.id());
        payload.put("materialCode", material.sku());
        payload.put("materialName", material.name());
        payload.put("tenantId", tenantId);
        payload.put("warehouseId", warehouseId);
        payload.put("warehouseName", warehouseName(tenantId, warehouseId));
        payload.put("unit", material.unit());
        payload.put("quantity", ScmSupport.qty(quantity));
        payload.put("safetyStock", ScmSupport.qty(material.safetyStock()));
        payload.put("detectedAt", ScmSupport.iso(now));
        return eventPublisher.publish(ScmTopics.STOCK_LOW, ScmTopics.STOCK_LOW, payload);
    }

    /** 物料主数据变更：下游按 SKU 对齐，不依赖物料 ID。 */
    private void publishMaterialChanged(String tenantId, MaterialRow material) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("materialId", material.id());
        payload.put("materialCode", material.sku());
        payload.put("materialName", material.name());
        payload.put("tenantId", tenantId);
        payload.put("spec", material.spec());
        payload.put("unit", material.unit());
        payload.put("category", material.category());
        payload.put("status", material.status());
        payload.put("changedAt", ScmSupport.iso(Instant.now()));
        eventPublisher.publish(ScmTopics.MATERIAL_CHANGED, ScmTopics.MATERIAL_CHANGED, payload);
    }

    private String warehouseName(String tenantId, String warehouseId) {
        return jdbc.query("SELECT name FROM scm_warehouse WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString(1), tenantId, warehouseId).stream().findFirst()
                .orElse(null);
    }

    private String nextNo(String tenantId, String table, String column, String prefix) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        String period = YearMonth.now().toString().replace("-", "");
        String candidate = prefix + "-" + period + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsNo(tenantId, table, column, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + period + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsNo(String tenantId, String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private BigDecimal requireQuantity(BigDecimal quantity, String field) {
        BigDecimal value = ScmSupport.qty(quantity);
        if (value.signum() <= 0) {
            throw ApiException.badRequest(field + "必须大于 0");
        }
        return value;
    }

    private BigDecimal parseQuantity(String value, BigDecimal fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("实盘数量必须为数字：" + value);
        }
    }

    private Map<String, Integer> stocktakeStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "COUNTING", "COMPLETED", "ADJUSTED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM scm_stocktake WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    // ---------------------------------------------------------------- 视图转换

    private Warehouse toWarehouse(WarehouseRow row) {
        return new Warehouse(row.id(), row.code(), row.name(), row.address(), row.manager(),
                row.status(), row.locationCount(), ScmSupport.amount(row.stockValue()),
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private Location toLocation(LocationRow row) {
        return new Location(row.id(), row.warehouseId(), row.code(), row.name(), row.status(),
                ScmSupport.iso(row.createdAt()));
    }

    private Material toMaterial(MaterialRow row) {
        BigDecimal quantity = ScmSupport.qty(row.quantity());
        BigDecimal available = ScmSupport.qty(row.availableQuantity());
        BigDecimal avgCost = row.avgCost() == null ? BigDecimal.ZERO
                : row.avgCost().setScale(4, RoundingMode.HALF_UP);
        return new Material(row.id(), row.sku(), row.name(), row.spec(), row.unit(), row.category(),
                row.batchManaged(), ScmSupport.qty(row.safetyStock()), row.status(), quantity,
                available, avgCost, quantity.compareTo(row.safetyStock()) < 0,
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private Stock toStock(StockRow row) {
        BigDecimal available = row.quantity().subtract(row.reservedQuantity());
        BigDecimal avgCost = ScmSupport.price(row.avgCost());
        return new Stock(row.id(), row.warehouseId(), row.warehouseName(), row.locationId(),
                row.locationName(), row.materialId(), row.materialCode(), row.materialName(),
                row.unit(), row.batchNo(), ScmSupport.qty(row.quantity()),
                ScmSupport.qty(row.reservedQuantity()), ScmSupport.qty(available), avgCost,
                ScmSupport.amount(row.quantity(), avgCost), ScmSupport.iso(row.updatedAt()));
    }

    private StockMovement toMovement(MovementRow row) {
        return new StockMovement(row.id(), row.movementType(),
                ScmSupport.movementLabel(row.movementType()), row.warehouseId(), row.warehouseName(),
                row.locationId(), row.locationName(), row.materialId(), row.materialCode(),
                row.materialName(), row.unit(), row.batchNo(), ScmSupport.qty(row.quantity()),
                ScmSupport.price(row.unitCost()), ScmSupport.amount(row.amount()),
                ScmSupport.qty(row.balanceAfter()), row.sourceType(), row.sourceRef(), row.operator(),
                ScmSupport.iso(row.occurredAt()), row.remark());
    }

    private Reservation toReservation(ReservationRow row) {
        return new Reservation(row.id(), row.materialId(), row.materialCode(), row.materialName(),
                row.warehouseId(), ScmSupport.qty(row.quantity()), row.status(), row.sourceType(),
                row.sourceRef(), row.remark(), ScmSupport.iso(row.createdAt()));
    }

    private Stocktake toStocktake(StocktakeRow row, boolean withLines) {
        List<StocktakeLine> lines = withLines
                ? stocktakeLines(ScmSupport.requireTenant(), row.id()).stream()
                .map(line -> new StocktakeLine(line.id(), line.materialId(), line.materialCode(),
                        line.materialName(), line.unit(), line.locationId(), line.locationName(),
                        line.batchNo(), ScmSupport.qty(line.bookQuantity()),
                        ScmSupport.qty(line.countedQuantity()),
                        ScmSupport.qty(line.differenceQuantity()),
                        ScmSupport.price(line.unitCost()),
                        ScmSupport.amount(line.differenceAmount()), line.adjusted(), line.remark()))
                .toList() : null;
        return new Stocktake(row.id(), row.stocktakeNo(), row.warehouseId(), row.warehouseName(),
                row.name(), row.status(), ScmSupport.stocktakeStatusLabel(row.status()),
                ScmSupport.dateText(row.plannedDate()), ScmSupport.iso(row.completedAt()),
                ScmSupport.iso(row.adjustedAt()), row.operator(), row.remark(), lines,
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private StockAlert toAlert(AlertRow row) {
        return new StockAlert(row.id(), row.materialId(), row.materialCode(), row.materialName(),
                row.warehouseId(), row.warehouseName(), row.unit(), ScmSupport.qty(row.quantity()),
                ScmSupport.qty(row.safetyStock()), row.status(), ScmSupport.iso(row.detectedAt()),
                ScmSupport.iso(row.resolvedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "scm_inventory",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    /**
     * 只读库存快照（服务间内部接口）：按仓库与物料返回在库数量与预留数量，
     * 供制造域 MRP 计算净需求；不包含成本与批次明细。
     */
    public List<ScmDtos.StockSnapshot> stockSnapshot(String tenantId) {
        return jdbc.query("""
                SELECT material_id, material_code, material_name, unit, warehouse_id, quantity,
                       reserved_quantity
                FROM scm_stock WHERE tenant_id = ? ORDER BY material_code, warehouse_id
                """, (rs, i) -> new ScmDtos.StockSnapshot(rs.getString("material_id"),
                rs.getString("material_code"), rs.getString("material_name"), rs.getString("unit"),
                rs.getString("warehouse_id"), ScmSupport.qty(rs.getBigDecimal("quantity")),
                ScmSupport.qty(rs.getBigDecimal("reserved_quantity"))), tenantId);
    }
}
