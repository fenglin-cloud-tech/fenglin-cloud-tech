package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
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
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.BomLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.BomRow;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dto.MomDtos.Bom;
import com.fenglin.cloud.mom.dto.MomDtos.BomLine;
import com.fenglin.cloud.mom.dto.MomDtos.BomLineInput;
import com.fenglin.cloud.mom.dto.MomDtos.BomRequest;
import com.fenglin.cloud.mom.dto.MomDtos.BomTree;
import com.fenglin.cloud.mom.dto.MomDtos.BomTreeNode;
import com.fenglin.cloud.mom.event.MomTopics;

/**
 * MOM-05 多级 BOM：版本、生效/失效、替代料、用量与损耗率，多级展开与版本发布。
 *
 * <p>状态机：草稿 → 已发布 → 已失效。同一物料同时只有一个「已发布且当前生效」版本，
 * 新版本发布时旧版本自动失效；发布通过 {@code fl.mom.bom.released.v1} 通知下游。</p>
 */
@Service
public class MomBomService {

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public MomBomService(JdbcTemplate jdbc, MomSequence sequence, MomMasterDataService masterData,
                         DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 查询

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
    public List<Bom> boms(String keyword, String materialId, String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, bom_no, material_id, material_code, "
                + "material_name, version, status, base_qty, plant_id, effective_from, effective_to, description, "
                + "created_by, released_by, released_at, created_at, updated_at FROM mom_bom WHERE tenant_id = ?");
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
            sql.append(" AND (LOWER(bom_no) LIKE ? OR LOWER(material_code) LIKE ?"
                    + " OR LOWER(material_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY material_code, version DESC");
        return jdbc.query(sql.toString(), MomRepository.BOM_MAPPER, args.toArray()).stream()
                .map(row -> toBom(row, true))
                .toList();
    }

    /**
     * 处理物料清单，入参依次为物料清单。
     *
     * @param bomId 物料清单
     *
     * @return 物料清单
     */
    public Bom bom(String bomId) {
        return toBom(requireBom(MomSupport.requireTenant(), bomId), true);
    }

    /**
     * 处理相关数据，入参依次为物料清单。
     *
     * @param bomId 物料清单
     *
     * @return 相关数据
     */
    public List<BomLine> lines(String bomId) {
        String tenantId = MomSupport.requireTenant();
        requireBom(tenantId, bomId);
        return linesOf(tenantId, bomId).stream().map(MomBomService::toLine).toList();
    }

    BomRow requireBom(String tenantId, String bomId) {
        List<BomRow> rows = jdbc.query("SELECT id, tenant_id, bom_no, material_id, material_code, material_name, "
                + "version, status, base_qty, plant_id, effective_from, effective_to, description, created_by, "
                + "released_by, released_at, created_at, updated_at FROM mom_bom WHERE tenant_id = ? AND id = ?",
                MomRepository.BOM_MAPPER, tenantId, bomId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("BOM 不存在：" + bomId);
        }
        return rows.get(0);
    }

    List<BomLineRow> linesOf(String tenantId, String bomId) {
        return jdbc.query("SELECT id, tenant_id, bom_id, line_no, component_material_id, component_code, "
                + "component_name, unit, quantity, loss_rate, substitute_group, substitute_rank, remark, created_at, "
                + "updated_at FROM mom_bom_line WHERE tenant_id = ? AND bom_id = ?"
                + " ORDER BY line_no", MomRepository.BOM_LINE_MAPPER, tenantId, bomId);
    }

    /**
     * 一次取回本租户全部 BOM 行，按 BOM 分组。
     *
     * <p>MRP 展开会遍历全部已发布 BOM（压测数据 253 个 BOM / 1,159 行），
     * 逐 BOM 调用 {@link #linesOf} 会产生 250+ 次往返；批量预加载后只剩 1 次。
     * 顺序仍按 {@code bom_id, line_no}，与单查结果一致，展开顺序不变。</p>
     */
    Map<String, List<BomLineRow>> linesByBom(String tenantId) {
        Map<String, List<BomLineRow>> grouped = new HashMap<>();
        jdbc.query("SELECT id, tenant_id, bom_id, line_no, component_material_id, component_code, component_name, "
                + "unit, quantity, loss_rate, substitute_group, substitute_rank, remark, created_at, "
                + "updated_at FROM mom_bom_line WHERE tenant_id = ? ORDER BY bom_id, line_no",
                (rs, i) -> {
                    BomLineRow row = MomRepository.BOM_LINE_MAPPER.mapRow(rs, i);
                    grouped.computeIfAbsent(row.bomId(), key -> new ArrayList<>()).add(row);
                    return row;
                }, tenantId);
        return grouped;
    }

    /**
     * 当前生效的已发布 BOM：取状态 RELEASED、生效区间覆盖指定日期的最新版本。
     */
    Optional<BomRow> effectiveBom(String tenantId, String materialId, LocalDate date) {
        LocalDate onDate = date == null ? LocalDate.now() : date;
        List<BomRow> rows = jdbc.query("""
                SELECT id, tenant_id, bom_no, material_id, material_code, material_name, version, status, base_qty,
                       plant_id, effective_from, effective_to, description, created_by, released_by, released_at,
                       created_at, updated_at FROM mom_bom
                WHERE tenant_id = ? AND material_id = ? AND status = 'RELEASED'
                  AND (effective_from IS NULL OR effective_from <= ?)
                  AND (effective_to IS NULL OR effective_to >= ?)
                ORDER BY version DESC
                """, MomRepository.BOM_MAPPER, tenantId, materialId, Date.valueOf(onDate),
                Date.valueOf(onDate));
        return rows.stream().findFirst();
    }

    // ---------------------------------------------------------------- 维护

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Bom create(BomRequest request) {
        String tenantId = MomSupport.requireTenant();
        MaterialRow material = masterData.requireMaterial(tenantId,
                MomSupport.requireText(request.materialId(), "BOM 物料"));
        int version = request.version() == null ? nextVersion(tenantId, material.id())
                : MomSupport.intValue(request.version(), 1, "版本", 1, 9999);
        String bomNo = sequence.next(tenantId, "BOM");
        Timestamp now = MomSupport.now();
        String id = MomSupport.id("bom");
        try {
            jdbc.update("""
                    INSERT INTO mom_bom (id, tenant_id, bom_no, material_id, material_code,
                        material_name, version, status, base_qty, plant_id, effective_from,
                        effective_to, description, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, bomNo, material.id(), material.code(), material.name(), version,
                    MomSupport.positive(request.baseQty() == null ? BigDecimal.ONE : request.baseQty(),
                            "基准数量"),
                    MomSupport.trimToNull(request.plantId()),
                    dateOrNull(request.effectiveFrom(), "生效日期"),
                    dateOrNull(request.effectiveTo(), "失效日期"),
                    MomSupport.trimToNull(request.description()), MomSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw MomSupport.conflict("该物料版本已存在：" + material.code() + " v" + version);
        }
        replaceLines(tenantId, id, request.lines());
        audit(tenantId, "MOM_BOM_CREATE", id, "新建 BOM " + bomNo + " " + material.code() + " v" + version);
        return bom(id);
    }

    /**
     * 更新相关数据，入参依次为物料清单、请求体。
     *
     * @param bomId 物料清单
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Bom update(String bomId, BomRequest request) {
        String tenantId = MomSupport.requireTenant();
        BomRow row = requireBom(tenantId, bomId);
        if (!"DRAFT".equals(row.status())) {
            throw MomSupport.conflict("只有草稿 BOM 可以修改，当前状态：" + row.status());
        }
        jdbc.update("""
                UPDATE mom_bom SET base_qty = ?, plant_id = ?, effective_from = ?, effective_to = ?,
                    description = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """,
                MomSupport.positive(request.baseQty() == null ? row.baseQty() : request.baseQty(),
                        "基准数量"),
                MomSupport.trimToNull(request.plantId()),
                dateOrNull(request.effectiveFrom(), "生效日期"),
                dateOrNull(request.effectiveTo(), "失效日期"),
                MomSupport.trimToNull(request.description()), MomSupport.now(), tenantId, bomId);
        replaceLines(tenantId, bomId, request.lines());
        audit(tenantId, "MOM_BOM_UPDATE", bomId, "修改 BOM " + row.bomNo());
        return bom(bomId);
    }

    /**
     * 发布 BOM 版本：校验替代料分组与用量，旧版本自动失效，并投递 BOM 发布事件。
     */
    @Transactional
    public Bom release(String bomId) {
        String tenantId = MomSupport.requireTenant();
        BomRow row = requireBom(tenantId, bomId);
        if (!"DRAFT".equals(row.status())) {
            throw MomSupport.conflict("只有草稿 BOM 可以发布，当前状态：" + row.status());
        }
        List<BomLineRow> lines = linesOf(tenantId, bomId);
        if (lines.isEmpty()) {
            throw ApiException.badRequest("BOM 至少需要一行组件才能发布");
        }
        validateSubstitutes(lines);
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_bom SET status = 'RELEASED', released_by = ?, released_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, MomSupport.operatorId(), now, now, tenantId, bomId);
        jdbc.update("""
                UPDATE mom_bom SET status = 'OBSOLETE', updated_at = ?
                WHERE tenant_id = ? AND material_id = ? AND id <> ? AND status = 'RELEASED'
                """, now, tenantId, row.materialId(), bomId);
        publishReleased(tenantId, row, lines, now);
        audit(tenantId, "MOM_BOM_RELEASE", bomId, "发布 BOM " + row.bomNo());
        return bom(bomId);
    }

    /**
     * 处理相关数据，入参依次为物料清单。
     *
     * @param bomId 物料清单
     *
     * @return 相关数据
     */
    @Transactional
    public Bom obsolete(String bomId) {
        String tenantId = MomSupport.requireTenant();
        BomRow row = requireBom(tenantId, bomId);
        if (!"RELEASED".equals(row.status())) {
            throw MomSupport.conflict("只有已发布 BOM 可以失效，当前状态：" + row.status());
        }
        jdbc.update("UPDATE mom_bom SET status = 'OBSOLETE', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", MomSupport.now(), tenantId, bomId);
        audit(tenantId, "MOM_BOM_OBSOLETE", bomId, "失效 BOM " + row.bomNo());
        return bom(bomId);
    }

    // ---------------------------------------------------------------- 多级展开

    /**
     * 处理相关数据，入参依次为物料清单、maxLevel 入参。
     *
     * @param bomId 物料清单
     *
     * @param maxLevel maxLevel 入参
     *
     * @return 相关数据
     */
    public BomTree tree(String bomId, Integer maxLevel) {
        String tenantId = MomSupport.requireTenant();
        BomRow root = requireBom(tenantId, bomId);
        int limit = MomSupport.intValue(maxLevel, 5, "展开层级", 1, 10);
        List<BomTreeNode> children = new ArrayList<>();
        for (BomLineRow line : linesOf(tenantId, root.id())) {
            children.add(expand(tenantId, line.componentMaterialId(), line.componentCode(),
                    line.componentName(), line.unit(), 1, line.quantity(), line.lossRate(),
                    line.substituteRank() > 0, limit));
        }
        return new BomTree(root.id(), root.materialId(), root.materialCode(), root.materialName(),
                root.version(), children);
    }

    private BomTreeNode expand(String tenantId, String materialId, String code, String name,
                               String unit, int level, BigDecimal perParentQty,
                               BigDecimal lossRate, boolean substitute, int limit) {
        List<BomTreeNode> children = new ArrayList<>();
        String bomId = null;
        int version = 0;
        if (level < limit) {
            Optional<BomRow> childBom = effectiveBom(tenantId, materialId, LocalDate.now());
            if (childBom.isPresent()) {
                BomRow child = childBom.get();
                bomId = child.id();
                version = child.version();
                for (BomLineRow line : linesOf(tenantId, child.id())) {
                    children.add(expand(tenantId, line.componentMaterialId(), line.componentCode(),
                            line.componentName(), line.unit(), level + 1, line.quantity(),
                            line.lossRate(), line.substituteRank() > 0, limit));
                }
            }
        }
        return new BomTreeNode(materialId, code, name, unit, level, bomId, version, perParentQty,
                lossRate, perParentQty, substitute, children);
    }

    // ---------------------------------------------------------------- 内部

    private int nextVersion(String tenantId, String materialId) {
        Integer max = jdbc.queryForObject("SELECT MAX(version) FROM mom_bom"
                + " WHERE tenant_id = ? AND material_id = ?", Integer.class, tenantId, materialId);
        return (max == null ? 0 : max) + 1;
    }

    private void replaceLines(String tenantId, String bomId, List<BomLineInput> lines) {
        if (lines == null) {
            return;
        }
        jdbc.update("DELETE FROM mom_bom_line WHERE tenant_id = ? AND bom_id = ?", tenantId, bomId);
        int lineNo = 1;
        for (BomLineInput input : lines) {
            MaterialRow component = resolveComponent(tenantId, input);
            jdbc.update("""
                    INSERT INTO mom_bom_line (id, tenant_id, bom_id, line_no, component_material_id,
                        component_code, component_name, unit, quantity, loss_rate, substitute_group,
                        substitute_rank, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, MomSupport.id("boml"), tenantId, bomId, lineNo, component.id(),
                    component.code(), component.name(),
                    input.unit() == null || input.unit().isBlank() ? component.unit() : input.unit(),
                    MomSupport.positive(input.quantity(), "组件用量"),
                    MomSupport.percent(input.lossRate() == null ? BigDecimal.ZERO : input.lossRate()),
                    MomSupport.trimToNull(input.substituteGroup()),
                    input.substituteRank() == null ? 0
                            : MomSupport.intValue(input.substituteRank(), 0, "替代优先级", 0, 99),
                    MomSupport.trimToNull(input.remark()), MomSupport.now(), MomSupport.now());
            lineNo++;
        }
    }

    private MaterialRow resolveComponent(String tenantId, BomLineInput input) {
        if (input == null) {
            throw ApiException.badRequest("BOM 组件行不能为空");
        }
        if (input.componentMaterialId() != null && !input.componentMaterialId().isBlank()) {
            return masterData.requireMaterial(tenantId, input.componentMaterialId());
        }
        String code = MomSupport.trimToNull(input.componentCode());
        if (code == null) {
            throw ApiException.badRequest("组件物料或组件编码不能为空");
        }
        MaterialRow row = masterData.findMaterialByCode(tenantId, code);
        if (row == null) {
            throw ApiException.notFound("组件物料不存在：" + code);
        }
        return row;
    }

    private void validateSubstitutes(List<BomLineRow> lines) {
        Map<String, Integer> mainCount = new LinkedHashMap<>();
        for (BomLineRow line : lines) {
            String group = line.substituteGroup();
            if (group == null) {
                continue;
            }
            if (line.substituteRank() == 0) {
                mainCount.merge(group, 1, Integer::sum);
            }
        }
        for (BomLineRow line : lines) {
            String group = line.substituteGroup();
            if (group != null && line.substituteRank() > 0 && mainCount.getOrDefault(group, 0) == 0) {
                throw ApiException.badRequest("替代料分组 " + group + " 缺少主料行");
            }
        }
        mainCount.forEach((group, count) -> {
            if (count > 1) {
                throw ApiException.badRequest("替代料分组 " + group + " 只能有一个主料行");
            }
        });
    }

    private void publishReleased(String tenantId, BomRow bom, List<BomLineRow> lines, Timestamp now) {
        List<Map<String, Object>> payloadLines = new ArrayList<>();
        for (BomLineRow line : lines) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("lineNo", line.lineNo());
            item.put("componentMaterialId", line.componentMaterialId());
            item.put("componentCode", line.componentCode());
            item.put("componentName", line.componentName());
            item.put("unit", line.unit());
            item.put("quantity", line.quantity());
            item.put("lossRate", line.lossRate());
            item.put("substituteGroup", line.substituteGroup());
            item.put("substituteRank", line.substituteRank());
            payloadLines.add(item);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("bomId", bom.id());
        payload.put("bomNo", bom.bomNo());
        payload.put("tenantId", tenantId);
        payload.put("materialId", bom.materialId());
        payload.put("materialCode", bom.materialCode());
        payload.put("materialName", bom.materialName());
        payload.put("version", bom.version());
        payload.put("baseQty", bom.baseQty());
        payload.put("effectiveFrom", MomSupport.dateText(bom.effectiveFrom()));
        payload.put("effectiveTo", MomSupport.dateText(bom.effectiveTo()));
        payload.put("releasedBy", MomSupport.operatorId());
        payload.put("releasedAt", now.toInstant().toString());
        payload.put("lines", payloadLines);
        eventPublisher.publish(MomTopics.BOM_RELEASED, "BOM_RELEASED", payload);
    }

    private Bom toBom(BomRow row, boolean withLines) {
        List<BomLine> lines = withLines
                ? linesOf(TenantContext.requireTenantId(), row.id()).stream()
                        .map(MomBomService::toLine).toList()
                : List.of();
        return new Bom(row.id(), row.bomNo(), row.materialId(), row.materialCode(), row.materialName(),
                row.version(), row.status(), MomSupport.statusLabel(row.status()), row.baseQty(),
                row.plantId(), MomSupport.dateText(row.effectiveFrom()),
                MomSupport.dateText(row.effectiveTo()), row.description(), row.createdBy(),
                row.releasedBy(), MomSupport.iso(row.releasedAt()), MomSupport.iso(row.createdAt()),
                lines.size(), lines);
    }

    static BomLine toLine(BomLineRow row) {
        return new BomLine(row.id(), row.lineNo(), row.componentMaterialId(), row.componentCode(),
                row.componentName(), row.unit(), row.quantity(), row.lossRate(),
                row.substituteGroup(), row.substituteRank(), row.substituteRank() > 0, row.remark());
    }

    /**
     * 按父件数量展开单层组件需求：需求量 = 父件数量 ÷ 基准数量 × 组件用量 × (1 + 损耗率%)。
     */
    static BigDecimal explodeQuantity(BigDecimal parentQty, BigDecimal baseQty,
                                      BigDecimal lineQty, BigDecimal lossRate) {
        BigDecimal base = baseQty == null || baseQty.signum() == 0 ? BigDecimal.ONE : baseQty;
        BigDecimal qty = parentQty.multiply(lineQty).divide(base, 6, RoundingMode.HALF_UP);
        BigDecimal loss = lossRate == null ? BigDecimal.ZERO : lossRate;
        return qty.multiply(BigDecimal.ONE.add(loss.divide(new BigDecimal("100"), 6,
                RoundingMode.HALF_UP))).setScale(4, RoundingMode.HALF_UP);
    }

    private LocalDate dateOrNull(String value, String field) {
        return MomSupport.date(value, field, null);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_bom", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }

    static Comparator<BomLineRow> byLineNo() {
        return Comparator.comparingInt(BomLineRow::lineNo);
    }
}
