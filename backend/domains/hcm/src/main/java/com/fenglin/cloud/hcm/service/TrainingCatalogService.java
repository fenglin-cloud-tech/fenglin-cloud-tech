package com.fenglin.cloud.hcm.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dao.TrainingMapper;
import com.fenglin.cloud.hcm.dao.TrainingRepository;
import com.fenglin.cloud.hcm.dto.HcmDtos;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Course;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CourseDetail;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CourseMaterial;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CoursePage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CourseRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Instructor;
import com.fenglin.cloud.hcm.dto.TrainingDtos.InstructorRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.MaterialRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.PlanPage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.PlanRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.PlanStatusRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Session;
import com.fenglin.cloud.hcm.dto.TrainingDtos.SessionDetail;
import com.fenglin.cloud.hcm.dto.TrainingDtos.SessionPage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.SessionRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.SessionStatusRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.TrainingPlan;
import com.fenglin.cloud.hcm.event.TrainingTopics;

/**
 * 培训与学习：课程与课件元数据、内外部讲师、培训计划与预算、班次与排课。
 * 课程封面与课件仅保存协同办公知识文章 id，不复制知识正文。
 */
@Service
public class TrainingCatalogService {

    private static final BigDecimal MAX_CREDIT_HOURS = BigDecimal.valueOf(200);
    private static final BigDecimal MAX_BUDGET = BigDecimal.valueOf(100000000);

    private final TrainingRepository repository;
    private final TrainingAccess access;
    private final HcmOrgService orgService;
    private final HcmLookup lookup;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public TrainingCatalogService(TrainingRepository repository, TrainingAccess access,
                                  HcmOrgService orgService, HcmLookup lookup,
                                  DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.repository = repository;
        this.access = access;
        this.orgService = orgService;
        this.lookup = lookup;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 课程与课件

    public CoursePage courses(String status, String category, String keyword, String page,
                              String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : TrainingSupport.requireEnum(status, TrainingSupport.COURSE_STATUSES, "status",
                null);
        if (scope.level() == HcmScope.Level.SELF) {
            resolvedStatus = "PUBLISHED";
        }
        String resolvedCategory = category == null || category.isBlank() || "ALL".equals(category)
                ? null : TrainingSupport.requireEnum(category, TrainingSupport.COURSE_CATEGORIES,
                "category", null);
        int currentPage = TrainingSupport.page(page);
        int pageSize = TrainingSupport.size(size);
        int offset = (currentPage - 1) * pageSize;
        List<TrainingRepository.CourseRow> rows = repository.findCourses(tenantId, resolvedStatus,
                resolvedCategory, keyword, pageSize, offset);
        int total = repository.countCourses(tenantId, resolvedStatus, resolvedCategory, keyword);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        return new CoursePage(rows.stream().map(row -> TrainingMapper.course(row, snapshot))
                .toList(), total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为课程标识。
     *
     * @param courseId 课程标识
     *
     * @return 相关数据
     */
    public CourseDetail course(String courseId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        TrainingRepository.CourseRow row = requireCourse(tenantId, courseId);
        if (scope.level() == HcmScope.Level.SELF && !"PUBLISHED".equals(row.status())) {
            throw ApiException.forbidden("员工自助仅可查看已发布课程");
        }
        List<CourseMaterial> materials = repository.findMaterials(tenantId, courseId).stream()
                .map(TrainingMapper::material).toList();
        return new CourseDetail(TrainingMapper.course(row, lookup.load(tenantId)), materials);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Course createCourse(CourseRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String courseNo = HcmSupport.requireText(request.courseNo(), "课程编号");
        if (repository.courseNoExists(tenantId, courseNo)) {
            throw HcmSupport.conflict("课程编号已存在：" + courseNo);
        }
        String title = HcmSupport.requireText(request.title(), "课程名称");
        String category = TrainingSupport.requireEnum(request.category(),
                TrainingSupport.COURSE_CATEGORIES, "category", "GENERAL");
        String deliveryMode = TrainingSupport.requireEnum(request.deliveryMode(),
                TrainingSupport.DELIVERY_MODES, "deliveryMode", "ONSITE");
        String provider = TrainingSupport.requireEnum(request.provider(), TrainingSupport.PROVIDERS,
                "provider", "INTERNAL");
        BigDecimal creditHours = creditHours(request.creditHours());
        String ownerEmployeeId = HcmSupport.trimToNull(request.ownerEmployeeId());
        if (ownerEmployeeId != null) {
            access.requireVisibleEmployee(tenantId, scope, ownerEmployeeId);
        }
        TrainingRepository.CourseRow row = new TrainingRepository.CourseRow(
                HcmSupport.newId("crs_"), tenantId, courseNo, title, category, deliveryMode,
                provider, creditHours, Boolean.TRUE.equals(request.compliance()), "DRAFT",
                HcmSupport.trimToNull(request.description()),
                HcmSupport.trimToNull(request.targetAudience()),
                HcmSupport.trimToNull(request.coverArticleId()), ownerEmployeeId,
                HcmSupport.operator(), Instant.now(), 0);
        repository.insertCourse(row);
        audit(tenantId, "HCM_TRAINING_COURSE_CREATE", row.id(),
                "创建培训课程 " + courseNo + "（" + title + "）");
        return TrainingMapper.course(row, lookup.load(tenantId));
    }

    /**
     * 更新相关数据，入参依次为课程标识、请求体。
     *
     * @param courseId 课程标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Course updateCourse(String courseId, CourseRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        TrainingRepository.CourseRow row = requireCourse(tenantId, courseId);
        if ("ARCHIVED".equals(row.status())) {
            throw HcmSupport.conflict("已归档课程不可修改");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String category = request.category() == null ? row.category()
                : TrainingSupport.requireEnum(request.category(), TrainingSupport.COURSE_CATEGORIES,
                "category", null);
        String deliveryMode = request.deliveryMode() == null ? row.deliveryMode()
                : TrainingSupport.requireEnum(request.deliveryMode(),
                TrainingSupport.DELIVERY_MODES, "deliveryMode", null);
        String provider = request.provider() == null ? row.provider()
                : TrainingSupport.requireEnum(request.provider(), TrainingSupport.PROVIDERS,
                "provider", null);
        BigDecimal creditHours = request.creditHours() == null ? row.creditHours()
                : creditHours(request.creditHours());
        boolean compliance = request.compliance() == null ? row.compliance()
                : request.compliance();
        String ownerEmployeeId = request.ownerEmployeeId() == null ? row.ownerEmployeeId()
                : HcmSupport.trimToNull(request.ownerEmployeeId());
        if (ownerEmployeeId != null) {
            access.requireVisibleEmployee(tenantId, scope, ownerEmployeeId);
        }
        repository.updateCourse(tenantId, courseId,
                request.title() == null ? row.title()
                        : HcmSupport.requireText(request.title(), "课程名称"),
                category, deliveryMode, provider, creditHours, compliance,
                request.description() == null ? row.description()
                        : HcmSupport.trimToNull(request.description()),
                request.targetAudience() == null ? row.targetAudience()
                        : HcmSupport.trimToNull(request.targetAudience()),
                request.coverArticleId() == null ? row.coverArticleId()
                        : HcmSupport.trimToNull(request.coverArticleId()),
                ownerEmployeeId);
        audit(tenantId, "HCM_TRAINING_COURSE_UPDATE", courseId, "更新培训课程 " + row.courseNo());
        return TrainingMapper.course(repository.findCourse(tenantId, courseId).orElseThrow(),
                lookup.load(tenantId));
    }

    /**
     * 发布相关数据，入参依次为课程标识。
     *
     * @param courseId 课程标识
     *
     * @return 相关数据
     */
    @Transactional
    public Course publishCourse(String courseId) {
        String tenantId = HcmSupport.requireTenant();
        access.manageScope(tenantId);
        TrainingRepository.CourseRow row = requireCourse(tenantId, courseId);
        TrainingSupport.checkCourseTransition(row.status(), "PUBLISHED");
        if (repository.updateCourseStatus(tenantId, courseId, row.status(), "PUBLISHED") == 0) {
            throw HcmSupport.conflict("课程状态已变化，请刷新后重试");
        }
        audit(tenantId, "HCM_TRAINING_COURSE_PUBLISH", courseId,
                "发布培训课程 " + row.courseNo());
        return TrainingMapper.course(repository.findCourse(tenantId, courseId).orElseThrow(),
                lookup.load(tenantId));
    }

    /**
     * 新增相关数据，入参依次为课程标识、请求体。
     *
     * @param courseId 课程标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CourseMaterial addMaterial(String courseId, MaterialRequest request) {
        String tenantId = HcmSupport.requireTenant();
        access.manageScope(tenantId);
        TrainingRepository.CourseRow course = requireCourse(tenantId, courseId);
        if ("ARCHIVED".equals(course.status())) {
            throw HcmSupport.conflict("已归档课程不可新增课件");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String title = HcmSupport.requireText(request.title(), "课件标题");
        String materialType = TrainingSupport.requireEnum(request.materialType(),
                TrainingSupport.MATERIAL_TYPES, "materialType", "DOC");
        String articleId = HcmSupport.trimToNull(request.articleId());
        HcmDtos.Attachment file = request.file();
        if ("LINK".equals(materialType) && articleId == null) {
            throw ApiException.badRequest("链接类课件必须引用协同办公知识文章 id");
        }
        if (file != null && file.fileName() == null) {
            throw ApiException.badRequest("课件附件必须提供文件名");
        }
        int sortOrder = request.sortOrder() == null ? course.materialCount() + 1
                : request.sortOrder();
        if (sortOrder < 1 || sortOrder > 999) {
            throw ApiException.badRequest("课件排序取值范围为 1-999");
        }
        Integer duration = request.durationMinutes();
        if (duration != null && (duration < 1 || duration > 6000)) {
            throw ApiException.badRequest("课件时长取值范围为 1-6000 分钟");
        }
        TrainingRepository.MaterialRow row = new TrainingRepository.MaterialRow(
                HcmSupport.newId("mat_"), tenantId, courseId, title, materialType, articleId,
                file == null ? null : file.fileName(), file == null ? null : file.contentType(),
                file == null ? null : file.sizeBytes(),
                file == null ? null : file.storageKey(), duration, sortOrder, Instant.now());
        repository.insertMaterial(row);
        audit(tenantId, "HCM_TRAINING_MATERIAL_ADD", row.id(),
                "为课程 " + course.courseNo() + " 新增课件 " + title);
        return TrainingMapper.material(row);
    }

    // ---------------------------------------------------------------- 讲师

    /**
     * 处理相关数据，入参依次为instructorType 入参、状态、检索关键字。
     *
     * @param instructorType instructorType 入参
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Instructor> instructors(String instructorType, String status, String keyword) {
        String tenantId = HcmSupport.requireTenant();
        access.catalogScope(tenantId);
        String type = instructorType == null || instructorType.isBlank()
                || "ALL".equals(instructorType) ? null
                : TrainingSupport.requireEnum(instructorType, TrainingSupport.INSTRUCTOR_TYPES,
                "instructorType", null);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : TrainingSupport.requireEnum(status, TrainingSupport.INSTRUCTOR_STATUSES,
                "status", null);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        return repository.findInstructors(tenantId, type, resolvedStatus, keyword).stream()
                .map(row -> TrainingMapper.instructor(row, snapshot)).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Instructor createInstructor(InstructorRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String instructorNo = HcmSupport.requireText(request.instructorNo(), "讲师编号");
        if (repository.instructorNoExists(tenantId, instructorNo)) {
            throw HcmSupport.conflict("讲师编号已存在：" + instructorNo);
        }
        String type = TrainingSupport.requireEnum(request.instructorType(),
                TrainingSupport.INSTRUCTOR_TYPES, "instructorType", "INTERNAL");
        String employeeId = HcmSupport.trimToNull(request.employeeId());
        String organization = HcmSupport.trimToNull(request.organization());
        validateInstructorSource(tenantId, scope, type, employeeId, organization);
        TrainingRepository.InstructorRow row = new TrainingRepository.InstructorRow(
                HcmSupport.newId("ins_"), tenantId, instructorNo,
                HcmSupport.requireText(request.name(), "讲师姓名"), type, employeeId,
                "INTERNAL".equals(type) ? "丰麟云创科技有限公司" : organization,
                HcmSupport.trimToNull(request.title()), HcmSupport.trimToNull(request.mobile()),
                HcmSupport.trimToNull(request.email()), HcmSupport.trimToNull(request.expertise()),
                TrainingSupport.requireEnum(request.status(), TrainingSupport.INSTRUCTOR_STATUSES,
                        "status", "ACTIVE"), Instant.now());
        repository.insertInstructor(row);
        audit(tenantId, "HCM_TRAINING_INSTRUCTOR_CREATE", row.id(),
                "新增" + ("INTERNAL".equals(type) ? "内部" : "外部") + "讲师 " + row.name());
        return TrainingMapper.instructor(row, lookup.load(tenantId));
    }

    /**
     * 更新相关数据，入参依次为instructorId 入参、请求体。
     *
     * @param instructorId instructorId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Instructor updateInstructor(String instructorId, InstructorRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        TrainingRepository.InstructorRow row = repository.findInstructor(tenantId, instructorId)
                .orElseThrow(() -> ApiException.notFound("讲师不存在：" + instructorId));
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String type = request.instructorType() == null ? row.instructorType()
                : TrainingSupport.requireEnum(request.instructorType(),
                TrainingSupport.INSTRUCTOR_TYPES, "instructorType", null);
        String employeeId = request.employeeId() == null ? row.employeeId()
                : HcmSupport.trimToNull(request.employeeId());
        String organization = request.organization() == null ? row.organization()
                : HcmSupport.trimToNull(request.organization());
        validateInstructorSource(tenantId, scope, type, employeeId, organization);
        repository.updateInstructor(tenantId, instructorId,
                request.name() == null ? row.name()
                        : HcmSupport.requireText(request.name(), "讲师姓名"),
                type, employeeId, organization,
                request.title() == null ? row.title() : HcmSupport.trimToNull(request.title()),
                request.mobile() == null ? row.mobile() : HcmSupport.trimToNull(request.mobile()),
                request.email() == null ? row.email() : HcmSupport.trimToNull(request.email()),
                request.expertise() == null ? row.expertise()
                        : HcmSupport.trimToNull(request.expertise()),
                request.status() == null ? row.status()
                        : TrainingSupport.requireEnum(request.status(),
                        TrainingSupport.INSTRUCTOR_STATUSES, "status", null));
        audit(tenantId, "HCM_TRAINING_INSTRUCTOR_UPDATE", instructorId, "更新讲师 " + row.name());
        return TrainingMapper.instructor(
                repository.findInstructor(tenantId, instructorId).orElseThrow(),
                lookup.load(tenantId));
    }

    private void validateInstructorSource(String tenantId, HcmScope scope, String type,
                                          String employeeId, String organization) {
        if ("INTERNAL".equals(type)) {
            if (employeeId == null) {
                throw ApiException.badRequest("内部讲师必须关联员工");
            }
            access.requireVisibleEmployee(tenantId, scope, employeeId);
        } else if (organization == null) {
            throw ApiException.badRequest("外部讲师必须填写所属机构");
        }
    }

    // ---------------------------------------------------------------- 计划与预算

    /**
     * 处理相关数据，入参依次为年度、状态、页码、每页条数。
     *
     * @param year 年度
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public PlanPage plans(String year, String status, String page, String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        Integer resolvedYear = year == null || year.isBlank() ? null
                : TrainingSupport.intValue(year, 0, "year", 2000, 2100);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : TrainingSupport.requireEnum(status, TrainingSupport.PLAN_STATUSES, "status", null);
        int currentPage = TrainingSupport.page(page);
        int pageSize = TrainingSupport.size(size);
        int offset = (currentPage - 1) * pageSize;
        List<TrainingRepository.PlanRow> rows = repository.findPlans(tenantId,
                scope.level().name(), scope.departmentPath(), resolvedYear, resolvedStatus,
                pageSize, offset);
        int total = repository.countPlans(tenantId, scope.level().name(), scope.departmentPath(),
                resolvedYear, resolvedStatus);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        return new PlanPage(rows.stream().map(row -> TrainingMapper.plan(row, snapshot)).toList(),
                total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    public TrainingPlan plan(String planId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        TrainingRepository.PlanRow row = requirePlan(tenantId, scope, planId);
        return TrainingMapper.plan(row, lookup.load(tenantId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TrainingPlan createPlan(PlanRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String planNo = HcmSupport.requireText(request.planNo(), "计划编号");
        if (repository.planNoExists(tenantId, planNo)) {
            throw HcmSupport.conflict("培训计划编号已存在：" + planNo);
        }
        String name = HcmSupport.requireText(request.name(), "计划名称");
        LocalDate periodStart = HcmSupport.parseDate(request.periodStart(), "periodStart");
        LocalDate periodEnd = HcmSupport.parseDate(request.periodEnd(), "periodEnd");
        if (periodStart == null || periodEnd == null) {
            throw ApiException.badRequest("培训计划起止日期不能为空");
        }
        if (periodEnd.isBefore(periodStart)) {
            throw ApiException.badRequest("培训计划结束日期不能早于开始日期");
        }
        int year = request.year() == null ? periodStart.getYear() : request.year();
        if (year < 2000 || year > 2100) {
            throw ApiException.badRequest("计划年度取值范围为 2000-2100");
        }
        String departmentId = HcmSupport.requireText(request.departmentId(), "培训归属部门");
        HcmRepository.DepartmentRow department = orgService.requireDepartment(tenantId,
                departmentId);
        if (!"ACTIVE".equals(department.status())) {
            throw ApiException.badRequest("部门已停用：" + departmentId);
        }
        if (!scope.canAccessDepartment(department.path())) {
            throw ApiException.forbidden("无权在该部门创建培训计划");
        }
        BigDecimal budget = budget(request.budgetAmount());
        String ownerEmployeeId = HcmSupport.trimToNull(request.ownerEmployeeId());
        if (ownerEmployeeId != null) {
            access.requireVisibleEmployee(tenantId, scope, ownerEmployeeId);
        }
        TrainingRepository.PlanRow row = new TrainingRepository.PlanRow(
                HcmSupport.newId("plan_"), tenantId, planNo, name, year, periodStart, periodEnd,
                departmentId, ownerEmployeeId, budget, BigDecimal.ZERO,
                TrainingSupport.requireEnum(request.currency(), Set.of("CNY", "USD", "EUR"),
                        "currency", "CNY"), "DRAFT", null, null, null,
                HcmSupport.operator(), Instant.now(), department.name());
        repository.insertPlan(row);
        audit(tenantId, "HCM_TRAINING_PLAN_CREATE", row.id(),
                "创建培训计划 " + planNo + "，预算 " + budget);
        return TrainingMapper.plan(row, lookup.load(tenantId));
    }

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
    public TrainingPlan changePlanStatus(String planId, PlanStatusRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        TrainingRepository.PlanRow row = requirePlan(tenantId, scope, planId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String target = TrainingSupport.requireEnum(request.status(),
                TrainingSupport.PLAN_STATUSES, "status", null);
        TrainingSupport.checkPlanTransition(row.status(), target);
        String comment = HcmSupport.trimToNull(request.comment());
        if ("REJECTED".equals(target) && comment == null) {
            throw ApiException.badRequest("驳回培训计划必须填写原因");
        }
        LocalDateTime approvedAt = "APPROVED".equals(target) || "REJECTED".equals(target)
                ? LocalDateTime.now() : null;
        if (repository.updatePlanStatus(tenantId, planId, row.status(), target, comment,
                approvedAt == null ? null : HcmSupport.operator(), approvedAt) == 0) {
            throw HcmSupport.conflict("培训计划状态已变化，请刷新后重试");
        }
        audit(tenantId, "HCM_TRAINING_PLAN_" + target, planId,
                "培训计划 " + row.planNo() + " 状态 " + row.status() + " → " + target);
        return TrainingMapper.plan(repository.findPlan(tenantId, planId).orElseThrow(),
                lookup.load(tenantId));
    }

    private TrainingRepository.PlanRow requirePlan(String tenantId, HcmScope scope, String planId) {
        TrainingRepository.PlanRow row = repository.findPlan(tenantId, planId)
                .orElseThrow(() -> ApiException.notFound("培训计划不存在：" + planId));
        if (!scope.isAll()) {
            Map<String, String> paths = scope.departmentPaths();
            if (!scope.canAccessDepartment(paths.get(row.departmentId()))) {
                throw ApiException.forbidden("无权访问该培训计划");
            }
        }
        return row;
    }

    // ---------------------------------------------------------------- 班次与排课

    public SessionPage sessions(String planId, String courseId, String status, String from,
                                String to, String page, String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : TrainingSupport.requireEnum(status, TrainingSupport.SESSION_STATUSES, "status",
                null);
        LocalDateTime fromAt = TrainingSupport.parseDateTime(from, "from", null);
        LocalDateTime toAt = TrainingSupport.parseDateTime(to, "to", null);
        int currentPage = TrainingSupport.page(page);
        int pageSize = TrainingSupport.size(size);
        int offset = (currentPage - 1) * pageSize;
        List<TrainingRepository.SessionRow> rows = repository.findSessions(tenantId,
                scope.level().name(), scope.departmentPath(), planId, courseId, resolvedStatus,
                fromAt, toAt, pageSize, offset);
        int total = repository.countSessions(tenantId, scope.level().name(),
                scope.departmentPath(), planId, courseId, resolvedStatus, fromAt, toAt);
        return new SessionPage(rows.stream().map(TrainingMapper::session).toList(), total,
                currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为sessionId 入参。
     *
     * @param sessionId sessionId 入参
     *
     * @return 相关数据
     */
    public SessionDetail session(String sessionId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        TrainingRepository.SessionRow row = requireSession(tenantId, scope, sessionId);
        return new SessionDetail(TrainingMapper.session(row),
                repository.findSessionEnrollments(tenantId, sessionId).stream()
                        .map(TrainingMapper::enrollment).toList(),
                repository.findAttendances(tenantId, sessionId).stream()
                        .map(TrainingMapper::attendance).toList());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Session createSession(SessionRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String sessionNo = HcmSupport.requireText(request.sessionNo(), "班次编号");
        if (repository.sessionNoExists(tenantId, sessionNo)) {
            throw HcmSupport.conflict("班次编号已存在：" + sessionNo);
        }
        String planId = HcmSupport.requireText(request.planId(), "培训计划");
        TrainingRepository.PlanRow plan = requirePlan(tenantId, scope, planId);
        if (!"APPROVED".equals(plan.status())) {
            throw HcmSupport.conflict("仅已审批通过的培训计划可排课");
        }
        String courseId = HcmSupport.requireText(request.courseId(), "课程");
        TrainingRepository.CourseRow course = requireCourse(tenantId, courseId);
        if (!"PUBLISHED".equals(course.status())) {
            throw HcmSupport.conflict("仅已发布课程可排课");
        }
        String instructorId = HcmSupport.trimToNull(request.instructorId());
        if (instructorId != null) {
            TrainingRepository.InstructorRow instructor = repository
                    .findInstructor(tenantId, instructorId)
                    .orElseThrow(() -> ApiException.badRequest("讲师不存在：" + instructorId));
            if (!"ACTIVE".equals(instructor.status())) {
                throw ApiException.badRequest("讲师已停用：" + instructorId);
            }
        }
        LocalDateTime startAt = TrainingSupport.parseDateTime(request.startAt(), "startAt");
        LocalDateTime endAt = TrainingSupport.parseDateTime(request.endAt(), "endAt");
        if (!endAt.isAfter(startAt)) {
            throw ApiException.badRequest("班次结束时间必须晚于开始时间");
        }
        int capacity = request.capacity() == null ? 30 : request.capacity();
        if (capacity < 1 || capacity > 500) {
            throw ApiException.badRequest("班次容量取值范围为 1-500");
        }
        BigDecimal cost = request.costAmount() == null ? BigDecimal.ZERO
                : request.costAmount();
        if (cost.signum() < 0) {
            throw ApiException.badRequest("班次费用不能为负数");
        }
        if (repository.consumeBudget(tenantId, planId, cost) == 0) {
            throw HcmSupport.conflict("培训计划预算不足，无法安排该班次");
        }
        TrainingRepository.SessionRow row = new TrainingRepository.SessionRow(
                HcmSupport.newId("ses_"), tenantId, sessionNo, planId, courseId, instructorId,
                request.title() == null ? course.title()
                        : HcmSupport.requireText(request.title(), "班次名称"),
                startAt, endAt, HcmSupport.trimToNull(request.location()),
                TrainingSupport.requireEnum(request.deliveryMode(), TrainingSupport.DELIVERY_MODES,
                        "deliveryMode", course.deliveryMode()),
                capacity, cost, "DRAFT", HcmSupport.trimToNull(request.scheduleNote()),
                HcmSupport.operator(), Instant.now(), plan.planNo(), course.title(), null, 0);
        repository.insertSession(row);
        audit(tenantId, "HCM_TRAINING_SESSION_CREATE", row.id(),
                "创建培训班次 " + sessionNo + "（" + row.title() + "）");
        return TrainingMapper.session(repository.findSession(tenantId, row.id()).orElseThrow());
    }

    /**
     * 处理相关数据，入参依次为sessionId 入参、请求体。
     *
     * @param sessionId sessionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Session changeSessionStatus(String sessionId, SessionStatusRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        TrainingRepository.SessionRow row = requireSession(tenantId, scope, sessionId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String target = TrainingSupport.requireEnum(request.status(),
                TrainingSupport.SESSION_STATUSES, "status", null);
        TrainingSupport.checkSessionTransition(row.status(), target);
        String note = HcmSupport.trimToNull(request.note());
        if (repository.updateSessionStatus(tenantId, sessionId, row.status(), target, note) == 0) {
            throw HcmSupport.conflict("培训班次状态已变化，请刷新后重试");
        }
        if ("COMPLETED".equals(target)) {
            publishTrainingCompleted(tenantId, row);
        }
        audit(tenantId, "HCM_TRAINING_SESSION_" + target, sessionId,
                "培训班次 " + row.sessionNo() + " 状态 " + row.status() + " → " + target);
        return TrainingMapper.session(
                repository.findSession(tenantId, sessionId).orElseThrow());
    }

    TrainingRepository.SessionRow requireSession(String tenantId, HcmScope scope,
                                                 String sessionId) {
        TrainingRepository.SessionRow row = repository.findSession(tenantId, sessionId)
                .orElseThrow(() -> ApiException.notFound("培训班次不存在：" + sessionId));
        if (!scope.isAll()) {
            TrainingRepository.PlanRow plan = repository.findPlan(tenantId, row.planId())
                    .orElse(null);
            if (plan == null || !scope.canAccessDepartment(
                    scope.departmentPaths().get(plan.departmentId()))) {
                throw ApiException.forbidden("无权访问该培训班次");
            }
        }
        return row;
    }

    TrainingRepository.CourseRow requireCourse(String tenantId, String courseId) {
        return repository.findCourse(tenantId, courseId)
                .orElseThrow(() -> ApiException.notFound("课程不存在：" + courseId));
    }

    private BigDecimal creditHours(BigDecimal value) {
        BigDecimal hours = value == null ? BigDecimal.ONE : value;
        if (hours.signum() <= 0 || hours.compareTo(MAX_CREDIT_HOURS) > 0) {
            throw ApiException.badRequest("课程学时必须大于 0 且不超过 200");
        }
        return hours;
    }

    private BigDecimal budget(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.compareTo(MAX_BUDGET) > 0) {
            throw ApiException.badRequest("培训预算必须大于 0 且不超过 1 亿元");
        }
        return value;
    }

    private void publishTrainingCompleted(String tenantId, TrainingRepository.SessionRow session) {
        List<TrainingRepository.RecordRow> records = repository.findSessionRecords(tenantId,
                session.id());
        List<Map<String, Object>> participants = new ArrayList<>();
        BigDecimal totalHours = BigDecimal.ZERO;
        int completedCount = 0;
        for (TrainingRepository.RecordRow record : records) {
            Map<String, Object> participant = new LinkedHashMap<>();
            participant.put("employeeId", record.employeeId());
            participant.put("employeeName", record.employeeName());
            participant.put("completionStatus", record.completionStatus());
            participant.put("earnedHours", record.earnedHours());
            participant.put("finalScore", record.finalScore());
            participant.put("passed", record.passed());
            participants.add(participant);
            totalHours = totalHours.add(record.earnedHours() == null
                    ? BigDecimal.ZERO : record.earnedHours());
            if ("COMPLETED".equals(record.completionStatus())) {
                completedCount++;
            }
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("sessionId", session.id());
        payload.put("sessionNo", session.sessionNo());
        payload.put("courseId", session.courseId());
        payload.put("courseTitle", session.courseTitle());
        payload.put("planId", session.planId());
        payload.put("instructorId", session.instructorId());
        payload.put("instructorName", session.instructorName());
        payload.put("participantCount", participants.size());
        payload.put("completedCount", completedCount);
        payload.put("totalEarnedHours", totalHours);
        payload.put("completedAt", Instant.now().toString());
        payload.put("participants", participants);
        eventPublisher.publish(TrainingTopics.TRAINING_COMPLETED,
                TrainingTopics.TRAINING_COMPLETED, payload);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "hcm_training",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
