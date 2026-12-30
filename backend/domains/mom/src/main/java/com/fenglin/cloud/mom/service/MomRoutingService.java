package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dao.MomRepository.OperationRow;
import com.fenglin.cloud.mom.dao.MomRepository.ParameterRow;
import com.fenglin.cloud.mom.dao.MomRepository.RoutingRow;
import com.fenglin.cloud.mom.dto.MomDtos.OperationParameter;
import com.fenglin.cloud.mom.dto.MomDtos.OperationParameterInput;
import com.fenglin.cloud.mom.dto.MomDtos.Routing;
import com.fenglin.cloud.mom.dto.MomDtos.RoutingOperation;
import com.fenglin.cloud.mom.dto.MomDtos.RoutingOperationInput;
import com.fenglin.cloud.mom.dto.MomDtos.RoutingRequest;

/**
 * MOM-05 工艺路线：物料工艺路线版本、工序、工序参数与工时定额（准备/单件/排队工时）。
 * 发布后的工艺路线供产能负荷与 APS 排程展开工时。
 */
@Service
public class MomRoutingService {

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final AuditClient auditClient;

    public MomRoutingService(JdbcTemplate jdbc, MomSequence sequence,
                             MomMasterDataService masterData, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.auditClient = auditClient;
    }

    /**
     * 处理相关数据，入参依次为检索关键字、materialId 入参、状态。
     *
     * @param keyword 检索关键字
     *
     * @param materialId materialId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Routing> routings(String keyword, String materialId, String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, routing_no, material_id, material_code, "
                + "material_name, version, status, plant_id, effective_from, effective_to, description, created_by, "
                + "released_by, released_at, created_at, updated_at FROM mom_routing WHERE tenant_id = ?");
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
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(routing_no) LIKE ? OR LOWER(material_code) LIKE ?"
                    + " OR LOWER(material_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY material_code, version DESC");
        return jdbc.query(sql.toString(), MomRepository.ROUTING_MAPPER, args.toArray()).stream()
                .map(row -> toRouting(tenantId, row))
                .toList();
    }

    /**
     * 处理路由，入参依次为路由。
     *
     * @param routingId 路由
     *
     * @return 路由
     */
    public Routing routing(String routingId) {
        String tenantId = MomSupport.requireTenant();
        return toRouting(tenantId, requireRouting(tenantId, routingId));
    }

    RoutingRow requireRouting(String tenantId, String routingId) {
        List<RoutingRow> rows = jdbc.query("SELECT id, tenant_id, routing_no, material_id, material_code, "
                + "material_name, version, status, plant_id, effective_from, effective_to, description, created_by, "
                + "released_by, released_at, created_at, updated_at FROM mom_routing WHERE tenant_id = ? AND id = ?",
                MomRepository.ROUTING_MAPPER, tenantId, routingId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("工艺路线不存在：" + routingId);
        }
        return rows.get(0);
    }

    List<OperationRow> operationsOf(String tenantId, String routingId) {
        return jdbc.query("SELECT id, tenant_id, routing_id, seq_no, operation_code, name, work_center_id, "
                + "work_center_code, work_center_name, setup_minutes, run_minutes_per_unit, queue_minutes, "
                + "description, created_at, "
                + "updated_at FROM mom_routing_operation WHERE tenant_id = ? AND routing_id = ?"
                + " ORDER BY seq_no", MomRepository.OPERATION_MAPPER, tenantId, routingId);
    }

    private List<ParameterRow> parametersOf(String tenantId, String operationId) {
        return jdbc.query("SELECT id, tenant_id, operation_id, param_key, param_value, unit, remark, "
                + "created_at FROM mom_operation_parameter WHERE tenant_id = ?"
                + " AND operation_id = ? ORDER BY param_key", MomRepository.PARAMETER_MAPPER,
                tenantId, operationId);
    }

    Optional<RoutingRow> effectiveRouting(String tenantId, String materialId, LocalDate date) {
        LocalDate onDate = date == null ? LocalDate.now() : date;
        List<RoutingRow> rows = jdbc.query("""
                SELECT id, tenant_id, routing_no, material_id, material_code, material_name, version, status,
                       plant_id, effective_from, effective_to, description, created_by, released_by, released_at,
                       created_at, updated_at FROM mom_routing
                WHERE tenant_id = ? AND material_id = ? AND status = 'RELEASED'
                  AND (effective_from IS NULL OR effective_from <= ?)
                  AND (effective_to IS NULL OR effective_to >= ?)
                ORDER BY version DESC
                """, MomRepository.ROUTING_MAPPER, tenantId, materialId, Date.valueOf(onDate),
                Date.valueOf(onDate));
        return rows.stream().findFirst();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Routing create(RoutingRequest request) {
        String tenantId = MomSupport.requireTenant();
        MaterialRow material = masterData.requireMaterial(tenantId,
                MomSupport.requireText(request.materialId(), "工艺路线物料"));
        int version = request.version() == null ? nextVersion(tenantId, material.id())
                : MomSupport.intValue(request.version(), 1, "版本", 1, 9999);
        String routingNo = sequence.next(tenantId, "RT");
        Timestamp now = MomSupport.now();
        String id = MomSupport.id("rt");
        try {
            jdbc.update("""
                    INSERT INTO mom_routing (id, tenant_id, routing_no, material_id, material_code,
                        material_name, version, status, plant_id, effective_from, effective_to,
                        description, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, routingNo, material.id(), material.code(), material.name(),
                    version, MomSupport.trimToNull(request.plantId()),
                    dateOrNull(request.effectiveFrom(), "生效日期"),
                    dateOrNull(request.effectiveTo(), "失效日期"),
                    MomSupport.trimToNull(request.description()), MomSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw MomSupport.conflict("该物料工艺路线版本已存在：" + material.code() + " v" + version);
        }
        replaceOperations(tenantId, id, request.operations());
        audit(tenantId, "MOM_ROUTING_CREATE", id, "新建工艺路线 " + routingNo);
        return routing(id);
    }

    /**
     * 更新相关数据，入参依次为路由、请求体。
     *
     * @param routingId 路由
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Routing update(String routingId, RoutingRequest request) {
        String tenantId = MomSupport.requireTenant();
        RoutingRow row = requireRouting(tenantId, routingId);
        if (!"DRAFT".equals(row.status())) {
            throw MomSupport.conflict("只有草稿工艺路线可以修改，当前状态：" + row.status());
        }
        jdbc.update("""
                UPDATE mom_routing SET plant_id = ?, effective_from = ?, effective_to = ?,
                    description = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, MomSupport.trimToNull(request.plantId()),
                dateOrNull(request.effectiveFrom(), "生效日期"),
                dateOrNull(request.effectiveTo(), "失效日期"),
                MomSupport.trimToNull(request.description()), MomSupport.now(), tenantId, routingId);
        replaceOperations(tenantId, routingId, request.operations());
        audit(tenantId, "MOM_ROUTING_UPDATE", routingId, "修改工艺路线 " + row.routingNo());
        return routing(routingId);
    }

    /**
     * 处理相关数据，入参依次为路由。
     *
     * @param routingId 路由
     *
     * @return 相关数据
     */
    @Transactional
    public Routing release(String routingId) {
        String tenantId = MomSupport.requireTenant();
        RoutingRow row = requireRouting(tenantId, routingId);
        if (!"DRAFT".equals(row.status())) {
            throw MomSupport.conflict("只有草稿工艺路线可以发布，当前状态：" + row.status());
        }
        if (operationsOf(tenantId, routingId).isEmpty()) {
            throw ApiException.badRequest("工艺路线至少需要一道工序才能发布");
        }
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_routing SET status = 'RELEASED', released_by = ?, released_at = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, MomSupport.operatorId(), now, now, tenantId, routingId);
        jdbc.update("""
                UPDATE mom_routing SET status = 'OBSOLETE', updated_at = ?
                WHERE tenant_id = ? AND material_id = ? AND id <> ? AND status = 'RELEASED'
                """, now, tenantId, row.materialId(), routingId);
        audit(tenantId, "MOM_ROUTING_RELEASE", routingId, "发布工艺路线 " + row.routingNo());
        return routing(routingId);
    }

    private void replaceOperations(String tenantId, String routingId,
                                   List<RoutingOperationInput> operations) {
        if (operations == null) {
            return;
        }
        List<String> existing = jdbc.query("SELECT id FROM mom_routing_operation"
                        + " WHERE tenant_id = ? AND routing_id = ?", (rs, i) -> rs.getString("id"),
                tenantId, routingId);
        for (String operationId : existing) {
            jdbc.update("DELETE FROM mom_operation_parameter WHERE tenant_id = ? AND operation_id = ?",
                    tenantId, operationId);
        }
        jdbc.update("DELETE FROM mom_routing_operation WHERE tenant_id = ? AND routing_id = ?",
                tenantId, routingId);
        int seq = 10;
        int index = 0;
        for (RoutingOperationInput input : operations) {
            if (input == null) {
                continue;
            }
            index++;
            int seqNo = input.seqNo() == null ? seq : input.seqNo();
            seq = seqNo + 10;
            var workCenter = masterData.requireWorkCenter(tenantId,
                    MomSupport.requireText(input.workCenterId(), "工作中心"));
            String operationId = MomSupport.id("op");
            jdbc.update("""
                    INSERT INTO mom_routing_operation (id, tenant_id, routing_id, seq_no,
                        operation_code, name, work_center_id, work_center_code, work_center_name,
                        setup_minutes, run_minutes_per_unit, queue_minutes, description,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, operationId, tenantId, routingId, seqNo,
                    input.operationCode() == null || input.operationCode().isBlank()
                            ? "OP" + String.format("%03d", index) : input.operationCode().trim(),
                    MomSupport.requireText(input.name(), "工序名称"), workCenter.id(),
                    workCenter.code(), workCenter.name(),
                    MomSupport.minutes(input.setupMinutes() == null ? new BigDecimal("10")
                            : input.setupMinutes()),
                    MomSupport.minutes(input.runMinutesPerUnit() == null ? BigDecimal.ZERO
                            : input.runMinutesPerUnit()),
                    MomSupport.minutes(input.queueMinutes() == null ? BigDecimal.ZERO
                            : input.queueMinutes()),
                    MomSupport.trimToNull(input.description()), MomSupport.now(), MomSupport.now());
            if (input.parameters() != null) {
                for (OperationParameterInput parameter : input.parameters()) {
                    if (parameter == null || parameter.key() == null || parameter.key().isBlank()) {
                        continue;
                    }
                    jdbc.update("""
                            INSERT INTO mom_operation_parameter (id, tenant_id, operation_id, param_key,
                                param_value, unit, remark, created_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                            """, MomSupport.id("param"), tenantId, operationId, parameter.key().trim(),
                            parameter.value() == null ? "" : parameter.value(),
                            MomSupport.trimToNull(parameter.unit()), null, MomSupport.now());
                }
            }
        }
    }

    private int nextVersion(String tenantId, String materialId) {
        Integer max = jdbc.queryForObject("SELECT MAX(version) FROM mom_routing"
                + " WHERE tenant_id = ? AND material_id = ?", Integer.class, tenantId, materialId);
        return (max == null ? 0 : max) + 1;
    }

    private Routing toRouting(String tenantId, RoutingRow row) {
        List<RoutingOperation> operations = new ArrayList<>();
        for (OperationRow operation : operationsOf(tenantId, row.id())) {
            List<OperationParameter> parameters = parametersOf(tenantId, operation.id()).stream()
                    .map(p -> new OperationParameter(p.paramKey(), p.paramValue(), p.unit()))
                    .toList();
            operations.add(new RoutingOperation(operation.id(), operation.seqNo(),
                    operation.operationCode(), operation.name(), operation.workCenterId(),
                    operation.workCenterCode(), operation.workCenterName(), operation.setupMinutes(),
                    operation.runMinutesPerUnit(), operation.queueMinutes(),
                    standardMinutes(operation, BigDecimal.ONE), operation.description(), parameters));
        }
        return new Routing(row.id(), row.routingNo(), row.materialId(), row.materialCode(),
                row.materialName(), row.version(), row.status(),
                MomSupport.statusLabel(row.status()), row.plantId(),
                MomSupport.dateText(row.effectiveFrom()), MomSupport.dateText(row.effectiveTo()),
                row.description(), row.releasedBy(), MomSupport.iso(row.releasedAt()),
                MomSupport.iso(row.createdAt()), operations);
    }

    /**
     * 工时定额：准备工时 + 单件工时 × 数量 + 排队工时。
     */
    static BigDecimal requiredMinutes(OperationRow operation, BigDecimal quantity) {
        BigDecimal qty = quantity == null ? BigDecimal.ZERO : quantity;
        BigDecimal setup = operation.setupMinutes() == null ? BigDecimal.ZERO
                : operation.setupMinutes();
        BigDecimal run = operation.runMinutesPerUnit() == null ? BigDecimal.ZERO
                : operation.runMinutesPerUnit();
        BigDecimal queue = operation.queueMinutes() == null ? BigDecimal.ZERO : operation.queueMinutes();
        return setup.add(run.multiply(qty)).add(queue).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal standardMinutes(OperationRow operation, BigDecimal quantity) {
        return requiredMinutes(operation, quantity);
    }

    private LocalDate dateOrNull(String value, String field) {
        return MomSupport.date(value, field, null);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_routing", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }

    static Map<String, Object> parametersAsMap(List<ParameterRow> rows) {
        Map<String, Object> map = new LinkedHashMap<>();
        rows.forEach(row -> map.put(row.paramKey(), row.paramValue()));
        return map;
    }
}
