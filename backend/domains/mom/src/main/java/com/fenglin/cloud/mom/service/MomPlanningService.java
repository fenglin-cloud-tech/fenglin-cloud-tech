package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dao.MomRepository.MpsLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.MpsRow;
import com.fenglin.cloud.mom.dto.MomDtos.Mps;
import com.fenglin.cloud.mom.dto.MomDtos.MpsLine;
import com.fenglin.cloud.mom.dto.MomDtos.MpsLineInput;
import com.fenglin.cloud.mom.dto.MomDtos.MpsRequest;

/**
 * MOM-01 主生产计划 MPS：独立需求维护、发布与关闭。
 * 只有已发布 MPS 可以运行 MRP，保证计划口径（计划期）稳定可追溯。
 */
@Service
public class MomPlanningService {

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final AuditClient auditClient;

    public MomPlanningService(JdbcTemplate jdbc, MomSequence sequence,
                             MomMasterDataService masterData, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.auditClient = auditClient;
    }

    /**
     * 处理相关数据，入参依次为检索关键字、状态、plantId 入参。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @param plantId plantId 入参
     *
     * @return 相关数据
     */
    public List<Mps> mpsList(String keyword, String status, String plantId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, mps_no, name, plant_id, period, status, remark, "
                + "created_by, released_by, released_at, created_at, updated_at FROM mom_mps WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(mps_no) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY period DESC, mps_no DESC");
        return jdbc.query(sql.toString(), MomRepository.MPS_MAPPER, args.toArray()).stream()
                .map(row -> toMps(tenantId, row))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为mpsId 入参。
     *
     * @param mpsId mpsId 入参
     *
     * @return 相关数据
     */
    public Mps mps(String mpsId) {
        String tenantId = MomSupport.requireTenant();
        return toMps(tenantId, requireMps(tenantId, mpsId));
    }

    MpsRow requireMps(String tenantId, String mpsId) {
        List<MpsRow> rows = jdbc.query("SELECT id, tenant_id, mps_no, name, plant_id, period, status, remark, "
                + "created_by, released_by, released_at, created_at, "
                + "updated_at FROM mom_mps WHERE tenant_id = ? AND id = ?",
                MomRepository.MPS_MAPPER, tenantId, mpsId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("主生产计划不存在：" + mpsId);
        }
        return rows.get(0);
    }

    List<MpsLineRow> linesOf(String tenantId, String mpsId) {
        return jdbc.query("SELECT id, tenant_id, mps_id, line_no, material_id, material_code, material_name, unit, "
                + "demand_date, quantity, priority, status, "
                + "remark FROM mom_mps_line WHERE tenant_id = ? AND mps_id = ?"
                + " ORDER BY line_no", MomRepository.MPS_LINE_MAPPER, tenantId, mpsId);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Mps create(MpsRequest request) {
        String tenantId = MomSupport.requireTenant();
        var plant = masterData.requirePlant(tenantId,
                MomSupport.requireText(request.plantId(), "计划工厂"));
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("主生产计划至少需要一条独立需求");
        }
        String id = MomSupport.id("mps");
        String mpsNo = sequence.next(tenantId, "MPS");
        Timestamp now = MomSupport.now();
        String period = MomSupport.trimToNull(request.period());
        if (period == null) {
            period = YearMonth.now().toString();
        }
        jdbc.update("""
                INSERT INTO mom_mps (id, tenant_id, mps_no, name, plant_id, period, status, remark,
                    created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?)
                """, id, tenantId, mpsNo, MomSupport.requireText(request.name(), "计划名称"),
                plant.id(), period, MomSupport.trimToNull(request.remark()),
                MomSupport.operatorId(), now, now);
        appendLines(tenantId, id, request.lines());
        audit(tenantId, "MOM_MPS_CREATE", id, "新建主生产计划 " + mpsNo);
        return mps(id);
    }

    /**
     * 新增相关数据，入参依次为mpsId 入参、lines 入参。
     *
     * @param mpsId mpsId 入参
     *
     * @param lines lines 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Mps addLines(String mpsId, List<MpsLineInput> lines) {
        String tenantId = MomSupport.requireTenant();
        MpsRow row = requireMps(tenantId, mpsId);
        if (!"DRAFT".equals(row.status())) {
            throw MomSupport.conflict("只有草稿状态的主生产计划可以追加需求");
        }
        if (lines == null || lines.isEmpty()) {
            throw ApiException.badRequest("独立需求行不能为空");
        }
        appendLines(tenantId, mpsId, lines);
        return mps(mpsId);
    }

    private void appendLines(String tenantId, String mpsId, List<MpsLineInput> lines) {
        Integer max = jdbc.queryForObject("SELECT MAX(line_no) FROM mom_mps_line"
                + " WHERE tenant_id = ? AND mps_id = ?", Integer.class, tenantId, mpsId);
        int lineNo = (max == null ? 0 : max) + 1;
        for (MpsLineInput input : lines) {
            if (input == null) {
                continue;
            }
            MaterialRow material = masterData.requireMaterial(tenantId,
                    MomSupport.requireText(input.materialId(), "需求物料"));
            LocalDate demandDate = MomSupport.date(input.demandDate(), "需求日期", null);
            if (demandDate == null) {
                throw ApiException.badRequest("需求日期不能为空");
            }
            jdbc.update("""
                    INSERT INTO mom_mps_line (id, tenant_id, mps_id, line_no, material_id,
                        material_code, material_name, unit, demand_date, quantity, priority, status,
                        remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PLANNED', ?)
                    """, MomSupport.id("mpsl"), tenantId, mpsId, lineNo++, material.id(),
                    material.code(), material.name(), material.unit(), Date.valueOf(demandDate),
                    MomSupport.positive(input.quantity(), "需求数量"),
                    MomSupport.intValue(input.priority(), 5, "优先级", 1, 9),
                    MomSupport.trimToNull(input.remark()));
        }
    }

    /**
     * 处理相关数据，入参依次为mpsId 入参。
     *
     * @param mpsId mpsId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Mps release(String mpsId) {
        String tenantId = MomSupport.requireTenant();
        MpsRow row = requireMps(tenantId, mpsId);
        if (!"DRAFT".equals(row.status())) {
            throw MomSupport.conflict("只有草稿状态的主生产计划可以发布，当前状态：" + row.status());
        }
        if (linesOf(tenantId, mpsId).isEmpty()) {
            throw ApiException.badRequest("主生产计划没有独立需求，无法发布");
        }
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_mps SET status = 'RELEASED', released_by = ?, released_at = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, MomSupport.operatorId(), now, now, tenantId, mpsId);
        audit(tenantId, "MOM_MPS_RELEASE", mpsId, "发布主生产计划 " + row.mpsNo());
        return mps(mpsId);
    }

    /**
     * 关闭相关数据，入参依次为mpsId 入参。
     *
     * @param mpsId mpsId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Mps close(String mpsId) {
        String tenantId = MomSupport.requireTenant();
        MpsRow row = requireMps(tenantId, mpsId);
        if ("CLOSED".equals(row.status())) {
            throw MomSupport.conflict("主生产计划已关闭");
        }
        jdbc.update("UPDATE mom_mps SET status = 'CLOSED', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", MomSupport.now(), tenantId, mpsId);
        audit(tenantId, "MOM_MPS_CLOSE", mpsId, "关闭主生产计划 " + row.mpsNo());
        return mps(mpsId);
    }

    private Mps toMps(String tenantId, MpsRow row) {
        List<MpsLineRow> lineRows = linesOf(tenantId, row.id());
        List<MpsLine> lines = lineRows.stream()
                .map(line -> new MpsLine(line.id(), line.lineNo(), line.materialId(),
                        line.materialCode(), line.materialName(), line.unit(),
                        MomSupport.dateText(line.demandDate()), line.quantity(), line.priority(),
                        line.status(), line.remark()))
                .toList();
        BigDecimal total = lines.stream().map(MpsLine::quantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Mps(row.id(), row.mpsNo(), row.name(), row.plantId(), row.period(), row.status(),
                MomSupport.statusLabel(row.status()), row.remark(), row.createdBy(), row.releasedBy(),
                MomSupport.iso(row.releasedAt()), MomSupport.iso(row.createdAt()), total, lines);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_mps", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
