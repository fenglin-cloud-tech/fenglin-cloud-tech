package com.fenglin.cloud.edu.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.edu.dao.EduRows;
import com.fenglin.cloud.edu.dto.AdmissionDtos.AdmissionExamRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.ApplicationRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.Attachment;
import com.fenglin.cloud.edu.dto.AdmissionDtos.CancelRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.DeferRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.EnrollmentRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.ExamResultRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.OfferBatchRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.OfferConfirmRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.PlanRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.ReviewRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.StudentRequest;
import com.fenglin.cloud.edu.event.EduTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 招生与录取（EDU-V03）：招生计划、报名与审核、入学考试、录取通知、缴费确认、报到注册、招生漏斗。
 *
 * <p>名额防超录：录取占位使用带 {@code issued_count + accepted_count < plan_count} 条件的原子 UPDATE，
 * 数据库行锁保证并发下仅一个请求成功；其余返回 {@code FL220204}，计划剩余名额不为负。</p>
 */
@Service
public class AdmissionService {

    private static final String PLAN_OPEN_STATUS = "PUBLISHED";

    private final JdbcTemplate jdbc;
    private final EduCrypto crypto;
    private final EduSequence sequence;
    private final DomainEventPublisher eventPublisher;
    private final StudentService studentService;
    private final TransactionTemplate transactionTemplate;
    private final int offerBatchMax;
    private final int attachmentMaxCount;
    private final long attachmentMaxBytes;

    AdmissionService(JdbcTemplate jdbc, EduCrypto crypto, EduSequence sequence,
                     DomainEventPublisher eventPublisher, StudentService studentService,
                     TransactionTemplate transactionTemplate,
                     @Value("${fl.edu.admission.offer-batch-max:500}") int offerBatchMax,
                     @Value("${fl.edu.admission.attachment-max-count:10}") int attachmentMaxCount,
                     @Value("${fl.edu.admission.attachment-max-bytes:20971520}") long attachmentMaxBytes) {
        this.jdbc = jdbc;
        this.crypto = crypto;
        this.sequence = sequence;
        this.eventPublisher = eventPublisher;
        this.studentService = studentService;
        this.transactionTemplate = transactionTemplate;
        this.offerBatchMax = offerBatchMax;
        this.attachmentMaxCount = attachmentMaxCount;
        this.attachmentMaxBytes = attachmentMaxBytes;
    }

    // ---------------------------------------------------------------- 招生计划

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createPlan(PlanRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.admissionParam("请求体不能为空");
        }
        String schoolYear = EduSupport.schoolYear(request.schoolYear(), "schoolYear");
        String batchCode = EduSupport.enumValue(request.batchCode(), EduSupport.BATCH_CODES,
                "batchCode", null);
        String campusId = EduSupport.requireText(request.campusId(), "campusId");
        EduSupport.assertCampus(campusId, "FL220401");
        String departmentId = EduSupport.requireText(request.departmentId(), "departmentId");
        String majorCode = EduSupport.requireText(request.majorCode(), "majorCode");
        String majorName = EduSupport.requireText(request.majorName(), "majorName");
        String level = EduSupport.enumValue(request.level(), EduSupport.LEVELS, "level", null);
        if (request.planCount() == null) {
            throw EduErrors.admissionParam("planCount 不能为空");
        }
        int planCount = EduSupport.intValue(request.planCount(), 0, "planCount", 1, 100000);
        String feeItemId = EduSupport.requireText(request.feeStandardItemId(), "feeStandardItemId");
        BigDecimal deposit = EduSupport.nonNegative(request.depositAmount(), "depositAmount");
        Instant start = EduSupport.requireInstant(request.applicationStartAt(), "applicationStartAt");
        Instant end = EduSupport.requireInstant(request.applicationEndAt(), "applicationEndAt");
        if (!end.isAfter(start)) {
            throw EduErrors.admissionParam("报名截止时间必须晚于开始时间");
        }
        boolean examRequired = request.examRequired() == null || request.examRequired();
        Timestamp now = EduSupport.now();
        String planId = EduSupport.id("plan");
        String planNo = "PLN" + schoolYear.substring(0, 4) + batchCode
                + sequence.nextPlain("admission-plan-" + schoolYear + "-" + batchCode);
        try {
            jdbc.update("""
                    INSERT INTO edu_admission_plan (id, tenant_id, plan_no, school_year, batch_code,
                        campus_id, department_id, major_code, major_name, level, plan_count,
                        issued_count, accepted_count, enroll_count, deferred_count,
                        fee_standard_item_id, deposit_amount, application_start_at,
                        application_end_at, exam_required, min_score, status, remark, version,
                        created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, 0, ?, ?, ?, ?, ?, ?, 'DRAFT',
                        ?, 0, ?, ?, ?)
                    """, planId, tenantId, planNo, schoolYear, batchCode, campusId, departmentId,
                    majorCode, majorName, level, planCount, feeItemId, deposit,
                    EduSupport.ts(start), EduSupport.ts(end), examRequired,
                    request.minScore() == null ? null : request.minScore().setScale(2,
                            RoundingMode.HALF_UP),
                    EduSupport.trimToNull(request.remark()), EduSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw EduErrors.admissionParam("同学年同校区同批次同专业同层次计划已存在");
        }
        return planView(requirePlan(tenantId, planId));
    }

    public Map<String, Object> listPlans(String schoolYear, String campusId, String majorCode,
                                         String status, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (schoolYear != null && !schoolYear.isBlank()) {
            where.append(" AND school_year = ?");
            args.add(EduSupport.schoolYear(schoolYear, "schoolYear"));
        }
        if (campusId != null && !campusId.isBlank()) {
            where.append(" AND campus_id = ?");
            args.add(campusId.trim());
        }
        if (majorCode != null && !majorCode.isBlank()) {
            where.append(" AND major_code = ?");
            args.add(majorCode.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.PLAN_STATUSES, "status", null));
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_admission_plan" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, plan_no, school_year, batch_code, campus_id, department_id, major_code, "
                        + "major_name, level, plan_count, issued_count, accepted_count, enroll_count, "
                        + "deferred_count, fee_standard_item_id, deposit_amount, application_start_at, "
                        + "application_end_at, exam_required, min_score, status, remark, version, created_by, "
                        + "created_at, "
                        + "updated_at FROM edu_admission_plan" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::planView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 获取相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    public Map<String, Object> getPlan(String planId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> plan = requirePlan(tenantId, planId);
        EduSupport.assertCampus(EduRows.str(plan, "campus_id"), "FL220401");
        return planView(plan);
    }

    /**
     * 更新相关数据，入参依次为planId 入参、请求体、ifMatchVersion 入参。
     *
     * @param planId planId 入参
     *
     * @param request 请求体
     *
     * @param ifMatchVersion ifMatchVersion 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> updatePlan(String planId, PlanRequest request, Integer ifMatchVersion) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> plan = requirePlan(tenantId, planId);
        EduSupport.assertCampus(EduRows.str(plan, "campus_id"), "FL220401");
        int version = resolveVersion(request == null ? null : request.version(), ifMatchVersion,
                EduRows.intOr(plan, "version", 0));
        String status = EduRows.str(plan, "status");
        if (!"DRAFT".equals(status) && !"PUBLISHED".equals(status)) {
            throw EduErrors.admissionTransition("计划状态 " + status + " 不允许编辑");
        }
        int planCount = request.planCount() == null ? EduRows.intOr(plan, "plan_count", 0)
                : EduSupport.intValue(request.planCount(), 0, "planCount", 1, 100000);
        int issued = EduRows.intOr(plan, "issued_count", 0);
        int accepted = EduRows.intOr(plan, "accepted_count", 0);
        if (planCount < issued + accepted) {
            throw EduErrors.admissionParam("计划数不得小于已录取与已确认之和");
        }
        Instant end = request.applicationEndAt() == null ? EduRows.ts(plan, "application_end_at").toInstant()
                : EduSupport.requireInstant(request.applicationEndAt(), "applicationEndAt");
        Instant start = request.applicationStartAt() == null
                ? EduRows.ts(plan, "application_start_at").toInstant()
                : EduSupport.requireInstant(request.applicationStartAt(), "applicationStartAt");
        if (!end.isAfter(start)) {
            throw EduErrors.admissionParam("报名截止时间必须晚于开始时间");
        }
        if ("PUBLISHED".equals(status)) {
            // 已发布仅允许调整报名截止与名额上限（PRD §7 PATCH）
            int updated = jdbc.update("""
                    UPDATE edu_admission_plan SET plan_count = ?, application_end_at = ?,
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND version = ?
                    """, planCount, EduSupport.ts(end), EduSupport.now(), tenantId, planId, version);
            if (updated == 0) {
                throw EduErrors.admissionConcurrency();
            }
        } else {
            String departmentId = request.departmentId() == null
                    ? EduRows.str(plan, "department_id")
                    : EduSupport.requireText(request.departmentId(), "departmentId");
            String majorName = request.majorName() == null ? EduRows.str(plan, "major_name")
                    : EduSupport.requireText(request.majorName(), "majorName");
            BigDecimal deposit = request.depositAmount() == null
                    ? EduRows.dec(plan, "deposit_amount")
                    : EduSupport.nonNegative(request.depositAmount(), "depositAmount");
            String feeItemId = request.feeStandardItemId() == null
                    ? EduRows.str(plan, "fee_standard_item_id")
                    : EduSupport.requireText(request.feeStandardItemId(), "feeStandardItemId");
            boolean examRequired = request.examRequired() == null
                    ? EduRows.bool(plan, "exam_required") : request.examRequired();
            int updated = jdbc.update("""
                    UPDATE edu_admission_plan SET department_id = ?, major_name = ?, plan_count = ?,
                        fee_standard_item_id = ?, deposit_amount = ?, application_start_at = ?,
                        application_end_at = ?, exam_required = ?, min_score = ?, remark = ?,
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND version = ?
                    """, departmentId, majorName, planCount, feeItemId, deposit, EduSupport.ts(start),
                    EduSupport.ts(end), examRequired,
                    request.minScore() == null ? EduRows.dec(plan, "min_score") : request.minScore(),
                    request.remark() == null ? EduRows.str(plan, "remark")
                            : EduSupport.trimToNull(request.remark()),
                    EduSupport.now(), tenantId, planId, version);
            if (updated == 0) {
                throw EduErrors.admissionConcurrency();
            }
        }
        return planView(requirePlan(tenantId, planId));
    }

    /**
     * 发布相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> publishPlan(String planId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> plan = requirePlan(tenantId, planId);
        EduSupport.assertCampus(EduRows.str(plan, "campus_id"), "FL220401");
        if ("PUBLISHED".equals(EduRows.str(plan, "status"))) {
            return counters(plan);
        }
        int updated = jdbc.update("""
                UPDATE edu_admission_plan SET status = 'PUBLISHED', version = version + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, EduSupport.now(), tenantId, planId);
        if (updated == 0) {
            throw EduErrors.admissionTransition("计划状态不允许发布：" + EduRows.str(plan, "status"));
        }
        return counters(requirePlan(tenantId, planId));
    }

    /**
     * 关闭相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> closePlan(String planId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> plan = requirePlan(tenantId, planId);
        EduSupport.assertCampus(EduRows.str(plan, "campus_id"), "FL220401");
        if ("CLOSED".equals(EduRows.str(plan, "status"))) {
            return counters(plan);
        }
        int updated = jdbc.update("""
                UPDATE edu_admission_plan SET status = 'CLOSED', version = version + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'PUBLISHED'
                """, EduSupport.now(), tenantId, planId);
        if (updated == 0) {
            throw EduErrors.admissionTransition("计划状态不允许关闭：" + EduRows.str(plan, "status"));
        }
        return counters(requirePlan(tenantId, planId));
    }

    // ---------------------------------------------------------------- 报名

    /**
     * 创建应用入口，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 应用入口
     */
    @Transactional
    public Map<String, Object> createApplication(ApplicationRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.applicationInvalid("请求体不能为空");
        }
        String planId = EduSupport.requireText(request.planId(), "planId");
        Map<String, Object> plan = requirePlan(tenantId, planId);
        EduSupport.assertCampus(EduRows.str(plan, "campus_id"), "FL220401");
        if (!"PUBLISHED".equals(EduRows.str(plan, "status"))) {
            throw EduErrors.planNotOpen();
        }
        Timestamp now = EduSupport.now();
        Timestamp start = EduRows.ts(plan, "application_start_at");
        Timestamp end = EduRows.ts(plan, "application_end_at");
        if (now.before(start) || now.after(end)) {
            throw EduErrors.planNotOpen();
        }
        String applicantName = EduSupport.requireText(request.applicantName(), "applicantName");
        String idCard = EduSupport.requireText(request.idCard(), "idCard");
        if (!idCard.matches("\\d{17}[\\dXx]")) {
            throw EduErrors.applicationInvalid("证件号格式非法");
        }
        String gender = EduSupport.enumValue(request.gender(), EduSupport.GENDERS, "gender", null);
        LocalDate birthDate = EduSupport.requireDate(request.birthDate(), "birthDate");
        String phone = EduSupport.requireText(request.phone(), "phone");
        String channel = EduSupport.enumValue(request.channel(), EduSupport.APPLICATION_CHANNELS,
                "channel", null);
        String crmLeadId = EduSupport.trimToNull(request.crmLeadId());
        if ("CRM_LEAD".equals(channel) && crmLeadId == null) {
            throw EduErrors.applicationInvalid("渠道为 CRM_LEAD 时 crmLeadId 必填");
        }
        String firstChoice = EduSupport.requireText(request.firstChoiceMajor(), "firstChoiceMajor");
        String secondChoice = EduSupport.trimToNull(request.secondChoiceMajor());
        if (secondChoice != null && secondChoice.equals(firstChoice)) {
            throw EduErrors.applicationInvalid("两个志愿专业不能相同");
        }
        boolean minor = Period.between(birthDate, EduSupport.today()).getYears() < 18;
        String guardianName = EduSupport.trimToNull(request.guardianName());
        String guardianPhone = EduSupport.trimToNull(request.guardianPhone());
        if (minor && (guardianName == null || guardianPhone == null)) {
            throw EduErrors.applicationInvalid("未成年考生必须填写监护人姓名与电话");
        }
        String attachments = validateAttachments(request.attachments());
        String idCardHash = crypto.blindIndex(idCard);
        Map<String, Object> existing = EduRows.one(jdbc, """
                SELECT id, tenant_id, application_no, plan_id, campus_id, department_id, applicant_name,
                       id_card_encrypted, id_card_hash, gender, birth_date, phone_encrypted, phone_hash,
                       guardian_name_encrypted, guardian_phone_encrypted, channel, crm_lead_id, first_choice_major,
                       second_choice_major, exam_id, exam_score, interview_score, total_score, qualified,
                       attachments, status, payment_status, offer_id, student_id, bill_id, submitted_at,
                       confirmed_at, checked_in_at, review_deadline, active_token, remark, version, created_by,
                       created_at, updated_at FROM edu_application WHERE tenant_id = ? AND plan_id = ?
                  AND id_card_hash = ? AND active_token = 'Y'
                """, tenantId, planId, idCardHash);
        if (existing != null) {
            if ("RETURNED".equals(EduRows.str(existing, "status"))) {
                // 退回补正后重提：回到 SUBMITTED，revision+1
                String applicationId = EduRows.str(existing, "id");
                jdbc.update("""
                        UPDATE edu_application SET status = 'SUBMITTED', review_deadline = NULL,
                            phone_encrypted = ?, phone_hash = ?, guardian_name_encrypted = ?,
                            guardian_phone_encrypted = ?, attachments = ?, remark = ?,
                            version = version + 1, updated_at = ?
                        WHERE tenant_id = ? AND id = ? AND status = 'RETURNED'
                        """, crypto.encrypt(phone), crypto.blindIndex(phone),
                        crypto.encrypt(guardianName), crypto.encrypt(guardianPhone), attachments,
                        EduSupport.trimToNull(request.remark()), now, tenantId, applicationId);
                log(tenantId, applicationId, "RESUBMIT", "RETURNED", "SUBMITTED", null,
                        "考生补正后重新提交");
                Map<String, Object> row = requireApplication(tenantId, applicationId);
                publishApplied(row, EduRows.intOr(row, "version", 0));
                return applicationView(row);
            }
            // 重复报名：返回原报名单，不覆盖、不合并
            return applicationView(existing);
        }
        String applicationId = EduSupport.id("apl");
        String applicationNo = sequence.next("admission-application", "APL");
        try {
            jdbc.update("""
                    INSERT INTO edu_application (id, tenant_id, application_no, plan_id, campus_id,
                        department_id, applicant_name, id_card_encrypted, id_card_hash, gender,
                        birth_date, phone_encrypted, phone_hash, guardian_name_encrypted,
                        guardian_phone_encrypted, channel, crm_lead_id, first_choice_major,
                        second_choice_major, attachments, status, payment_status, submitted_at,
                        active_token, remark, version, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED',
                        'UNPAID', ?, 'Y', ?, 0, ?, ?, ?)
                    """, applicationId, tenantId, applicationNo, planId,
                    EduRows.str(plan, "campus_id"), EduRows.str(plan, "department_id"),
                    applicantName, crypto.encrypt(idCard), idCardHash, gender,
                    Date.valueOf(birthDate), crypto.encrypt(phone),
                    crypto.blindIndex(phone), crypto.encrypt(guardianName),
                    crypto.encrypt(guardianPhone), channel, crmLeadId, firstChoice, secondChoice,
                    attachments, now, EduSupport.trimToNull(request.remark()),
                    EduSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            Map<String, Object> duplicated = EduRows.one(jdbc, """
                    SELECT id, tenant_id, application_no, plan_id, campus_id, department_id, applicant_name,
                           id_card_encrypted, id_card_hash, gender, birth_date, phone_encrypted, phone_hash,
                           guardian_name_encrypted, guardian_phone_encrypted, channel, crm_lead_id,
                           first_choice_major, second_choice_major, exam_id, exam_score, interview_score,
                           total_score, qualified, attachments, status, payment_status, offer_id, student_id,
                           bill_id, submitted_at, confirmed_at, checked_in_at, review_deadline, active_token, remark,
                           version, created_by, created_at,
                           updated_at FROM edu_application WHERE tenant_id = ? AND plan_id = ?
                      AND id_card_hash = ? AND active_token = 'Y'
                    """, tenantId, planId, idCardHash);
            if (duplicated != null) {
                return applicationView(duplicated);
            }
            throw EduErrors.admissionConcurrency();
        }
        log(tenantId, applicationId, "CREATE", null, "SUBMITTED", null, "报名提交");
        Map<String, Object> row = requireApplication(tenantId, applicationId);
        publishApplied(row, 0);
        return applicationView(row);
    }

    public Map<String, Object> listApplications(String planId, String status, String channel,
                                                String keyword, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (planId != null && !planId.isBlank()) {
            where.append(" AND plan_id = ?");
            args.add(planId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.APPLICATION_STATUSES, "status", null));
        }
        if (channel != null && !channel.isBlank()) {
            where.append(" AND channel = ?");
            args.add(EduSupport.enumValue(channel, EduSupport.APPLICATION_CHANNELS, "channel", null));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (applicant_name LIKE ? OR application_no LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_application" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, application_no, plan_id, campus_id, department_id, applicant_name, "
                        + "id_card_encrypted, id_card_hash, gender, birth_date, phone_encrypted, phone_hash, "
                        + "guardian_name_encrypted, guardian_phone_encrypted, channel, crm_lead_id, "
                        + "first_choice_major, second_choice_major, exam_id, exam_score, interview_score, "
                        + "total_score, qualified, attachments, status, payment_status, offer_id, student_id, "
                        + "bill_id, submitted_at, confirmed_at, checked_in_at, review_deadline, active_token, "
                        + "remark, version, created_by, "
                        + "created_at, "
                        + "updated_at FROM edu_application" + where + " ORDER BY submitted_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::applicationView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 获取应用入口，入参依次为应用入口。
     *
     * @param applicationId 应用入口
     *
     * @return 应用入口
     */
    public Map<String, Object> getApplication(String applicationId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireApplication(tenantId, applicationId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220401");
        Map<String, Object> view = applicationView(row);
        view.put("logs", EduRows.query(jdbc, """
                SELECT action, from_status, to_status, operator_name, reason, created_at
                FROM edu_application_log WHERE tenant_id = ? AND application_id = ?
                ORDER BY created_at
                """, tenantId, applicationId).stream().map(log -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("action", EduRows.str(log, "action"));
            item.put("fromStatus", EduRows.str(log, "from_status"));
            item.put("toStatus", EduRows.str(log, "to_status"));
            item.put("operatorName", EduRows.str(log, "operator_name"));
            item.put("reason", EduRows.str(log, "reason"));
            item.put("createdAt", EduRows.iso(log, "created_at"));
            return item;
        }).toList());
        return view;
    }

    /**
     * 处理审阅，入参依次为应用入口、请求体。
     *
     * @param applicationId 应用入口
     *
     * @param request 请求体
     *
     * @return 审阅
     */
    @Transactional
    public Map<String, Object> review(String applicationId, ReviewRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireApplication(tenantId, applicationId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220401");
        String status = EduRows.str(row, "status");
        if (!List.of("SUBMITTED", "UNDER_REVIEW").contains(status)) {
            throw EduErrors.admissionTransition("报名状态 " + status + " 不允许审核");
        }
        if (request == null) {
            throw EduErrors.applicationInvalid("审核请求体不能为空");
        }
        String result = EduSupport.enumValue(request.result(),
                Set.of("APPROVED", "RETURNED", "REJECTED"), "result", null);
        String toStatus;
        Timestamp deadline = null;
        if ("APPROVED".equals(result)) {
            toStatus = "REVIEW_PASSED";
        } else if ("RETURNED".equals(result)) {
            toStatus = "RETURNED";
            deadline = EduSupport.ts(EduSupport.requireInstant(request.resubmitDeadline(),
                    "resubmitDeadline"));
        } else {
            if (EduSupport.trimToNull(request.reasonCode()) == null) {
                throw EduErrors.applicationInvalid("拒绝审核必须提供 reasonCode");
            }
            toStatus = "REVIEW_REJECTED";
        }
        int version = EduRows.intOr(row, "version", 0);
        if (request.version() != null && request.version() != version) {
            throw EduErrors.admissionConcurrency();
        }
        jdbc.update("""
                UPDATE edu_application SET status = ?, review_deadline = ?, active_token = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, toStatus, deadline, "REVIEW_REJECTED".equals(toStatus) ? null : "Y",
                EduSupport.now(), tenantId, applicationId, version);
        String logId = log(tenantId, applicationId, "REVIEW", status, toStatus,
                request.reasonCode(), request.reason());
        eventPublisher.publish(EduTopics.ADMISSION_REVIEWED, EduTopics.ADMISSION_REVIEWED,
                Map.of("applicationId", applicationId, "result", result,
                        "reasonCode", request.reasonCode() == null ? "" : request.reasonCode(),
                        "operatorId", EduSupport.operatorId(),
                        "revision", version + 1, "effectiveAt", Instant.now().toString()));
        Map<String, Object> updated = requireApplication(tenantId, applicationId);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("applicationId", applicationId);
        view.put("status", toStatus);
        view.put("logId", logId);
        view.put("operatorName", EduSupport.operatorName());
        view.put("reviewedAt", EduRows.iso(requireLog(tenantId, logId), "created_at"));
        return view;
    }

    /**
     * 取消应用入口，入参依次为应用入口、请求体。
     *
     * @param applicationId 应用入口
     *
     * @param request 请求体
     *
     * @return 应用入口
     */
    @Transactional
    public Map<String, Object> cancelApplication(String applicationId, CancelRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireApplication(tenantId, applicationId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220401");
        String status = EduRows.str(row, "status");
        if ("CANCELLED".equals(status)) {
            return applicationView(row);
        }
        if (List.of("CHECKED_IN", "REVIEW_REJECTED").contains(status)) {
            throw EduErrors.admissionTransition("报名状态 " + status + " 不允许取消");
        }
        if ("OFFERED".equals(status) || "CONFIRMED".equals(status)) {
            throw EduErrors.admissionPrecondition("已发录取的报名请走放弃/撤回录取");
        }
        String reason = request == null ? "考生取消" : EduSupport.requireText(request.reason(), "reason");
        jdbc.update("""
                UPDATE edu_application SET status = 'CANCELLED', active_token = NULL,
                    version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, EduSupport.now(), tenantId, applicationId);
        log(tenantId, applicationId, "CANCEL", status, "CANCELLED", reason, reason);
        return applicationView(requireApplication(tenantId, applicationId));
    }

    /**
     * 处理相关数据，入参依次为应用入口、请求体。
     *
     * @param applicationId 应用入口
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> recordExamResult(String applicationId, ExamResultRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireApplication(tenantId, applicationId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220401");
        String status = EduRows.str(row, "status");
        if (!List.of("REVIEW_PASSED", "EXAM_SCHEDULED").contains(status)) {
            throw EduErrors.admissionTransition("报名状态 " + status + " 不允许录入考试成绩");
        }
        Map<String, Object> plan = requirePlan(tenantId, EduRows.str(row, "plan_id"));
        String examId = EduSupport.trimToNull(request.examId());
        boolean newExamAssignment = examId != null && !examId.equals(EduRows.str(row, "exam_id"));
        if (newExamAssignment) {
            Map<String, Object> exam = requireExam(tenantId, examId);
            if (!EduRows.str(exam, "plan_id").equals(EduRows.str(row, "plan_id"))) {
                throw EduErrors.applicationInvalid("考试场次不属于该招生计划");
            }
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM edu_application WHERE tenant_id = ? AND exam_id = ?
                      AND id <> ?
                    """, Integer.class, tenantId, examId, applicationId);
            if (count != null && count >= EduRows.intOr(exam, "capacity", 0)) {
                throw EduErrors.admissionCapacity("考试场次容量已满");
            }
            jdbc.update("""
                    UPDATE edu_admission_exam SET applicant_count = applicant_count + 1,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, EduSupport.now(), tenantId, examId);
        }
        BigDecimal examScore = score(request.examScore(), "examScore");
        BigDecimal interviewScore = score(request.interviewScore(), "interviewScore");
        if (examScore == null && interviewScore == null) {
            throw EduErrors.applicationInvalid("考试成绩与面试成绩至少填写一项");
        }
        BigDecimal total = (examScore == null ? BigDecimal.ZERO : examScore)
                .add(interviewScore == null ? BigDecimal.ZERO : interviewScore);
        BigDecimal minScore = EduRows.dec(plan, "min_score");
        Boolean qualified = plan.get("min_score") == null ? null : total.compareTo(minScore) >= 0;
        jdbc.update("""
                UPDATE edu_application SET exam_id = COALESCE(?, exam_id), exam_score = ?,
                    interview_score = ?, total_score = ?, qualified = ?, status = 'EXAM_SCHEDULED',
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, examId, examScore, interviewScore, total, qualified, EduSupport.now(), tenantId,
                applicationId);
        return applicationView(requireApplication(tenantId, applicationId));
    }

    // ---------------------------------------------------------------- 考试场次

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createExam(AdmissionExamRequest request) {
        String tenantId = EduSupport.requireTenant();
        String planId = EduSupport.requireText(request.planId(), "planId");
        Map<String, Object> plan = requirePlan(tenantId, planId);
        String campusId = request.campusId() == null ? EduRows.str(plan, "campus_id")
                : EduSupport.requireText(request.campusId(), "campusId");
        EduSupport.assertCampus(campusId, "FL220401");
        String examType = EduSupport.enumValue(request.examType(), EduSupport.ADMISSION_EXAM_TYPES,
                "examType", null);
        LocalDate examDate = EduSupport.requireDate(request.examDate(), "examDate");
        String startTime = EduSupport.requireText(request.startTime(), "startTime");
        String endTime = EduSupport.requireText(request.endTime(), "endTime");
        String venueText = EduSupport.requireText(request.venueText(), "venueText");
        int capacity = EduSupport.intValue(request.capacity(), 0, "capacity", 1, 10000);
        String examId = EduSupport.id("aex");
        String examNo = "AEX" + EduSupport.today().toString().replace("-", "")
                + sequence.nextPlain("admission-exam").substring(4);
        try {
            jdbc.update("""
                    INSERT INTO edu_admission_exam (id, tenant_id, exam_no, plan_id, campus_id,
                        exam_type, exam_date, start_time, end_time, venue_room_id, venue_text,
                        capacity, applicant_count, invigilator_ids, status, version, created_by,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 'PLANNED', 0, ?, ?, ?)
                    """, examId, tenantId, examNo, planId, campusId, examType,
                    Date.valueOf(examDate), startTime, endTime,
                    EduSupport.trimToNull(request.venueRoomId()), venueText, capacity,
                    EduSupport.jsonList(request.invigilatorIds()), EduSupport.operatorId(),
                    EduSupport.now(), EduSupport.now());
        } catch (DuplicateKeyException ex) {
            throw EduErrors.admissionTransition("同计划同日期同时段同地点考试场次已存在");
        }
        return examView(requireExam(tenantId, examId));
    }

    /**
     * 发布相关数据，入参依次为examId 入参。
     *
     * @param examId examId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> publishExam(String examId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> exam = requireExam(tenantId, examId);
        EduSupport.assertCampus(EduRows.str(exam, "campus_id"), "FL220401");
        if ("PUBLISHED".equals(EduRows.str(exam, "status"))) {
            return examView(exam);
        }
        int updated = jdbc.update("""
                UPDATE edu_admission_exam SET status = 'PUBLISHED', version = version + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'PLANNED'
                """, EduSupport.now(), tenantId, examId);
        if (updated == 0) {
            throw EduErrors.admissionTransition("场次状态不允许发布：" + EduRows.str(exam, "status"));
        }
        return examView(requireExam(tenantId, examId));
    }

    // ---------------------------------------------------------------- 录取

    /**
     * 查询列表相关数据，入参依次为planId 入参、状态、页码、每页条数。
     *
     * @param planId planId 入参
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public Map<String, Object> listOffers(String planId, String status, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (planId != null && !planId.isBlank()) {
            where.append(" AND plan_id = ?");
            args.add(planId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.OFFER_STATUSES, "status", null));
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_offer" + where, Integer.class,
                args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, offer_no, application_id, plan_id, campus_id, department_id, major_code, "
                        + "level, accept_deadline, deposit_amount, bill_id, payment_id, paid_amount, "
                        + "manual_payment_no, status, issued_at, accepted_at, revoked_at, remark, active_token, "
                        + "version, created_by, created_at, "
                        + "updated_at FROM edu_offer" + where + " ORDER BY issued_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::offerView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public Map<String, Object> createOffers(OfferBatchRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null || request.applicationIds() == null || request.applicationIds().isEmpty()) {
            throw EduErrors.admissionParam("applicationIds 不能为空");
        }
        if (request.applicationIds().size() > offerBatchMax) {
            throw EduErrors.admissionCapacity("单批发录取不得超过 " + offerBatchMax + " 条");
        }
        Timestamp deadline = request.acceptDeadline() == null
                ? Timestamp.from(Instant.now().plusSeconds(86400))
                : EduSupport.ts(EduSupport.requireInstant(request.acceptDeadline(), "acceptDeadline"));
        BigDecimal deposit = EduSupport.nonNegative(request.depositAmount(), "depositAmount");
        List<Map<String, Object>> succeeded = new ArrayList<>();
        List<Map<String, Object>> failed = new ArrayList<>();
        String planId = null;
        for (String applicationId : request.applicationIds()) {
            try {
                Map<String, Object> offer = transactionTemplate.execute(status -> createOneOffer(
                        tenantId, applicationId, deadline, deposit));
                succeeded.add(offer);
                planId = String.valueOf(offer.get("planId"));
            } catch (ApiException ex) {
                Map<String, Object> failure = new LinkedHashMap<>();
                failure.put("applicationId", applicationId);
                failure.put("code", ex.getCode());
                failure.put("message", ex.getMessage());
                failed.add(failure);
            }
        }
        Integer remaining = null;
        if (planId != null) {
            Map<String, Object> plan = requirePlan(tenantId, planId);
            remaining = remaining(plan);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("succeeded", succeeded);
        result.put("failed", failed);
        result.put("planRemaining", remaining);
        return result;
    }

    /**
     * 确认相关数据，入参依次为offerId 入参、请求体。
     *
     * @param offerId offerId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> confirmOffer(String offerId, OfferConfirmRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> offer = requireOffer(tenantId, offerId);
        EduSupport.assertCampus(EduRows.str(offer, "campus_id"), "FL220401");
        String status = EduRows.str(offer, "status");
        if ("ACCEPTED".equals(status)) {
            return offerView(offer);
        }
        if (!"ISSUED".equals(status)) {
            throw EduErrors.offerExpired();
        }
        Timestamp deadline = EduRows.ts(offer, "accept_deadline");
        if (deadline != null && deadline.toInstant().isBefore(Instant.now())) {
            throw EduErrors.offerExpired();
        }
        String manualPaymentNo = request == null ? null
                : EduSupport.trimToNull(request.manualPaymentNo());
        if (manualPaymentNo == null) {
            throw EduErrors.admissionPrecondition("线下缴费人工确认必须提供 manualPaymentNo");
        }
        BigDecimal paid = request.manualAmount() == null ? EduRows.dec(offer, "deposit_amount")
                : EduSupport.nonNegative(request.manualAmount(), "manualAmount");
        return acceptOffer(tenantId, offer, null, null, paid, manualPaymentNo,
                request.remark(), "MANUAL");
    }

    /**
     * 缴费到账事件驱动的录取确认（FIN 与 EDU 解耦）：同一 offer 重复投递只确认一次。
     */
    @Transactional
    public Map<String, Object> confirmFromPayment(String tenantId, String offerId, String billId,
                                                  String paymentId, BigDecimal amount) {
        Map<String, Object> offer = EduRows.one(jdbc,
                "SELECT id, tenant_id, offer_no, application_id, plan_id, campus_id, department_id, major_code, "
                        + "level, accept_deadline, deposit_amount, bill_id, payment_id, paid_amount, "
                        + "manual_payment_no, status, issued_at, accepted_at, revoked_at, remark, active_token, "
                        + "version, created_by, created_at, "
                        + "updated_at FROM edu_offer WHERE tenant_id = ? AND id = ?", tenantId, offerId);
        if (offer == null) {
            return null;
        }
        if (!"ISSUED".equals(EduRows.str(offer, "status"))) {
            return offerView(offer);
        }
        if (billId != null && !billId.equals(EduRows.str(offer, "bill_id"))) {
            jdbc.update("""
                    UPDATE edu_offer SET bill_id = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, billId, EduSupport.now(), tenantId, offerId);
        }
        return acceptOffer(tenantId, offer, billId, paymentId, amount, null, null, "ONLINE");
    }

    private Map<String, Object> acceptOffer(String tenantId, Map<String, Object> offer, String billId,
                                            String paymentId, BigDecimal paidAmount,
                                            String manualPaymentNo, String remark, String channel) {
        String offerId = EduRows.str(offer, "id");
        int version = EduRows.intOr(offer, "version", 0);
        Timestamp now = EduSupport.now();
        int updated = jdbc.update("""
                UPDATE edu_offer SET status = 'ACCEPTED', accepted_at = ?, bill_id = COALESCE(?, bill_id),
                    payment_id = COALESCE(?, payment_id), paid_amount = ?, manual_payment_no = ?,
                    remark = COALESCE(?, remark), version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'ISSUED' AND version = ?
                """, now, billId, paymentId, EduSupport.amount(paidAmount), manualPaymentNo, remark,
                now, tenantId, offerId, version);
        if (updated == 0) {
            Map<String, Object> latest = requireOffer(tenantId, offerId);
            if ("ACCEPTED".equals(EduRows.str(latest, "status"))) {
                return offerView(latest);
            }
            throw EduErrors.admissionConcurrency();
        }
        String planId = EduRows.str(offer, "plan_id");
        // 名额从 issued 转入 accepted，remaining 不变
        jdbc.update("""
                UPDATE edu_admission_plan SET issued_count = CASE WHEN issued_count > 0
                        THEN issued_count - 1 ELSE 0 END, accepted_count = accepted_count + 1,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, tenantId, planId);
        String applicationId = EduRows.str(offer, "application_id");
        jdbc.update("""
                UPDATE edu_application SET status = 'CONFIRMED', payment_status = 'PAID',
                    confirmed_at = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, applicationId);
        log(tenantId, applicationId, "CONFIRM", "OFFERED", "CONFIRMED", null,
                "缴费确认(" + channel + ")");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("offerId", offerId);
        payload.put("applicationId", applicationId);
        payload.put("planId", planId);
        payload.put("billId", billId);
        payload.put("paymentId", paymentId);
        payload.put("paidAmount", EduSupport.amount(paidAmount).toPlainString());
        payload.put("confirmedAt", now.toInstant().toString());
        payload.put("revision", version + 1);
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.ADMISSION_CONFIRMED, EduTopics.ADMISSION_CONFIRMED, payload);
        return offerView(requireOffer(tenantId, offerId));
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
    public Map<String, Object> declineOffer(String offerId, CancelRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> offer = requireOffer(tenantId, offerId);
        EduSupport.assertCampus(EduRows.str(offer, "campus_id"), "FL220401");
        String reason = request == null ? "考生放弃" : EduSupport.requireText(request.reason(), "reason");
        if ("DECLINED".equals(EduRows.str(offer, "status"))) {
            return offerView(offer);
        }
        if (!"ISSUED".equals(EduRows.str(offer, "status"))) {
            throw EduErrors.admissionTransition("录取状态 " + EduRows.str(offer, "status")
                    + " 不允许放弃，已缴费请走退费");
        }
        releaseOffer(tenantId, offer, "DECLINED", "DECLINED", reason, "DECLINED");
        return offerView(requireOffer(tenantId, offerId));
    }

    /**
     * 撤销相关数据，入参依次为offerId 入参、请求体。
     *
     * @param offerId offerId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> revokeOffer(String offerId, CancelRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> offer = requireOffer(tenantId, offerId);
        EduSupport.assertCampus(EduRows.str(offer, "campus_id"), "FL220401");
        String reason = request == null ? "招生办撤回" : EduSupport.requireText(request.reason(), "reason");
        String status = EduRows.str(offer, "status");
        if ("REVOKED".equals(status)) {
            return offerView(offer);
        }
        if (!List.of("ISSUED", "ACCEPTED").contains(status)) {
            throw EduErrors.admissionTransition("录取状态 " + status + " 不允许撤回");
        }
        releaseOffer(tenantId, offer, "REVOKED", "REVOKED", reason, "REVOKED");
        return offerView(requireOffer(tenantId, offerId));
    }

    private void releaseOffer(String tenantId, Map<String, Object> offer, String toStatus,
                              String appStatus, String reason, String changeType) {
        String offerId = EduRows.str(offer, "id");
        String fromStatus = EduRows.str(offer, "status");
        Timestamp now = EduSupport.now();
        int updated = jdbc.update("""
                UPDATE edu_offer SET status = ?, active_token = NULL, revoked_at = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, now, now, tenantId, offerId, fromStatus);
        if (updated == 0) {
            throw EduErrors.admissionConcurrency();
        }
        String planId = EduRows.str(offer, "plan_id");
        if ("ACCEPTED".equals(fromStatus)) {
            jdbc.update("""
                    UPDATE edu_admission_plan SET accepted_count = CASE WHEN accepted_count > 0
                            THEN accepted_count - 1 ELSE 0 END, version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, now, tenantId, planId);
        } else {
            jdbc.update("""
                    UPDATE edu_admission_plan SET issued_count = CASE WHEN issued_count > 0
                            THEN issued_count - 1 ELSE 0 END, version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, now, tenantId, planId);
        }
        String applicationId = EduRows.str(offer, "application_id");
        String paymentStatus = "ACCEPTED".equals(fromStatus) ? "REFUND_PENDING" : "UNPAID";
        jdbc.update("""
                UPDATE edu_application SET status = 'CANCELLED', payment_status = ?,
                    active_token = NULL, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, paymentStatus, now, tenantId, applicationId);
        log(tenantId, applicationId, "CANCEL", "OFFERED", "CANCELLED", changeType, reason);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("offerId", offerId);
        payload.put("offerNo", EduRows.str(offer, "offer_no"));
        payload.put("applicationId", applicationId);
        payload.put("planId", planId);
        payload.put("acceptDeadline", EduRows.iso(offer, "accept_deadline"));
        payload.put("depositAmount", EduRows.dec(offer, "deposit_amount").toPlainString());
        payload.put("changeType", changeType);
        payload.put("reason", reason);
        payload.put("revision", EduRows.intOr(offer, "version", 0) + 1);
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.ADMISSION_OFFERED, EduTopics.ADMISSION_OFFERED, payload);
    }

    // ---------------------------------------------------------------- 报到

    /**
     * 创建入学，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 入学
     */
    @Transactional
    public Map<String, Object> createEnrollment(EnrollmentRequest request) {
        String tenantId = EduSupport.requireTenant();
        String offerId = EduSupport.requireText(request.offerId(), "offerId");
        Map<String, Object> offer = requireOffer(tenantId, offerId);
        EduSupport.assertCampus(EduRows.str(offer, "campus_id"), "FL220401");
        Map<String, Object> existing = EduRows.one(jdbc,
                "SELECT id, tenant_id, enrollment_no, offer_id, application_id, student_id, campus_id, "
                        + "department_id, major_code, class_id, checkin_at, status, defer_to_year, term, bill_id, "
                        + "operator_id, operator_name, version, created_at, "
                        + "updated_at FROM edu_enrollment WHERE tenant_id = ? AND offer_id = ?", tenantId, offerId);
        if (existing != null) {
            return enrollmentView(existing);
        }
        if (!"ACCEPTED".equals(EduRows.str(offer, "status"))) {
            throw EduErrors.admissionPrecondition("录取未缴费确认，不能报到");
        }
        String campusId = request.campusId() == null ? EduRows.str(offer, "campus_id")
                : EduSupport.requireText(request.campusId(), "campusId");
        String departmentId = request.departmentId() == null ? EduRows.str(offer, "department_id")
                : EduSupport.requireText(request.departmentId(), "departmentId");
        String majorCode = request.majorCode() == null ? EduRows.str(offer, "major_code")
                : EduSupport.requireText(request.majorCode(), "majorCode");
        EduSupport.assertCampus(campusId, "FL220401");
        Instant checkin = EduSupport.instant(request.checkinAt(), "checkinAt", Instant.now());
        String term = EduSupport.termOf(checkin.atZone(EduSupport.ZONE).toLocalDate());
        String enrollmentId = EduSupport.id("enr");
        String enrollmentNo = sequence.next("admission-enrollment", "ENR");
        Timestamp now = EduSupport.now();
        jdbc.update("""
                INSERT INTO edu_enrollment (id, tenant_id, enrollment_no, offer_id, application_id,
                    campus_id, department_id, major_code, class_id, checkin_at, status, term,
                    operator_id, operator_name, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'CHECKED_IN', ?, ?, ?, 0, ?, ?)
                """, enrollmentId, tenantId, enrollmentNo, offerId, EduRows.str(offer, "application_id"),
                campusId, departmentId, majorCode, EduSupport.trimToNull(request.classId()),
                EduSupport.ts(checkin), term, EduSupport.operatorId(), EduSupport.operatorName(),
                now, now);
        Map<String, Object> application = requireApplication(tenantId,
                EduRows.str(offer, "application_id"));
        String studentId;
        String studentNo;
        try {
            Map<String, Object> student = studentService.createFromAdmission(
                    new StudentRequest(EduRows.str(application, "id"), offerId, enrollmentId,
                            EduRows.str(application, "applicant_name"),
                            EduRows.str(application, "gender"),
                            EduRows.isoDate(application, "birth_date"),
                            crypto.decrypt(EduRows.str(application, "id_card_encrypted")),
                            crypto.decrypt(EduRows.str(application, "phone_encrypted")),
                            crypto.decrypt(EduRows.str(application, "guardian_name_encrypted")),
                            crypto.decrypt(EduRows.str(application, "guardian_phone_encrypted")),
                            campusId, departmentId, majorCode, null,
                            EduSupport.trimToNull(request.classId()),
                            String.valueOf(checkin.atZone(EduSupport.ZONE).getYear()),
                            EduRows.str(offer, "level"), "FULL_TIME",
                            checkin.atZone(EduSupport.ZONE).toLocalDate().toString(), null,
                            "ADMISSION", null));
            studentId = String.valueOf(student.get("studentId"));
            studentNo = String.valueOf(student.get("studentNo"));
        } catch (ApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw EduErrors.admissionDependency("学籍服务不可用，报到单保持待报到：" + ex.getMessage());
        }
        jdbc.update("""
                UPDATE edu_enrollment SET student_id = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, studentId, now, tenantId, enrollmentId);
        jdbc.update("""
                UPDATE edu_application SET status = 'CHECKED_IN', student_id = ?, checked_in_at = ?,
                    version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, studentId, now, now, tenantId, EduRows.str(offer, "application_id"));
        jdbc.update("""
                UPDATE edu_admission_plan SET enroll_count = enroll_count + 1,
                    version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, now, tenantId, EduRows.str(offer, "plan_id"));
        log(tenantId, EduRows.str(offer, "application_id"), "CHECK_IN", "CONFIRMED", "CHECKED_IN",
                null, "报到注册");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("enrollmentId", enrollmentId);
        payload.put("enrollmentNo", enrollmentNo);
        payload.put("applicationId", EduRows.str(offer, "application_id"));
        payload.put("offerId", offerId);
        payload.put("studentId", studentId);
        payload.put("studentNo", studentNo);
        payload.put("campusId", campusId);
        payload.put("majorCode", majorCode);
        payload.put("classId", EduSupport.trimToNull(request.classId()));
        payload.put("term", term);
        payload.put("revision", 1);
        payload.put("effectiveAt", checkin.toString());
        eventPublisher.publish(EduTopics.ADMISSION_ENROLLED, EduTopics.ADMISSION_ENROLLED, payload);
        return enrollmentView(EduRows.one(jdbc,
                "SELECT id, tenant_id, enrollment_no, offer_id, application_id, student_id, campus_id, "
                        + "department_id, major_code, class_id, checkin_at, status, defer_to_year, term, bill_id, "
                        + "operator_id, operator_name, version, created_at, "
                        + "updated_at FROM edu_enrollment WHERE tenant_id = ? AND id = ?", tenantId, enrollmentId));
    }

    public Map<String, Object> listEnrollments(String campusId, String status, String page,
                                               String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (campusId != null && !campusId.isBlank()) {
            where.append(" AND campus_id = ?");
            args.add(campusId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.ENROLLMENT_STATUSES, "status", null));
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_enrollment" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, enrollment_no, offer_id, application_id, student_id, campus_id, "
                        + "department_id, major_code, class_id, checkin_at, status, defer_to_year, term, bill_id, "
                        + "operator_id, operator_name, "
                        + "version, created_at, "
                        + "updated_at FROM edu_enrollment" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::enrollmentView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理入学，入参依次为入学、请求体。
     *
     * @param enrollmentId 入学
     *
     * @param request 请求体
     *
     * @return 入学
     */
    @Transactional
    public Map<String, Object> deferEnrollment(String enrollmentId, DeferRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> enrollment = EduRows.one(jdbc,
                "SELECT id, tenant_id, enrollment_no, offer_id, application_id, student_id, campus_id, "
                        + "department_id, major_code, class_id, checkin_at, status, defer_to_year, term, bill_id, "
                        + "operator_id, operator_name, version, created_at, "
                        + "updated_at FROM edu_enrollment WHERE tenant_id = ? AND id = ?", tenantId, enrollmentId);
        if (enrollment == null) {
            throw EduErrors.admissionNotFound();
        }
        EduSupport.assertCampus(EduRows.str(enrollment, "campus_id"), "FL220401");
        String status = EduRows.str(enrollment, "status");
        if ("DEFERRED".equals(status)) {
            return enrollmentView(enrollment);
        }
        if (!"PENDING".equals(status) && !"CHECKED_IN".equals(status)) {
            throw EduErrors.admissionTransition("报到单状态 " + status + " 不允许保留入学资格");
        }
        String deferToYear = EduSupport.schoolYear(request.deferToYear(), "deferToYear");
        jdbc.update("""
                UPDATE edu_enrollment SET status = 'DEFERRED', defer_to_year = ?,
                    version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, deferToYear, EduSupport.now(), tenantId, enrollmentId);
        jdbc.update("""
                UPDATE edu_admission_plan SET deferred_count = deferred_count + 1,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = (SELECT plan_id FROM edu_offer WHERE tenant_id = ?
                    AND id = ?)
                """, EduSupport.now(), tenantId, tenantId, EduRows.str(enrollment, "offer_id"));
        return enrollmentView(EduRows.one(jdbc,
                "SELECT id, tenant_id, enrollment_no, offer_id, application_id, student_id, campus_id, "
                        + "department_id, major_code, class_id, checkin_at, status, defer_to_year, term, bill_id, "
                        + "operator_id, operator_name, version, created_at, "
                        + "updated_at FROM edu_enrollment WHERE tenant_id = ? AND id = ?", tenantId, enrollmentId));
    }

    // ---------------------------------------------------------------- 漏斗

    /**
     * 处理相关数据，入参依次为planId 入参、schoolYear 入参。
     *
     * @param planId planId 入参
     *
     * @param schoolYear schoolYear 入参
     *
     * @return 相关数据
     */
    public Map<String, Object> funnel(String planId, String schoolYear) {
        String tenantId = EduSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE a.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (planId != null && !planId.isBlank()) {
            where.append(" AND a.plan_id = ?");
            args.add(planId.trim());
        }
        if (schoolYear != null && !schoolYear.isBlank()) {
            where.append(" AND p.school_year = ?");
            args.add(EduSupport.schoolYear(schoolYear, "schoolYear"));
        }
        appendCampusScope(where, args, "a.campus_id");
        String baseSql = " FROM edu_application a JOIN edu_admission_plan p ON p.id = a.plan_id"
                + " AND p.tenant_id = a.tenant_id" + where;
        Map<String, Object> counts = EduRows.one(jdbc, """
                SELECT COUNT(*) AS applied,
                    SUM(CASE WHEN a.status IN ('REVIEW_PASSED','EXAM_SCHEDULED','OFFERED','CONFIRMED',
                        'CHECKED_IN') THEN 1 ELSE 0 END) AS review_passed,
                    SUM(CASE WHEN a.offer_id IS NOT NULL THEN 1 ELSE 0 END) AS offered,
                    SUM(CASE WHEN a.status IN ('CONFIRMED','CHECKED_IN') THEN 1 ELSE 0 END) AS confirmed,
                    SUM(CASE WHEN a.status = 'CHECKED_IN' THEN 1 ELSE 0 END) AS enrolled
                """ + baseSql, args.toArray());
        int applied = counts == null ? 0 : EduRows.intOr(counts, "applied", 0);
        int enrolled = counts == null ? 0 : EduRows.intOr(counts, "enrolled", 0);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("planId", planId);
        result.put("schoolYear", schoolYear);
        result.put("applied", applied);
        result.put("reviewPassed", counts == null ? 0 : EduRows.intOr(counts, "review_passed", 0));
        result.put("offered", counts == null ? 0 : EduRows.intOr(counts, "offered", 0));
        result.put("confirmed", counts == null ? 0 : EduRows.intOr(counts, "confirmed", 0));
        result.put("enrolled", enrolled);
        result.put("conversionRate", applied == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(enrolled).divide(BigDecimal.valueOf(applied), 4,
                        RoundingMode.HALF_UP));
        result.put("byChannel", EduRows.query(jdbc, """
                        SELECT a.channel, COUNT(*) AS applied,
                            SUM(CASE WHEN a.status IN ('CONFIRMED','CHECKED_IN') THEN 1 ELSE 0 END)
                                AS confirmed
                        """ + baseSql + " GROUP BY a.channel", args.toArray()).stream().map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("channel", EduRows.str(row, "channel"));
            item.put("applied", EduRows.intOr(row, "applied", 0));
            item.put("confirmed", EduRows.intOr(row, "confirmed", 0));
            return item;
        }).toList());
        return result;
    }

    // ---------------------------------------------------------------- 事件与定时任务

    /** 录取通知逾期失效（15 分钟粒度定时任务）：名额回退并把报名置 CANCELLED。 */
    @Transactional
    public int expireOffers(String tenantId) {
        List<Map<String, Object>> expired = EduRows.query(jdbc, """
                SELECT id, tenant_id, offer_no, application_id, plan_id, campus_id, department_id, major_code, level,
                       accept_deadline, deposit_amount, bill_id, payment_id, paid_amount, manual_payment_no, status,
                       issued_at, accepted_at, revoked_at, remark, active_token, version, created_by, created_at,
                       updated_at FROM edu_offer WHERE tenant_id = ? AND status = 'ISSUED'
                  AND accept_deadline < ?
                """, tenantId, EduSupport.now());
        int count = 0;
        for (Map<String, Object> offer : expired) {
            int updated = jdbc.update("""
                    UPDATE edu_offer SET status = 'EXPIRED', active_token = NULL,
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'ISSUED'
                    """, EduSupport.now(), tenantId, EduRows.str(offer, "id"));
            if (updated == 0) {
                continue;
            }
            jdbc.update("""
                    UPDATE edu_admission_plan SET issued_count = CASE WHEN issued_count > 0
                            THEN issued_count - 1 ELSE 0 END, version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, EduSupport.now(), tenantId, EduRows.str(offer, "plan_id"));
            jdbc.update("""
                    UPDATE edu_application SET status = 'CANCELLED', active_token = NULL,
                        version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                        AND status = 'OFFERED'
                    """, EduSupport.now(), tenantId, EduRows.str(offer, "application_id"));
            log(tenantId, EduRows.str(offer, "application_id"), "CANCEL", "OFFERED", "CANCELLED",
                    "EXPIRED", "录取通知逾期未缴费");
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("offerId", EduRows.str(offer, "id"));
            payload.put("offerNo", EduRows.str(offer, "offer_no"));
            payload.put("applicationId", EduRows.str(offer, "application_id"));
            payload.put("planId", EduRows.str(offer, "plan_id"));
            payload.put("acceptDeadline", EduRows.iso(offer, "accept_deadline"));
            payload.put("depositAmount", EduRows.dec(offer, "deposit_amount").toPlainString());
            payload.put("changeType", "EXPIRED");
            payload.put("revision", EduRows.intOr(offer, "version", 0) + 1);
            payload.put("effectiveAt", EduSupport.now().toInstant().toString());
            eventPublisher.publish(EduTopics.ADMISSION_OFFERED, EduTopics.ADMISSION_OFFERED, payload);
            count++;
        }
        return count;
    }

    /** 招生定金账单创建后回填录取引用（FIN 出账同库直连）。 */
    public void attachBill(String tenantId, String offerId, String billId) {
        jdbc.update("""
                UPDATE edu_offer SET bill_id = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND bill_id IS NULL
                """, billId, EduSupport.now(), tenantId, offerId);
        jdbc.update("""
                UPDATE edu_application SET bill_id = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND offer_id = ?
                """, billId, EduSupport.now(), tenantId, offerId);
    }

    /**
     * 查询相关数据，入参依次为租户标识、billId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    public Map<String, Object> findOfferByBill(String tenantId, String billId) {
        return EduRows.one(jdbc, "SELECT id, tenant_id, offer_no, application_id, plan_id, campus_id, department_id, "
                + "major_code, level, accept_deadline, deposit_amount, bill_id, payment_id, paid_amount, "
                + "manual_payment_no, status, issued_at, accepted_at, revoked_at, remark, active_token, version, "
                + "created_by, created_at, updated_at FROM edu_offer WHERE tenant_id = ? AND bill_id = ?",
                tenantId, billId);
    }

    // ---------------------------------------------------------------- 内部查询

    Map<String, Object> requirePlan(String tenantId, String planId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, plan_no, school_year, batch_code, campus_id, department_id, major_code, "
                        + "major_name, level, plan_count, issued_count, accepted_count, enroll_count, "
                        + "deferred_count, fee_standard_item_id, deposit_amount, application_start_at, "
                        + "application_end_at, exam_required, min_score, status, remark, version, created_by, "
                        + "created_at, "
                        + "updated_at FROM edu_admission_plan WHERE tenant_id = ? AND id = ?", tenantId, planId);
        if (row == null) {
            throw EduErrors.admissionNotFound();
        }
        return row;
    }

    Map<String, Object> requireApplication(String tenantId, String applicationId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, application_no, plan_id, campus_id, department_id, applicant_name, "
                        + "id_card_encrypted, id_card_hash, gender, birth_date, phone_encrypted, phone_hash, "
                        + "guardian_name_encrypted, guardian_phone_encrypted, channel, crm_lead_id, "
                        + "first_choice_major, second_choice_major, exam_id, exam_score, interview_score, "
                        + "total_score, qualified, attachments, status, payment_status, offer_id, student_id, "
                        + "bill_id, submitted_at, confirmed_at, checked_in_at, review_deadline, active_token, "
                        + "remark, version, created_by, created_at, "
                        + "updated_at FROM edu_application WHERE tenant_id = ? AND id = ?", tenantId,
                applicationId);
        if (row == null) {
            throw EduErrors.admissionNotFound();
        }
        return row;
    }

    Map<String, Object> requireOffer(String tenantId, String offerId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, offer_no, application_id, plan_id, campus_id, department_id, major_code, "
                        + "level, accept_deadline, deposit_amount, bill_id, payment_id, paid_amount, "
                        + "manual_payment_no, status, issued_at, accepted_at, revoked_at, remark, active_token, "
                        + "version, created_by, created_at, "
                        + "updated_at FROM edu_offer WHERE tenant_id = ? AND id = ?", tenantId, offerId);
        if (row == null) {
            throw EduErrors.admissionNotFound();
        }
        return row;
    }

    Map<String, Object> requireExam(String tenantId, String examId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, exam_no, plan_id, campus_id, exam_type, exam_date, start_time, end_time, "
                        + "venue_room_id, venue_text, capacity, applicant_count, invigilator_ids, status, version, "
                        + "created_by, created_at, "
                        + "updated_at FROM edu_admission_exam WHERE tenant_id = ? AND id = ?", tenantId, examId);
        if (row == null) {
            throw EduErrors.admissionNotFound();
        }
        return row;
    }

    private Map<String, Object> requireLog(String tenantId, String logId) {
        return EduRows.one(jdbc,
                "SELECT id, tenant_id, application_id, action, from_status, to_status, operator_id, operator_name, "
                        + "reason, diff_json, "
                        + "created_at FROM edu_application_log WHERE tenant_id = ? AND id = ?", tenantId, logId);
    }

    // ---------------------------------------------------------------- 视图

    Map<String, Object> planView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("planId", EduRows.str(row, "id"));
        view.put("planNo", EduRows.str(row, "plan_no"));
        view.put("schoolYear", EduRows.str(row, "school_year"));
        view.put("batchCode", EduRows.str(row, "batch_code"));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("majorCode", EduRows.str(row, "major_code"));
        view.put("majorName", EduRows.str(row, "major_name"));
        view.put("level", EduRows.str(row, "level"));
        view.put("planCount", EduRows.intOr(row, "plan_count", 0));
        view.put("issuedCount", EduRows.intOr(row, "issued_count", 0));
        view.put("acceptedCount", EduRows.intOr(row, "accepted_count", 0));
        view.put("enrollCount", EduRows.intOr(row, "enroll_count", 0));
        view.put("deferredCount", EduRows.intOr(row, "deferred_count", 0));
        view.put("remaining", remaining(row));
        view.put("status", EduRows.str(row, "status"));
        view.put("feeStandardItemId", EduRows.str(row, "fee_standard_item_id"));
        view.put("depositAmount", EduRows.dec(row, "deposit_amount"));
        view.put("applicationStartAt", EduRows.iso(row, "application_start_at"));
        view.put("applicationEndAt", EduRows.iso(row, "application_end_at"));
        view.put("examRequired", EduRows.bool(row, "exam_required"));
        view.put("minScore", row.get("min_score") == null ? null : EduRows.dec(row, "min_score"));
        view.put("version", EduRows.intOr(row, "version", 0));
        view.put("createdAt", EduRows.iso(row, "created_at"));
        return view;
    }

    Map<String, Object> counters(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("planId", EduRows.str(row, "id"));
        view.put("planCount", EduRows.intOr(row, "plan_count", 0));
        view.put("issuedCount", EduRows.intOr(row, "issued_count", 0));
        view.put("acceptedCount", EduRows.intOr(row, "accepted_count", 0));
        view.put("enrollCount", EduRows.intOr(row, "enroll_count", 0));
        view.put("deferredCount", EduRows.intOr(row, "deferred_count", 0));
        view.put("remaining", remaining(row));
        view.put("status", EduRows.str(row, "status"));
        return view;
    }

    private int remaining(Map<String, Object> row) {
        return EduRows.intOr(row, "plan_count", 0) - EduRows.intOr(row, "issued_count", 0)
                - EduRows.intOr(row, "accepted_count", 0);
    }

    Map<String, Object> applicationView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("applicationId", EduRows.str(row, "id"));
        view.put("applicationNo", EduRows.str(row, "application_no"));
        view.put("planId", EduRows.str(row, "plan_id"));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("applicantName", EduRows.str(row, "applicant_name"));
        view.put("idCardMasked", EduSupport.maskIdNo(
                crypto.decrypt(EduRows.str(row, "id_card_encrypted"))));
        view.put("gender", EduRows.str(row, "gender"));
        view.put("birthDate", EduRows.isoDate(row, "birth_date"));
        view.put("phoneMasked", EduSupport.maskPhone(
                crypto.decrypt(EduRows.str(row, "phone_encrypted"))));
        view.put("channel", EduRows.str(row, "channel"));
        view.put("crmLeadId", EduRows.str(row, "crm_lead_id"));
        view.put("firstChoiceMajor", EduRows.str(row, "first_choice_major"));
        view.put("secondChoiceMajor", EduRows.str(row, "second_choice_major"));
        view.put("examId", EduRows.str(row, "exam_id"));
        view.put("examScore", row.get("exam_score") == null ? null : EduRows.dec(row, "exam_score"));
        view.put("interviewScore", row.get("interview_score") == null ? null
                : EduRows.dec(row, "interview_score"));
        view.put("totalScore", row.get("total_score") == null ? null
                : EduRows.dec(row, "total_score"));
        view.put("qualified", EduRows.boolOrNull(row, "qualified"));
        view.put("status", EduRows.str(row, "status"));
        view.put("paymentStatus", EduRows.str(row, "payment_status"));
        view.put("offerId", EduRows.str(row, "offer_id"));
        view.put("studentId", EduRows.str(row, "student_id"));
        view.put("billId", EduRows.str(row, "bill_id"));
        view.put("submittedAt", EduRows.iso(row, "submitted_at"));
        view.put("confirmedAt", EduRows.iso(row, "confirmed_at"));
        view.put("checkedInAt", EduRows.iso(row, "checked_in_at"));
        view.put("reviewDeadline", EduRows.iso(row, "review_deadline"));
        view.put("version", EduRows.intOr(row, "version", 0));
        return view;
    }

    Map<String, Object> offerView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("offerId", EduRows.str(row, "id"));
        view.put("offerNo", EduRows.str(row, "offer_no"));
        view.put("applicationId", EduRows.str(row, "application_id"));
        view.put("planId", EduRows.str(row, "plan_id"));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("majorCode", EduRows.str(row, "major_code"));
        view.put("level", EduRows.str(row, "level"));
        view.put("acceptDeadline", EduRows.iso(row, "accept_deadline"));
        view.put("depositAmount", EduRows.dec(row, "deposit_amount"));
        view.put("paidAmount", EduRows.dec(row, "paid_amount"));
        view.put("billId", EduRows.str(row, "bill_id"));
        view.put("paymentId", EduRows.str(row, "payment_id"));
        view.put("status", EduRows.str(row, "status"));
        view.put("issuedAt", EduRows.iso(row, "issued_at"));
        view.put("acceptedAt", EduRows.iso(row, "accepted_at"));
        view.put("revokedAt", EduRows.iso(row, "revoked_at"));
        view.put("version", EduRows.intOr(row, "version", 0));
        return view;
    }

    Map<String, Object> enrollmentView(Map<String, Object> row) {
        Map<String, Object> student = EduRows.one(jdbc,
                "SELECT student_no FROM edu_student WHERE tenant_id = ? AND id = ?",
                EduRows.str(row, "tenant_id"), EduRows.str(row, "student_id"));
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("enrollmentId", EduRows.str(row, "id"));
        view.put("enrollmentNo", EduRows.str(row, "enrollment_no"));
        view.put("offerId", EduRows.str(row, "offer_id"));
        view.put("applicationId", EduRows.str(row, "application_id"));
        view.put("studentId", EduRows.str(row, "student_id"));
        view.put("studentNo", student == null ? null : EduRows.str(student, "student_no"));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("majorCode", EduRows.str(row, "major_code"));
        view.put("classId", EduRows.str(row, "class_id"));
        view.put("checkinAt", EduRows.iso(row, "checkin_at"));
        view.put("status", EduRows.str(row, "status"));
        view.put("deferToYear", EduRows.str(row, "defer_to_year"));
        view.put("term", EduRows.str(row, "term"));
        view.put("billId", EduRows.str(row, "bill_id"));
        return view;
    }

    Map<String, Object> examView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("examId", EduRows.str(row, "id"));
        view.put("examNo", EduRows.str(row, "exam_no"));
        view.put("planId", EduRows.str(row, "plan_id"));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("examType", EduRows.str(row, "exam_type"));
        view.put("examDate", EduRows.isoDate(row, "exam_date"));
        view.put("startTime", EduRows.str(row, "start_time"));
        view.put("endTime", EduRows.str(row, "end_time"));
        view.put("venueRoomId", EduRows.str(row, "venue_room_id"));
        view.put("venueText", EduRows.str(row, "venue_text"));
        view.put("capacity", EduRows.intOr(row, "capacity", 0));
        view.put("applicantCount", EduRows.intOr(row, "applicant_count", 0));
        view.put("invigilatorIds", EduRows.str(row, "invigilator_ids"));
        view.put("status", EduRows.str(row, "status"));
        return view;
    }

    // ---------------------------------------------------------------- 私有

    private Map<String, Object> createOneOffer(String tenantId, String applicationId,
                                               Timestamp deadline, BigDecimal deposit) {
        Map<String, Object> application = requireApplication(tenantId, applicationId);
        EduSupport.assertCampus(EduRows.str(application, "campus_id"), "FL220401");
        String status = EduRows.str(application, "status");
        if (!List.of("REVIEW_PASSED", "EXAM_SCHEDULED").contains(status)) {
            throw EduErrors.admissionPrecondition("报名状态 " + status + " 不允许发录取，请先审核通过");
        }
        String planId = EduRows.str(application, "plan_id");
        Map<String, Object> plan = requirePlan(tenantId, planId);
        String planStatus = EduRows.str(plan, "status");
        if (!"PUBLISHED".equals(planStatus) && !"CLOSED".equals(planStatus)) {
            throw EduErrors.planNotOpen();
        }
        int reserved = jdbc.update("""
                UPDATE edu_admission_plan SET issued_count = issued_count + 1,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('PUBLISHED','CLOSED')
                  AND issued_count + accepted_count < plan_count
                """, EduSupport.now(), tenantId, planId);
        if (reserved == 0) {
            Map<String, Object> latest = requirePlan(tenantId, planId);
            if (remaining(latest) <= 0) {
                throw EduErrors.planFull();
            }
            throw EduErrors.admissionConcurrency();
        }
        String offerId = EduSupport.id("ofr");
        String offerNo = sequence.next("admission-offer", "OFR");
        Timestamp now = EduSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO edu_offer (id, tenant_id, offer_no, application_id, plan_id,
                        campus_id, department_id, major_code, level, accept_deadline, deposit_amount,
                        paid_amount, status, issued_at, active_token, version, created_by,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 'ISSUED', ?, 'Y', 0, ?, ?, ?)
                    """, offerId, tenantId, offerNo, applicationId, planId,
                    EduRows.str(application, "campus_id"),
                    EduRows.str(application, "department_id"),
                    EduRows.str(application, "first_choice_major"),
                    EduRows.str(plan, "level"), deadline, deposit, now,
                    EduSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw EduErrors.offerDuplicate();
        }
        jdbc.update("""
                UPDATE edu_application SET status = 'OFFERED', offer_id = ?, version = version + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, offerId, now, tenantId, applicationId);
        log(tenantId, applicationId, "OFFER", status, "OFFERED", null, "发放录取通知");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("offerId", offerId);
        payload.put("offerNo", offerNo);
        payload.put("applicationId", applicationId);
        payload.put("planId", planId);
        payload.put("acceptDeadline", deadline.toInstant().toString());
        payload.put("depositAmount", deposit.toPlainString());
        payload.put("changeType", "ISSUED");
        payload.put("revision", 1);
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.ADMISSION_OFFERED, EduTopics.ADMISSION_OFFERED, payload);
        return offerView(requireOffer(tenantId, offerId));
    }

    private void publishApplied(Map<String, Object> row, int revision) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("applicationId", EduRows.str(row, "id"));
        payload.put("applicationNo", EduRows.str(row, "application_no"));
        payload.put("planId", EduRows.str(row, "plan_id"));
        payload.put("campusId", EduRows.str(row, "campus_id"));
        payload.put("majorCode", EduRows.str(row, "first_choice_major"));
        payload.put("channel", EduRows.str(row, "channel"));
        payload.put("crmLeadId", EduRows.str(row, "crm_lead_id"));
        payload.put("submittedAt", EduRows.iso(row, "submitted_at"));
        payload.put("revision", revision);
        payload.put("effectiveAt", EduRows.iso(row, "submitted_at"));
        eventPublisher.publish(EduTopics.ADMISSION_APPLIED, EduTopics.ADMISSION_APPLIED, payload);
    }

    private String log(String tenantId, String applicationId, String action, String from, String to,
                       String reasonCode, String reason) {
        String logId = EduSupport.id("aplg");
        jdbc.update("""
                INSERT INTO edu_application_log (id, tenant_id, application_id, action, from_status,
                    to_status, operator_id, operator_name, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, logId, tenantId, applicationId, action, from, to, EduSupport.operatorId(),
                EduSupport.operatorName(),
                EduSupport.trimToNull((reasonCode == null ? "" : reasonCode + " ") + (reason == null ? "" : reason)),
                EduSupport.now());
        return logId;
    }

    private String validateAttachments(List<Attachment> attachments) {
        if (attachments == null || attachments.isEmpty()) {
            return null;
        }
        if (attachments.size() > attachmentMaxCount) {
            throw EduErrors.applicationInvalid("附件数量不得超过 " + attachmentMaxCount + " 个");
        }
        List<String> fileIds = new ArrayList<>();
        for (Attachment attachment : attachments) {
            if (attachment == null || EduSupport.trimToNull(attachment.fileId()) == null) {
                throw EduErrors.applicationInvalid("附件 fileId 不能为空");
            }
            if (attachment.size() != null && attachment.size() > attachmentMaxBytes) {
                throw EduErrors.applicationInvalid("单个附件不得超过 20MB");
            }
            fileIds.add(attachment.fileId());
        }
        return EduSupport.jsonList(fileIds);
    }

    private BigDecimal score(BigDecimal value, String field) {
        if (value == null) {
            return null;
        }
        if (value.signum() < 0 || value.compareTo(BigDecimal.valueOf(1000)) > 0) {
            throw EduErrors.applicationInvalid(field + " 取值范围为 0-1000");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private int resolveVersion(Integer bodyVersion, Integer ifMatch, int current) {
        Integer version = bodyVersion != null ? bodyVersion : ifMatch;
        if (version == null) {
            return current;
        }
        if (version != current) {
            throw EduErrors.admissionConcurrency();
        }
        return version;
    }

    private void appendCampusScope(StringBuilder where, List<Object> args) {
        appendCampusScope(where, args, "campus_id");
    }

    private void appendCampusScope(StringBuilder where, List<Object> args, String column) {
        if (EduSupport.campusScopeAll()) {
            return;
        }
        var campuses = EduSupport.allowedCampuses();
        if (campuses.isEmpty()) {
            where.append(" AND 1 = 0");
            return;
        }
        where.append(" AND ").append(column).append(" IN (")
                .append(String.join(",", Collections.nCopies(campuses.size(), "?")))
                .append(")");
        args.addAll(campuses);
    }
}
