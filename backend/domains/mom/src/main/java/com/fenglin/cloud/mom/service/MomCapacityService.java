package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.CalendarRow;
import com.fenglin.cloud.mom.dao.MomRepository.CapacityLoadRow;
import com.fenglin.cloud.mom.dao.MomRepository.OperationRow;
import com.fenglin.cloud.mom.dao.MomRepository.PlannedOrderRow;
import com.fenglin.cloud.mom.dao.MomRepository.RoutingRow;
import com.fenglin.cloud.mom.dao.MomRepository.ScheduleRow;
import com.fenglin.cloud.mom.dao.MomRepository.WorkCenterRow;
import com.fenglin.cloud.mom.dto.MomDtos.CapacityLoad;
import com.fenglin.cloud.mom.dto.MomDtos.CapacityLoadRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Schedule;
import com.fenglin.cloud.mom.dto.MomDtos.ScheduleRequest;
import com.fenglin.cloud.mom.dto.MomDtos.ScheduleResult;

/**
 * MOM-01 产能负荷与简化 APS 排程。
 *
 * <p>日历口径：工作中心按「工作日历行」取当日可用工时；无日历行时按周一至周五取工作中心
 * 标准日产能、周末 0 分钟。排程为有限产能正排：按优先级规则排序订单，逐工序占用工作中心
 * 当日剩余产能，工序之间按结束时间衔接，产能不足则顺延到下一个工作日。</p>
 */
@Service
public class MomCapacityService {

    private static final LocalTime SHIFT_START = LocalTime.of(8, 0);
    private static final int DEFAULT_HORIZON_DAYS = 30;

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final MomMrpService mrpService;
    private final MomRoutingService routingService;
    private final AuditClient auditClient;

    public MomCapacityService(JdbcTemplate jdbc, MomSequence sequence,
                              MomMasterDataService masterData, MomMrpService mrpService,
                              MomRoutingService routingService, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.mrpService = mrpService;
        this.routingService = routingService;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 产能负荷

    /**
     * 处理相关数据，入参依次为runId 入参、plantId 入参。
     *
     * @param runId runId 入参
     *
     * @param plantId plantId 入参
     *
     * @return 相关数据
     */
    public List<CapacityLoad> loads(String runId, String plantId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, plant_id, work_center_id, work_center_code, "
                + "work_center_name, load_date, required_minutes, available_minutes, load_rate, source_type, "
                + "source_ref, created_at FROM mom_capacity_load WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (runId != null && !runId.isBlank()) {
            sql.append(" AND source_ref = ?");
            args.add(runId.trim());
        }
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        sql.append(" ORDER BY load_date, work_center_code");
        return jdbc.query(sql.toString(), MomRepository.CAPACITY_LOAD_MAPPER, args.toArray()).stream()
                .map(MomCapacityService::toLoad)
                .toList();
    }

    /**
     * 按 MRP 计划订单（自制件）计算工作中心日负荷：有限产能正排，负荷率 = 占用 ÷ 可用。
     */
    @Transactional
    public List<CapacityLoad> computeLoads(CapacityLoadRequest request) {
        String tenantId = MomSupport.requireTenant();
        var run = mrpService.requireRun(tenantId, MomSupport.requireText(request.runId(), "MRP 运行"));
        List<PlannedOrderRow> orders = mrpService.plannedOrderRows(tenantId, run.id()).stream()
                .filter(order -> "MAKE".equals(order.orderType()))
                .filter(order -> "PLANNED".equals(order.status()))
                .sorted(Comparator.comparing(PlannedOrderRow::dueDate)
                        .thenComparing(PlannedOrderRow::orderNo))
                .toList();
        jdbc.update("DELETE FROM mom_capacity_load WHERE tenant_id = ? AND source_type = 'MRP'"
                + " AND source_ref = ?", tenantId, run.id());
        if (orders.isEmpty()) {
            return List.of();
        }
        LocalDate horizonEnd = orders.stream().map(PlannedOrderRow::dueDate)
                .max(Comparator.naturalOrder()).orElse(LocalDate.now()).plusDays(DEFAULT_HORIZON_DAYS);

        Map<String, BigDecimal> used = new HashMap<>();
        Map<String, BigDecimal> requiredByCenterDate = new LinkedHashMap<>();
        Map<String, WorkCenterRow> centerByKey = new LinkedHashMap<>();
        Map<String, LocalDate> dateByKey = new LinkedHashMap<>();
        Map<String, BigDecimal> availableByKey = new LinkedHashMap<>();

        for (PlannedOrderRow order : orders) {
            RoutingRow routing = routingService.effectiveRouting(tenantId, order.materialId(),
                    order.startDate()).orElse(null);
            if (routing == null) {
                continue;
            }
            LocalDateTime cursor = order.startDate().atTime(SHIFT_START);
            for (OperationRow operation : routingService.operationsOf(tenantId, routing.id())) {
                WorkCenterRow center = masterData.requireWorkCenter(tenantId,
                        operation.workCenterId());
                BigDecimal required = MomRoutingService.requiredMinutes(operation, order.quantity());
                List<Slot> slots = allocate(center, required, cursor, used, horizonEnd);
                for (Slot slot : slots) {
                    String key = center.id() + "|" + slot.date();
                    requiredByCenterDate.merge(key, slot.minutes(), BigDecimal::add);
                    centerByKey.put(key, center);
                    dateByKey.put(key, slot.date());
                    availableByKey.put(key, slot.availableMinutes());
                }
                cursor = slots.get(slots.size() - 1).end();
            }
        }

        Timestamp now = MomSupport.now();
        List<CapacityLoad> result = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : requiredByCenterDate.entrySet()) {
            WorkCenterRow center = centerByKey.get(entry.getKey());
            LocalDate date = dateByKey.get(entry.getKey());
            BigDecimal available = availableByKey.get(entry.getKey());
            BigDecimal required = entry.getValue().setScale(2, RoundingMode.HALF_UP);
            BigDecimal rate = available.signum() == 0 ? new BigDecimal("100.00")
                    : required.multiply(new BigDecimal("100"))
                            .divide(available, 2, RoundingMode.HALF_UP);
            String id = MomSupport.id("load");
            jdbc.update("""
                    INSERT INTO mom_capacity_load (id, tenant_id, plant_id, work_center_id,
                        work_center_code, work_center_name, load_date, required_minutes,
                        available_minutes, load_rate, source_type, source_ref, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'MRP', ?, ?)
                    """, id, tenantId, center.plantId(), center.id(), center.code(), center.name(),
                    Date.valueOf(date), required, available, rate, run.id(), now);
            result.add(new CapacityLoad(id, center.plantId(), center.id(), center.code(),
                    center.name(), MomSupport.dateText(date), required, available, rate, "MRP",
                    run.id()));
        }
        audit(tenantId, "MOM_CAPACITY_LOAD", run.id(), "计算产能负荷 " + run.runNo());
        return result;
    }

    // ---------------------------------------------------------------- APS 排程

    /**
     * 处理相关数据，入参依次为runId 入参、排班。
     *
     * @param runId runId 入参
     *
     * @param scheduleNo 排班
     *
     * @return 相关数据
     */
    public List<Schedule> schedules(String runId, String scheduleNo) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, schedule_no, plant_id, order_id, order_no, "
                + "material_id, material_code, material_name, operation_seq, operation_code, operation_name, "
                + "work_center_id, work_center_code, work_center_name, planned_start, planned_end, required_minutes, "
                + "priority, status, created_at FROM mom_schedule WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (runId != null && !runId.isBlank()) {
            sql.append(" AND order_id IN (SELECT id FROM mom_planned_order WHERE tenant_id = ?"
                    + " AND run_id = ?)");
            args.add(tenantId);
            args.add(runId.trim());
        }
        if (scheduleNo != null && !scheduleNo.isBlank()) {
            sql.append(" AND schedule_no = ?");
            args.add(scheduleNo.trim());
        }
        sql.append(" ORDER BY schedule_no DESC, order_no, operation_seq");
        return jdbc.query(sql.toString(), MomRepository.SCHEDULE_MAPPER, args.toArray()).stream()
                .map(MomCapacityService::toSchedule)
                .toList();
    }

    /**
     * 简化 APS：按优先级规则对计划订单排序，逐工序有限产能正排，输出工序级排程结果。
     */
    @Transactional
    public ScheduleResult schedule(ScheduleRequest request) {
        String tenantId = MomSupport.requireTenant();
        var run = mrpService.requireRun(tenantId, MomSupport.requireText(request.runId(), "MRP 运行"));
        String rule = MomSupport.enumValue(request.priorityRule(), MomSupport.PRIORITY_RULES,
                "优先级规则", "DUE_DATE");
        LocalDate startDate = MomSupport.date(request.startDate(), "排程开始日期", LocalDate.now());
        int horizonDays = MomSupport.intValue(request.horizonDays(), DEFAULT_HORIZON_DAYS,
                "排程展望天数", 1, 180);
        LocalDate horizonEnd = startDate.plusDays(horizonDays);

        List<PlannedOrderRow> orders = mrpService.plannedOrderRows(tenantId, run.id()).stream()
                .filter(order -> "MAKE".equals(order.orderType()))
                .filter(order -> "PLANNED".equals(order.status()))
                .sorted(orderComparator(rule))
                .toList();
        if (orders.isEmpty()) {
            throw ApiException.badRequest("该 MRP 运行没有可排程的自制计划订单");
        }

        Map<String, BigDecimal> used = new HashMap<>();
        String scheduleNo = sequence.next(tenantId, "APS");
        Timestamp now = MomSupport.now();
        List<Schedule> items = new ArrayList<>();
        int sequenceNo = 0;
        for (PlannedOrderRow order : orders) {
            sequenceNo++;
            RoutingRow routing = routingService.effectiveRouting(tenantId, order.materialId(),
                    startDate).orElseThrow(() -> ApiException.badRequest(
                            "物料 " + order.materialCode() + " 缺少已发布工艺路线，无法排程"));
            LocalDateTime cursor = startDate.atTime(SHIFT_START);
            for (OperationRow operation : routingService.operationsOf(tenantId, routing.id())) {
                WorkCenterRow center = masterData.requireWorkCenter(tenantId,
                        operation.workCenterId());
                BigDecimal required = MomRoutingService.requiredMinutes(operation, order.quantity());
                List<Slot> slots = allocate(center, required, cursor, used, horizonEnd);
                LocalDateTime plannedStart = slots.get(0).start();
                LocalDateTime plannedEnd = slots.get(slots.size() - 1).end();
                String id = MomSupport.id("sch");
                jdbc.update("""
                        INSERT INTO mom_schedule (id, tenant_id, schedule_no, plant_id, order_id,
                            order_no, material_id, material_code, material_name, operation_seq,
                            operation_code, operation_name, work_center_id, work_center_code,
                            work_center_name, planned_start, planned_end, required_minutes, priority,
                            status, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PLANNED', ?)
                        """, id, tenantId, scheduleNo, run.plantId(), order.id(), order.orderNo(),
                        order.materialId(), order.materialCode(), order.materialName(),
                        operation.seqNo(), operation.operationCode(), operation.name(), center.id(),
                        center.code(), center.name(), Timestamp.valueOf(plannedStart),
                        Timestamp.valueOf(plannedEnd), required, sequenceNo, now);
                items.add(new Schedule(id, scheduleNo, run.plantId(), order.id(), order.orderNo(),
                        order.materialId(), order.materialCode(), order.materialName(),
                        operation.seqNo(), operation.operationCode(), operation.name(), center.id(),
                        center.code(), center.name(), MomSupport.iso(Timestamp.valueOf(plannedStart)),
                        MomSupport.iso(Timestamp.valueOf(plannedEnd)), required, sequenceNo,
                        "PLANNED"));
                cursor = plannedEnd;
            }
        }
        audit(tenantId, "MOM_APS_SCHEDULE", scheduleNo, "APS 排程 " + scheduleNo
                + "，工序 " + items.size());
        return new ScheduleResult(scheduleNo, rule, orders.size(), items.size(), items);
    }

    private Comparator<PlannedOrderRow> orderComparator(String rule) {
        Comparator<PlannedOrderRow> byDue = Comparator.comparing(PlannedOrderRow::dueDate)
                .thenComparing(PlannedOrderRow::orderNo);
        return switch (rule) {
            case "PRIORITY" -> Comparator.comparing(PlannedOrderRow::dueDate)
                    .thenComparing(PlannedOrderRow::orderNo);
            case "FIFO" -> Comparator.comparing(PlannedOrderRow::orderNo);
            default -> byDue;
        };
    }

    /**
     * 有限产能分配：从最早开始时间起逐日占用工作中心可用工时。
     */
    private List<Slot> allocate(WorkCenterRow center, BigDecimal required, LocalDateTime earliest,
                                Map<String, BigDecimal> used, LocalDate horizonEnd) {
        BigDecimal remaining = required.setScale(2, RoundingMode.HALF_UP);
        LocalDate firstDate = earliest.toLocalDate();
        LocalDate date = firstDate;
        long minOffset = earliest.toLocalTime().isAfter(SHIFT_START)
                ? Duration.between(SHIFT_START, earliest.toLocalTime()).toMinutes() : 0;
        List<Slot> slots = new ArrayList<>();
        while (remaining.signum() > 0) {
            if (date.isAfter(horizonEnd)) {
                throw MomSupport.conflict("工作中心 " + center.code() + " 产能不足，排程超出展望期");
            }
            BigDecimal available = availability(center, date);
            String key = center.id() + "|" + date;
            BigDecimal usedMinutes = used.getOrDefault(key, BigDecimal.ZERO);
            if (date.equals(firstDate) && BigDecimal.valueOf(minOffset)
                    .compareTo(usedMinutes) > 0) {
                usedMinutes = BigDecimal.valueOf(minOffset);
            }
            BigDecimal free = available.subtract(usedMinutes);
            if (free.signum() > 0) {
                BigDecimal take = remaining.min(free);
                LocalDateTime start = date.atTime(SHIFT_START).plusMinutes(usedMinutes.longValue());
                LocalDateTime end = start.plusMinutes(take.longValue());
                slots.add(new Slot(date, take, start, end, available));
                used.put(key, usedMinutes.add(take));
                remaining = remaining.subtract(take);
            }
            date = date.plusDays(1);
        }
        if (slots.isEmpty()) {
            throw MomSupport.conflict("工作中心 " + center.code() + " 无可用产能");
        }
        return slots;
    }

    /**
     * 当日可用工时：日历优先，缺省按周一至周五标准日产能、周末休息。
     */
    private BigDecimal availability(WorkCenterRow center, LocalDate date) {
        String tenantId = MomSupport.requireTenant();
        List<CalendarRow> rows = jdbc.query("SELECT id, tenant_id, work_center_id, calendar_date, available_minutes, "
                + "status, remark, created_at, updated_at FROM mom_work_center_calendar"
                + " WHERE tenant_id = ? AND work_center_id = ? AND calendar_date = ?",
                MomRepository.CALENDAR_MAPPER, tenantId, center.id(), Date.valueOf(date));
        if (!rows.isEmpty()) {
            CalendarRow row = rows.get(0);
            return "HOLIDAY".equals(row.status()) ? BigDecimal.ZERO : row.availableMinutes();
        }
        var weekday = date.getDayOfWeek();
        if (weekday == DayOfWeek.SATURDAY || weekday == DayOfWeek.SUNDAY) {
            return BigDecimal.ZERO;
        }
        return center.capacityMinutesPerDay().multiply(center.efficiency())
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }

    static CapacityLoad toLoad(CapacityLoadRow row) {
        return new CapacityLoad(row.id(), row.plantId(), row.workCenterId(), row.workCenterCode(),
                row.workCenterName(), MomSupport.dateText(row.loadDate()), row.requiredMinutes(),
                row.availableMinutes(), row.loadRate(), row.sourceType(), row.sourceRef());
    }

    static Schedule toSchedule(ScheduleRow row) {
        return new Schedule(row.id(), row.scheduleNo(), row.plantId(), row.orderId(), row.orderNo(),
                row.materialId(), row.materialCode(), row.materialName(), row.operationSeq(),
                row.operationCode(), row.operationName(), row.workCenterId(), row.workCenterCode(),
                row.workCenterName(), MomSupport.iso(row.plannedStart()),
                MomSupport.iso(row.plannedEnd()), row.requiredMinutes(), row.priority(), row.status());
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_capacity", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }

    private record Slot(LocalDate date, BigDecimal minutes, LocalDateTime start, LocalDateTime end,
                        BigDecimal availableMinutes) {
    }
}
