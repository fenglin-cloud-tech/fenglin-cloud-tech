package com.fenglin.cloud.hcm.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
import com.fenglin.cloud.hcm.dto.HcmDtos;
import com.fenglin.cloud.hcm.dto.RecruitDtos.CandidateDetail;
import com.fenglin.cloud.hcm.dto.RecruitDtos.ConvertRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Offer;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferAcceptRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferApprovalRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferDeclineRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferPage;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferRequest;
import com.fenglin.cloud.hcm.event.RecruitTopics;

/**
 * Offer 与候选人转员工服务：Offer 审批（待审批 → 通过/驳回）、接受/拒绝，
 * 以及候选人经 HCM 入职流程转为员工并同步开通 IAM 账号、回填招聘需求到岗人数。
 */
@Service
public class RecruitOfferService {

    private final RecruitRepository repository;
    private final RecruitService recruitService;
    private final HcmRepository hcmRepository;
    private final HcmLookup lookup;
    private final HcmEmployeeService employeeService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public RecruitOfferService(RecruitRepository repository, RecruitService recruitService,
                               HcmRepository hcmRepository, HcmLookup lookup,
                               HcmEmployeeService employeeService,
                               DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.repository = repository;
        this.recruitService = recruitService;
        this.hcmRepository = hcmRepository;
        this.lookup = lookup;
        this.employeeService = employeeService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- Offer 查询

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
    public OfferPage offers(String status, String page, String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = recruitService.requireRecruitScope(tenantId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : RecruitSupport.requireEnum(status, RecruitSupport.OFFER_STATUSES, "status", null);
        int currentPage = RecruitSupport.page(page);
        int pageSize = RecruitSupport.size(size);
        int offset = (currentPage - 1) * pageSize;
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        List<Offer> items = repository.findOffers(tenantId, scope.level().name(),
                        scope.departmentPath(), resolvedStatus, pageSize, offset).stream()
                .map(row -> toOffer(tenantId, row, snapshot)).toList();
        long total = repository.countOffers(tenantId, scope.level().name(),
                scope.departmentPath(), resolvedStatus);
        return new OfferPage(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为offerId 入参。
     *
     * @param offerId offerId 入参
     *
     * @return 相关数据
     */
    public Offer offer(String offerId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = recruitService.requireRecruitScope(tenantId);
        RecruitRepository.OfferRow row = requireOffer(tenantId, scope, offerId);
        return toOffer(tenantId, row, lookup.load(tenantId));
    }

    // ---------------------------------------------------------------- Offer 流程

    /**
     * 创建相关数据，入参依次为candidateId 入参、请求体。
     *
     * @param candidateId candidateId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CandidateDetail createOffer(String candidateId, OfferRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = recruitService.requireRecruitScope(tenantId);
        RecruitRepository.CandidateRow candidate = recruitService.requireCandidate(tenantId, scope,
                candidateId);
        if (!"INTERVIEW".equals(candidate.stage())) {
            throw HcmSupport.conflict("仅面试阶段的候选人可发起 Offer");
        }
        if (repository.hasActiveOffer(tenantId, candidateId)) {
            throw HcmSupport.conflict("该候选人已有进行中的 Offer");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        BigDecimal baseSalary = request.baseSalary();
        if (baseSalary == null || baseSalary.signum() <= 0) {
            throw ApiException.badRequest("Offer 基本薪资必须大于 0");
        }
        if (request.bonus() != null && request.bonus().signum() < 0) {
            throw ApiException.badRequest("Offer 奖金不能为负数");
        }
        LocalDate expiresOn = RecruitSupport.parseDate(request.expiresOn(), "expiresOn", null);
        if (repository.updateCandidateStage(tenantId, candidateId, "INTERVIEW", "OFFER", null) == 0) {
            throw HcmSupport.conflict("候选人阶段已变化，请刷新后重试");
        }
        RecruitRepository.OfferRow row = new RecruitRepository.OfferRow(HcmSupport.newId("offer_"),
                tenantId, candidateId, candidate.requisitionId(), baseSalary, request.bonus(),
                HcmSupport.trimToNull(request.currency()) == null ? "CNY" : request.currency().trim(),
                "PENDING_APPROVAL", null, null, null, null, null, null, expiresOn,
                HcmSupport.operator(), Instant.now());
        repository.insertOffer(row);
        audit(tenantId, "RECRUIT_OFFER_CREATE", row.id(),
                "为候选人 " + candidate.name() + " 发起 Offer，基本薪资 " + baseSalary);
        return recruitService.candidate(candidateId);
    }

    /**
     * 审批通过相关数据，入参依次为offerId 入参、请求体。
     *
     * @param offerId offerId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Offer approve(String offerId, OfferApprovalRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = recruitService.requireRecruitScope(tenantId);
        RecruitRepository.OfferRow row = requireOffer(tenantId, scope, offerId);
        RecruitSupport.checkOfferTransition(row.status(), "APPROVED");
        String comment = request == null ? null : HcmSupport.trimToNull(request.comment());
        String approverId = currentEmployeeId(tenantId);
        if (repository.updateOfferStatus(tenantId, offerId, "PENDING_APPROVAL", "APPROVED",
                approverId, LocalDateTime.now(), comment, null) == 0) {
            throw HcmSupport.conflict("Offer 状态已变化，请刷新后重试");
        }
        audit(tenantId, "RECRUIT_OFFER_APPROVE", offerId, "审批通过 Offer" + suffix(comment));
        return offer(offerId);
    }

    /**
     * 驳回相关数据，入参依次为offerId 入参、请求体。
     *
     * @param offerId offerId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Offer reject(String offerId, OfferApprovalRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = recruitService.requireRecruitScope(tenantId);
        RecruitRepository.OfferRow row = requireOffer(tenantId, scope, offerId);
        RecruitSupport.checkOfferTransition(row.status(), "REJECTED");
        String comment = request == null ? null : HcmSupport.trimToNull(request.comment());
        if (comment == null) {
            throw ApiException.badRequest("驳回 Offer 必须填写原因");
        }
        if (repository.updateOfferStatus(tenantId, offerId, "PENDING_APPROVAL", "REJECTED",
                currentEmployeeId(tenantId), LocalDateTime.now(), comment, null) == 0) {
            throw HcmSupport.conflict("Offer 状态已变化，请刷新后重试");
        }
        audit(tenantId, "RECRUIT_OFFER_REJECT", offerId, "驳回 Offer，原因：" + comment);
        return offer(offerId);
    }

    /**
     * 处理相关数据，入参依次为offerId 入参、请求体。
     *
     * @param offerId offerId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Offer accept(String offerId, OfferAcceptRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = recruitService.requireRecruitScope(tenantId);
        RecruitRepository.OfferRow row = requireOffer(tenantId, scope, offerId);
        RecruitSupport.checkOfferTransition(row.status(), "ACCEPTED");
        LocalDateTime acceptedAt = request != null
                && HcmSupport.trimToNull(request.acceptedAt()) != null
                ? RecruitSupport.parseDateTime(request.acceptedAt(), "acceptedAt")
                : LocalDateTime.now();
        if (repository.updateOfferStatus(tenantId, offerId, "APPROVED", "ACCEPTED", null,
                acceptedAt, null, null) == 0) {
            throw HcmSupport.conflict("Offer 状态已变化，请刷新后重试");
        }
        publishAccepted(tenantId, row, acceptedAt);
        audit(tenantId, "RECRUIT_OFFER_ACCEPT", offerId, "候选人已接受 Offer");
        return offer(offerId);
    }

    /**
     * 处理相关数据，入参依次为offerId 入参、请求体。
     *
     * @param offerId offerId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Offer decline(String offerId, OfferDeclineRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = recruitService.requireRecruitScope(tenantId);
        RecruitRepository.OfferRow row = requireOffer(tenantId, scope, offerId);
        RecruitSupport.checkOfferTransition(row.status(), "DECLINED");
        String reason = request == null ? null : HcmSupport.trimToNull(request.reason());
        if (reason == null) {
            throw ApiException.badRequest("候选人拒绝 Offer 必须填写原因");
        }
        if (repository.updateOfferStatus(tenantId, offerId, "APPROVED", "DECLINED", null,
                LocalDateTime.now(), null, reason) == 0) {
            throw HcmSupport.conflict("Offer 状态已变化，请刷新后重试");
        }
        audit(tenantId, "RECRUIT_OFFER_DECLINE", offerId, "候选人拒绝 Offer，原因：" + reason);
        return offer(offerId);
    }

    // ---------------------------------------------------------------- 候选人转员工

    /**
     * 候选人转员工：复用 HCM 入职流程创建档案并开通 IAM 账号，成功后回填候选人 employeeId、
     * 招聘需求到岗人数，并在编制满员时自动关闭需求。
     */
    @Transactional
    public CandidateDetail convert(String candidateId, ConvertRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = recruitService.requireRecruitScope(tenantId);
        RecruitRepository.CandidateRow candidate = recruitService.requireCandidate(tenantId, scope,
                candidateId);
        if (!"OFFER".equals(candidate.stage())) {
            throw HcmSupport.conflict("仅 Offer 阶段的候选人可办理入职");
        }
        RecruitRepository.RequisitionRow requisition = recruitService.requireRequisition(tenantId,
                scope, candidate.requisitionId());
        boolean accepted = repository.findOffersByCandidate(tenantId, candidateId).stream()
                .anyMatch(offer -> "ACCEPTED".equals(offer.status()));
        if (!accepted) {
            throw HcmSupport.conflict("候选人尚未接受 Offer，不能办理入职");
        }
        ConvertRequest convert = request == null ? new ConvertRequest(null, null, null, null, null,
                null, null, null, null, null, null, null, null) : request;
        String employeeNo = HcmSupport.trimToNull(convert.employeeNo()) == null
                ? "R-" + candidate.id().substring(Math.max(0, candidate.id().length() - 6))
                : convert.employeeNo().trim();
        String departmentId = HcmSupport.trimToNull(convert.departmentId()) == null
                ? requisition.departmentId() : convert.departmentId().trim();
        String positionId = HcmSupport.trimToNull(convert.positionId()) == null
                ? requisition.positionId() : convert.positionId().trim();
        HcmDtos.OnboardRequest onboard = new HcmDtos.OnboardRequest(employeeNo, candidate.name(),
                convert.gender(),
                HcmSupport.trimToNull(convert.mobile()) == null ? candidate.mobile() : convert.mobile(),
                HcmSupport.trimToNull(convert.email()) == null ? candidate.email() : convert.email(),
                convert.idCardNo(), convert.birthDate(), convert.legalEntityId(), departmentId,
                positionId, convert.managerId(), requisition.employmentType(), convert.hireDate(),
                convert.probationMonths(), convert.username());
        HcmDtos.EmployeeDetail employee = employeeService.onboard(onboard);
        String employeeId = employee.employee().id();
        if (repository.updateCandidateEmployee(tenantId, candidateId, employeeId) == 0) {
            throw HcmSupport.conflict("候选人阶段已变化，请刷新后重试");
        }
        repository.incrementFilledCount(tenantId, requisition.id());
        RecruitRepository.RequisitionRow updated = repository
                .findRequisition(tenantId, requisition.id()).orElse(requisition);
        if (updated.filledCount() >= updated.headcount() && "OPEN".equals(updated.status())) {
            repository.updateRequisitionStatus(tenantId, updated.id(), "OPEN", "CLOSED", null,
                    LocalDateTime.now());
        }
        audit(tenantId, "RECRUIT_CANDIDATE_HIRE", candidateId,
                "候选人 " + candidate.name() + " 转员工 " + employeeNo + "，部门=" + departmentId);
        return recruitService.candidate(candidateId);
    }

    // ---------------------------------------------------------------- 内部

    private RecruitRepository.OfferRow requireOffer(String tenantId, HcmScope scope, String offerId) {
        RecruitRepository.OfferRow row = repository.findOffer(tenantId, offerId)
                .orElseThrow(() -> ApiException.notFound("Offer 不存在：" + offerId));
        recruitService.requireCandidate(tenantId, scope, row.candidateId());
        return row;
    }

    private Offer toOffer(String tenantId, RecruitRepository.OfferRow row,
                          HcmLookup.Snapshot snapshot) {
        RecruitRepository.CandidateRow candidate = repository
                .findCandidate(tenantId, row.candidateId()).orElse(null);
        RecruitRepository.RequisitionRow requisition = repository
                .findRequisition(tenantId, row.requisitionId()).orElse(null);
        return RecruitMapper.offer(row, candidate == null ? null : candidate.name(),
                requisition == null ? null : requisition.requisitionNo(), snapshot);
    }

    private String currentEmployeeId(String tenantId) {
        return hcmRepository.findEmployeeByIamUser(tenantId, TenantContext.userId())
                .map(HcmRepository.EmployeeRow::id).orElse(null);
    }

    private void publishAccepted(String tenantId, RecruitRepository.OfferRow row,
                                 LocalDateTime acceptedAt) {
        RecruitRepository.CandidateRow candidate = repository
                .findCandidate(tenantId, row.candidateId()).orElse(null);
        RecruitRepository.RequisitionRow requisition = repository
                .findRequisition(tenantId, row.requisitionId()).orElse(null);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("offerId", row.id());
        payload.put("candidateId", row.candidateId());
        payload.put("candidateName", candidate == null ? null : candidate.name());
        payload.put("requisitionId", row.requisitionId());
        payload.put("requisitionNo", requisition == null ? null : requisition.requisitionNo());
        payload.put("departmentId", requisition == null ? null : requisition.departmentId());
        payload.put("positionId", requisition == null ? null : requisition.positionId());
        payload.put("baseSalary", row.baseSalary());
        payload.put("currency", row.currency());
        payload.put("acceptedBy", HcmSupport.operator());
        payload.put("acceptedAt", acceptedAt.toString());
        eventPublisher.publish(RecruitTopics.OFFER_ACCEPTED, RecruitTopics.OFFER_ACCEPTED, payload);
    }

    private static String suffix(String comment) {
        return comment == null ? "" : "，意见：" + comment;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "hcm_recruit",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
