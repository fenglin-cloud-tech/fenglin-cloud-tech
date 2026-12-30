package com.fenglin.cloud.eam.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eam.dao.EamFacilityRepository;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.AccessRecordRow;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.AccessRuleRow;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.VisitorRow;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRecord;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRecordPage;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRule;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRuleRequest;
import com.fenglin.cloud.eam.service.EamAccessDeviceAdapter.DeviceCheck;

/**
 * 门禁权限与通行记录：按主体（员工/部门/访客）授权楼宇、楼层与时段，
 * 通行时经设备适配器（mock）校验设备可用性并落通行记录。
 */
@Service
public class EamAccessService {

    private static final Set<String> SUBJECT_TYPES = Set.of("EMPLOYEE", "DEPARTMENT", "VISITOR");
    private static final Set<String> DIRECTIONS = Set.of("IN", "OUT");
    private static final Set<String> RESULTS = Set.of("ALLOWED", "DENIED");
    private static final Set<String> RULE_STATUSES = Set.of("ACTIVE", "DISABLED");

    private final JdbcTemplate jdbc;
    private final EamAccessDeviceAdapter deviceAdapter;
    private final AuditClient auditClient;

    public EamAccessService(JdbcTemplate jdbc, EamAccessDeviceAdapter deviceAdapter,
                            AuditClient auditClient) {
        this.jdbc = jdbc;
        this.deviceAdapter = deviceAdapter;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 权限规则

    /**
     * 处理相关数据，入参依次为subjectId 入参、buildingId 入参、状态。
     *
     * @param subjectId subjectId 入参
     *
     * @param buildingId buildingId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<AccessRule> rules(String subjectId, String buildingId, String status) {
        String tenantId = EamSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT r.id, r.subject_type, r.subject_id, r.subject_name, r.building_id,
                       b.name AS building_name, r.floor_id, f.name AS floor_name, r.zone_name,
                       r.valid_from, r.valid_to, r.time_start, r.time_end, r.status, r.remark,
                       r.created_at, r.updated_at
                FROM eam_access_rule r
                LEFT JOIN eam_building b ON b.id = r.building_id AND b.tenant_id = r.tenant_id
                LEFT JOIN eam_floor f ON f.id = r.floor_id AND f.tenant_id = r.tenant_id
                WHERE r.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (subjectId != null && !subjectId.isBlank()) {
            sql.append(" AND r.subject_id = ?");
            args.add(subjectId.trim());
        }
        if (buildingId != null && !buildingId.isBlank()) {
            sql.append(" AND r.building_id = ?");
            args.add(buildingId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND r.status = ?");
            args.add(EamSupport.enumValue(status, RULE_STATUSES, "状态", null));
        }
        sql.append(" ORDER BY r.subject_type, r.subject_id, r.created_at");
        return jdbc.query(sql.toString(), EamFacilityRepository.ACCESS_RULE_MAPPER, args.toArray())
                .stream().map(this::toRule).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AccessRule createRule(AccessRuleRequest request) {
        String tenantId = EamSupport.requireTenant();
        String subjectType = EamSupport.enumValue(request.subjectType(), SUBJECT_TYPES, "主体类型",
                "EMPLOYEE");
        String subjectId = EamSupport.requireText(request.subjectId(), "主体编号");
        LocalDate validFrom = EamFacilitySupport.dateOrNull(request.validFrom(), "生效日期");
        LocalDate validTo = EamFacilitySupport.dateOrNull(request.validTo(), "失效日期");
        if (validFrom != null && validTo != null && validTo.isBefore(validFrom)) {
            throw ApiException.badRequest("失效日期不能早于生效日期");
        }
        LocalTime timeStart = EamFacilitySupport.timeOrNull(request.timeStart(), "允许开始时间");
        LocalTime timeEnd = EamFacilitySupport.timeOrNull(request.timeEnd(), "允许结束时间");
        if (timeStart != null && timeEnd != null && !timeStart.isBefore(timeEnd)) {
            throw ApiException.badRequest("允许开始时间必须早于结束时间");
        }
        String id = EamSupport.id("rule");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO eam_access_rule (id, tenant_id, subject_type, subject_id, subject_name,
                    building_id, floor_id, zone_name, valid_from, valid_to, time_start, time_end,
                    status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, subjectType, subjectId,
                EamFacilitySupport.optionalText(request.subjectName(), 128, "主体名称"),
                EamSupport.trimToNull(request.buildingId()),
                EamSupport.trimToNull(request.floorId()),
                EamFacilitySupport.optionalText(request.zoneName(), 64, "区域"),
                validFrom, validTo, timeStart, timeEnd,
                EamSupport.enumValue(request.status(), RULE_STATUSES, "状态", "ACTIVE"),
                EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        audit(tenantId, "EAM_FACILITY_ACCESS_RULE_CREATE", id,
                "新增门禁权限 " + subjectType + ":" + subjectId);
        return rules(subjectId, null, null).stream()
                .filter(rule -> rule.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("门禁权限创建失败，请重试"));
    }

    // ---------------------------------------------------------------- 通行记录

    public AccessRecordPage records(String subjectId, String buildingId, String result,
                                    String page, String size) {
        String tenantId = EamSupport.requireTenant();
        int currentPage = EamSupport.page(page);
        int pageSize = EamSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (subjectId != null && !subjectId.isBlank()) {
            where.append(" AND subject_id = ?");
            args.add(subjectId.trim());
        }
        if (buildingId != null && !buildingId.isBlank()) {
            where.append(" AND building_id = ?");
            args.add(buildingId.trim());
        }
        if (result != null && !result.isBlank()) {
            where.append(" AND result = ?");
            args.add(EamSupport.enumValue(result, RESULTS, "通行结果", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_access_record" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<AccessRecord> items = jdbc.query("""
                        SELECT id, subject_type, subject_id, subject_name, building_id, floor_id,
                               device_id, device_name, pass_direction, result, reason, occurred_at,
                               created_at
                        FROM eam_access_record
                        """ + where + " ORDER BY occurred_at DESC LIMIT ? OFFSET ?",
                EamFacilityRepository.ACCESS_RECORD_MAPPER, pageArgs.toArray()).stream()
                .map(this::toRecord).toList();
        return new AccessRecordPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AccessRecord simulate(AccessRequest request) {
        String tenantId = EamSupport.requireTenant();
        String subjectType = EamSupport.enumValue(request.subjectType(), SUBJECT_TYPES, "主体类型",
                "EMPLOYEE");
        String subjectId = EamSupport.requireText(request.subjectId(), "主体编号");
        String subjectName = request.subjectName() == null || request.subjectName().isBlank()
                ? subjectId : request.subjectName().trim();
        String deviceId = EamSupport.requireText(request.deviceId(), "门禁设备");
        String direction = EamSupport.enumValue(request.direction(), DIRECTIONS, "通行方向", "IN");
        String buildingId = EamSupport.trimToNull(request.buildingId());
        String floorId = EamSupport.trimToNull(request.floorId());

        DeviceCheck device = deviceAdapter.check(deviceId);
        String result;
        String reason = null;
        if (!device.online()) {
            result = "DENIED";
            reason = device.reason();
        } else if (!hasValidRule(tenantId, subjectType, subjectId, buildingId, floorId)) {
            result = "DENIED";
            reason = "无有效门禁权限";
        } else {
            result = "ALLOWED";
        }
        Timestamp now = Timestamp.from(Instant.now());
        String id = EamSupport.id("acc");
        jdbc.update("""
                INSERT INTO eam_access_record (id, tenant_id, subject_type, subject_id,
                    subject_name, building_id, floor_id, device_id, device_name, pass_direction,
                    result, reason, occurred_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, subjectType, subjectId, subjectName, buildingId, floorId,
                deviceId, device.deviceName(), direction, result, reason, now, now);
        audit(tenantId, "EAM_FACILITY_ACCESS_SIMULATE", id,
                "门禁通行 " + subjectName + " " + direction + " " + device.deviceName()
                        + " 结果=" + result);
        return toRecord(requireRecord(tenantId, id));
    }

    /**
     * 访客闸机放行：由访客登记流程调用，直接写入一条放行记录（权限已在访客审核阶段校验）。
     */
    @Transactional
    public void recordVisitorGate(String tenantId, VisitorRow visitor, String deviceId) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO eam_access_record (id, tenant_id, subject_type, subject_id,
                    subject_name, building_id, floor_id, device_id, device_name, pass_direction,
                    result, reason, occurred_at, created_at)
                VALUES (?, ?, 'VISITOR', ?, ?, ?, ?, ?, ?, 'IN', 'ALLOWED', ?, ?, ?)
                """, EamSupport.id("acc"), tenantId, visitor.id(), visitor.visitorName(),
                visitor.buildingId(), visitor.floorId(),
                deviceId == null || deviceId.isBlank() ? "dev_visitor_gate_01" : deviceId.trim(),
                deviceAdapter.visitorGateName(deviceId), "访客登记放行", now, now);
    }

    private boolean hasValidRule(String tenantId, String subjectType, String subjectId,
                                 String buildingId, String floorId) {
        LocalDate today = LocalDate.now();
        LocalTime now = LocalTime.now();
        List<AccessRuleRow> matched = jdbc.query("""
                        SELECT r.id, r.subject_type, r.subject_id, r.subject_name, r.building_id,
                               NULL AS building_name, r.floor_id, NULL AS floor_name, r.zone_name,
                               r.valid_from, r.valid_to, r.time_start, r.time_end, r.status,
                               r.remark, r.created_at, r.updated_at
                        FROM eam_access_rule r
                        WHERE r.tenant_id = ? AND r.status = 'ACTIVE' AND r.subject_type = ?
                          AND r.subject_id = ?
                        """, EamFacilityRepository.ACCESS_RULE_MAPPER, tenantId, subjectType,
                subjectId);
        for (AccessRuleRow rule : matched) {
            if (rule.validFrom() != null && today.isBefore(rule.validFrom())) {
                continue;
            }
            if (rule.validTo() != null && today.isAfter(rule.validTo())) {
                continue;
            }
            if (rule.timeStart() != null && now.isBefore(rule.timeStart())) {
                continue;
            }
            if (rule.timeEnd() != null && now.isAfter(rule.timeEnd())) {
                continue;
            }
            if (buildingId != null && rule.buildingId() != null
                    && !buildingId.equals(rule.buildingId())) {
                continue;
            }
            if (floorId != null && rule.floorId() != null && !floorId.equals(rule.floorId())) {
                continue;
            }
            return true;
        }
        return false;
    }

    private AccessRecordRow requireRecord(String tenantId, String recordId) {
        return jdbc.query("""
                        SELECT id, subject_type, subject_id, subject_name, building_id, floor_id,
                               device_id, device_name, pass_direction, result, reason, occurred_at,
                               created_at
                        FROM eam_access_record WHERE tenant_id = ? AND id = ?
                        """, EamFacilityRepository.ACCESS_RECORD_MAPPER, tenantId, recordId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound(
                        "通行记录不存在或不属于当前租户：" + recordId));
    }

    private AccessRule toRule(AccessRuleRow row) {
        return new AccessRule(row.id(), row.subjectType(), row.subjectId(), row.subjectName(),
                row.buildingId(), row.buildingName(), row.floorId(), row.floorName(),
                row.zoneName(), EamFacilitySupport.dateText(row.validFrom()),
                EamFacilitySupport.dateText(row.validTo()),
                EamFacilitySupport.timeText(row.timeStart()),
                EamFacilitySupport.timeText(row.timeEnd()), row.status(), row.remark(),
                EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    private AccessRecord toRecord(AccessRecordRow row) {
        return new AccessRecord(row.id(), row.subjectType(), row.subjectId(), row.subjectName(),
                row.buildingId(), row.floorId(), row.deviceId(), row.deviceName(), row.direction(),
                EamFacilitySupport.accessDirectionLabel(row.direction()), row.result(),
                EamFacilitySupport.accessResultLabel(row.result()), row.reason(),
                EamSupport.iso(row.occurredAt()), EamSupport.iso(row.createdAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "eam_facility",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
