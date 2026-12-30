package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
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
import com.fenglin.cloud.eam.dao.EamRepository;
import com.fenglin.cloud.eam.dao.EamRepository.AssetRow;
import com.fenglin.cloud.eam.dao.EamRepository.LocationRow;
import com.fenglin.cloud.eam.dao.EamRepository.PlanRow;
import com.fenglin.cloud.eam.dao.EamRepository.TaskRow;
import com.fenglin.cloud.eam.dto.EamDtos.Asset;
import com.fenglin.cloud.eam.dto.EamDtos.CheckTaskRequest;
import com.fenglin.cloud.eam.dto.EamDtos.CreatePlanRequest;
import com.fenglin.cloud.eam.dto.EamDtos.DifferenceItem;
import com.fenglin.cloud.eam.dto.EamDtos.DifferenceRequest;
import com.fenglin.cloud.eam.dto.EamDtos.DifferenceResult;
import com.fenglin.cloud.eam.dto.EamDtos.InventoryPlan;
import com.fenglin.cloud.eam.dto.EamDtos.InventoryPlanDetail;
import com.fenglin.cloud.eam.dto.EamDtos.InventoryPlanPage;
import com.fenglin.cloud.eam.dto.EamDtos.InventoryTask;

/**
 * 固定资产盘点：盘点计划、盘点任务、盘盈登记、盘亏核销与差异处理。
 *
 * <p>计划按「草稿 → 盘点中 → 已完成」流转；任务逐项核对账面资产，
 * 账实不符的差异（盘亏/盘盈）必须经差异处理确认后才允许结束计划，
 * 盘亏资产转入「盘亏待处置」，盘盈资产自动生成新的固定资产卡片。</p>
 */
@Service
public class EamInventoryService {

    private static final Set<String> PLAN_STATUSES =
            Set.of("DRAFT", "IN_PROGRESS", "COMPLETED", "CANCELLED");

    private final JdbcTemplate jdbc;
    private final EamAssetService assetService;
    private final AuditClient auditClient;

    public EamInventoryService(JdbcTemplate jdbc, EamAssetService assetService,
                               AuditClient auditClient) {
        this.jdbc = jdbc;
        this.assetService = assetService;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 计划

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
    public InventoryPlanPage plans(String status, String keyword, String page, String size) {
        String tenantId = EamSupport.requireTenant();
        int currentPage = EamSupport.page(page);
        int pageSize = EamSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EamSupport.enumValue(status, PLAN_STATUSES, "计划状态", null));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(plan_no) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_inventory_plan" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<InventoryPlan> items = jdbc.query("SELECT " + PLAN_COLUMNS + " FROM eam_inventory_plan"
                                + where + " ORDER BY start_date DESC, plan_no DESC LIMIT ? OFFSET ?",
                        EamRepository.PLAN_MAPPER, pageArgs.toArray()).stream()
                .map(this::toPlan)
                .toList();
        return new InventoryPlanPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public InventoryPlanDetail createPlan(CreatePlanRequest request) {
        String tenantId = EamSupport.requireTenant();
        String name = EamSupport.requireText(request.name(), "盘点计划名称");
        LocalDate startDate = EamSupport.date(request.startDate(), "开始日期", LocalDate.now());
        LocalDate endDate = EamSupport.date(request.endDate(), "结束日期", startDate);
        if (endDate.isBefore(startDate)) {
            throw ApiException.badRequest("结束日期不能早于开始日期");
        }
        List<AssetRow> assets = planAssets(tenantId, request);
        if (assets.isEmpty()) {
            throw ApiException.unprocessable("盘点范围内没有可盘点的资产");
        }
        String planId = EamSupport.id("inv");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO eam_inventory_plan (id, tenant_id, plan_no, name, start_date,
                            end_date, scope_department_id, scope_department_name, owner, status,
                            task_count, checked_count, gain_count, loss_count, closed_at, remark,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, 0, 0, 0, NULL, ?, ?, ?)
                        """,
                planId, tenantId, nextPlanNo(tenantId, startDate.getYear()), name, startDate,
                endDate, EamSupport.trimToNull(request.scopeDepartmentId()),
                EamSupport.trimToNull(request.scopeDepartmentName()),
                request.owner() == null || request.owner().isBlank()
                        ? EamSupport.operatorName() : request.owner().trim(),
                assets.size(), EamSupport.trimToNull(request.remark()), now, now);
        for (AssetRow asset : assets) {
            jdbc.update("""
                            INSERT INTO eam_inventory_task (id, tenant_id, plan_id, asset_id,
                                asset_no, asset_name, department_name, expected_location_id,
                                expected_location_name, actual_location_id, actual_location_name,
                                result, surplus_name, surplus_spec, surplus_category_id,
                                surplus_original_cost, difference_type, handled, handler, handled_at,
                                remark, checked_at, created_at, updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL, 'PENDING', NULL, NULL,
                                NULL, NULL, NULL, FALSE, NULL, NULL, NULL, NULL, ?, ?)
                            """,
                    EamSupport.id("invt"), tenantId, planId, asset.id(), asset.assetNo(),
                    asset.name(), asset.departmentName(), asset.locationId(), asset.locationName(),
                    now, now);
        }
        refreshCounts(tenantId, planId);
        audit(tenantId, "EAM_INVENTORY_PLAN_CREATE", planId,
                "新建盘点计划 " + name + "，资产 " + assets.size() + " 项");
        return detail(planId);
    }

    /**
     * 处理明细，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 明细
     */
    public InventoryPlanDetail detail(String planId) {
        String tenantId = EamSupport.requireTenant();
        PlanRow plan = requirePlan(tenantId, planId);
        List<InventoryTask> tasks = jdbc.query("""
                        SELECT id, plan_id, asset_id, asset_no, asset_name, department_name,
                               expected_location_id, expected_location_name, actual_location_id,
                               actual_location_name, result, surplus_name, surplus_spec,
                               surplus_category_id, surplus_original_cost, difference_type, handled,
                               handler, handled_at, remark, checked_at
                        FROM eam_inventory_task WHERE tenant_id = ? AND plan_id = ?
                        ORDER BY asset_no, id
                        """, EamRepository.TASK_MAPPER, tenantId, planId).stream()
                .map(this::toTask)
                .toList();
        return new InventoryPlanDetail(toPlan(plan), tasks);
    }

    /**
     * 启动相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public InventoryPlanDetail start(String planId) {
        String tenantId = EamSupport.requireTenant();
        PlanRow plan = requirePlan(tenantId, planId);
        if (!"DRAFT".equals(plan.status())) {
            throw EamSupport.conflict("只有草稿状态的盘点计划可以开始，当前状态：" + plan.status());
        }
        jdbc.update("UPDATE eam_inventory_plan SET status = 'IN_PROGRESS', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", Timestamp.from(Instant.now()), tenantId, planId);
        audit(tenantId, "EAM_INVENTORY_PLAN_START", planId, "开始盘点计划 " + plan.planNo());
        return detail(planId);
    }

    // ---------------------------------------------------------------- 盘点任务

    /**
     * 校验相关数据，入参依次为任务、请求体。
     *
     * @param taskId 任务
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public InventoryTask check(String taskId, CheckTaskRequest request) {
        String tenantId = EamSupport.requireTenant();
        TaskRow task = requireTask(tenantId, taskId);
        PlanRow plan = requirePlan(tenantId, task.planId());
        if (!"IN_PROGRESS".equals(plan.status())) {
            throw EamSupport.conflict("盘点计划未开始或已结束，不能录入盘点结果");
        }
        if (!"PENDING".equals(task.result())) {
            throw EamSupport.conflict("该资产已录入盘点结果：" + task.result());
        }
        String result = EamSupport.enumValue(request.result(), Set.of("FOUND", "MISSING"),
                "盘点结果", null);
        LocationRow location = request.actualLocationId() == null
                || request.actualLocationId().isBlank() ? null
                : requireLocation(tenantId, request.actualLocationId());
        boolean found = "FOUND".equals(result);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE eam_inventory_task SET actual_location_id = ?, actual_location_name = ?,
                            result = ?, difference_type = ?, handled = ?, handler = ?, handled_at = ?,
                            remark = ?, checked_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                location == null ? task.expectedLocationId() : location.id(),
                location == null ? task.expectedLocationName() : location.name(),
                result, found ? "NONE" : "LOSS", found,
                found ? EamSupport.operatorName() : null, found ? now : null,
                request.remark() == null ? task.remark() : EamSupport.trimToNull(request.remark()),
                now, now, tenantId, taskId);
        refreshCounts(tenantId, task.planId());
        audit(tenantId, "EAM_INVENTORY_CHECK", taskId,
                "盘点 " + task.assetNo() + " 结果=" + (found ? "账实相符" : "盘亏"));
        return toTask(requireTask(tenantId, taskId));
    }

    /**
     * 盘盈登记：盘点中发现账面没有的实物资产，登记为盘盈差异等待处理。
     */
    @Transactional
    public InventoryTask registerSurplus(String planId, CheckTaskRequest request) {
        String tenantId = EamSupport.requireTenant();
        PlanRow plan = requirePlan(tenantId, planId);
        if (!"IN_PROGRESS".equals(plan.status())) {
            throw EamSupport.conflict("盘点计划未开始或已结束，不能登记盘盈");
        }
        String name = EamSupport.requireText(request.surplusName(), "盘盈资产名称");
        BigDecimal cost = EamSupport.money(request.surplusOriginalCost());
        if (cost.signum() <= 0) {
            throw ApiException.badRequest("盘盈资产原值必须大于 0");
        }
        if (request.surplusCategoryId() != null && !request.surplusCategoryId().isBlank()) {
            requireCategory(tenantId, request.surplusCategoryId());
        }
        LocationRow location = request.actualLocationId() == null
                || request.actualLocationId().isBlank() ? null
                : requireLocation(tenantId, request.actualLocationId());
        String taskId = EamSupport.id("invt");
        String placeholderId = EamSupport.id("surplus");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO eam_inventory_task (id, tenant_id, plan_id, asset_id, asset_no,
                            asset_name, department_name, expected_location_id,
                            expected_location_name, actual_location_id, actual_location_name,
                            result, surplus_name, surplus_spec, surplus_category_id,
                            surplus_original_cost, difference_type, handled, handler, handled_at,
                            remark, checked_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, NULL, NULL, NULL, ?, ?, 'SURPLUS', ?, ?, ?, ?,
                            'GAIN', FALSE, NULL, NULL, ?, ?, ?, ?)
                        """,
                taskId, tenantId, planId, placeholderId, placeholderId, name,
                location == null ? null : location.id(), location == null ? null : location.name(),
                name, EamSupport.trimToNull(request.surplusSpec()),
                EamSupport.trimToNull(request.surplusCategoryId()), cost,
                EamSupport.trimToNull(request.remark()), now, now, now);
        refreshCounts(tenantId, planId);
        audit(tenantId, "EAM_INVENTORY_SURPLUS", taskId,
                "登记盘盈 " + name + "，原值=" + cost);
        return toTask(requireTask(tenantId, taskId));
    }

    // ---------------------------------------------------------------- 差异处理

    /**
     * 处理相关数据，入参依次为planId 入参、请求体。
     *
     * @param planId planId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DifferenceResult handleDifferences(String planId, DifferenceRequest request) {
        String tenantId = EamSupport.requireTenant();
        PlanRow plan = requirePlan(tenantId, planId);
        if (!"IN_PROGRESS".equals(plan.status())) {
            throw EamSupport.conflict("盘点计划未开始或已结束，不能处理差异");
        }
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw ApiException.badRequest("差异处理明细不能为空");
        }
        int lossCount = 0;
        int gainCount = 0;
        List<String> assetIds = new ArrayList<>();
        for (DifferenceItem item : request.items()) {
            if (item == null || item.taskId() == null || item.taskId().isBlank()) {
                throw ApiException.badRequest("差异处理缺少盘点任务 ID");
            }
            TaskRow task = requireTask(tenantId, item.taskId().trim());
            if (!plan.id().equals(task.planId())) {
                throw ApiException.badRequest("盘点任务不属于该计划：" + task.id());
            }
            if (task.handled()) {
                throw EamSupport.conflict("盘点差异已处理：" + task.assetNo());
            }
            String action = EamSupport.enumValue(item.action(),
                    Set.of("CONFIRM_LOSS", "CONFIRM_GAIN"), "差异处理动作", null);
            String remark = EamSupport.trimToNull(item.remark());
            if ("MISSING".equals(task.result())) {
                if (!"CONFIRM_LOSS".equals(action)) {
                    throw ApiException.unprocessable("盘亏差异必须按盘亏核销处理：" + task.assetNo());
                }
                assetService.confirmInventoryLoss(task.assetId(),
                        remark == null ? "盘点盘亏核销" : remark);
                markHandled(tenantId, task.id(), "LOSS", EamSupport.operatorName(), remark);
                assetIds.add(task.assetId());
                lossCount++;
            } else if ("SURPLUS".equals(task.result())) {
                if (!"CONFIRM_GAIN".equals(action)) {
                    throw ApiException.unprocessable("盘盈差异必须按盘盈入账处理：" + task.assetNo());
                }
                String categoryId = task.surplusCategoryId() == null
                        || task.surplusCategoryId().isBlank()
                        ? defaultCategory(tenantId) : task.surplusCategoryId();
                Asset asset = assetService.createGain(task.surplusName(), task.surplusSpec(),
                        categoryId, task.surplusOriginalCost(), task.actualLocationId(), null, null,
                        remark == null ? "盘点盘盈入账" : remark);
                jdbc.update("""
                                UPDATE eam_inventory_task SET asset_id = ?, asset_no = ?,
                                    asset_name = ?, handled = TRUE, handler = ?, handled_at = ?,
                                    difference_type = 'GAIN',
                                    remark = CASE WHEN CAST(? AS VARCHAR) IS NULL
                                        THEN remark ELSE CAST(? AS VARCHAR) END,
                                    updated_at = ?
                                WHERE tenant_id = ? AND id = ?
                                """,
                        asset.id(), asset.assetNo(), asset.name(), EamSupport.operatorName(),
                        Timestamp.from(Instant.now()), remark, remark, Timestamp.from(Instant.now()),
                        tenantId, task.id());
                assetIds.add(asset.id());
                gainCount++;
            } else {
                throw ApiException.unprocessable("该盘点任务没有待处理的差异：" + task.assetNo());
            }
        }
        refreshCounts(tenantId, planId);
        audit(tenantId, "EAM_INVENTORY_DIFFERENCE", planId,
                "盘点差异处理，盘亏 " + lossCount + " 项，盘盈 " + gainCount + " 项");
        return new DifferenceResult(planId, lossCount + gainCount, gainCount, lossCount, assetIds);
    }

    /**
     * 关闭相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public InventoryPlanDetail close(String planId) {
        String tenantId = EamSupport.requireTenant();
        PlanRow plan = requirePlan(tenantId, planId);
        if (!"IN_PROGRESS".equals(plan.status())) {
            throw EamSupport.conflict("只有盘点中的计划可以结束，当前状态：" + plan.status());
        }
        Integer pending = jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_inventory_task
                WHERE tenant_id = ? AND plan_id = ? AND result = 'PENDING'
                """, Integer.class, tenantId, planId);
        if (pending != null && pending > 0) {
            throw ApiException.unprocessable("还有 " + pending + " 项资产未录入盘点结果");
        }
        Integer unhandled = jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_inventory_task
                WHERE tenant_id = ? AND plan_id = ? AND handled = FALSE
                """, Integer.class, tenantId, planId);
        if (unhandled != null && unhandled > 0) {
            throw ApiException.unprocessable("还有 " + unhandled + " 项盘点差异未处理");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("UPDATE eam_inventory_plan SET status = 'COMPLETED', closed_at = ?,"
                + " updated_at = ? WHERE tenant_id = ? AND id = ?", now, now, tenantId, planId);
        refreshCounts(tenantId, planId);
        audit(tenantId, "EAM_INVENTORY_PLAN_CLOSE", planId, "结束盘点计划 " + plan.planNo());
        return detail(planId);
    }

    // ---------------------------------------------------------------- 内部

    private static final String PLAN_COLUMNS = """
            id, plan_no, name, start_date, end_date, scope_department_id, scope_department_name,
            owner, status, task_count, checked_count, gain_count, loss_count, closed_at, remark,
            created_at, updated_at
            """;

    private List<AssetRow> planAssets(String tenantId, CreatePlanRequest request) {
        List<String> assetIds = request.assetIds() == null ? List.of() : request.assetIds().stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .toList();
        if (!assetIds.isEmpty()) {
            List<AssetRow> assets = new ArrayList<>();
            for (String assetId : assetIds) {
                assets.add(jdbc.query("SELECT " + assetColumns() + " FROM eam_asset"
                                + " WHERE tenant_id = ? AND id = ?", EamRepository.ASSET_MAPPER,
                        tenantId, assetId).stream().findFirst()
                        .orElseThrow(() -> ApiException.notFound("资产不存在：" + assetId)));
            }
            return assets;
        }
        StringBuilder sql = new StringBuilder("SELECT " + assetColumns() + " FROM eam_asset"
                + " WHERE tenant_id = ? AND status NOT IN ('DISPOSED', 'LOST')");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        String departmentId = EamSupport.trimToNull(request.scopeDepartmentId());
        if (departmentId != null) {
            sql.append(" AND department_id = ?");
            args.add(departmentId);
        }
        sql.append(" ORDER BY asset_no");
        return jdbc.query(sql.toString(), EamRepository.ASSET_MAPPER, args.toArray());
    }

    private String assetColumns() {
        return """
                id, asset_no, name, category_id, category_code, category_name, spec, purchase_date,
                original_cost, residual_rate, useful_life_months, depreciation_method,
                department_id, department_name, custodian_id, custodian_name, location_id,
                location_name, source_id, source_name, status, accumulated_depreciation, net_value,
                depreciated_months, last_depreciation_period, disposed_at, dispose_type, remark,
                created_at, updated_at
                """;
    }

    private void markHandled(String tenantId, String taskId, String differenceType, String operator,
                             String remark) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE eam_inventory_task SET handled = TRUE, handler = ?, handled_at = ?,
                            difference_type = ?,
                            remark = CASE WHEN CAST(? AS VARCHAR) IS NULL
                                THEN remark ELSE CAST(? AS VARCHAR) END,
                            updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                operator, now, differenceType, remark, remark, now, tenantId, taskId);
    }

    private void refreshCounts(String tenantId, String planId) {
        int taskCount = count(tenantId, planId, "1 = 1");
        int checked = count(tenantId, planId, "result <> 'PENDING'");
        int gain = count(tenantId, planId, "result = 'SURPLUS'");
        int loss = count(tenantId, planId, "result = 'MISSING'");
        jdbc.update("""
                        UPDATE eam_inventory_plan SET task_count = ?, checked_count = ?,
                            gain_count = ?, loss_count = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                taskCount, checked, gain, loss, Timestamp.from(Instant.now()), tenantId, planId);
    }

    private int count(String tenantId, String planId, String condition) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM eam_inventory_task"
                + " WHERE tenant_id = ? AND plan_id = ? AND " + condition, Integer.class, tenantId, planId);
        return value == null ? 0 : value;
    }

    private String defaultCategory(String tenantId) {
        return jdbc.query("SELECT id FROM eam_asset_category WHERE tenant_id = ? AND status = 'ACTIVE'"
                        + " ORDER BY sort_order, code LIMIT 1",
                (rs, index) -> rs.getString("id"), tenantId).stream().findFirst()
                .orElseThrow(() -> ApiException.unprocessable("缺少可用的资产分类，无法登记盘盈"));
    }

    private PlanRow requirePlan(String tenantId, String planId) {
        return jdbc.query("SELECT " + PLAN_COLUMNS + " FROM eam_inventory_plan"
                        + " WHERE tenant_id = ? AND id = ?", EamRepository.PLAN_MAPPER, tenantId, planId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("盘点计划不存在：" + planId));
    }

    private TaskRow requireTask(String tenantId, String taskId) {
        return jdbc.query("""
                        SELECT id, plan_id, asset_id, asset_no, asset_name, department_name,
                               expected_location_id, expected_location_name, actual_location_id,
                               actual_location_name, result, surplus_name, surplus_spec,
                               surplus_category_id, surplus_original_cost, difference_type, handled,
                               handler, handled_at, remark, checked_at
                        FROM eam_inventory_task WHERE tenant_id = ? AND id = ?
                        """, EamRepository.TASK_MAPPER, tenantId, taskId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("盘点任务不存在：" + taskId));
    }

    private LocationRow requireLocation(String tenantId, String locationId) {
        return jdbc.query("""
                        SELECT id, code, name, address, manager, status, 0 AS asset_count
                        FROM eam_location WHERE tenant_id = ? AND id = ?
                        """, EamRepository.LOCATION_MAPPER, tenantId, locationId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("存放地点不存在：" + locationId));
    }

    private void requireCategory(String tenantId, String categoryId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM eam_asset_category"
                + " WHERE tenant_id = ? AND id = ?", Integer.class, tenantId, categoryId);
        if (count == null || count == 0) {
            throw ApiException.notFound("资产分类不存在：" + categoryId);
        }
    }

    private String nextPlanNo(String tenantId, int year) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_inventory_plan"
                + " WHERE tenant_id = ?", Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        String candidate = "PD-" + year + "-" + String.format("%03d", sequence);
        int guard = 0;
        while (existsPlanNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "PD-" + year + "-" + String.format("%03d", sequence);
        }
        return candidate;
    }

    private boolean existsPlanNo(String tenantId, String planNo) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM eam_inventory_plan"
                + " WHERE tenant_id = ? AND plan_no = ?", Integer.class, tenantId, planNo);
        return count != null && count > 0;
    }

    private InventoryPlan toPlan(PlanRow row) {
        return new InventoryPlan(row.id(), row.planNo(), row.name(),
                EamRepository.localDateText(row.startDate()),
                EamRepository.localDateText(row.endDate()), row.scopeDepartmentId(),
                row.scopeDepartmentName(), row.owner(), row.status(), row.taskCount(),
                row.checkedCount(), row.gainCount(), row.lossCount(), EamSupport.iso(row.closedAt()),
                row.remark(), EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    private InventoryTask toTask(TaskRow row) {
        return new InventoryTask(row.id(), row.planId(), row.assetId(), row.assetNo(),
                row.assetName(), row.departmentName(), row.expectedLocationId(),
                row.expectedLocationName(), row.actualLocationId(), row.actualLocationName(),
                row.result(), row.differenceType(), row.surplusName(), row.surplusSpec(),
                row.surplusCategoryId(),
                row.surplusOriginalCost() == null ? null : EamSupport.money(row.surplusOriginalCost()),
                row.handled(), row.handler(), EamSupport.iso(row.handledAt()), row.remark(),
                EamSupport.iso(row.checkedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "eam_inventory",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
