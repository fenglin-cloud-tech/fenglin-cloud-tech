package com.fenglin.cloud.hcm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dao.PerfRepository;
import com.fenglin.cloud.hcm.dao.RecruitMapper;
import com.fenglin.cloud.hcm.dto.PerfDtos.Calibration;
import com.fenglin.cloud.hcm.dto.PerfDtos.CalibrationRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.Cycle;
import com.fenglin.cloud.hcm.dto.PerfDtos.CycleDetail;
import com.fenglin.cloud.hcm.dto.PerfDtos.CycleRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.CycleStatusRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.Goal;
import com.fenglin.cloud.hcm.dto.PerfDtos.GoalProgressRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.GoalRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.KeyResult;
import com.fenglin.cloud.hcm.dto.PerfDtos.KeyResultRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.Result;
import com.fenglin.cloud.hcm.dto.PerfDtos.Review;
import com.fenglin.cloud.hcm.dto.PerfDtos.ReviewRequest;
import com.fenglin.cloud.hcm.event.PerfTopics;

/**
 * 绩效与目标服务：周期状态机（DRAFT/ACTIVE/CALIBRATION/CLOSED）、目标与关键结果、
 * 自评/上级评/互评、校准与结果生成。数据范围与组织人事一致：
 * HR 管理员全租户、HR 经理本子树、员工仅本人。
 */
@Service
public class PerfService {

    private static final Set<String> PERIOD_TYPES = Set.of("ANNUAL", "HALF_YEAR", "QUARTER", "MONTH");
    private static final Set<String> SCOPE_TYPES = Set.of("ALL", "DEPARTMENT");
    private static final Set<String> CYCLE_STATUSES = Set.of("DRAFT", "ACTIVE", "CALIBRATION",
            "CLOSED");
    private static final Set<String> REVIEW_TYPES = Set.of("SELF", "MANAGER", "PEER");
    private static final Set<String> REVIEW_STATUSES = Set.of("DRAFT", "SUBMITTED");
    private static final Set<String> GOAL_STATUSES = Set.of("DRAFT", "ACTIVE", "ACHIEVED", "CLOSED");

    private final PerfRepository repository;
    private final HcmRepository hcmRepository;
    private final HcmLookup lookup;
    private final HcmScopeResolver scopeResolver;
    private final HcmOrgService orgService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public PerfService(PerfRepository repository, HcmRepository hcmRepository, HcmLookup lookup,
                       HcmScopeResolver scopeResolver, HcmOrgService orgService,
                       DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.repository = repository;
        this.hcmRepository = hcmRepository;
        this.lookup = lookup;
        this.scopeResolver = scopeResolver;
        this.orgService = orgService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 周期

    /**
     * 处理相关数据，入参依次为状态、页码、每页条数。
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public List<Cycle> cycles(String status, String page, String size) {
        String tenantId = requireTenant();
        resolveScope(tenantId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : HcmSupport.requireEnum(status, CYCLE_STATUSES, "status", null);
        int currentPage = intValue(page, 1, "page", 1, 1000);
        int pageSize = intValue(size, 20, "size", 1, 100);
        int offset = (currentPage - 1) * pageSize;
        return repository.findCycles(tenantId, resolvedStatus, pageSize, offset).stream()
                .map(row -> toCycle(tenantId, row)).toList();
    }

    /**
     * 统计相关数据，入参依次为状态。
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public long countCycles(String status) {
        String tenantId = requireTenant();
        resolveScope(tenantId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : HcmSupport.requireEnum(status, CYCLE_STATUSES, "status", null);
        return repository.countCycles(tenantId, resolvedStatus);
    }

    /**
     * 处理明细，入参依次为cycleId 入参。
     *
     * @param cycleId cycleId 入参
     *
     * @return 明细
     */
    public CycleDetail detail(String cycleId) {
        String tenantId = requireTenant();
        HcmScope scope = resolveScope(tenantId);
        PerfRepository.CycleRow cycle = requireCycle(tenantId, cycleId);
        List<Goal> goals = repository.findGoals(tenantId, cycleId, null).stream()
                .filter(row -> canView(tenantId, scope, row.employeeId(), new HashMap<>()))
                .map(row -> toGoal(tenantId, row)).toList();
        List<Review> reviews = repository.findReviews(tenantId, cycleId, null, null).stream()
                .filter(row -> canView(tenantId, scope, row.employeeId(), new HashMap<>()))
                .map(row -> toReview(tenantId, row)).toList();
        List<Calibration> calibrations = repository.findCalibrations(tenantId, cycleId).stream()
                .filter(row -> canView(tenantId, scope, row.employeeId(), new HashMap<>()))
                .map(row -> toCalibration(tenantId, row)).toList();
        List<Result> results = repository.findResults(tenantId, cycleId).stream()
                .filter(row -> canView(tenantId, scope, row.employeeId(), new HashMap<>()))
                .map(row -> toResult(tenantId, row)).toList();
        return new CycleDetail(toCycle(tenantId, cycle), goals, reviews, calibrations, results);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Cycle createCycle(CycleRequest request) {
        String tenantId = requireTenant();
        HcmScope scope = requireManageScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String code = HcmSupport.requireText(request.code(), "周期编码");
        if (repository.cycleCodeExists(tenantId, code)) {
            throw HcmSupport.conflict("绩效周期编码已存在：" + code);
        }
        String periodType = HcmSupport.requireEnum(request.periodType(), PERIOD_TYPES, "periodType",
                null);
        LocalDate periodStart = HcmSupport.parseDate(request.periodStart(), "periodStart");
        LocalDate periodEnd = HcmSupport.parseDate(request.periodEnd(), "periodEnd");
        if (periodStart == null || periodEnd == null) {
            throw ApiException.badRequest("绩效周期起止日期不能为空");
        }
        if (periodEnd.isBefore(periodStart)) {
            throw ApiException.badRequest("绩效周期结束日期不能早于开始日期");
        }
        String scopeType = HcmSupport.requireEnum(request.scopeType(), SCOPE_TYPES, "scopeType",
                "ALL");
        String scopeDepartmentId = HcmSupport.trimToNull(request.scopeDepartmentId());
        if ("DEPARTMENT".equals(scopeType)) {
            if (scopeDepartmentId == null) {
                throw ApiException.badRequest("部门范围绩效周期必须指定部门");
            }
            HcmRepository.DepartmentRow department =
                    orgService.requireDepartment(tenantId, scopeDepartmentId);
            if (!scope.canAccessDepartment(department.path())) {
                throw ApiException.forbidden("无权在该部门发起绩效周期");
            }
        } else {
            scopeDepartmentId = null;
        }
        PerfRepository.CycleRow row = new PerfRepository.CycleRow(HcmSupport.newId("perf_cycle_"),
                tenantId, code, HcmSupport.requireText(request.name(), "周期名称"), periodType,
                periodStart, periodEnd, scopeType, scopeDepartmentId, "DRAFT",
                HcmSupport.parseDate(request.selfReviewDue(), "selfReviewDue"),
                HcmSupport.parseDate(request.managerReviewDue(), "managerReviewDue"), null, null,
                Instant.now());
        repository.insertCycle(row);
        audit(tenantId, "PERF_CYCLE_CREATE", row.id(), "创建绩效周期 " + code + "（" + row.name() + "）");
        return toCycle(tenantId, row);
    }

    /**
     * 更新相关数据，入参依次为cycleId 入参、请求体。
     *
     * @param cycleId cycleId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Cycle updateCycle(String cycleId, CycleRequest request) {
        String tenantId = requireTenant();
        HcmScope scope = requireManageScope(tenantId);
        PerfRepository.CycleRow row = requireCycle(tenantId, cycleId);
        if (!"DRAFT".equals(row.status())) {
            throw HcmSupport.conflict("仅草稿状态的绩效周期可修改");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        LocalDate periodStart = request.periodStart() == null ? row.periodStart()
                : HcmSupport.parseDate(request.periodStart(), "periodStart");
        LocalDate periodEnd = request.periodEnd() == null ? row.periodEnd()
                : HcmSupport.parseDate(request.periodEnd(), "periodEnd");
        if (periodEnd.isBefore(periodStart)) {
            throw ApiException.badRequest("绩效周期结束日期不能早于开始日期");
        }
        String scopeType = request.scopeType() == null ? row.scopeType()
                : HcmSupport.requireEnum(request.scopeType(), SCOPE_TYPES, "scopeType", null);
        String scopeDepartmentId = request.scopeDepartmentId() == null ? row.scopeDepartmentId()
                : HcmSupport.trimToNull(request.scopeDepartmentId());
        if ("DEPARTMENT".equals(scopeType)) {
            if (scopeDepartmentId == null) {
                throw ApiException.badRequest("部门范围绩效周期必须指定部门");
            }
            HcmRepository.DepartmentRow department =
                    orgService.requireDepartment(tenantId, scopeDepartmentId);
            if (!scope.canAccessDepartment(department.path())) {
                throw ApiException.forbidden("无权指定该部门");
            }
        } else {
            scopeDepartmentId = null;
        }
        repository.updateCycle(tenantId, cycleId,
                request.name() == null ? row.name() : HcmSupport.requireText(request.name(), "周期名称"),
                periodStart, periodEnd, scopeType, scopeDepartmentId,
                request.selfReviewDue() == null ? row.selfReviewDue()
                        : HcmSupport.parseDate(request.selfReviewDue(), "selfReviewDue"),
                request.managerReviewDue() == null ? row.managerReviewDue()
                        : HcmSupport.parseDate(request.managerReviewDue(), "managerReviewDue"));
        audit(tenantId, "PERF_CYCLE_UPDATE", cycleId, "更新绩效周期 " + row.code());
        return toCycle(tenantId, requireCycle(tenantId, cycleId));
    }

    /**
     * 处理相关数据，入参依次为cycleId 入参、请求体。
     *
     * @param cycleId cycleId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Cycle changeCycleStatus(String cycleId, CycleStatusRequest request) {
        String tenantId = requireTenant();
        HcmScope scope = requireManageScope(tenantId);
        PerfRepository.CycleRow cycle = requireCycle(tenantId, cycleId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String target = HcmSupport.requireEnum(request.status(), CYCLE_STATUSES, "status", null);
        if ("CLOSED".equals(target) && !TenantContext.hasPermission("hcm:perf:close")
                && !TenantContext.isPlatformAdmin()) {
            throw ApiException.forbidden("缺少 hcm:perf:close 权限，不能关闭绩效周期");
        }
        checkCycleTransition(cycle.status(), target);
        LocalDateTime now = LocalDateTime.now();
        String operator = HcmSupport.operator();
        if (repository.updateCycleStatus(tenantId, cycleId, cycle.status(), target,
                "CLOSED".equals(target) ? now : null, "CLOSED".equals(target) ? operator : null) == 0) {
            throw HcmSupport.conflict("绩效周期状态已变化，请刷新后重试");
        }
        if ("CLOSED".equals(target)) {
            closeCycle(tenantId, cycle, scope, now);
        }
        audit(tenantId, "PERF_CYCLE_" + target, cycleId,
                "绩效周期 " + cycle.code() + " 状态 " + cycle.status() + " → " + target);
        return toCycle(tenantId, requireCycle(tenantId, cycleId));
    }

    // ---------------------------------------------------------------- 目标

    /**
     * 处理相关数据，入参依次为cycleId 入参、员工标识。
     *
     * @param cycleId cycleId 入参
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public List<Goal> goals(String cycleId, String employeeId) {
        String tenantId = requireTenant();
        HcmScope scope = resolveScope(tenantId);
        requireCycle(tenantId, cycleId);
        String resolvedEmployeeId = HcmSupport.trimToNull(employeeId);
        if (resolvedEmployeeId != null) {
            requireVisibleEmployee(tenantId, scope, resolvedEmployeeId);
        }
        Map<String, Boolean> visibility = new HashMap<>();
        return repository.findGoals(tenantId, cycleId, resolvedEmployeeId).stream()
                .filter(row -> canView(tenantId, scope, row.employeeId(), visibility))
                .map(row -> toGoal(tenantId, row)).toList();
    }

    /**
     * 创建相关数据，入参依次为cycleId 入参、请求体。
     *
     * @param cycleId cycleId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Goal createGoal(String cycleId, GoalRequest request) {
        String tenantId = requireTenant();
        HcmScope scope = resolveScope(tenantId);
        PerfRepository.CycleRow cycle = requireCycle(tenantId, cycleId);
        if (!"ACTIVE".equals(cycle.status())) {
            throw HcmSupport.conflict("仅进行中的绩效周期可新增目标");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String employeeId = HcmSupport.requireText(request.employeeId(), "目标所属员工");
        requireVisibleEmployee(tenantId, scope, employeeId);
        if (scope.level() == HcmScope.Level.SELF
                && !employeeId.equals(currentEmployeeId(tenantId))) {
            throw ApiException.forbidden("员工自助只能维护本人目标");
        }
        BigDecimal weight = percent(request.weight(), new BigDecimal("100"), "weight");
        BigDecimal progress = percent(request.progress(), BigDecimal.ZERO, "progress");
        String status = request.status() == null ? "ACTIVE"
                : HcmSupport.requireEnum(request.status(), GOAL_STATUSES, "status", null);
        PerfRepository.GoalRow row = new PerfRepository.GoalRow(HcmSupport.newId("goal_"), tenantId,
                cycleId, employeeId, HcmSupport.requireText(request.objective(), "目标"),
                HcmSupport.trimToNull(request.category()), weight, progress, status,
                Instant.now());
        repository.insertGoal(row);
        saveKeyResults(tenantId, row.id(), request.keyResults());
        audit(tenantId, "PERF_GOAL_CREATE", row.id(),
                "为员工 " + employeeId + " 新增绩效目标：" + row.objective());
        return toGoal(tenantId, row);
    }

    /**
     * 更新相关数据，入参依次为goalId 入参、请求体。
     *
     * @param goalId goalId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Goal updateGoal(String goalId, GoalRequest request) {
        String tenantId = requireTenant();
        HcmScope scope = resolveScope(tenantId);
        PerfRepository.GoalRow row = requireGoal(tenantId, goalId);
        PerfRepository.CycleRow cycle = requireCycle(tenantId, row.cycleId());
        if ("CLOSED".equals(cycle.status())) {
            throw HcmSupport.conflict("绩效周期已关闭，目标不可修改");
        }
        requireWritableGoal(tenantId, scope, row);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        repository.updateGoal(tenantId, goalId,
                request.objective() == null ? row.objective()
                        : HcmSupport.requireText(request.objective(), "目标"),
                request.category() == null ? row.category()
                        : HcmSupport.trimToNull(request.category()),
                percent(request.weight(), row.weight(), "weight"),
                percent(request.progress(), row.progress(), "progress"),
                request.status() == null ? row.status()
                        : HcmSupport.requireEnum(request.status(), GOAL_STATUSES, "status", null));
        if (request.keyResults() != null) {
            repository.deleteKeyResults(tenantId, goalId);
            saveKeyResults(tenantId, goalId, request.keyResults());
        }
        audit(tenantId, "PERF_GOAL_UPDATE", goalId, "更新绩效目标：" + row.objective());
        return toGoal(tenantId, requireGoal(tenantId, goalId));
    }

    /**
     * 更新相关数据，入参依次为goalId 入参、请求体。
     *
     * @param goalId goalId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Goal updateProgress(String goalId, GoalProgressRequest request) {
        String tenantId = requireTenant();
        HcmScope scope = resolveScope(tenantId);
        PerfRepository.GoalRow row = requireGoal(tenantId, goalId);
        PerfRepository.CycleRow cycle = requireCycle(tenantId, row.cycleId());
        if ("CLOSED".equals(cycle.status())) {
            throw HcmSupport.conflict("绩效周期已关闭，目标进度不可更新");
        }
        requireWritableGoal(tenantId, scope, row);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        BigDecimal progress = percent(request.progress(), row.progress(), "progress");
        String status = request.status() == null ? row.status()
                : HcmSupport.requireEnum(request.status(), GOAL_STATUSES, "status", null);
        repository.updateGoalProgress(tenantId, goalId, progress, status);
        if (request.keyResults() != null) {
            repository.deleteKeyResults(tenantId, goalId);
            saveKeyResults(tenantId, goalId, request.keyResults());
        }
        audit(tenantId, "PERF_GOAL_PROGRESS", goalId, "更新目标进度至 " + progress + "%");
        return toGoal(tenantId, requireGoal(tenantId, goalId));
    }

    private void saveKeyResults(String tenantId, String goalId, List<KeyResultRequest> requests) {
        if (requests == null) {
            return;
        }
        for (KeyResultRequest request : requests) {
            if (request == null) {
                continue;
            }
            repository.insertKeyResult(new PerfRepository.KeyResultRow(HcmSupport.newId("kr_"),
                    tenantId, goalId, HcmSupport.requireText(request.title(), "关键结果"),
                    request.targetValue(), request.currentValue(),
                    HcmSupport.trimToNull(request.unit()),
                    percent(request.weight(), BigDecimal.ZERO, "keyResult.weight"),
                    percent(request.progress(), BigDecimal.ZERO, "keyResult.progress")));
        }
    }

    // ---------------------------------------------------------------- 评价

    /**
     * 处理相关数据，入参依次为cycleId 入参、员工标识、审阅。
     *
     * @param cycleId cycleId 入参
     *
     * @param employeeId 员工标识
     *
     * @param reviewType 审阅
     *
     * @return 相关数据
     */
    public List<Review> reviews(String cycleId, String employeeId, String reviewType) {
        String tenantId = requireTenant();
        HcmScope scope = resolveScope(tenantId);
        requireCycle(tenantId, cycleId);
        String resolvedEmployeeId = HcmSupport.trimToNull(employeeId);
        if (resolvedEmployeeId != null) {
            requireVisibleEmployee(tenantId, scope, resolvedEmployeeId);
        }
        String resolvedType = HcmSupport.trimToNull(reviewType) == null ? null
                : HcmSupport.requireEnum(reviewType, REVIEW_TYPES, "reviewType", null);
        Map<String, Boolean> visibility = new HashMap<>();
        return repository.findReviews(tenantId, cycleId, resolvedEmployeeId, resolvedType).stream()
                .filter(row -> canView(tenantId, scope, row.employeeId(), visibility))
                .map(row -> toReview(tenantId, row)).toList();
    }

    /**
     * 提交审阅，入参依次为cycleId 入参、请求体。
     *
     * @param cycleId cycleId 入参
     *
     * @param request 请求体
     *
     * @return 审阅
     */
    @Transactional
    public Review submitReview(String cycleId, ReviewRequest request) {
        String tenantId = requireTenant();
        HcmScope scope = resolveScope(tenantId);
        PerfRepository.CycleRow cycle = requireCycle(tenantId, cycleId);
        if ("CLOSED".equals(cycle.status())) {
            throw HcmSupport.conflict("绩效周期已关闭，不能提交评价");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String employeeId = HcmSupport.requireText(request.employeeId(), "评价对象");
        requireVisibleEmployee(tenantId, scope, employeeId);
        String reviewType = HcmSupport.requireEnum(request.reviewType(), REVIEW_TYPES,
                "reviewType", null);
        String selfEmployeeId = currentEmployeeId(tenantId);
        String reviewerEmployeeId;
        if ("SELF".equals(reviewType)) {
            if (selfEmployeeId == null || !selfEmployeeId.equals(employeeId)) {
                throw ApiException.forbidden("自评只能由员工本人提交");
            }
            reviewerEmployeeId = employeeId;
        } else {
            if (scope.level() == HcmScope.Level.SELF) {
                throw ApiException.forbidden("员工自助不能提交上级评或互评");
            }
            reviewerEmployeeId = HcmSupport.trimToNull(request.reviewerEmployeeId()) == null
                    ? selfEmployeeId : request.reviewerEmployeeId().trim();
            if (reviewerEmployeeId == null) {
                throw ApiException.badRequest("评价人不能为空");
            }
            requireVisibleEmployee(tenantId, scope, reviewerEmployeeId);
            if ("MANAGER".equals(reviewType)) {
                HcmRepository.EmployeeRow employee = requireVisibleEmployee(tenantId, scope,
                        employeeId);
                if (!reviewerEmployeeId.equals(employee.managerId())) {
                    throw ApiException.forbidden("上级评必须由该员工的直属上级提交");
                }
            }
        }
        boolean submit = request.submit() == null || request.submit();
        BigDecimal score = request.score();
        if (submit && score == null) {
            throw ApiException.badRequest("提交评价必须填写评分");
        }
        if (score != null) {
            score = percent(score, null, "score");
        }
        String grade = HcmSupport.trimToNull(request.grade());
        if (grade == null && score != null) {
            grade = grade(score);
        }
        String status = submit ? "SUBMITTED" : "DRAFT";
        LocalDateTime submittedAt = submit ? LocalDateTime.now() : null;
        String comment = HcmSupport.trimToNull(request.comment());

        PerfRepository.ReviewRow existing = repository.findReviewBySource(tenantId, cycleId,
                employeeId, reviewType, reviewerEmployeeId).orElse(null);
        if (existing == null) {
            PerfRepository.ReviewRow row = new PerfRepository.ReviewRow(HcmSupport.newId("review_"),
                    tenantId, cycleId, employeeId, reviewerEmployeeId, reviewType, score, grade,
                    comment, status, submittedAt, Instant.now());
            repository.insertReview(row);
            audit(tenantId, "PERF_REVIEW_SUBMIT", row.id(),
                    "提交 " + reviewType + " 评价，对象=" + employeeId + "，评分=" + score);
            return toReview(tenantId, row);
        }
        if ("SUBMITTED".equals(existing.status())) {
            throw HcmSupport.conflict("该评价已提交，不能重复提交");
        }
        repository.updateReview(tenantId, existing.id(), score, grade, comment, status, submittedAt);
        audit(tenantId, "PERF_REVIEW_SUBMIT", existing.id(),
                "更新并提交 " + reviewType + " 评价，对象=" + employeeId + "，评分=" + score);
        return toReview(tenantId, repository.findReview(tenantId, existing.id()).orElseThrow());
    }

    // ---------------------------------------------------------------- 校准与结果

    /**
     * 处理相关数据，入参依次为cycleId 入参、请求体。
     *
     * @param cycleId cycleId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Calibration calibrate(String cycleId, CalibrationRequest request) {
        String tenantId = requireTenant();
        HcmScope scope = requireManageScope(tenantId);
        PerfRepository.CycleRow cycle = requireCycle(tenantId, cycleId);
        if (!"CALIBRATION".equals(cycle.status())) {
            throw HcmSupport.conflict("仅校准阶段的绩效周期可执行校准");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String employeeId = HcmSupport.requireText(request.employeeId(), "校准对象");
        requireVisibleEmployee(tenantId, scope, employeeId);
        BigDecimal calibratedScore = percent(request.calibratedScore(), null, "calibratedScore");
        BigDecimal originalScore = repository.findReviews(tenantId, cycleId, employeeId, null)
                .stream()
                .filter(row -> "SUBMITTED".equals(row.status()))
                .filter(row -> "MANAGER".equals(row.reviewType()) || "SELF".equals(row.reviewType()))
                .sorted((left, right) -> "MANAGER".equals(left.reviewType()) ? -1
                        : "MANAGER".equals(right.reviewType()) ? 1 : 0)
                .map(PerfRepository.ReviewRow::score)
                .filter(Objects::nonNull)
                .findFirst().orElse(null);
        String calibratedGrade = HcmSupport.trimToNull(request.grade()) == null
                ? grade(calibratedScore) : request.grade().trim();
        PerfRepository.CalibrationRow row = new PerfRepository.CalibrationRow(
                HcmSupport.newId("cal_"), tenantId, cycleId, employeeId, HcmSupport.operator(),
                originalScore, calibratedScore, originalScore == null ? null : grade(originalScore),
                calibratedGrade, HcmSupport.trimToNull(request.comment()), Instant.now());
        repository.insertCalibration(row);
        audit(tenantId, "PERF_CALIBRATION", row.id(),
                "校准员工 " + employeeId + " 绩效分 " + originalScore + " → " + calibratedScore);
        return toCalibration(tenantId, row);
    }

    /**
     * 处理相关数据，入参依次为cycleId 入参。
     *
     * @param cycleId cycleId 入参
     *
     * @return 相关数据
     */
    public List<Result> results(String cycleId) {
        String tenantId = requireTenant();
        HcmScope scope = resolveScope(tenantId);
        requireCycle(tenantId, cycleId);
        Map<String, Boolean> visibility = new HashMap<>();
        return repository.findResults(tenantId, cycleId).stream()
                .filter(row -> canView(tenantId, scope, row.employeeId(), visibility))
                .map(row -> toResult(tenantId, row)).toList();
    }

    private void closeCycle(String tenantId, PerfRepository.CycleRow cycle, HcmScope scope,
                            LocalDateTime closedAt) {
        Map<String, PerfRepository.CalibrationRow> calibrations = new LinkedHashMap<>();
        for (PerfRepository.CalibrationRow row : repository.findCalibrations(tenantId, cycle.id())) {
            calibrations.put(row.employeeId(), row);
        }
        Map<String, PerfRepository.ReviewRow> selfReviews = new LinkedHashMap<>();
        Map<String, PerfRepository.ReviewRow> managerReviews = new LinkedHashMap<>();
        for (PerfRepository.ReviewRow row : repository.findReviews(tenantId, cycle.id(), null, null)) {
            if (!"SUBMITTED".equals(row.status())) {
                continue;
            }
            if ("SELF".equals(row.reviewType())) {
                selfReviews.put(row.employeeId(), row);
            } else if ("MANAGER".equals(row.reviewType())) {
                managerReviews.put(row.employeeId(), row);
            }
        }
        Set<String> employeeIds = new LinkedHashSet<>();
        repository.findGoals(tenantId, cycle.id(), null)
                .forEach(row -> employeeIds.add(row.employeeId()));
        employeeIds.addAll(selfReviews.keySet());
        employeeIds.addAll(managerReviews.keySet());
        Map<String, Integer> distribution = new LinkedHashMap<>();
        int count = 0;
        for (String employeeId : employeeIds) {
            PerfRepository.ReviewRow self = selfReviews.get(employeeId);
            PerfRepository.ReviewRow manager = managerReviews.get(employeeId);
            PerfRepository.CalibrationRow calibration = calibrations.get(employeeId);
            BigDecimal selfScore = self == null ? null : self.score();
            BigDecimal managerScore = manager == null ? null : manager.score();
            BigDecimal finalScore = calibration != null ? calibration.calibratedScore()
                    : managerScore != null ? managerScore : selfScore;
            if (finalScore == null) {
                continue;
            }
            String grade = calibration != null && calibration.calibratedGrade() != null
                    ? calibration.calibratedGrade() : grade(finalScore);
            String bucket = bucket(grade);
            repository.upsertResult(new PerfRepository.ResultRow(tenantId, cycle.id(), employeeId,
                    selfScore, managerScore, finalScore, grade, bucket, Instant.now()));
            distribution.merge(grade, 1, Integer::sum);
            count++;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("cycleId", cycle.id());
        payload.put("cycleCode", cycle.code());
        payload.put("cycleName", cycle.name());
        payload.put("periodStart", cycle.periodStart().toString());
        payload.put("periodEnd", cycle.periodEnd().toString());
        payload.put("employeeCount", count);
        payload.put("gradeDistribution", distribution);
        payload.put("closedBy", HcmSupport.operator());
        payload.put("closedAt", closedAt.toString());
        eventPublisher.publish(PerfTopics.CYCLE_CLOSED, PerfTopics.CYCLE_CLOSED, payload);
    }

    // ---------------------------------------------------------------- 内部

    private String requireTenant() {
        return HcmSupport.requireTenant();
    }

    private HcmScope resolveScope(String tenantId) {
        return scopeResolver.resolve(tenantId);
    }

    private HcmScope requireManageScope(String tenantId) {
        HcmScope scope = resolveScope(tenantId);
        if (scope.level() == HcmScope.Level.SELF) {
            throw ApiException.forbidden("员工自助无权维护绩效周期");
        }
        return scope;
    }

    private PerfRepository.CycleRow requireCycle(String tenantId, String cycleId) {
        return repository.findCycle(tenantId, cycleId)
                .orElseThrow(() -> ApiException.notFound("绩效周期不存在：" + cycleId));
    }

    private PerfRepository.GoalRow requireGoal(String tenantId, String goalId) {
        return repository.findGoal(tenantId, goalId)
                .orElseThrow(() -> ApiException.notFound("绩效目标不存在：" + goalId));
    }

    private HcmRepository.EmployeeRow requireVisibleEmployee(String tenantId, HcmScope scope,
                                                             String employeeId) {
        HcmRepository.EmployeeRow row = hcmRepository.findEmployee(tenantId, employeeId)
                .orElseThrow(() -> ApiException.notFound("员工不存在：" + employeeId));
        if (!scope.canView(row)) {
            throw ApiException.forbidden("无权访问该员工的绩效数据");
        }
        return row;
    }

    private void requireWritableGoal(String tenantId, HcmScope scope,
                                     PerfRepository.GoalRow goal) {
        if (scope.level() == HcmScope.Level.SELF) {
            String selfEmployeeId = currentEmployeeId(tenantId);
            if (selfEmployeeId == null || !selfEmployeeId.equals(goal.employeeId())) {
                throw ApiException.forbidden("员工自助只能维护本人目标");
            }
            return;
        }
        requireVisibleEmployee(tenantId, scope, goal.employeeId());
    }

    private boolean canView(String tenantId, HcmScope scope, String employeeId,
                            Map<String, Boolean> cache) {
        if (scope.isAll()) {
            return true;
        }
        return cache.computeIfAbsent(employeeId, id -> hcmRepository.findEmployee(tenantId, id)
                .map(scope::canView).orElse(false));
    }

    private String currentEmployeeId(String tenantId) {
        return hcmRepository.findEmployeeByIamUser(tenantId, TenantContext.userId())
                .map(HcmRepository.EmployeeRow::id).orElse(null);
    }

    private static void checkCycleTransition(String from, String to) {
        boolean allowed = switch (from) {
            case "DRAFT" -> "ACTIVE".equals(to);
            case "ACTIVE" -> "CALIBRATION".equals(to);
            case "CALIBRATION" -> "CLOSED".equals(to);
            default -> false;
        };
        if (!allowed) {
            throw HcmSupport.conflict("绩效周期状态不允许从 " + from + " 变更为 " + to);
        }
    }

    private static BigDecimal percent(BigDecimal value, BigDecimal fallback, String field) {
        BigDecimal resolved = value == null ? fallback : value;
        if (resolved == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        if (resolved.signum() < 0 || resolved.compareTo(new BigDecimal("100")) > 0) {
            throw ApiException.badRequest(field + " 取值范围为 0-100");
        }
        return resolved.setScale(2, RoundingMode.HALF_UP);
    }

    static String grade(BigDecimal score) {
        if (score == null) {
            return null;
        }
        if (score.compareTo(new BigDecimal("90")) >= 0) {
            return "A";
        }
        if (score.compareTo(new BigDecimal("80")) >= 0) {
            return "B";
        }
        if (score.compareTo(new BigDecimal("70")) >= 0) {
            return "C";
        }
        return "D";
    }

    static String bucket(String grade) {
        return switch (grade == null ? "" : grade) {
            case "A" -> "TOP";
            case "B" -> "CORE";
            case "C" -> "DEVELOP";
            default -> "IMPROVE";
        };
    }

    private static int intValue(String value, int fallback, String field, int min, int max) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(field + " 必须为整数：" + value);
        }
        if (parsed < min || parsed > max) {
            throw ApiException.badRequest(field + " 取值范围为 " + min + "-" + max);
        }
        return parsed;
    }

    // ---------------------------------------------------------------- 映射

    private Cycle toCycle(String tenantId, PerfRepository.CycleRow row) {
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        String departmentName = row.scopeDepartmentId() == null ? null
                : RecruitMapper.departmentName(row.scopeDepartmentId(), snapshot);
        return new Cycle(row.id(), row.code(), row.name(), row.periodType(),
                row.periodStart().toString(), row.periodEnd().toString(), row.scopeType(),
                row.scopeDepartmentId(), departmentName, row.status(),
                row.selfReviewDue() == null ? null : row.selfReviewDue().toString(),
                row.managerReviewDue() == null ? null : row.managerReviewDue().toString(),
                row.closedAt() == null ? null : row.closedAt().toString(), row.closedBy(),
                repository.countGoals(tenantId, row.id()), repository.countReviews(tenantId, row.id()),
                row.createdAt() == null ? null : row.createdAt().toString());
    }

    private Goal toGoal(String tenantId, PerfRepository.GoalRow row) {
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        List<KeyResult> keyResults = repository.findKeyResults(tenantId, row.id()).stream()
                .map(keyResult -> new KeyResult(keyResult.id(), keyResult.title(),
                        keyResult.targetValue(), keyResult.currentValue(), keyResult.unit(),
                        keyResult.weight(), keyResult.progress()))
                .toList();
        return new Goal(row.id(), row.cycleId(), row.employeeId(),
                RecruitMapper.employeeName(row.employeeId(), snapshot), row.objective(),
                row.category(), row.weight(), row.progress(), row.status(), keyResults,
                row.createdAt() == null ? null : row.createdAt().toString());
    }

    private Review toReview(String tenantId, PerfRepository.ReviewRow row) {
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        return new Review(row.id(), row.cycleId(), row.employeeId(),
                RecruitMapper.employeeName(row.employeeId(), snapshot), row.reviewerEmployeeId(),
                RecruitMapper.employeeName(row.reviewerEmployeeId(), snapshot), row.reviewType(),
                row.score(), row.grade(), row.comment(), row.status(),
                row.submittedAt() == null ? null : row.submittedAt().toString(),
                row.createdAt() == null ? null : row.createdAt().toString());
    }

    private Calibration toCalibration(String tenantId, PerfRepository.CalibrationRow row) {
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        return new Calibration(row.id(), row.cycleId(), row.employeeId(),
                RecruitMapper.employeeName(row.employeeId(), snapshot), row.calibratedBy(),
                row.originalScore(), row.calibratedScore(), row.originalGrade(),
                row.calibratedGrade(), row.comment(),
                row.createdAt() == null ? null : row.createdAt().toString());
    }

    private Result toResult(String tenantId, PerfRepository.ResultRow row) {
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        return new Result(row.employeeId(), RecruitMapper.employeeName(row.employeeId(), snapshot),
                row.selfScore(), row.managerScore(), row.finalScore(), row.grade(), row.bucket(),
                row.createdAt() == null ? null : row.createdAt().toString());
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "hcm_performance",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
