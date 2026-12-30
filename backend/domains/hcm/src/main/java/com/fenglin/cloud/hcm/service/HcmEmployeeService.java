package com.fenglin.cloud.hcm.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import com.fenglin.cloud.hcm.dao.HcmMapper;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dto.HcmDtos;
import com.fenglin.cloud.hcm.dto.HcmDtos.Attachment;
import com.fenglin.cloud.hcm.dto.HcmDtos.Contract;
import com.fenglin.cloud.hcm.dto.HcmDtos.ContractRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.DirectoryEntry;
import com.fenglin.cloud.hcm.dto.HcmDtos.DirectoryPage;
import com.fenglin.cloud.hcm.dto.HcmDtos.Employee;
import com.fenglin.cloud.hcm.dto.HcmDtos.EmployeeDetail;
import com.fenglin.cloud.hcm.dto.HcmDtos.EmployeePage;
import com.fenglin.cloud.hcm.dto.HcmDtos.EmployeeRef;
import com.fenglin.cloud.hcm.dto.HcmDtos.OffboardRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.OnboardRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.RegularizeRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.Timeline;
import com.fenglin.cloud.hcm.dto.HcmDtos.TimelineEntry;
import com.fenglin.cloud.hcm.dto.HcmDtos.TransferRequest;
import com.fenglin.cloud.hcm.event.HcmTopics;

/**
 * 员工全生命周期服务：花名册、入职、转正、调岗、离职、异动时间线、劳动合同与通讯录。
 * 入转调离与 IAM 账号开通/停用/组织同步在同一事务内完成，失败即回滚，避免账号与档案不一致。
 */
@Service
public class HcmEmployeeService {

    private static final Set<String> LIST_STATUSES = Set.of("ALL", "PROBATION", "ACTIVE", "LEFT");
    private static final Set<String> GENDERS = Set.of("MALE", "FEMALE");
    private static final Set<String> EMPLOYMENT_TYPES =
            Set.of("FULL_TIME", "PART_TIME", "INTERN", "DISPATCH");
    private static final Set<String> CONTRACT_TYPES =
            Set.of("FIXED_TERM", "OPEN_ENDED", "INTERNSHIP");

    private final HcmRepository repository;
    private final HcmLookup lookup;
    private final HcmScopeResolver scopeResolver;
    private final HcmOrgService orgService;
    private final IamAccountClient iamAccountClient;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public HcmEmployeeService(HcmRepository repository, HcmLookup lookup,
                              HcmScopeResolver scopeResolver, HcmOrgService orgService,
                              IamAccountClient iamAccountClient, DomainEventPublisher eventPublisher,
                              AuditClient auditClient) {
        this.repository = repository;
        this.lookup = lookup;
        this.scopeResolver = scopeResolver;
        this.orgService = orgService;
        this.iamAccountClient = iamAccountClient;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 查询

    public EmployeePage employees(String keyword, String departmentId, String status,
                                  String page, String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        String resolvedStatus = HcmSupport.requireEnum(status, LIST_STATUSES, "status", "ALL");
        int currentPage = page(page);
        int pageSize = size(size);
        int offset = (currentPage - 1) * pageSize;
        String scopeLevel = scope.level().name();

        List<HcmRepository.EmployeeRow> rows = repository.findEmployees(tenantId, scopeLevel,
                scope.departmentPath(), scope.iamUserId(), keyword, departmentId,
                resolvedStatus, pageSize, offset);
        int total = repository.countEmployees(tenantId, scopeLevel, scope.departmentPath(),
                scope.iamUserId(), keyword, departmentId, resolvedStatus);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId, referencedEmployeeIds(rows));
        List<Employee> items = rows.stream()
                .map(row -> HcmMapper.employee(row, snapshot))
                .toList();
        return new EmployeePage(items, total, currentPage, pageSize);
    }

    /** 列表页映射只引用「本行员工 + 直属上级」，字典快照按这两个集合加载即可。 */
    private static Set<String> referencedEmployeeIds(List<HcmRepository.EmployeeRow> rows) {
        Set<String> ids = new HashSet<>();
        for (HcmRepository.EmployeeRow row : rows) {
            if (row.id() != null) {
                ids.add(row.id());
            }
            if (row.managerId() != null && !row.managerId().isBlank()) {
                ids.add(row.managerId());
            }
        }
        return ids;
    }

    /**
     * 处理明细，入参依次为员工标识。
     *
     * @param employeeId 员工标识
     *
     * @return 明细
     */
    public EmployeeDetail detail(String employeeId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmRepository.EmployeeRow row = requireVisibleEmployee(tenantId, scope, employeeId);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        List<EmployeeRef> reports = repository.findDirectReports(tenantId, employeeId).stream()
                .filter(scope::canView)
                .map(report -> HcmMapper.employeeRef(report.id(), snapshot))
                .toList();
        List<Contract> contracts = repository.findContracts(tenantId, employeeId).stream()
                .map(HcmMapper::contract)
                .toList();
        return new EmployeeDetail(HcmMapper.employee(row, snapshot), reports, contracts);
    }

    /**
     * 处理相关数据，入参依次为检索关键字、departmentId 入参、页码、每页条数。
     *
     * @param keyword 检索关键字
     *
     * @param departmentId departmentId 入参
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public DirectoryPage directory(String keyword, String departmentId, String page, String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        int currentPage = page(page);
        int pageSize = size(size);
        int offset = (currentPage - 1) * pageSize;
        String scopeLevel = scope.level().name();
        List<HcmRepository.EmployeeRow> rows = repository.findEmployees(tenantId, scopeLevel,
                scope.departmentPath(), scope.iamUserId(), keyword, departmentId, "EMPLOYED",
                pageSize, offset);
        int total = repository.countEmployees(tenantId, scopeLevel, scope.departmentPath(),
                scope.iamUserId(), keyword, departmentId, "EMPLOYED");
        HcmLookup.Snapshot snapshot = lookup.load(tenantId, referencedEmployeeIds(rows));
        List<DirectoryEntry> items = new ArrayList<>();
        for (HcmRepository.EmployeeRow row : rows) {
            HcmRepository.DepartmentRow department = snapshot.departments().get(row.departmentId());
            HcmRepository.PositionRow position = snapshot.positions().get(row.positionId());
            HcmRepository.EmployeeNameRow manager = row.managerId() == null ? null
                    : snapshot.employees().get(row.managerId());
            items.add(new DirectoryEntry(row.id(), row.employeeNo(), row.name(),
                    department == null ? null : department.name(),
                    position == null ? null : position.name(),
                    manager == null ? null : manager.name(), row.mobile(), row.email()));
        }
        return new DirectoryPage(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为员工标识。
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public Timeline timeline(String employeeId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        requireVisibleEmployee(tenantId, scope, employeeId);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        List<TimelineEntry> items = repository.findEvents(tenantId, employeeId).stream()
                .map(event -> HcmMapper.timeline(event, snapshot))
                .toList();
        return new Timeline(items);
    }

    /**
     * 处理相关数据，入参依次为员工标识。
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public List<Contract> contracts(String employeeId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        requireVisibleEmployee(tenantId, scope, employeeId);
        return repository.findContracts(tenantId, employeeId).stream()
                .map(HcmMapper::contract)
                .toList();
    }

    // ---------------------------------------------------------------- 入职

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EmployeeDetail onboard(OnboardRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String employeeNo = HcmSupport.requireText(request.employeeNo(), "工号");
        String name = HcmSupport.requireText(request.name(), "姓名");
        String departmentId = HcmSupport.requireText(request.departmentId(), "部门");
        String positionId = HcmSupport.requireText(request.positionId(), "岗位");
        if (repository.findEmployeeByNo(tenantId, employeeNo).isPresent()) {
            throw HcmSupport.conflict("工号已存在：" + employeeNo);
        }

        HcmRepository.DepartmentRow department = orgService.requireDepartment(tenantId, departmentId);
        if (!"ACTIVE".equals(department.status())) {
            throw ApiException.badRequest("部门已停用：" + departmentId);
        }
        if (!scope.canAccessDepartment(department.path())) {
            throw ApiException.forbidden("无权在该部门办理入职");
        }
        HcmRepository.PositionRow position = orgService.requirePosition(tenantId, positionId);
        if (!"ACTIVE".equals(position.status())) {
            throw ApiException.badRequest("岗位已停用：" + positionId);
        }
        String legalEntityId = HcmSupport.trimToNull(request.legalEntityId());
        if (legalEntityId == null) {
            legalEntityId = department.legalEntityId();
        }
        String resolvedLegalEntityId = legalEntityId;
        HcmRepository.LegalEntityRow entity =
                repository.findLegalEntity(tenantId, resolvedLegalEntityId)
                .orElseThrow(() -> ApiException.badRequest("法人不存在：" + resolvedLegalEntityId));
        if (!"ACTIVE".equals(entity.status())) {
            throw ApiException.badRequest("法人已停用：" + resolvedLegalEntityId);
        }
        String managerId = HcmSupport.trimToNull(request.managerId());
        orgService.requireActiveEmployeeIfPresent(tenantId, managerId, "直属上级");
        if (managerId != null && !scope.canView(requireEmployee(tenantId, managerId))) {
            throw ApiException.forbidden("无权指定该直属上级");
        }

        String gender = HcmSupport.trimToNull(request.gender()) == null ? null
                : HcmSupport.requireEnum(request.gender(), GENDERS, "gender", null);
        String employmentType = HcmSupport.requireEnum(request.employmentType(), EMPLOYMENT_TYPES,
                "employmentType", "FULL_TIME");
        LocalDate hireDate = HcmSupport.parseDate(request.hireDate(), "hireDate", LocalDate.now());
        int probationMonths = request.probationMonths() == null ? 3 : request.probationMonths();
        if (probationMonths < 0 || probationMonths > 12) {
            throw ApiException.badRequest("试用期月数取值范围为 0-12");
        }
        LocalDate probationEndDate = probationMonths == 0 ? null
                : hireDate.plusMonths(probationMonths);
        String status = probationMonths == 0 ? "ACTIVE" : "PROBATION";

        String id = HcmSupport.newId("emp_");
        HcmRepository.EmployeeRow row = new HcmRepository.EmployeeRow(id, tenantId, employeeNo, name,
                gender, HcmSupport.trimToNull(request.mobile()), HcmSupport.trimToNull(request.email()),
                maskIdCard(request.idCardNo()), HcmSupport.parseDate(request.birthDate(), "birthDate"),
                legalEntityId, departmentId, positionId, managerId, employmentType, status, hireDate,
                probationMonths, probationEndDate, probationMonths == 0 ? hireDate : null, null, null,
                null, null, null, Instant.now());
        repository.insertEmployee(row);

        String usernameSeed = HcmSupport.trimToNull(request.username()) == null
                ? employeeNo : request.username();
        HcmDtos.IamAccount account = iamAccountClient.provision(tenantId, usernameSeed, name, id,
                departmentId, positionId);
        repository.updateIamAccount(tenantId, id, account.userId(), account.username(),
                account.status());

        repository.insertEvent(new HcmRepository.EventRow(HcmSupport.newId("he_"), tenantId, id,
                "ONBOARDED", hireDate, null, departmentId, null, positionId, null, managerId,
                "办理入职，试用期 " + probationMonths + " 个月", HcmSupport.operator(), Instant.now()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("employeeId", id);
        payload.put("employeeNo", employeeNo);
        payload.put("name", name);
        payload.put("tenantId", tenantId);
        payload.put("legalEntityId", legalEntityId);
        payload.put("departmentId", departmentId);
        payload.put("departmentName", department.name());
        payload.put("costCenter", department.costCenter());
        payload.put("positionId", positionId);
        payload.put("managerId", managerId);
        payload.put("managerName", employeeName(tenantId, managerId));
        payload.put("hireDate", hireDate.toString());
        payload.put("status", status);
        payload.put("iamUserId", account.userId());
        payload.put("onboardedAt", Instant.now().toString());
        publish(HcmTopics.EMPLOYEE_ONBOARDED, payload);

        audit(tenantId, "EMPLOYEE_ONBOARD", id, "为 " + name + "（" + employeeNo + "）办理入职，部门="
                + department.name() + "，IAM 账号=" + account.username());
        return detail(id);
    }

    // ---------------------------------------------------------------- 转正

    /**
     * 处理相关数据，入参依次为员工标识、请求体。
     *
     * @param employeeId 员工标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EmployeeDetail regularize(String employeeId, RegularizeRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmRepository.EmployeeRow row = requireWritableEmployee(tenantId, scope, employeeId);
        if (!"PROBATION".equals(row.status())) {
            throw HcmSupport.conflict("仅试用期员工可办理转正");
        }
        LocalDate effectiveDate = HcmSupport.parseDate(
                request == null ? null : request.effectiveDate(), "effectiveDate", LocalDate.now());
        String remark = request == null || HcmSupport.trimToNull(request.remark()) == null
                ? "试用期考核通过，办理转正" : request.remark().trim();
        if (repository.markRegularized(tenantId, employeeId, effectiveDate) == 0) {
            throw HcmSupport.conflict("员工状态已变化，请刷新后重试");
        }
        repository.insertEvent(new HcmRepository.EventRow(HcmSupport.newId("he_"), tenantId,
                employeeId, "REGULARIZED", effectiveDate, row.departmentId(), row.departmentId(),
                row.positionId(), row.positionId(), row.managerId(), row.managerId(), remark,
                HcmSupport.operator(), Instant.now()));

        Map<String, Object> payload = changedPayload(tenantId, row, "REGULARIZED", effectiveDate);
        payload.put("status", "ACTIVE");
        publish(HcmTopics.EMPLOYEE_CHANGED, payload);
        audit(tenantId, "EMPLOYEE_REGULARIZE", employeeId,
                "为 " + row.name() + "（" + row.employeeNo() + "）办理转正，生效日期=" + effectiveDate);
        return detail(employeeId);
    }

    // ---------------------------------------------------------------- 调岗

    /**
     * 处理相关数据，入参依次为员工标识、请求体。
     *
     * @param employeeId 员工标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EmployeeDetail transfer(String employeeId, TransferRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmRepository.EmployeeRow row = requireWritableEmployee(tenantId, scope, employeeId);
        if ("LEFT".equals(row.status())) {
            throw HcmSupport.conflict("已离职员工不能调岗");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String departmentId = HcmSupport.requireText(request.departmentId(), "调入部门");
        String positionId = HcmSupport.requireText(request.positionId(), "调入岗位");
        HcmRepository.DepartmentRow department = orgService.requireDepartment(tenantId, departmentId);
        if (!"ACTIVE".equals(department.status())) {
            throw ApiException.badRequest("调入部门已停用：" + departmentId);
        }
        if (!scope.canAccessDepartment(department.path())) {
            throw ApiException.forbidden("无权调入该部门");
        }
        HcmRepository.PositionRow position = orgService.requirePosition(tenantId, positionId);
        if (!"ACTIVE".equals(position.status())) {
            throw ApiException.badRequest("调入岗位已停用：" + positionId);
        }
        String managerId = HcmSupport.trimToNull(request.managerId());
        if (employeeId.equals(managerId)) {
            throw ApiException.badRequest("直属上级不能为本人");
        }
        orgService.requireActiveEmployeeIfPresent(tenantId, managerId, "直属上级");
        if (managerId != null && !scope.canView(requireEmployee(tenantId, managerId))) {
            throw ApiException.forbidden("无权指定该直属上级");
        }
        if (departmentId.equals(row.departmentId()) && positionId.equals(row.positionId())
                && Objects.equals(managerId, row.managerId())) {
            throw HcmSupport.conflict("调岗信息与当前任职一致");
        }
        LocalDate effectiveDate = HcmSupport.parseDate(request.effectiveDate(), "effectiveDate",
                LocalDate.now());
        repository.updateAssignment(tenantId, employeeId, departmentId, positionId, managerId);
        if (row.iamUserId() != null) {
            iamAccountClient.updateOrg(tenantId, row.iamUserId(), departmentId, positionId);
        }
        String remark = HcmSupport.trimToNull(request.remark()) == null
                ? "组织调整，调入 " + department.name() : request.remark().trim();
        repository.insertEvent(new HcmRepository.EventRow(HcmSupport.newId("he_"), tenantId,
                employeeId, "TRANSFERRED", effectiveDate, row.departmentId(), departmentId,
                row.positionId(), positionId, row.managerId(), managerId, remark,
                HcmSupport.operator(), Instant.now()));

        Map<String, Object> payload = changedPayload(tenantId, row, "TRANSFER", effectiveDate);
        payload.put("departmentId", departmentId);
        payload.put("departmentName", department.name());
        payload.put("costCenter", department.costCenter());
        payload.put("managerId", managerId);
        payload.put("managerName", employeeName(tenantId, managerId));
        payload.put("toDepartmentId", departmentId);
        payload.put("toPositionId", positionId);
        payload.put("toManagerId", managerId);
        payload.put("status", row.status());
        publish(HcmTopics.EMPLOYEE_CHANGED, payload);
        audit(tenantId, "EMPLOYEE_TRANSFER", employeeId, "为 " + row.name() + "（" + row.employeeNo()
                + "）办理调岗，调入部门=" + department.name() + "，岗位=" + position.name());
        return detail(employeeId);
    }

    // ---------------------------------------------------------------- 离职

    /**
     * 处理相关数据，入参依次为员工标识、请求体。
     *
     * @param employeeId 员工标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EmployeeDetail offboard(String employeeId, OffboardRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmRepository.EmployeeRow row = requireVisibleEmployee(tenantId, scope, employeeId);
        if ("LEFT".equals(row.status())) {
            throw HcmSupport.conflict("该员工已离职，请勿重复办理");
        }
        String reason = request == null ? null : HcmSupport.trimToNull(request.reason());
        if (reason == null) {
            throw ApiException.badRequest("离职原因不能为空");
        }
        LocalDate leaveDate = HcmSupport.parseDate(
                request.leaveDate(), "leaveDate", LocalDate.now());
        if (repository.markOffboarded(tenantId, employeeId, leaveDate, reason) == 0) {
            throw HcmSupport.conflict("员工状态已变化，请刷新后重试");
        }
        if (row.iamUserId() != null) {
            iamAccountClient.disable(tenantId, row.iamUserId(), reason);
        }
        repository.insertEvent(new HcmRepository.EventRow(HcmSupport.newId("he_"), tenantId,
                employeeId, "OFFBOARDED", leaveDate, row.departmentId(), null, row.positionId(),
                null, row.managerId(), null, reason, HcmSupport.operator(), Instant.now()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("employeeId", employeeId);
        payload.put("employeeNo", row.employeeNo());
        payload.put("name", row.name());
        payload.put("tenantId", tenantId);
        payload.put("departmentId", row.departmentId());
        payload.put("departmentName", departmentName(tenantId, row.departmentId()));
        payload.put("costCenter", departmentCostCenter(tenantId, row.departmentId()));
        payload.put("positionId", row.positionId());
        payload.put("managerId", row.managerId());
        payload.put("managerName", employeeName(tenantId, row.managerId()));
        payload.put("leaveDate", leaveDate.toString());
        payload.put("reason", reason);
        payload.put("iamUserId", row.iamUserId());
        payload.put("offboardedAt", Instant.now().toString());
        publish(HcmTopics.EMPLOYEE_OFFBOARDED, payload);
        audit(tenantId, "EMPLOYEE_OFFBOARD", employeeId,
                "为 " + row.name() + "（" + row.employeeNo() + "）办理离职，原因=" + reason);
        return detail(employeeId);
    }

    // ---------------------------------------------------------------- 劳动合同

    /**
     * 新增合同，入参依次为员工标识、请求体。
     *
     * @param employeeId 员工标识
     *
     * @param request 请求体
     *
     * @return 合同
     */
    @Transactional
    public Contract addContract(String employeeId, ContractRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmRepository.EmployeeRow row = requireWritableEmployee(tenantId, scope, employeeId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String contractNo = HcmSupport.requireText(request.contractNo(), "合同编号");
        if (repository.contractNoExists(tenantId, contractNo)) {
            throw HcmSupport.conflict("合同编号已存在：" + contractNo);
        }
        String contractType = HcmSupport.requireEnum(request.contractType(), CONTRACT_TYPES,
                "contractType", null);
        LocalDate startDate = HcmSupport.parseDate(request.startDate(), "startDate");
        LocalDate endDate = HcmSupport.parseDate(request.endDate(), "endDate");
        if (endDate != null && endDate.isBefore(startDate)) {
            throw ApiException.badRequest("合同结束日期不能早于开始日期");
        }
        Attachment attachment = request.attachment();
        if (attachment != null && attachment.sizeBytes() != null && attachment.sizeBytes() < 0) {
            throw ApiException.badRequest("附件大小不能为负数");
        }
        String id = HcmSupport.newId("ctr_");
        repository.insertContract(new HcmRepository.ContractRow(id, tenantId, employeeId, contractNo,
                contractType, startDate, endDate, "ACTIVE",
                attachment == null ? null : HcmSupport.trimToNull(attachment.fileName()),
                attachment == null ? null : HcmSupport.trimToNull(attachment.contentType()),
                attachment == null ? null : attachment.sizeBytes(),
                attachment == null ? null : HcmSupport.trimToNull(attachment.storageKey()),
                Instant.now()));
        audit(tenantId, "EMPLOYEE_CONTRACT_CREATE", id,
                "为 " + row.name() + "（" + row.employeeNo() + "）登记劳动合同 " + contractNo);
        return repository.findContracts(tenantId, employeeId).stream()
                .filter(contract -> contract.id().equals(id))
                .findFirst().map(HcmMapper::contract)
                .orElseThrow(() -> HcmSupport.serviceUnavailable("合同保存失败，请重试"));
    }

    // ---------------------------------------------------------------- 内部

    private HcmRepository.EmployeeRow requireEmployee(String tenantId, String employeeId) {
        return repository.findEmployee(tenantId, employeeId)
                .orElseThrow(() -> ApiException.notFound("员工不存在：" + employeeId));
    }

    private HcmRepository.EmployeeRow requireVisibleEmployee(String tenantId, HcmScope scope,
                                                             String employeeId) {
        HcmRepository.EmployeeRow row = requireEmployee(tenantId, employeeId);
        if (!scope.canView(row)) {
            throw ApiException.forbidden("无权访问该员工数据");
        }
        return row;
    }

    private HcmRepository.EmployeeRow requireWritableEmployee(String tenantId, HcmScope scope,
                                                             String employeeId) {
        HcmRepository.EmployeeRow row = requireVisibleEmployee(tenantId, scope, employeeId);
        if (scope.level() == HcmScope.Level.SELF) {
            throw ApiException.forbidden("员工自助不可修改人事档案，请联系 HR");
        }
        return row;
    }

    private Map<String, Object> changedPayload(String tenantId, HcmRepository.EmployeeRow row,
                                               String changeType, LocalDate effectiveDate) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("employeeId", row.id());
        payload.put("employeeNo", row.employeeNo());
        payload.put("name", row.name());
        payload.put("tenantId", tenantId);
        payload.put("changeType", changeType);
        payload.put("departmentId", row.departmentId());
        payload.put("departmentName", departmentName(tenantId, row.departmentId()));
        payload.put("costCenter", departmentCostCenter(tenantId, row.departmentId()));
        payload.put("managerId", row.managerId());
        payload.put("managerName", employeeName(tenantId, row.managerId()));
        payload.put("iamUserId", row.iamUserId());
        payload.put("fromDepartmentId", row.departmentId());
        payload.put("toDepartmentId", row.departmentId());
        payload.put("fromPositionId", row.positionId());
        payload.put("toPositionId", row.positionId());
        payload.put("fromManagerId", row.managerId());
        payload.put("toManagerId", row.managerId());
        payload.put("effectiveDate", effectiveDate.toString());
        payload.put("changedAt", Instant.now().toString());
        return payload;
    }

    private String departmentName(String tenantId, String departmentId) {
        if (departmentId == null) {
            return null;
        }
        return repository.findDepartment(tenantId, departmentId)
                .map(HcmRepository.DepartmentRow::name).orElse(null);
    }

    private String departmentCostCenter(String tenantId, String departmentId) {
        if (departmentId == null) {
            return null;
        }
        return repository.findDepartment(tenantId, departmentId)
                .map(HcmRepository.DepartmentRow::costCenter).orElse(null);
    }

    private String employeeName(String tenantId, String employeeId) {
        if (employeeId == null) {
            return null;
        }
        return repository.findEmployee(tenantId, employeeId)
                .map(HcmRepository.EmployeeRow::name).orElse(null);
    }

    private void publish(String topic, Map<String, Object> payload) {
        eventPublisher.publish(topic, topic, payload);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "hcm_employee",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static String maskIdCard(String idCardNo) {
        String value = HcmSupport.trimToNull(idCardNo);
        if (value == null) {
            return null;
        }
        if (value.length() <= 8) {
            return "****";
        }
        String masked = value.substring(0, 6) + "********" + value.substring(value.length() - 4);
        return masked.length() <= 32 ? masked : masked.substring(0, 32);
    }

    private static int page(String value) {
        int page = parseInt(value, 1);
        if (page < 1) {
            throw ApiException.badRequest("page 必须大于等于 1");
        }
        return page;
    }

    private static int size(String value) {
        int size = parseInt(value, 20);
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("size 取值范围为 1-100");
        }
        return size;
    }

    private static int parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("分页参数必须为整数：" + value);
        }
    }
}
