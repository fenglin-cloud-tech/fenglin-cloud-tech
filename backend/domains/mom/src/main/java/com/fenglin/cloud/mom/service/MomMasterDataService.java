package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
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
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.CalendarRow;
import com.fenglin.cloud.mom.dao.MomRepository.InventoryRow;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dao.MomRepository.PlantRow;
import com.fenglin.cloud.mom.dao.MomRepository.WorkCenterRow;
import com.fenglin.cloud.mom.dao.MomRepository.WorkshopRow;
import com.fenglin.cloud.mom.dto.MomDtos.CalendarDay;
import com.fenglin.cloud.mom.dto.MomDtos.CalendarDayRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Inventory;
import com.fenglin.cloud.mom.dto.MomDtos.Material;
import com.fenglin.cloud.mom.dto.MomDtos.MaterialRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Plant;
import com.fenglin.cloud.mom.dto.MomDtos.PlantRequest;
import com.fenglin.cloud.mom.dto.MomDtos.WorkCenter;
import com.fenglin.cloud.mom.dto.MomDtos.WorkCenterRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Workshop;
import com.fenglin.cloud.mom.dto.MomDtos.WorkshopRequest;

/**
 * 制造主数据：工厂、车间、工作中心与工作日历、物料（可引用 SCM 物料），以及库存/在途快照。
 * 全部读写按租户隔离；编码在租户内唯一。
 */
@Service
public class MomMasterDataService {

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public MomMasterDataService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 物料

    public List<Material> materials(String keyword, String category, String materialType,
                                   String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, code, name, spec, unit, category, "
                + "material_type, source_type, scm_material_id, planning_strategy, lead_days, safety_stock, status, "
                + "created_at, updated_at FROM mom_material WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (category != null && !category.isBlank()) {
            sql.append(" AND category = ?");
            args.add(category.trim().toUpperCase());
        }
        if (materialType != null && !materialType.isBlank()) {
            sql.append(" AND material_type = ?");
            args.add(materialType.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY code");
        return jdbc.query(sql.toString(), MomRepository.MATERIAL_MAPPER, args.toArray()).stream()
                .map(MomMasterDataService::toMaterial)
                .toList();
    }

    /**
     * 处理相关数据，入参依次为materialId 入参。
     *
     * @param materialId materialId 入参
     *
     * @return 相关数据
     */
    public Material material(String materialId) {
        return toMaterial(requireMaterial(MomSupport.requireTenant(), materialId));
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
        String tenantId = MomSupport.requireTenant();
        String code = MomSupport.requireText(request.code(), "物料编码");
        String name = MomSupport.requireText(request.name(), "物料名称");
        String unit = MomSupport.requireText(request.unit(), "计量单位");
        String id = MomSupport.id("mat");
        Timestamp now = MomSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO mom_material (id, tenant_id, code, name, spec, unit, category,
                        material_type, source_type, scm_material_id, planning_strategy, lead_days,
                        safety_stock, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, code, name, MomSupport.trimToNull(request.spec()), unit,
                    MomSupport.enumValue(request.category(), MomSupport.MATERIAL_CATEGORIES, "物料分类",
                            "RAW"),
                    MomSupport.enumValue(request.materialType(), MomSupport.MATERIAL_TYPES, "物料类型",
                            "BUY"),
                    MomSupport.enumValue(request.sourceType(), MomSupport.SOURCE_TYPES, "数据来源",
                            "LOCAL"),
                    MomSupport.trimToNull(request.scmMaterialId()),
                    MomSupport.enumValue(request.planningStrategy(), MomSupport.PLANNING_STRATEGIES,
                            "计划策略", "MTS"),
                    MomSupport.intValue(request.leadDays(), 0, "提前期", 0, 365),
                    MomSupport.nonNegative(request.safetyStock(), "安全库存"),
                    MomSupport.enumValue(request.status(), MomSupport.ACTIVE_STATUSES, "状态", "ACTIVE"),
                    now, now);
        } catch (DuplicateKeyException ex) {
            throw MomSupport.conflict("物料编码已存在：" + code);
        }
        audit(tenantId, "MOM_MATERIAL_CREATE", id, "新增物料 " + code + " " + name);
        return material(id);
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
        String tenantId = MomSupport.requireTenant();
        requireMaterial(tenantId, materialId);
        jdbc.update("""
                UPDATE mom_material SET name = ?, spec = ?, unit = ?, category = ?, material_type = ?,
                    source_type = ?, scm_material_id = ?, planning_strategy = ?, lead_days = ?,
                    safety_stock = ?, status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                MomSupport.requireText(request.name(), "物料名称"),
                MomSupport.trimToNull(request.spec()),
                MomSupport.requireText(request.unit(), "计量单位"),
                MomSupport.enumValue(request.category(), MomSupport.MATERIAL_CATEGORIES, "物料分类",
                        "RAW"),
                MomSupport.enumValue(request.materialType(), MomSupport.MATERIAL_TYPES, "物料类型",
                        "BUY"),
                MomSupport.enumValue(request.sourceType(), MomSupport.SOURCE_TYPES, "数据来源",
                        "LOCAL"),
                MomSupport.trimToNull(request.scmMaterialId()),
                MomSupport.enumValue(request.planningStrategy(), MomSupport.PLANNING_STRATEGIES,
                        "计划策略", "MTS"),
                MomSupport.intValue(request.leadDays(), 0, "提前期", 0, 365),
                MomSupport.nonNegative(request.safetyStock(), "安全库存"),
                MomSupport.enumValue(request.status(), MomSupport.ACTIVE_STATUSES, "状态", "ACTIVE"),
                MomSupport.now(), tenantId, materialId);
        audit(tenantId, "MOM_MATERIAL_UPDATE", materialId, "更新物料 " + materialId);
        return material(materialId);
    }

    MaterialRow requireMaterial(String tenantId, String materialId) {
        if (materialId == null || materialId.isBlank()) {
            throw ApiException.badRequest("物料不能为空");
        }
        List<MaterialRow> rows = jdbc.query("SELECT id, tenant_id, code, name, spec, unit, category, material_type, "
                + "source_type, scm_material_id, planning_strategy, lead_days, safety_stock, status, created_at, "
                + "updated_at FROM mom_material WHERE tenant_id = ? AND id = ?",
                MomRepository.MATERIAL_MAPPER, tenantId, materialId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("物料不存在：" + materialId);
        }
        return rows.get(0);
    }

    MaterialRow findMaterialByCode(String tenantId, String code) {
        List<MaterialRow> rows = jdbc.query(
                "SELECT id, tenant_id, code, name, spec, unit, category, material_type, source_type, "
                        + "scm_material_id, planning_strategy, lead_days, safety_stock, status, created_at, "
                        + "updated_at FROM mom_material WHERE tenant_id = ? AND code = ?",
                MomRepository.MATERIAL_MAPPER, tenantId, code);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 本租户物料主数据索引（MRP 展开时一次性预加载，避免逐物料回查）。 */
    Map<String, MaterialRow> materialIndex(String tenantId) {
        Map<String, MaterialRow> index = new HashMap<>();
        jdbc.query("SELECT id, tenant_id, code, name, spec, unit, category, material_type, source_type, "
                + "scm_material_id, planning_strategy, lead_days, safety_stock, status, created_at, "
                + "updated_at FROM mom_material WHERE tenant_id = ?",
                rs -> {
                    MaterialRow row = MomRepository.MATERIAL_MAPPER.mapRow(rs, 0);
                    index.put(row.id(), row);
                }, tenantId);
        return index;
    }

    // ---------------------------------------------------------------- 工厂 / 车间

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Plant> plants(String keyword, String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, code, name, address, manager, status, "
                + "created_at, updated_at FROM mom_plant WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY code");
        return jdbc.query(sql.toString(), MomRepository.PLANT_MAPPER, args.toArray()).stream()
                .map(MomMasterDataService::toPlant)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Plant createPlant(PlantRequest request) {
        String tenantId = MomSupport.requireTenant();
        String code = MomSupport.requireText(request.code(), "工厂编码");
        String id = MomSupport.id("plant");
        Timestamp now = MomSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO mom_plant (id, tenant_id, code, name, address, manager, status,
                        created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, code, MomSupport.requireText(request.name(), "工厂名称"),
                    MomSupport.trimToNull(request.address()), MomSupport.trimToNull(request.manager()),
                    MomSupport.enumValue(request.status(), MomSupport.ACTIVE_STATUSES, "状态", "ACTIVE"),
                    now, now);
        } catch (DuplicateKeyException ex) {
            throw MomSupport.conflict("工厂编码已存在：" + code);
        }
        audit(tenantId, "MOM_PLANT_CREATE", id, "新增工厂 " + code);
        return toPlant(requirePlant(tenantId, id));
    }

    PlantRow requirePlant(String tenantId, String plantId) {
        List<PlantRow> rows = jdbc.query("SELECT id, tenant_id, code, name, address, manager, status, created_at, "
                + "updated_at FROM mom_plant WHERE tenant_id = ? AND id = ?",
                MomRepository.PLANT_MAPPER, tenantId, plantId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("工厂不存在：" + plantId);
        }
        return rows.get(0);
    }

    /**
     * 处理相关数据，入参依次为plantId 入参、检索关键字。
     *
     * @param plantId plantId 入参
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Workshop> workshops(String plantId, String keyword) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, plant_id, plant_code, code, name, manager, "
                + "status, created_at, updated_at FROM mom_workshop WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY code");
        return jdbc.query(sql.toString(), MomRepository.WORKSHOP_MAPPER, args.toArray()).stream()
                .map(MomMasterDataService::toWorkshop)
                .toList();
    }

    /**
     * 创建车间，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 车间
     */
    @Transactional
    public Workshop createWorkshop(WorkshopRequest request) {
        String tenantId = MomSupport.requireTenant();
        PlantRow plant = requirePlant(tenantId, MomSupport.requireText(request.plantId(), "所属工厂"));
        String code = MomSupport.requireText(request.code(), "车间编码");
        String id = MomSupport.id("ws");
        Timestamp now = MomSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO mom_workshop (id, tenant_id, plant_id, plant_code, code, name, manager,
                        status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, plant.id(), plant.code(), code,
                    MomSupport.requireText(request.name(), "车间名称"),
                    MomSupport.trimToNull(request.manager()),
                    MomSupport.enumValue(request.status(), MomSupport.ACTIVE_STATUSES, "状态", "ACTIVE"),
                    now, now);
        } catch (DuplicateKeyException ex) {
            throw MomSupport.conflict("车间编码已存在：" + code);
        }
        audit(tenantId, "MOM_WORKSHOP_CREATE", id, "新增车间 " + code);
        return toWorkshop(requireWorkshop(tenantId, id));
    }

    WorkshopRow requireWorkshop(String tenantId, String workshopId) {
        List<WorkshopRow> rows = jdbc.query("SELECT id, tenant_id, plant_id, plant_code, code, name, manager, "
                + "status, created_at, updated_at FROM mom_workshop WHERE tenant_id = ? AND id = ?",
                MomRepository.WORKSHOP_MAPPER, tenantId, workshopId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("车间不存在：" + workshopId);
        }
        return rows.get(0);
    }

    // ---------------------------------------------------------------- 工作中心与日历

    /**
     * 处理相关数据，入参依次为车间、plantId 入参、检索关键字。
     *
     * @param workshopId 车间
     *
     * @param plantId plantId 入参
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<WorkCenter> workCenters(String workshopId, String plantId, String keyword) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, plant_id, workshop_id, workshop_code, code, "
                + "name, capacity_minutes_per_day, efficiency, status, created_at, "
                + "updated_at FROM mom_work_center WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (workshopId != null && !workshopId.isBlank()) {
            sql.append(" AND workshop_id = ?");
            args.add(workshopId.trim());
        }
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY code");
        return jdbc.query(sql.toString(), MomRepository.WORK_CENTER_MAPPER, args.toArray()).stream()
                .map(MomMasterDataService::toWorkCenter)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public WorkCenter createWorkCenter(WorkCenterRequest request) {
        String tenantId = MomSupport.requireTenant();
        WorkshopRow workshop = requireWorkshop(tenantId,
                MomSupport.requireText(request.workshopId(), "所属车间"));
        String code = MomSupport.requireText(request.code(), "工作中心编码");
        String id = MomSupport.id("wc");
        Timestamp now = MomSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO mom_work_center (id, tenant_id, plant_id, workshop_id, workshop_code,
                        code, name, capacity_minutes_per_day, efficiency, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, workshop.plantId(), workshop.id(), workshop.code(), code,
                    MomSupport.requireText(request.name(), "工作中心名称"),
                    MomSupport.minutes(request.capacityMinutesPerDay() == null
                            ? new BigDecimal("480") : request.capacityMinutesPerDay()),
                    MomSupport.percent(request.efficiency() == null
                            ? new BigDecimal("100") : request.efficiency()),
                    MomSupport.enumValue(request.status(), MomSupport.ACTIVE_STATUSES, "状态", "ACTIVE"),
                    now, now);
        } catch (DuplicateKeyException ex) {
            throw MomSupport.conflict("工作中心编码已存在：" + code);
        }
        audit(tenantId, "MOM_WORK_CENTER_CREATE", id, "新增工作中心 " + code);
        return toWorkCenter(requireWorkCenter(tenantId, id));
    }

    WorkCenterRow requireWorkCenter(String tenantId, String workCenterId) {
        List<WorkCenterRow> rows = jdbc.query(
                "SELECT id, tenant_id, plant_id, workshop_id, workshop_code, code, name, capacity_minutes_per_day, "
                        + "efficiency, status, created_at, "
                        + "updated_at FROM mom_work_center WHERE tenant_id = ? AND id = ?",
                MomRepository.WORK_CENTER_MAPPER, tenantId, workCenterId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("工作中心不存在：" + workCenterId);
        }
        return rows.get(0);
    }

    /**
     * 处理日历，入参依次为workCenterId 入参、起始时间、截止时间。
     *
     * @param workCenterId workCenterId 入参
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 日历
     */
    public List<CalendarDay> calendar(String workCenterId, String from, String to) {
        String tenantId = MomSupport.requireTenant();
        requireWorkCenter(tenantId, workCenterId);
        LocalDate fromDate = MomSupport.date(from, "开始日期", LocalDate.now());
        LocalDate toDate = MomSupport.date(to, "结束日期", fromDate.plusDays(30));
        return jdbc.query("""
                SELECT id, tenant_id, work_center_id, calendar_date, available_minutes, status, remark, created_at,
                       updated_at FROM mom_work_center_calendar
                WHERE tenant_id = ? AND work_center_id = ? AND calendar_date BETWEEN ? AND ?
                ORDER BY calendar_date
                """, MomRepository.CALENDAR_MAPPER, tenantId, workCenterId, Date.valueOf(fromDate),
                Date.valueOf(toDate)).stream().map(MomMasterDataService::toCalendarDay).toList();
    }

    /**
     * 保存日历，入参依次为workCenterId 入参、请求体。
     *
     * @param workCenterId workCenterId 入参
     *
     * @param request 请求体
     *
     * @return 日历
     */
    @Transactional
    public CalendarDay upsertCalendarDay(String workCenterId, CalendarDayRequest request) {
        String tenantId = MomSupport.requireTenant();
        requireWorkCenter(tenantId, workCenterId);
        LocalDate day = MomSupport.date(request.calendarDate(), "日历日期", null);
        if (day == null) {
            throw ApiException.badRequest("日历日期不能为空");
        }
        BigDecimal minutes = request.availableMinutes() == null
                ? new BigDecimal("480") : request.availableMinutes();
        if (minutes.signum() < 0) {
            throw ApiException.badRequest("可用工时不能为负数");
        }
        String status = MomSupport.enumValue(request.status(), MomSupport.CALENDAR_STATUSES, "日历状态",
                "WORKING");
        Timestamp now = MomSupport.now();
        int updated = jdbc.update("""
                UPDATE mom_work_center_calendar SET available_minutes = ?, status = ?, remark = ?,
                    updated_at = ? WHERE tenant_id = ? AND work_center_id = ? AND calendar_date = ?
                """, MomSupport.minutes(minutes), status, MomSupport.trimToNull(request.remark()), now,
                tenantId, workCenterId, Date.valueOf(day));
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO mom_work_center_calendar (id, tenant_id, work_center_id, calendar_date,
                        available_minutes, status, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, MomSupport.id("cal"), tenantId, workCenterId, Date.valueOf(day),
                    MomSupport.minutes(minutes), status, MomSupport.trimToNull(request.remark()), now,
                    now);
        }
        audit(tenantId, "MOM_CALENDAR_UPSERT", workCenterId, "维护工作日历 " + day);
        return jdbc.query("""
                SELECT id, tenant_id, work_center_id, calendar_date, available_minutes, status, remark, created_at,
                       updated_at FROM mom_work_center_calendar
                WHERE tenant_id = ? AND work_center_id = ? AND calendar_date = ?
                """, MomRepository.CALENDAR_MAPPER, tenantId, workCenterId, Date.valueOf(day)).stream()
                .findFirst().map(MomMasterDataService::toCalendarDay)
                .orElseThrow(() -> ApiException.notFound("工作日历写入失败"));
    }

    // ---------------------------------------------------------------- 库存/在途快照

    /**
     * 处理库存，入参依次为plantId 入参、materialId 入参。
     *
     * @param plantId plantId 入参
     *
     * @param materialId materialId 入参
     *
     * @return 库存
     */
    public List<Inventory> inventory(String plantId, String materialId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, material_id, material_code, plant_id, "
                + "warehouse_id, on_hand_qty, in_transit_qty, safety_stock, "
                + "updated_at FROM mom_inventory WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        if (materialId != null && !materialId.isBlank()) {
            sql.append(" AND material_id = ?");
            args.add(materialId.trim());
        }
        sql.append(" ORDER BY material_code, plant_id");
        return jdbc.query(sql.toString(), MomRepository.INVENTORY_MAPPER, args.toArray()).stream()
                .map(MomMasterDataService::toInventory)
                .toList();
    }

    /**
     * 覆盖式写入某物料在某工厂的库存快照（库存与在途数量按仓库汇总后传入）。
     */
    @Transactional
    public void upsertInventory(String tenantId, String materialId, String materialCode,
                                String plantId, String warehouseId, BigDecimal onHand,
                                BigDecimal inTransit, BigDecimal safetyStock) {
        String resolvedWarehouse = MomSupport.trimToNull(warehouseId);
        List<String> existing = jdbc.query(
                "SELECT id FROM mom_inventory WHERE tenant_id = ? AND material_id = ? AND plant_id = ?"
                        + " AND ((warehouse_id IS NULL AND ? IS NULL) OR warehouse_id = ?)",
                (rs, i) -> rs.getString("id"), tenantId, materialId, plantId, resolvedWarehouse,
                resolvedWarehouse);
        Timestamp now = MomSupport.now();
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO mom_inventory (id, tenant_id, material_id, material_code, plant_id,
                        warehouse_id, on_hand_qty, in_transit_qty, safety_stock, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, MomSupport.id("inv"), tenantId, materialId, materialCode, plantId,
                    resolvedWarehouse, MomSupport.qty(onHand), MomSupport.qty(inTransit),
                    MomSupport.qty(safetyStock), now);
        } else {
            jdbc.update("""
                    UPDATE mom_inventory SET on_hand_qty = ?, in_transit_qty = ?, safety_stock = ?,
                        updated_at = ? WHERE id = ?
                    """, MomSupport.qty(onHand), MomSupport.qty(inTransit), MomSupport.qty(safetyStock),
                    now, existing.get(0));
        }
    }

    InventoryRow inventoryOf(String tenantId, String materialId, String plantId) {
        List<InventoryRow> rows = jdbc.query(
                "SELECT id, tenant_id, material_id, material_code, plant_id, warehouse_id, on_hand_qty, "
                        + "in_transit_qty, safety_stock, "
                        + "updated_at FROM mom_inventory WHERE tenant_id = ? AND material_id = ? AND plant_id = ?"
                        + " ORDER BY warehouse_id NULLS FIRST",
                MomRepository.INVENTORY_MAPPER, tenantId, materialId, plantId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    List<InventoryRow> inventoryRows(String tenantId, String plantId) {
        return jdbc.query("SELECT id, tenant_id, material_id, material_code, plant_id, warehouse_id, on_hand_qty, "
                + "in_transit_qty, safety_stock, updated_at FROM mom_inventory WHERE tenant_id = ? AND plant_id = ?",
                MomRepository.INVENTORY_MAPPER, tenantId, plantId);
    }

    // ---------------------------------------------------------------- 映射

    static Material toMaterial(MaterialRow row) {
        return new Material(row.id(), row.code(), row.name(), row.spec(), row.unit(), row.category(),
                MomSupport.materialCategoryLabel(row.category()),
                row.materialType(), MomSupport.materialTypeLabel(row.materialType()),
                row.sourceType(), row.scmMaterialId(), row.planningStrategy(), row.leadDays(),
                row.safetyStock(), row.status(), MomSupport.statusLabel(row.status()),
                MomSupport.iso(row.createdAt()));
    }

    static Plant toPlant(PlantRow row) {
        return new Plant(row.id(), row.code(), row.name(), row.address(), row.manager(), row.status(),
                MomSupport.iso(row.createdAt()));
    }

    static Workshop toWorkshop(WorkshopRow row) {
        return new Workshop(row.id(), row.plantId(), row.plantCode(), row.code(), row.name(),
                row.manager(), row.status(), MomSupport.iso(row.createdAt()));
    }

    static WorkCenter toWorkCenter(WorkCenterRow row) {
        return new WorkCenter(row.id(), row.plantId(), row.workshopId(), row.workshopCode(),
                row.code(), row.name(), row.capacityMinutesPerDay(), row.efficiency(), row.status(),
                MomSupport.iso(row.createdAt()));
    }

    static CalendarDay toCalendarDay(CalendarRow row) {
        return new CalendarDay(row.id(), row.workCenterId(),
                MomSupport.dateText(row.calendarDate()), row.availableMinutes(), row.status(),
                row.remark());
    }

    static Inventory toInventory(InventoryRow row) {
        return new Inventory(row.id(), row.materialId(), row.materialCode(), row.plantId(),
                row.warehouseId(), row.onHandQty(), row.inTransitQty(), row.safetyStock(),
                MomSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String targetId, String summary) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_master_data",
                targetId, "SUCCESS", summary, null, null, Instant.now()));
    }
}
