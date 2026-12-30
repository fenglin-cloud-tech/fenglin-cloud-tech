package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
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
import com.fenglin.cloud.eam.dao.EamFacilityRepository;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.EnergyAllocationRow;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.EnergyMeterRow;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.EnergyReadingRow;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyAllocation;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyAllocationRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyAllocationResult;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyMeter;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyMeterRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyReading;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyReadingRequest;

/**
 * 能耗抄表与分摊：表计台账、按期抄表（自动取上次读数计算用量）、
 * 按楼层面积或在岗人数分摊到楼层。
 *
 * <p>同一表计同一期间只允许一条抄表记录，重复抄表返回 409；
 * 同一期间已分摊后再次分摊返回 409，保证分摊结果可追溯、不重复入账。</p>
 */
@Service
public class EamEnergyService {

    private static final Set<String> METER_TYPES = Set.of("ELECTRICITY", "WATER", "GAS");
    private static final Set<String> METER_STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final Set<String> BASES = Set.of("AREA", "HEADCOUNT");

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public EamEnergyService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 表计

    /**
     * 处理相关数据，入参依次为检索关键字、meterType 入参、buildingId 入参。
     *
     * @param keyword 检索关键字
     *
     * @param meterType meterType 入参
     *
     * @param buildingId buildingId 入参
     *
     * @return 相关数据
     */
    public List<EnergyMeter> meters(String keyword, String meterType, String buildingId) {
        String tenantId = EamSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT m.id, m.meter_no, m.name, m.meter_type, m.building_id,
                       b.name AS building_name, m.floor_id, m.unit, m.unit_price, m.status,
                       m.remark, m.created_at, m.updated_at
                FROM eam_energy_meter m
                JOIN eam_building b ON b.id = m.building_id AND b.tenant_id = m.tenant_id
                WHERE m.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(m.meter_no) LIKE ? OR LOWER(m.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (meterType != null && !meterType.isBlank()) {
            sql.append(" AND m.meter_type = ?");
            args.add(EamSupport.enumValue(meterType, METER_TYPES, "表计类型", null));
        }
        if (buildingId != null && !buildingId.isBlank()) {
            sql.append(" AND m.building_id = ?");
            args.add(buildingId.trim());
        }
        sql.append(" ORDER BY m.meter_no");
        return jdbc.query(sql.toString(), EamFacilityRepository.ENERGY_METER_MAPPER, args.toArray())
                .stream().map(this::toMeter).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EnergyMeter createMeter(EnergyMeterRequest request) {
        String tenantId = EamSupport.requireTenant();
        String buildingId = EamSupport.requireText(request.buildingId(), "所属楼宇");
        Integer buildingCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM eam_building WHERE tenant_id = ? AND id = ?",
                Integer.class, tenantId, buildingId);
        if (buildingCount == null || buildingCount == 0) {
            throw ApiException.badRequest("楼宇不存在或不属于当前租户");
        }
        String meterNo = EamSupport.requireText(request.meterNo(), "表计编号");
        String name = EamSupport.requireText(request.name(), "表计名称");
        String meterType = EamSupport.enumValue(request.meterType(), METER_TYPES, "表计类型",
                "ELECTRICITY");
        BigDecimal unitPrice = EamFacilitySupport.decimal(request.unitPrice(), 4);
        if (unitPrice.signum() < 0) {
            throw ApiException.badRequest("单价不能为负数");
        }
        String unit = EamSupport.requireText(request.unit(), "计量单位");
        String id = EamSupport.id("mtr");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO eam_energy_meter (id, tenant_id, meter_no, name, meter_type,
                        building_id, floor_id, unit, unit_price, status, remark, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, meterNo, name, meterType, buildingId,
                    EamSupport.trimToNull(request.floorId()), unit, unitPrice,
                    EamSupport.enumValue(request.status(), METER_STATUSES, "状态", "ACTIVE"),
                    EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("表计编号已存在：" + meterNo);
        }
        audit(tenantId, "EAM_FACILITY_ENERGY_METER_CREATE", id, "新增能耗表计 " + meterNo);
        return requireMeterView(tenantId, id);
    }

    // ---------------------------------------------------------------- 抄表

    /**
     * 处理相关数据，入参依次为meterId 入参、期间。
     *
     * @param meterId meterId 入参
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public List<EnergyReading> readings(String meterId, String period) {
        String tenantId = EamSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT id, meter_id, meter_no, period_no, reading_date, previous_reading,
                       current_reading, usage_amount, unit, reader, remark, created_at
                FROM eam_energy_reading WHERE tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (meterId != null && !meterId.isBlank()) {
            sql.append(" AND meter_id = ?");
            args.add(meterId.trim());
        }
        if (period != null && !period.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(EamFacilitySupport.period(period, "能耗期间").toString());
        }
        sql.append(" ORDER BY period_no DESC, meter_no");
        return jdbc.query(sql.toString(), EamFacilityRepository.ENERGY_READING_MAPPER, args.toArray())
                .stream().map(this::toReading).toList();
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EnergyReading read(EnergyReadingRequest request) {
        String tenantId = EamSupport.requireTenant();
        String meterId = EamSupport.requireText(request.meterId(), "表计");
        EnergyMeterRow meter = requireMeter(tenantId, meterId);
        if (!"ACTIVE".equals(meter.status())) {
            throw EamSupport.conflict("表计 " + meter.meterNo() + " 已停用，不可抄表");
        }
        YearMonth month = EamFacilitySupport.period(request.period(), "能耗期间");
        if (request.currentReading() == null) {
            throw ApiException.badRequest("本次读数不能为空");
        }
        BigDecimal current = EamFacilitySupport.decimal(request.currentReading(), 2);
        if (current.signum() < 0) {
            throw ApiException.badRequest("本次读数不能为负数");
        }
        List<BigDecimal> previousList = jdbc.query("""
                        SELECT current_reading FROM eam_energy_reading
                        WHERE tenant_id = ? AND meter_id = ?
                        ORDER BY reading_date DESC, created_at DESC LIMIT 1
                        """, (rs, index) -> rs.getBigDecimal("current_reading"), tenantId, meterId);
        BigDecimal previous = previousList.isEmpty() ? EamSupport.ZERO
                : EamFacilitySupport.decimal(previousList.get(0), 2);
        if (current.compareTo(previous) < 0) {
            throw ApiException.badRequest("本次读数不能小于上次读数 " + previous);
        }
        BigDecimal usage = current.subtract(previous).setScale(2, RoundingMode.HALF_UP);
        LocalDate readingDate = EamFacilitySupport.dateOrNull(request.readingDate(), "抄表日期");
        if (readingDate == null) {
            readingDate = LocalDate.now();
        }
        String id = EamSupport.id("read");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO eam_energy_reading (id, tenant_id, meter_id, meter_no, period_no,
                        reading_date, previous_reading, current_reading, usage_amount, unit, reader,
                        remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, meterId, meter.meterNo(), month.toString(), readingDate,
                    previous, current, usage, meter.unit(),
                    EamFacilitySupport.optionalText(request.reader(), 64, "抄表人"),
                    EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("表计 " + meter.meterNo() + " 在 " + month + " 已抄表");
        }
        audit(tenantId, "EAM_FACILITY_ENERGY_READING", id,
                "抄表 " + meter.meterNo() + " " + month + " 用量=" + usage + meter.unit());
        return readings(meterId, month.toString()).stream()
                .filter(reading -> reading.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("抄表记录写入失败，请重试"));
    }

    // ---------------------------------------------------------------- 分摊

    /** 期间能耗金额：已分摊取分摊合计，未分摊按抄表用量 × 单价估算。 */
    public BigDecimal energyAmount(String tenantId, String periodNo) {
        BigDecimal allocated = jdbc.queryForObject("""
                SELECT COALESCE(SUM(allocated_amount), 0) FROM eam_energy_allocation
                WHERE tenant_id = ? AND period_no = ?
                """, BigDecimal.class, tenantId, periodNo);
        if (allocated != null && allocated.signum() > 0) {
            return EamFacilitySupport.decimal(allocated, 2);
        }
        BigDecimal estimated = jdbc.queryForObject("""
                SELECT COALESCE(SUM(r.usage_amount * m.unit_price), 0)
                FROM eam_energy_reading r
                JOIN eam_energy_meter m ON m.id = r.meter_id AND m.tenant_id = r.tenant_id
                WHERE r.tenant_id = ? AND r.period_no = ?
                """, BigDecimal.class, tenantId, periodNo);
        return EamFacilitySupport.decimal(estimated, 2);
    }

    /**
     * 处理相关数据，入参依次为期间。
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public List<EnergyAllocation> allocations(String period) {
        String tenantId = EamSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT id, period_no, building_id, building_name, floor_id, floor_name,
                       meter_type, basis, share_ratio, usage_amount, allocated_amount
                FROM eam_energy_allocation WHERE tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (period != null && !period.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(EamFacilitySupport.period(period, "能耗期间").toString());
        }
        sql.append(" ORDER BY period_no DESC, building_name, floor_name, meter_type");
        return jdbc.query(sql.toString(), EamFacilityRepository.ENERGY_ALLOCATION_MAPPER,
                args.toArray()).stream().map(this::toAllocation).toList();
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EnergyAllocationResult allocate(EnergyAllocationRequest request) {
        String tenantId = EamSupport.requireTenant();
        YearMonth month = EamFacilitySupport.period(request == null ? null : request.period(), "能耗期间");
        String basis = EamSupport.enumValue(request.basis(), BASES, "分摊依据", "AREA");
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_energy_allocation
                WHERE tenant_id = ? AND period_no = ?
                """, Integer.class, tenantId, month.toString());
        if (existing != null && existing > 0) {
            throw EamSupport.conflict("期间 " + month + " 已完成能耗分摊，如需重算请先作废原分摊");
        }
        List<Map<String, Object>> totals = jdbc.queryForList("""
                SELECT m.building_id, b.name AS building_name, m.meter_type,
                       COALESCE(SUM(r.usage_amount), 0) AS usage_amount,
                       COALESCE(SUM(r.usage_amount * m.unit_price), 0) AS amount
                FROM eam_energy_reading r
                JOIN eam_energy_meter m ON m.id = r.meter_id AND m.tenant_id = r.tenant_id
                JOIN eam_building b ON b.id = m.building_id AND b.tenant_id = m.tenant_id
                WHERE r.tenant_id = ? AND r.period_no = ?
                GROUP BY m.building_id, b.name, m.meter_type
                ORDER BY b.name, m.meter_type
                """, tenantId, month.toString());
        if (totals.isEmpty()) {
            throw ApiException.unprocessable("期间 " + month + " 没有可分摊的抄表数据");
        }
        Timestamp now = Timestamp.from(Instant.now());
        BigDecimal totalAmount = EamSupport.ZERO;
        int rowCount = 0;
        for (Map<String, Object> total : totals) {
            String buildingId = String.valueOf(total.get("building_id"));
            String buildingName = String.valueOf(total.get("building_name"));
            String meterType = String.valueOf(total.get("meter_type"));
            BigDecimal usage = EamFacilitySupport.decimal(
                    (BigDecimal) total.get("usage_amount"), 2);
            BigDecimal amount = EamFacilitySupport.decimal((BigDecimal) total.get("amount"), 2);
            List<Map<String, Object>> floors = jdbc.queryForList("""
                    SELECT f.id, f.name,
                           COALESCE(f.area_sqm, 0) AS area_sqm,
                           (SELECT COUNT(*) FROM eam_workstation w
                             WHERE w.tenant_id = f.tenant_id AND w.floor_id = f.id) AS seat_count
                    FROM eam_floor f
                    WHERE f.tenant_id = ? AND f.building_id = ?
                    ORDER BY f.floor_no
                    """, tenantId, buildingId);
            if (floors.isEmpty()) {
                jdbc.update("""
                        INSERT INTO eam_energy_allocation (id, tenant_id, period_no, building_id,
                            building_name, floor_id, floor_name, meter_type, basis, share_ratio,
                            usage_amount, allocated_amount, created_at)
                        VALUES (?, ?, ?, ?, ?, NULL, NULL, ?, ?, ?, ?, ?, ?)
                        """, EamSupport.id("alloc"), tenantId, month.toString(), buildingId,
                        buildingName, meterType, basis, BigDecimal.ONE.setScale(6), usage, amount,
                        now);
                totalAmount = totalAmount.add(amount);
                rowCount++;
                continue;
            }
            List<BigDecimal> weights = new ArrayList<>();
            BigDecimal totalWeight = EamSupport.ZERO;
            for (Map<String, Object> floor : floors) {
                BigDecimal weight = "HEADCOUNT".equals(basis)
                        ? BigDecimal.valueOf(((Number) floor.get("seat_count")).longValue())
                        : (BigDecimal) floor.get("area_sqm");
                weights.add(weight);
                totalWeight = totalWeight.add(weight);
            }
            for (int index = 0; index < floors.size(); index++) {
                Map<String, Object> floor = floors.get(index);
                BigDecimal share = totalWeight.signum() == 0
                        ? BigDecimal.ONE.divide(BigDecimal.valueOf(floors.size()), 6,
                        RoundingMode.HALF_UP)
                        : weights.get(index).divide(totalWeight, 6, RoundingMode.HALF_UP);
                BigDecimal allocatedUsage = usage.multiply(share).setScale(2, RoundingMode.HALF_UP);
                BigDecimal allocatedAmount = amount.multiply(share).setScale(2,
                        RoundingMode.HALF_UP);
                jdbc.update("""
                        INSERT INTO eam_energy_allocation (id, tenant_id, period_no, building_id,
                            building_name, floor_id, floor_name, meter_type, basis, share_ratio,
                            usage_amount, allocated_amount, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, EamSupport.id("alloc"), tenantId, month.toString(), buildingId,
                        buildingName, String.valueOf(floor.get("id")),
                        String.valueOf(floor.get("name")), meterType, basis, share,
                        allocatedUsage, allocatedAmount, now);
                totalAmount = totalAmount.add(allocatedAmount);
                rowCount++;
            }
        }
        audit(tenantId, "EAM_FACILITY_ENERGY_ALLOCATION", month.toString(),
                "能耗分摊 " + month + "，依据=" + basis + "，明细 " + rowCount + " 行，金额="
                        + totalAmount);
        return new EnergyAllocationResult(month.toString(), basis,
                EamFacilitySupport.allocationBasisLabel(basis),
                EamFacilitySupport.decimal(totalAmount, 2), allocations(month.toString()));
    }

    // ---------------------------------------------------------------- 内部

    private EnergyMeter requireMeterView(String tenantId, String meterId) {
        return toMeter(requireMeter(tenantId, meterId));
    }

    private EnergyMeterRow requireMeter(String tenantId, String meterId) {
        return jdbc.query("""
                        SELECT m.id, m.meter_no, m.name, m.meter_type, m.building_id,
                               b.name AS building_name, m.floor_id, m.unit, m.unit_price, m.status,
                               m.remark, m.created_at, m.updated_at
                        FROM eam_energy_meter m
                        JOIN eam_building b ON b.id = m.building_id AND b.tenant_id = m.tenant_id
                        WHERE m.tenant_id = ? AND m.id = ?
                        """, EamFacilityRepository.ENERGY_METER_MAPPER, tenantId, meterId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("表计不存在或不属于当前租户：" + meterId));
    }

    private EnergyMeter toMeter(EnergyMeterRow row) {
        return new EnergyMeter(row.id(), row.meterNo(), row.name(), row.meterType(),
                EamFacilitySupport.energyTypeLabel(row.meterType()), row.buildingId(),
                row.buildingName(), row.floorId(), row.unit(),
                EamFacilitySupport.decimal(row.unitPrice(), 4), row.status(), row.remark(),
                EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    private EnergyReading toReading(EnergyReadingRow row) {
        return new EnergyReading(row.id(), row.meterId(), row.meterNo(), row.periodNo(),
                EamFacilitySupport.dateText(row.readingDate()),
                EamFacilitySupport.decimal(row.previousReading(), 2),
                EamFacilitySupport.decimal(row.currentReading(), 2),
                EamFacilitySupport.decimal(row.usageAmount(), 2), row.unit(), row.reader(),
                row.remark(), EamSupport.iso(row.createdAt()));
    }

    private EnergyAllocation toAllocation(EnergyAllocationRow row) {
        return new EnergyAllocation(row.id(), row.periodNo(), row.buildingId(),
                row.buildingName(), row.floorId(), row.floorName(), row.meterType(),
                EamFacilitySupport.energyTypeLabel(row.meterType()), row.basis(),
                EamFacilitySupport.allocationBasisLabel(row.basis()),
                EamFacilitySupport.decimal(row.shareRatio(), 6),
                EamFacilitySupport.decimal(row.usageAmount(), 2),
                EamFacilitySupport.decimal(row.allocatedAmount(), 2));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "eam_facility",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
