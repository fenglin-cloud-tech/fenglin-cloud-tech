package com.fenglin.cloud.hcm.service;

import java.time.Instant;
import java.time.LocalDateTime;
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
import com.fenglin.cloud.hcm.dao.RecruitMapper;
import com.fenglin.cloud.hcm.dao.RecruitRepository;
import com.fenglin.cloud.hcm.dto.HcmDtos.Attachment;
import com.fenglin.cloud.hcm.dto.RecruitDtos;
import com.fenglin.cloud.hcm.dto.RecruitDtos.CandidateDetail;
import com.fenglin.cloud.hcm.dto.RecruitDtos.CandidatePage;
import com.fenglin.cloud.hcm.dto.RecruitDtos.CandidateRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.CandidateStageRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Interview;
import com.fenglin.cloud.hcm.dto.RecruitDtos.InterviewFeedbackRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.InterviewRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Requisition;
import com.fenglin.cloud.hcm.dto.RecruitDtos.RequisitionPage;
import com.fenglin.cloud.hcm.dto.RecruitDtos.RequisitionRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.RequisitionStatusRequest;
import com.fenglin.cloud.hcm.event.RecruitTopics;

/**
 * 招聘与人才服务：招聘需求状态机、候选人阶段推进、面试安排与反馈。
 * 数据范围与组织人事一致：HR 管理员全租户、HR 经理本子树；员工自助不可见招聘数据。
 */
@Service
public class RecruitService {

    private static final Set<String> EMPLOYMENT_TYPES =
            Set.of("FULL_TIME", "PART_TIME", "INTERN", "DISPATCH");

    private final RecruitRepository repository;
    private final HcmRepository hcmRepository;
    private final HcmLookup lookup;
    private final HcmScopeResolver scopeResolver;
    private final HcmOrgService orgService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public RecruitService(RecruitRepository repository, HcmRepository hcmRepository,
                          HcmLookup lookup, HcmScopeResolver scopeResolver,
                          HcmOrgService orgService, DomainEventPublisher eventPublisher,
                          AuditClient auditClient) {
        this.repository = repository;
        this.hcmRepository = hcmRepository;
        this.lookup = lookup;
        this.scopeResolver = scopeResolver;
        this.orgService = orgService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 招聘需求

    public RequisitionPage requisitions(String status, String departmentId, String keyword,
                                        String page, String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : RecruitSupport.requireEnum(status, RecruitSupport.REQUISITION_STATUSES,
                "status", null);
        int currentPage = RecruitSupport.page(page);
        int pageSize = RecruitSupport.size(size);
        int offset = (currentPage - 1) * pageSize;
        String level = scope.level().name();
        List<RecruitRepository.RequisitionRow> rows = repository.findRequisitions(tenantId, level,
                scope.departmentPath(), resolvedStatus, departmentId, keyword, pageSize, offset);
        int total = repository.countRequisitions(tenantId, level, scope.departmentPath(),
                resolvedStatus, departmentId, keyword);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        return new RequisitionPage(rows.stream()
                .map(row -> RecruitMapper.requisition(row, snapshot)).toList(),
                total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为requisitionId 入参。
     *
     * @param requisitionId requisitionId 入参
     *
     * @return 相关数据
     */
    public Requisition requisition(String requisitionId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        RecruitRepository.RequisitionRow row = requireRequisition(tenantId, scope, requisitionId);
        return RecruitMapper.requisition(row, lookup.load(tenantId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Requisition createRequisition(RequisitionRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String departmentId = HcmSupport.requireText(request.departmentId(), "部门");
        String positionId = HcmSupport.requireText(request.positionId(), "岗位");
        requireWritableDepartment(tenantId, scope, departmentId);
        requireActivePosition(tenantId, positionId);
        String requisitionNo = HcmSupport.requireText(request.requisitionNo(), "需求编号");
        if (repository.requisitionNoExists(tenantId, requisitionNo)) {
            throw HcmSupport.conflict("招聘需求编号已存在：" + requisitionNo);
        }
        String title = HcmSupport.requireText(request.title(), "岗位名称");
        int headcount = request.headcount() == null ? 1 : request.headcount();
        if (headcount < 1 || headcount > 999) {
            throw ApiException.badRequest("编制人数取值范围为 1-999");
        }
        String employmentType = RecruitSupport.requireEnum(request.employmentType(),
                EMPLOYMENT_TYPES, "employmentType", "FULL_TIME");
        String ownerEmployeeId = HcmSupport.trimToNull(request.ownerEmployeeId());
        requireVisibleEmployeeIfPresent(tenantId, scope, ownerEmployeeId);

        RecruitRepository.RequisitionRow row = new RecruitRepository.RequisitionRow(
                HcmSupport.newId("rq_"), tenantId, requisitionNo, title, departmentId, positionId,
                headcount, 0, employmentType, "DRAFT", ownerEmployeeId,
                HcmSupport.trimToNull(request.description()), null, null, HcmSupport.operator(),
                Instant.now());
        repository.insertRequisition(row);
        audit(tenantId, "RECRUIT_REQUISITION_CREATE", row.id(),
                "创建招聘需求 " + requisitionNo + "（" + title + "），编制 " + headcount + " 人");
        return RecruitMapper.requisition(row, lookup.load(tenantId));
    }

    /**
     * 更新相关数据，入参依次为requisitionId 入参、请求体。
     *
     * @param requisitionId requisitionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Requisition updateRequisition(String requisitionId, RequisitionRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        RecruitRepository.RequisitionRow row = requireRequisition(tenantId, scope, requisitionId);
        if ("CLOSED".equals(row.status())) {
            throw HcmSupport.conflict("已关闭的招聘需求不可修改");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        if (request.departmentId() != null && !request.departmentId().equals(row.departmentId())) {
            throw ApiException.badRequest("招聘需求创建后不允许变更部门");
        }
        int headcount = request.headcount() == null ? row.headcount() : request.headcount();
        if (headcount < 1 || headcount > 999) {
            throw ApiException.badRequest("编制人数取值范围为 1-999");
        }
        if (headcount < row.filledCount()) {
            throw HcmSupport.conflict("编制人数不能小于已到岗人数 " + row.filledCount());
        }
        String employmentType = request.employmentType() == null ? row.employmentType()
                : RecruitSupport.requireEnum(request.employmentType(), EMPLOYMENT_TYPES,
                "employmentType", null);
        String ownerEmployeeId = request.ownerEmployeeId() == null ? row.ownerEmployeeId()
                : HcmSupport.trimToNull(request.ownerEmployeeId());
        requireVisibleEmployeeIfPresent(tenantId, scope, ownerEmployeeId);
        repository.updateRequisition(tenantId, requisitionId,
                request.title() == null ? row.title() : HcmSupport.requireText(request.title(), "岗位名称"),
                headcount, employmentType, ownerEmployeeId,
                request.description() == null ? row.description()
                        : HcmSupport.trimToNull(request.description()));
        audit(tenantId, "RECRUIT_REQUISITION_UPDATE", requisitionId,
                "更新招聘需求 " + row.requisitionNo());
        return requisition(requisitionId);
    }

    @Transactional
    public Requisition changeRequisitionStatus(String requisitionId,
                                               RequisitionStatusRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        RecruitRepository.RequisitionRow row = requireRequisition(tenantId, scope, requisitionId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String target = RecruitSupport.requireEnum(request.status(),
                RecruitSupport.REQUISITION_STATUSES, "status", null);
        RecruitSupport.checkRequisitionTransition(row.status(), target);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime openedAt = "OPEN".equals(target) ? now : null;
        LocalDateTime closedAt = "CLOSED".equals(target) ? now : null;
        if (repository.updateRequisitionStatus(tenantId, requisitionId, row.status(), target,
                openedAt, closedAt) == 0) {
            throw HcmSupport.conflict("招聘需求状态已变化，请刷新后重试");
        }
        if ("OPEN".equals(target)) {
            publishOpened(tenantId, row);
        }
        audit(tenantId, "RECRUIT_REQUISITION_" + target, requisitionId,
                "招聘需求 " + row.requisitionNo() + " 状态 " + row.status() + " → " + target);
        return requisition(requisitionId);
    }

    // ---------------------------------------------------------------- 候选人

    public CandidatePage candidates(String requisitionId, String stage, String keyword, String page,
                                    String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        if (HcmSupport.trimToNull(requisitionId) != null) {
            requireRequisition(tenantId, scope, requisitionId);
        }
        String resolvedStage = stage == null || stage.isBlank() || "ALL".equals(stage) ? null
                : RecruitSupport.requireEnum(stage, RecruitSupport.CANDIDATE_STAGES, "stage", null);
        int currentPage = RecruitSupport.page(page);
        int pageSize = RecruitSupport.size(size);
        int offset = (currentPage - 1) * pageSize;
        List<RecruitRepository.CandidateRow> rows = repository.findCandidates(tenantId,
                scope.level().name(), scope.departmentPath(), requisitionId, resolvedStage, keyword,
                pageSize, offset);
        int total = repository.countCandidates(tenantId, scope.level().name(),
                scope.departmentPath(), requisitionId, resolvedStage, keyword);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        Map<String, String> requisitionNos = new LinkedHashMap<>();
        for (RecruitRepository.CandidateRow row : rows) {
            repository.findRequisition(tenantId, row.requisitionId()).ifPresent(requisition ->
                    requisitionNos.put(requisition.id(), requisition.requisitionNo()));
        }
        List<RecruitDtos.Candidate> items = rows.stream()
                .map(row -> RecruitMapper.candidate(row, requisitionNos.get(row.requisitionId()),
                        snapshot))
                .toList();
        return new CandidatePage(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为candidateId 入参。
     *
     * @param candidateId candidateId 入参
     *
     * @return 相关数据
     */
    public CandidateDetail candidate(String candidateId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        RecruitRepository.CandidateRow row = requireCandidate(tenantId, scope, candidateId);
        RecruitRepository.RequisitionRow requisition = requireRequisition(tenantId, scope,
                row.requisitionId());
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        return new CandidateDetail(
                RecruitMapper.candidate(row, requisition.requisitionNo(), snapshot),
                RecruitMapper.requisition(requisition, snapshot),
                repository.findInterviews(tenantId, candidateId).stream()
                        .map(interview -> RecruitMapper.interview(interview, snapshot)).toList(),
                repository.findOffersByCandidate(tenantId, candidateId).stream()
                        .map(offer -> RecruitMapper.offer(offer, row.name(),
                                requisition.requisitionNo(), snapshot)).toList());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CandidateDetail createCandidate(CandidateRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String requisitionId = HcmSupport.requireText(request.requisitionId(), "招聘需求");
        RecruitRepository.RequisitionRow requisition = requireRequisition(tenantId, scope,
                requisitionId);
        if (!"OPEN".equals(requisition.status())) {
            throw HcmSupport.conflict("仅开放中的招聘需求可新增候选人");
        }
        String name = HcmSupport.requireText(request.name(), "候选人姓名");
        String source = RecruitSupport.requireEnum(request.source(), RecruitSupport.CANDIDATE_SOURCES,
                "source", "JOB_BOARD");
        Attachment resume = request.resume();
        if (resume != null && resume.sizeBytes() != null && resume.sizeBytes() < 0) {
            throw ApiException.badRequest("简历附件大小不能为负数");
        }
        String ownerEmployeeId = HcmSupport.trimToNull(request.ownerEmployeeId());
        requireVisibleEmployeeIfPresent(tenantId, scope, ownerEmployeeId);
        RecruitRepository.CandidateRow row = new RecruitRepository.CandidateRow(
                HcmSupport.newId("cand_"), tenantId, requisitionId, name,
                HcmSupport.trimToNull(request.mobile()), HcmSupport.trimToNull(request.email()),
                source, "NEW", HcmSupport.trimToNull(request.currentCompany()),
                request.expectedSalary(), resume == null ? null : resume.fileName(),
                resume == null ? null : resume.contentType(),
                resume == null ? null : resume.sizeBytes(),
                resume == null ? null : resume.storageKey(), ownerEmployeeId, null, null,
                Instant.now());
        repository.insertCandidate(row);
        audit(tenantId, "RECRUIT_CANDIDATE_CREATE", row.id(),
                "为招聘需求 " + requisition.requisitionNo() + " 新增候选人 " + name);
        return candidate(row.id());
    }

    /**
     * 处理相关数据，入参依次为candidateId 入参、请求体。
     *
     * @param candidateId candidateId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CandidateDetail changeCandidateStage(String candidateId, CandidateStageRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        RecruitRepository.CandidateRow row = requireCandidate(tenantId, scope, candidateId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String target = RecruitSupport.requireEnum(request.stage(),
                RecruitSupport.CANDIDATE_STAGES, "stage", null);
        RecruitSupport.checkCandidateTransition(row.stage(), target);
        String reason = HcmSupport.trimToNull(request.reason());
        if ("REJECTED".equals(target) && reason == null) {
            throw ApiException.badRequest("淘汰候选人必须填写原因");
        }
        if (repository.updateCandidateStage(tenantId, candidateId, row.stage(), target,
                "REJECTED".equals(target) ? reason : null) == 0) {
            throw HcmSupport.conflict("候选人阶段已变化，请刷新后重试");
        }
        audit(tenantId, "RECRUIT_CANDIDATE_" + target, candidateId,
                "候选人 " + row.name() + " 阶段 " + row.stage() + " → " + target);
        return candidate(candidateId);
    }

    // ---------------------------------------------------------------- 面试

    /**
     * 处理相关数据，入参依次为candidateId 入参。
     *
     * @param candidateId candidateId 入参
     *
     * @return 相关数据
     */
    public List<Interview> interviews(String candidateId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        requireCandidate(tenantId, scope, candidateId);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        return repository.findInterviews(tenantId, candidateId).stream()
                .map(row -> RecruitMapper.interview(row, snapshot)).toList();
    }

    /**
     * 处理排班，入参依次为candidateId 入参、请求体。
     *
     * @param candidateId candidateId 入参
     *
     * @param request 请求体
     *
     * @return 排班
     */
    @Transactional
    public Interview scheduleInterview(String candidateId, InterviewRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        RecruitRepository.CandidateRow candidate = requireCandidate(tenantId, scope, candidateId);
        if (!"INTERVIEW".equals(candidate.stage())) {
            throw HcmSupport.conflict("候选人当前阶段不是 INTERVIEW，不能安排面试");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        LocalDateTime scheduledAt = RecruitSupport.parseDateTime(request.scheduledAt(), "scheduledAt");
        int duration = request.durationMinutes() == null ? 60 : request.durationMinutes();
        if (duration < 15 || duration > 240) {
            throw ApiException.badRequest("面试时长取值范围为 15-240 分钟");
        }
        String mode = RecruitSupport.requireEnum(request.mode(), RecruitSupport.INTERVIEW_MODES,
                "mode", "ONSITE");
        String interviewerId = HcmSupport.trimToNull(request.interviewerEmployeeId());
        requireVisibleEmployeeIfPresent(tenantId, scope, interviewerId);
        int roundNo = request.roundNo() == null ? repository.nextRoundNo(tenantId, candidateId)
                : request.roundNo();
        if (roundNo < 1 || roundNo > 20) {
            throw ApiException.badRequest("面试轮次取值范围为 1-20");
        }
        String roundName = HcmSupport.trimToNull(request.roundName()) == null
                ? "第 " + roundNo + " 轮面试" : request.roundName().trim();
        RecruitRepository.InterviewRow row = new RecruitRepository.InterviewRow(
                HcmSupport.newId("iv_"), tenantId, candidateId, roundNo, roundName, interviewerId,
                scheduledAt, duration, mode, "SCHEDULED", null, null, Instant.now());
        repository.insertInterview(row);
        audit(tenantId, "RECRUIT_INTERVIEW_SCHEDULE", row.id(),
                "为候选人 " + candidate.name() + " 安排第 " + roundNo + " 轮面试");
        return RecruitMapper.interview(row, lookup.load(tenantId));
    }

    /**
     * 提交相关数据，入参依次为interviewId 入参、请求体。
     *
     * @param interviewId interviewId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Interview submitFeedback(String interviewId, InterviewFeedbackRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = requireRecruitScope(tenantId);
        RecruitRepository.InterviewRow row = repository.findInterview(tenantId, interviewId)
                .orElseThrow(() -> ApiException.notFound("面试记录不存在：" + interviewId));
        requireCandidate(tenantId, scope, row.candidateId());
        if (!"SCHEDULED".equals(row.status())) {
            throw HcmSupport.conflict("该面试已提交反馈或已取消");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String feedback = HcmSupport.requireText(request.feedback(), "面试反馈");
        Integer score = request.score();
        if (score != null && (score < 0 || score > 100)) {
            throw ApiException.badRequest("面试评分取值范围为 0-100");
        }
        if (repository.completeInterview(tenantId, interviewId, feedback, score) == 0) {
            throw HcmSupport.conflict("面试状态已变化，请刷新后重试");
        }
        audit(tenantId, "RECRUIT_INTERVIEW_FEEDBACK", interviewId, "提交面试反馈，评分 " + score);
        return RecruitMapper.interview(repository.findInterview(tenantId, interviewId).orElseThrow(),
                lookup.load(tenantId));
    }

    // ---------------------------------------------------------------- 内部

    HcmScope requireRecruitScope(String tenantId) {
        HcmScope scope = scopeResolver.resolve(tenantId);
        if (scope.level() == HcmScope.Level.SELF) {
            throw ApiException.forbidden("员工自助无权访问招聘与人才数据");
        }
        return scope;
    }

    RecruitRepository.RequisitionRow requireRequisition(String tenantId, HcmScope scope,
                                                        String requisitionId) {
        RecruitRepository.RequisitionRow row = repository.findRequisition(tenantId, requisitionId)
                .orElseThrow(() -> ApiException.notFound("招聘需求不存在：" + requisitionId));
        if (!canViewRequisition(tenantId, scope, row)) {
            throw ApiException.forbidden("无权访问该招聘需求");
        }
        return row;
    }

    RecruitRepository.CandidateRow requireCandidate(String tenantId, HcmScope scope,
                                                    String candidateId) {
        RecruitRepository.CandidateRow row = repository.findCandidate(tenantId, candidateId)
                .orElseThrow(() -> ApiException.notFound("候选人不存在：" + candidateId));
        requireRequisition(tenantId, scope, row.requisitionId());
        return row;
    }

    boolean canViewRequisition(String tenantId, HcmScope scope,
                               RecruitRepository.RequisitionRow row) {
        if (scope.isAll()) {
            return true;
        }
        HcmRepository.DepartmentRow department = hcmRepository
                .findDepartment(tenantId, row.departmentId()).orElse(null);
        return department != null && scope.canAccessDepartment(department.path());
    }

    void requireWritableDepartment(String tenantId, HcmScope scope, String departmentId) {
        HcmRepository.DepartmentRow department = orgService.requireDepartment(tenantId, departmentId);
        if (!"ACTIVE".equals(department.status())) {
            throw ApiException.badRequest("部门已停用：" + departmentId);
        }
        if (!scope.canAccessDepartment(department.path())) {
            throw ApiException.forbidden("无权在该部门发起招聘需求");
        }
    }

    void requireActivePosition(String tenantId, String positionId) {
        HcmRepository.PositionRow position = orgService.requirePosition(tenantId, positionId);
        if (!"ACTIVE".equals(position.status())) {
            throw ApiException.badRequest("岗位已停用：" + positionId);
        }
    }

    void requireVisibleEmployeeIfPresent(String tenantId, HcmScope scope, String employeeId) {
        if (employeeId == null) {
            return;
        }
        HcmRepository.EmployeeRow employee = hcmRepository.findEmployee(tenantId, employeeId)
                .orElseThrow(() -> ApiException.badRequest("员工不存在：" + employeeId));
        if (!scope.canView(employee)) {
            throw ApiException.forbidden("无权指定该员工");
        }
    }

    private void publishOpened(String tenantId, RecruitRepository.RequisitionRow row) {
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("requisitionId", row.id());
        payload.put("requisitionNo", row.requisitionNo());
        payload.put("title", row.title());
        payload.put("departmentId", row.departmentId());
        payload.put("departmentName", RecruitMapper.departmentName(row.departmentId(), snapshot));
        payload.put("positionId", row.positionId());
        payload.put("positionName", RecruitMapper.positionName(row.positionId(), snapshot));
        payload.put("headcount", row.headcount());
        payload.put("employmentType", row.employmentType());
        payload.put("ownerEmployeeId", row.ownerEmployeeId());
        payload.put("ownerName", RecruitMapper.employeeName(row.ownerEmployeeId(), snapshot));
        payload.put("openedAt", Instant.now().toString());
        eventPublisher.publish(RecruitTopics.REQUISITION_OPENED, RecruitTopics.REQUISITION_OPENED,
                payload);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "hcm_recruit",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
