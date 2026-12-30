package com.fenglin.cloud.hcm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.hcm.dao.AttRepository;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dto.AttDtos.ApplyLeaveRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.ApplyOvertimeRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.LeaveBalance;
import com.fenglin.cloud.hcm.dto.AttDtos.LeaveRequestView;
import com.fenglin.cloud.hcm.dto.AttDtos.LeaveType;
import com.fenglin.cloud.hcm.dto.AttDtos.OvertimeView;
import com.fenglin.cloud.hcm.event.AttTopics;

/**
 * 请假与加班：假期类型与额度、请假申请与审批（自动路由直属上级，缺省转 HR）、
 * 加班申请与审批（审批通过后折算调休额度）。
 */
@Service
public class AttLeaveService {

    private static final Set<String> OVERTIME_TYPES = Set.of("WORKDAY", "WEEKEND", "HOLIDAY");
    private static final Set<String> FULL_SCOPE_ROLES =
            Set.of("HR_ADMIN", "TENANT_ADMIN", "PLATFORM_ADMIN");

    private final AttRepository repository;
    private final HcmRepository hcmRepository;
    private final HcmScopeResolver scopeResolver;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public AttLeaveService(AttRepository repository, HcmRepository hcmRepository,
                           HcmScopeResolver scopeResolver, DomainEventPublisher eventPublisher,
                           AuditClient auditClient) {
        this.repository = repository;
        this.hcmRepository = hcmRepository;
        this.scopeResolver = scopeResolver;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 假期类型与额度

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<LeaveType> leaveTypes() {
        String tenantId = AttSupport.requireTenant();
        return repository.findLeaveTypes(tenantId).stream().map(this::toLeaveType).toList();
    }

    /**
     * 处理相关数据，入参依次为年度。
     *
     * @param year 年度
     *
     * @return 相关数据
     */
    public List<LeaveBalance> balances(String year) {
        String tenantId = AttSupport.requireTenant();
        HcmRepository.EmployeeRow employee = AttSupport.currentEmployee(hcmRepository, tenantId)
                .orElse(null);
        if (employee == null) {
            return List.of();
        }
        int resolvedYear = parseYear(year);
        List<LeaveBalance> items = new ArrayList<>();
        for (AttRepository.LeaveTypeRow type : repository.findLeaveTypes(tenantId)) {
            if (!type.requiresBalance()) {
                continue;
            }
            AttRepository.LeaveBalanceRow balance = repository
                    .findLeaveBalance(tenantId, employee.id(), type.id(), resolvedYear)
                    .orElse(null);
            BigDecimal granted = balance == null ? type.annualQuota() : balance.grantedDays();
            BigDecimal used = balance == null ? AttSupport.ZERO : balance.usedDays();
            items.add(new LeaveBalance(type.id(), type.name(), resolvedYear, granted, used,
                    granted.subtract(used).max(BigDecimal.ZERO)));
        }
        return items;
    }

    // ---------------------------------------------------------------- 请假

    /**
     * 处理相关数据，入参依次为状态、员工标识、起始时间、截止时间。
     *
     * @param status 状态
     *
     * @param employeeId 员工标识
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public List<LeaveRequestView> leaves(String status, String employeeId, String from, String to) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        LocalDate fromDate = AttSupport.parseDate(from, "from", null);
        LocalDate toDate = AttSupport.parseDate(to, "to", null);
        String resolvedStatus = resolveStatus(status);
        Set<String> visible = visibleEmployeeIds(tenantId, scope);
        if (visible.isEmpty()) {
            return List.of();
        }
        Map<String, HcmRepository.EmployeeNameRow> names = hcmRepository.findAllEmployeeNames(tenantId);
        Map<String, AttRepository.LeaveTypeRow> types = leaveTypeMap(tenantId);
        return repository.findLeaves(tenantId, null, resolvedStatus, fromDate, toDate).stream()
                .filter(row -> visible.contains(row.employeeId()))
                .map(row -> toLeaveView(row, names, types))
                .toList();
    }

    /**
     * 提交相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LeaveRequestView applyLeave(ApplyLeaveRequest request) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        HcmRepository.EmployeeRow employee = AttSupport.targetEmployee(hcmRepository, scope, tenantId,
                request.employeeId());
        AttRepository.LeaveTypeRow type = requireLeaveType(tenantId, request.leaveTypeId());
        if (!"ACTIVE".equals(type.status())) {
            throw ApiException.badRequest("假期类型已停用：" + type.name());
        }
        LocalDate startDate = AttSupport.parseDate(request.startDate(), "startDate");
        LocalDate endDate = AttSupport.parseDate(request.endDate(), "endDate");
        if (endDate.isBefore(startDate)) {
            throw ApiException.badRequest("请假结束日期不能早于开始日期");
        }
        BigDecimal days = AttClockRules.businessDays(startDate, endDate);
        if (days.signum() <= 0) {
            throw ApiException.badRequest("请假区间内没有工作日");
        }
        ensureMonthsOpen(tenantId, startDate, endDate);
        Approver approver = resolveApprover(tenantId, employee);
        AttRepository.LeaveRow row = new AttRepository.LeaveRow(HcmSupport.newId("lv_"), tenantId,
                employee.id(), type.id(), startDate, endDate, days,
                AttSupport.textOrNull(request.reason()), "PENDING", approver.employeeId(),
                approver.iamUserId(), approver.name(), approver.source(), null, null,
                Instant.now(), Instant.now());
        repository.insertLeave(row);
        audit(tenantId, "ATT_LEAVE_APPLY", row.id(), employee.name() + " 申请" + type.name()
                + " " + days + " 天（" + startDate + " 至 " + endDate + "）");
        return toLeaveView(row, hcmRepository.findAllEmployeeNames(tenantId),
                leaveTypeMap(tenantId));
    }

    /**
     * 审批通过相关数据，入参依次为主键、说明。
     *
     * @param id 主键
     *
     * @param comment 说明
     *
     * @return 相关数据
     */
    @Transactional
    public LeaveRequestView approveLeave(String id, String comment) {
        String tenantId = AttSupport.requireTenant();
        AttRepository.LeaveRow row = requireLeave(tenantId, id);
        if (!"PENDING".equals(row.status())) {
            throw AttSupport.conflict("该请假申请已处理，请刷新后重试");
        }
        HcmRepository.EmployeeRow employee = AttSupport.requireEmployee(hcmRepository, tenantId,
                row.employeeId());
        authorizeApprover(row, employee);
        AttRepository.LeaveTypeRow type = requireLeaveType(tenantId, row.leaveTypeId());
        int year = row.startDate().getYear();
        if (type.requiresBalance()) {
            AttRepository.LeaveBalanceRow balance = requireBalance(tenantId, employee.id(), type, year);
            BigDecimal remaining = balance.grantedDays().subtract(balance.usedDays());
            if (remaining.compareTo(row.days()) < 0) {
                throw AttSupport.unprocessable("假期额度不足：" + type.name() + " 剩余 "
                        + remaining + " 天，本次申请 " + row.days() + " 天");
            }
            repository.updateLeaveBalanceUsed(tenantId, employee.id(), type.id(), year,
                    balance.usedDays().add(row.days()));
        }
        Instant now = Instant.now();
        if (repository.updateLeaveStatus(tenantId, id, "APPROVED", now,
                AttSupport.textOrNull(comment)) == 0) {
            throw AttSupport.conflict("该请假申请已处理，请刷新后重试");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("leaveRequestId", row.id());
        payload.put("employeeId", employee.id());
        payload.put("employeeNo", employee.employeeNo());
        payload.put("name", employee.name());
        payload.put("tenantId", tenantId);
        payload.put("leaveTypeCode", type.code());
        payload.put("leaveTypeName", type.name());
        payload.put("startDate", row.startDate().toString());
        payload.put("endDate", row.endDate().toString());
        payload.put("days", row.days());
        payload.put("approvedBy", AttSupport.currentActor());
        payload.put("approvedAt", now.toString());
        eventPublisher.publish(AttTopics.LEAVE_APPROVED, AttTopics.LEAVE_APPROVED, payload);
        audit(tenantId, "ATT_LEAVE_APPROVE", id, "审批通过 " + employee.name() + " 的"
                + type.name() + " " + row.days() + " 天");
        return toLeaveView(requireLeave(tenantId, id), hcmRepository.findAllEmployeeNames(tenantId),
                leaveTypeMap(tenantId));
    }

    /**
     * 驳回相关数据，入参依次为主键、变更原因。
     *
     * @param id 主键
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public LeaveRequestView rejectLeave(String id, String reason) {
        String tenantId = AttSupport.requireTenant();
        String comment = AttSupport.requireText(reason, "驳回原因");
        AttRepository.LeaveRow row = requireLeave(tenantId, id);
        if (!"PENDING".equals(row.status())) {
            throw AttSupport.conflict("该请假申请已处理，请刷新后重试");
        }
        HcmRepository.EmployeeRow employee = AttSupport.requireEmployee(hcmRepository, tenantId,
                row.employeeId());
        authorizeApprover(row, employee);
        if (repository.updateLeaveStatus(tenantId, id, "REJECTED", null, comment) == 0) {
            throw AttSupport.conflict("该请假申请已处理，请刷新后重试");
        }
        audit(tenantId, "ATT_LEAVE_REJECT", id, "驳回 " + employee.name() + " 的请假申请，原因："
                + comment);
        return toLeaveView(requireLeave(tenantId, id), hcmRepository.findAllEmployeeNames(tenantId),
                leaveTypeMap(tenantId));
    }

    // ---------------------------------------------------------------- 加班与调休

    /**
     * 处理相关数据，入参依次为状态、员工标识、起始时间、截止时间。
     *
     * @param status 状态
     *
     * @param employeeId 员工标识
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public List<OvertimeView> overtimes(String status, String employeeId, String from, String to) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        LocalDate fromDate = AttSupport.parseDate(from, "from", null);
        LocalDate toDate = AttSupport.parseDate(to, "to", null);
        String resolvedStatus = resolveStatus(status);
        Set<String> visible = visibleEmployeeIds(tenantId, scope);
        if (visible.isEmpty()) {
            return List.of();
        }
        Map<String, HcmRepository.EmployeeNameRow> names = hcmRepository.findAllEmployeeNames(tenantId);
        return repository.findOvertimes(tenantId, null, resolvedStatus, fromDate, toDate).stream()
                .filter(row -> visible.contains(row.employeeId()))
                .map(row -> toOvertimeView(row, names))
                .toList();
    }

    /**
     * 提交相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public OvertimeView applyOvertime(ApplyOvertimeRequest request) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        HcmRepository.EmployeeRow employee = AttSupport.targetEmployee(hcmRepository, scope, tenantId,
                request.employeeId());
        LocalDate overtimeDate = AttSupport.parseDate(request.overtimeDate(), "overtimeDate");
        LocalTime startTime = AttSupport.parseTime(request.startTime(), "加班开始时间");
        LocalTime endTime = AttSupport.parseTime(request.endTime(), "加班结束时间");
        int minutes = endTime.getHour() * 60 + endTime.getMinute()
                - (startTime.getHour() * 60 + startTime.getMinute());
        if (minutes <= 0) {
            minutes += 24 * 60;
        }
        if (minutes > 24 * 60) {
            throw ApiException.badRequest("单次加班时长不能超过 24 小时");
        }
        BigDecimal hours = BigDecimal.valueOf(minutes)
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        String type = AttSupport.requireText(request.type(), "加班类型").toUpperCase();
        if (!OVERTIME_TYPES.contains(type)) {
            throw ApiException.badRequest("加班类型取值非法：" + request.type());
        }
        ensureMonthsOpen(tenantId, overtimeDate, overtimeDate);
        boolean compTime = request.compTime() == null || request.compTime();
        BigDecimal compDays = compTime
                ? hours.divide(BigDecimal.valueOf(8), 2, RoundingMode.HALF_UP) : AttSupport.ZERO;
        Approver approver = resolveApprover(tenantId, employee);
        AttRepository.OvertimeRow row = new AttRepository.OvertimeRow(HcmSupport.newId("ot_"),
                tenantId, employee.id(), overtimeDate, startTime, endTime, hours, type,
                AttSupport.textOrNull(request.reason()), "PENDING", compDays, approver.employeeId(),
                approver.iamUserId(), approver.name(), approver.source(), null, null,
                Instant.now(), Instant.now());
        repository.insertOvertime(row);
        audit(tenantId, "ATT_OVERTIME_APPLY", row.id(), employee.name() + " 申请加班 "
                + overtimeDate + " " + hours + " 小时，调休 " + compDays + " 天");
        return toOvertimeView(row, hcmRepository.findAllEmployeeNames(tenantId));
    }

    /**
     * 审批通过相关数据，入参依次为主键、说明。
     *
     * @param id 主键
     *
     * @param comment 说明
     *
     * @return 相关数据
     */
    @Transactional
    public OvertimeView approveOvertime(String id, String comment) {
        String tenantId = AttSupport.requireTenant();
        AttRepository.OvertimeRow row = requireOvertime(tenantId, id);
        if (!"PENDING".equals(row.status())) {
            throw AttSupport.conflict("该加班申请已处理，请刷新后重试");
        }
        HcmRepository.EmployeeRow employee = AttSupport.requireEmployee(hcmRepository, tenantId,
                row.employeeId());
        authorizeApprover(row.approverIamUserId(), row.approverName(), employee);
        Instant now = Instant.now();
        if (repository.updateOvertimeStatus(tenantId, id, "APPROVED", now,
                AttSupport.textOrNull(comment)) == 0) {
            throw AttSupport.conflict("该加班申请已处理，请刷新后重试");
        }
        AttRepository.LeaveTypeRow compType = repository.findLeaveTypeByCode(tenantId, "COMP")
                .orElse(null);
        if (row.compTimeDays().signum() > 0 && compType != null) {
            int year = row.overtimeDate().getYear();
            AttRepository.LeaveBalanceRow balance = repository
                    .findLeaveBalance(tenantId, employee.id(), compType.id(), year)
                    .orElse(null);
            if (balance == null) {
                repository.insertLeaveBalance(tenantId, employee.id(), compType.id(), year,
                        AttSupport.ZERO);
            }
            repository.addLeaveBalanceGranted(tenantId, employee.id(), compType.id(), year,
                    row.compTimeDays());
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("overtimeId", row.id());
        payload.put("employeeId", employee.id());
        payload.put("employeeNo", employee.employeeNo());
        payload.put("name", employee.name());
        payload.put("tenantId", tenantId);
        payload.put("overtimeDate", row.overtimeDate().toString());
        payload.put("hours", row.hours());
        payload.put("compTimeDays", row.compTimeDays());
        payload.put("approvedBy", AttSupport.currentActor());
        payload.put("approvedAt", now.toString());
        eventPublisher.publish(AttTopics.OVERTIME_APPROVED, AttTopics.OVERTIME_APPROVED, payload);
        audit(tenantId, "ATT_OVERTIME_APPROVE", id, "审批通过 " + employee.name() + " 的加班 "
                + row.hours() + " 小时，调休 " + row.compTimeDays() + " 天");
        return toOvertimeView(requireOvertime(tenantId, id),
                hcmRepository.findAllEmployeeNames(tenantId));
    }

    /**
     * 驳回相关数据，入参依次为主键、变更原因。
     *
     * @param id 主键
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public OvertimeView rejectOvertime(String id, String reason) {
        String tenantId = AttSupport.requireTenant();
        String comment = AttSupport.requireText(reason, "驳回原因");
        AttRepository.OvertimeRow row = requireOvertime(tenantId, id);
        if (!"PENDING".equals(row.status())) {
            throw AttSupport.conflict("该加班申请已处理，请刷新后重试");
        }
        HcmRepository.EmployeeRow employee = AttSupport.requireEmployee(hcmRepository, tenantId,
                row.employeeId());
        authorizeApprover(row.approverIamUserId(), row.approverName(), employee);
        if (repository.updateOvertimeStatus(tenantId, id, "REJECTED", null, comment) == 0) {
            throw AttSupport.conflict("该加班申请已处理，请刷新后重试");
        }
        audit(tenantId, "ATT_OVERTIME_REJECT", id, "驳回 " + employee.name() + " 的加班申请，原因："
                + comment);
        return toOvertimeView(requireOvertime(tenantId, id),
                hcmRepository.findAllEmployeeNames(tenantId));
    }

    // ---------------------------------------------------------------- 内部

    private Set<String> visibleEmployeeIds(String tenantId, HcmScope scope) {
        return AttSupport.visibleEmployees(hcmRepository, scope, tenantId, null).stream()
                .map(HcmRepository.EmployeeRow::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private AttRepository.LeaveRow requireLeave(String tenantId, String id) {
        return repository.findLeave(tenantId, id)
                .orElseThrow(() -> ApiException.notFound("请假申请不存在：" + id));
    }

    private AttRepository.OvertimeRow requireOvertime(String tenantId, String id) {
        return repository.findOvertime(tenantId, id)
                .orElseThrow(() -> ApiException.notFound("加班申请不存在：" + id));
    }

    private AttRepository.LeaveTypeRow requireLeaveType(String tenantId, String id) {
        return repository.findLeaveType(tenantId, AttSupport.requireText(id, "假期类型"))
                .orElseThrow(() -> ApiException.notFound("假期类型不存在：" + id));
    }

    private AttRepository.LeaveBalanceRow requireBalance(String tenantId, String employeeId,
                                                         AttRepository.LeaveTypeRow type, int year) {
        AttRepository.LeaveBalanceRow existing = repository
                .findLeaveBalance(tenantId, employeeId, type.id(), year).orElse(null);
        if (existing != null) {
            return existing;
        }
        repository.insertLeaveBalance(tenantId, employeeId, type.id(), year, type.annualQuota());
        return repository.findLeaveBalance(tenantId, employeeId, type.id(), year)
                .orElseThrow(() -> ApiException.unprocessable("假期额度初始化失败，请重试"));
    }

    private Approver resolveApprover(String tenantId, HcmRepository.EmployeeRow employee) {
        String managerId = employee.managerId();
        if (managerId != null && !managerId.isBlank()) {
            HcmRepository.EmployeeRow manager = hcmRepository.findEmployee(tenantId, managerId)
                    .orElse(null);
            if (manager != null) {
                return new Approver(manager.id(), manager.iamUserId(), manager.name(), "MANAGER");
            }
        }
        return new Approver(null, null, "HR 管理员", "HR");
    }

    private void authorizeApprover(AttRepository.LeaveRow row, HcmRepository.EmployeeRow employee) {
        authorizeApprover(row.approverIamUserId(), row.approverName(), employee);
    }

    /**
     * 审批路由：指定审批人时仅本人或 HR 管理员可处理；未指定（直属上级无 IAM 账号）时转 HR 队列。
     */
    private void authorizeApprover(String approverIamUserId, String approverName,
                                   HcmRepository.EmployeeRow applicant) {
        String currentUserId = TenantContext.userId();
        if (applicant.iamUserId() != null && applicant.iamUserId().equals(currentUserId)) {
            throw ApiException.forbidden("不能审批本人的申请");
        }
        Set<String> roles = TenantContext.roles();
        boolean full = roles.stream().anyMatch(FULL_SCOPE_ROLES::contains);
        if (approverIamUserId != null && !approverIamUserId.isBlank()) {
            if (!full && !approverIamUserId.equals(currentUserId)) {
                throw ApiException.forbidden("该申请审批人为 " + approverName + "，无权处理");
            }
        } else if (!full && !roles.contains("HR_MANAGER")) {
            throw ApiException.forbidden("该申请需 HR 管理员审批");
        }
    }

    private void ensureMonthsOpen(String tenantId, LocalDate startDate, LocalDate endDate) {
        YearMonth cursor = YearMonth.from(startDate);
        YearMonth last = YearMonth.from(endDate);
        while (!cursor.isAfter(last)) {
            if (repository.findMonthClose(tenantId, cursor.toString())
                    .filter(close -> "CLOSED".equals(close.status())).isPresent()) {
                throw AttSupport.conflict("月份 " + cursor + " 已月结锁定，不能提交考勤申请");
            }
            cursor = cursor.plusMonths(1);
        }
    }

    private Map<String, AttRepository.LeaveTypeRow> leaveTypeMap(String tenantId) {
        Map<String, AttRepository.LeaveTypeRow> types = new LinkedHashMap<>();
        repository.findLeaveTypes(tenantId).forEach(type -> types.put(type.id(), type));
        return types;
    }

    private static String resolveStatus(String status) {
        String value = AttSupport.textOrNull(status);
        if (value == null) {
            return "ALL";
        }
        String resolved = value.toUpperCase();
        if (!Set.of("ALL", "PENDING", "APPROVED", "REJECTED", "CANCELLED").contains(resolved)) {
            throw ApiException.badRequest("状态取值非法：" + status);
        }
        return resolved;
    }

    private static int parseYear(String value) {
        String trimmed = AttSupport.textOrNull(value);
        if (trimmed == null) {
            return LocalDate.now().getYear();
        }
        try {
            return Integer.parseInt(trimmed);
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("year 必须为四位年份：" + value);
        }
    }

    private LeaveType toLeaveType(AttRepository.LeaveTypeRow row) {
        return new LeaveType(row.id(), row.code(), row.name(), row.paid(), row.annualQuota(),
                row.unit(), row.requiresBalance());
    }

    private LeaveRequestView toLeaveView(AttRepository.LeaveRow row,
                                         Map<String, HcmRepository.EmployeeNameRow> names,
                                         Map<String, AttRepository.LeaveTypeRow> types) {
        HcmRepository.EmployeeNameRow employee = names.get(row.employeeId());
        AttRepository.LeaveTypeRow type = types.get(row.leaveTypeId());
        return new LeaveRequestView(row.id(), row.employeeId(),
                employee == null ? null : employee.name(), row.leaveTypeId(),
                type == null ? null : type.code(), type == null ? null : type.name(),
                row.startDate().toString(), row.endDate().toString(), row.days(), row.reason(),
                row.status(), row.approverEmployeeId(), row.approverName(), row.approverSource(),
                AttSupport.iso(row.approvedAt()), row.comment(), AttSupport.iso(row.createdAt()));
    }

    private OvertimeView toOvertimeView(AttRepository.OvertimeRow row,
                                        Map<String, HcmRepository.EmployeeNameRow> names) {
        HcmRepository.EmployeeNameRow employee = names.get(row.employeeId());
        return new OvertimeView(row.id(), row.employeeId(),
                employee == null ? null : employee.name(), row.overtimeDate().toString(),
                AttSupport.time(row.startTime()), AttSupport.time(row.endTime()), row.hours(),
                row.type(), row.reason(), row.status(), row.compTimeDays(),
                row.approverEmployeeId(), row.approverName(), row.approverSource(),
                AttSupport.iso(row.approvedAt()), row.comment(), AttSupport.iso(row.createdAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "att_leave",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private record Approver(String employeeId, String iamUserId, String name, String source) {
    }
}
