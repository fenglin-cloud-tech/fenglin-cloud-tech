package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.dao.CrmRepository.AccountRow;
import com.fenglin.cloud.crm.dao.CrmServiceRepository;
import com.fenglin.cloud.crm.dao.CrmServiceRepository.EngineerRow;
import com.fenglin.cloud.crm.dao.CrmServiceRepository.FollowUpRow;
import com.fenglin.cloud.crm.dao.CrmServiceRepository.LogRow;
import com.fenglin.cloud.crm.dao.CrmServiceRepository.MaintenancePlanRow;
import com.fenglin.cloud.crm.dao.CrmServiceRepository.PartUsageRow;
import com.fenglin.cloud.crm.dao.CrmServiceRepository.ServiceContractRow;
import com.fenglin.cloud.crm.dao.CrmServiceRepository.ServiceRequestRow;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.CancelRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.CloseRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.CompleteRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.CreateRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.DispatchRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.Engineer;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.EngineerRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.FollowUp;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.FollowUpRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.MaintenancePlan;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.MaintenancePlanRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.PartUsage;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.PartUsageRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.RequestLog;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.ServiceContract;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.ServiceContractRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.ServiceRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.ServiceRequestPage;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.SlaView;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 售后服务与工单：服务请求受理、派单与工程师、SLA 计时与升级、备件领用、服务记录与回访、
 * 满意度、服务合同与保养计划。
 *
 * <p>状态机：{@code NEW → ASSIGNED → IN_PROGRESS → COMPLETED → FOLLOW_UP → CLOSED}；
 * 受理后、完工前可 {@code CANCELLED}。关闭发布 {@code fl.crm.service.request.closed.v1}，
 * 重复关闭返回 409 且不重复投递事件。</p>
 *
 * <p>SLA：受理时按服务合同（或优先级缺省）确定响应/解决时限并计算到期时间；
 * 派单与完工时回写超时标记，升级接口按超时维度推进升级级别。</p>
 *
 * <p>备件领用只登记来源 SCM 的库存引用（stock_ref 指向 scm_stock），本域不写入 SCM 任何表。</p>
 */
@Service
public class CrmServiceService {

    private static final Set<String> TERMINAL_STATUSES =
            Set.of("COMPLETED", "FOLLOW_UP", "CLOSED", "CANCELLED");

    private final JdbcTemplate jdbc;
    private final CrmAccountService accountService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmServiceService(JdbcTemplate jdbc, CrmAccountService accountService,
                             DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.accountService = accountService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 工程师

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Engineer> engineers(String keyword, String status) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(engineer_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(skill_tags) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        return jdbc.query("SELECT id, tenant_id, engineer_no, name, phone, email, skill_tags, region, level, status, "
                + "open_requests, created_by, created_at, updated_at FROM crm_service_engineer" + where
                        + " ORDER BY engineer_no", CrmServiceRepository.ENGINEER_MAPPER,
                args.toArray()).stream().map(this::toEngineer).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Engineer createEngineer(EngineerRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("工程师信息不能为空");
        }
        String name = CrmSupport.requireText(request.name(), "工程师姓名");
        String engineerNo = CrmSupport.trimToNull(request.engineerNo());
        if (engineerNo == null) {
            engineerNo = nextNo(tenantId, "crm_service_engineer", "engineer_no", "SE");
        }
        String level = CrmSupport.enumValue(request.level(), CrmSupport.ENGINEER_LEVELS,
                "工程师等级", "MID");
        String status = CrmSupport.enumValue(request.status(), CrmSupport.ENGINEER_STATUSES,
                "工程师状态", "ACTIVE");
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("eng");
        try {
            jdbc.update("""
                    INSERT INTO crm_service_engineer (id, tenant_id, engineer_no, name, phone,
                        email, skill_tags, region, level, status, open_requests, created_by,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                    """, id, tenantId, engineerNo, name, CrmSupport.trimToNull(request.phone()),
                    CrmSupport.trimToNull(request.email()),
                    CrmSupport.joinTags(splitSkills(request.skillTags())),
                    CrmSupport.trimToNull(request.region()), level, status,
                    CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("工程师编号已存在：" + engineerNo);
        }
        audit(tenantId, "CRM_SERVICE_ENGINEER_CREATE", id, "新建服务工程师 " + engineerNo);
        return toEngineer(requireEngineerRow(tenantId, id));
    }

    // ---------------------------------------------------------------- 服务合同

    public List<ServiceContract> serviceContracts(String keyword, String status,
                                                  String accountId) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(contract_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(account_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (accountId != null && !accountId.isBlank()) {
            where.append(" AND account_id = ?");
            args.add(accountId.trim());
        }
        return jdbc.query("SELECT id, tenant_id, contract_no, name, account_id, account_name, sales_contract_id, "
                + "service_level, start_date, end_date, amount, currency, response_minutes, resolve_minutes, status, "
                + "signed_at, owner_id, owner_name, remark, created_by, created_at, "
                + "updated_at FROM crm_service_contract" + where
                        + " ORDER BY contract_no", CrmServiceRepository.SERVICE_CONTRACT_MAPPER,
                args.toArray()).stream().map(this::toServiceContract).toList();
    }

    /**
     * 处理服务合同，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 服务合同
     */
    public ServiceContract serviceContract(String contractId) {
        String tenantId = CrmSupport.requireTenant();
        return toServiceContract(requireServiceContractRow(tenantId, contractId));
    }

    /**
     * 创建服务合同，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 服务合同
     */
    @Transactional
    public ServiceContract createServiceContract(ServiceContractRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("服务合同信息不能为空");
        }
        AccountRow account = accountService.requireAccount(tenantId,
                CrmSupport.requireText(request.accountId(), "客户"));
        String contractNo = CrmSupport.trimToNull(request.contractNo());
        if (contractNo == null) {
            contractNo = nextNo(tenantId, "crm_service_contract", "contract_no", "SC");
        }
        String status = CrmSupport.enumValue(request.status(), CrmSupport.SERVICE_CONTRACT_STATUSES,
                "服务合同状态", "ACTIVE");
        int responseMinutes = CrmSupport.intValue(request.responseMinutes(), 60,
                "响应时限（分钟）", 1, 10080);
        int resolveMinutes = CrmSupport.intValue(request.resolveMinutes(), 480,
                "解决时限（分钟）", 1, 43200);
        BigDecimal amount = CrmSupport.amount(request.amount());
        if (amount.signum() < 0) {
            throw ApiException.badRequest("服务合同金额不能为负数");
        }
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("sc");
        try {
            jdbc.update("""
                    INSERT INTO crm_service_contract (id, tenant_id, contract_no, name, account_id,
                        account_name, sales_contract_id, service_level, start_date, end_date,
                        amount, currency, response_minutes, resolve_minutes, status, signed_at,
                        owner_id, owner_name, remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, contractNo,
                    CrmSupport.requireText(request.name(), "服务合同名称"), account.id(),
                    account.name(), CrmSupport.trimToNull(request.salesContractId()),
                    CrmSupport.enumValue(request.serviceLevel(),
                            CrmSupport.SERVICE_LEVELS, "服务等级", "SILVER"),
                    CrmSupport.date(request.startDate(), "服务开始日期", null),
                    CrmSupport.date(request.endDate(), "服务结束日期", null), amount,
                    CrmSupport.CURRENCY, responseMinutes, resolveMinutes, status,
                    "ACTIVE".equals(status) ? now : null,
                    defaultIfBlank(request.ownerId(), CrmSupport.operatorId()),
                    defaultIfBlank(request.ownerName(), CrmSupport.operatorName()),
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("服务合同编号已存在：" + contractNo);
        }
        audit(tenantId, "CRM_SERVICE_CONTRACT_CREATE", id, "新建服务合同 " + contractNo);
        return toServiceContract(requireServiceContractRow(tenantId, id));
    }

    // ---------------------------------------------------------------- 保养计划

    /**
     * 处理相关数据，入参依次为服务合同、状态。
     *
     * @param serviceContractId 服务合同
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<MaintenancePlan> maintenancePlans(String serviceContractId, String status) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (serviceContractId != null && !serviceContractId.isBlank()) {
            where.append(" AND service_contract_id = ?");
            args.add(serviceContractId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        return jdbc.query("SELECT id, tenant_id, plan_no, name, service_contract_id, account_id, account_name, "
                + "equipment_name, equipment_code, cycle_type, cycle_days, last_service_date, next_service_date, "
                + "status, owner_id, owner_name, remark, created_by, created_at, "
                + "updated_at FROM crm_service_maintenance_plan" + where
                        + " ORDER BY next_service_date, plan_no",
                CrmServiceRepository.MAINTENANCE_PLAN_MAPPER, args.toArray()).stream()
                .map(this::toMaintenancePlan).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public MaintenancePlan createMaintenancePlan(MaintenancePlanRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("保养计划信息不能为空");
        }
        ServiceContractRow contract = requireServiceContractRow(tenantId,
                CrmSupport.requireText(request.serviceContractId(), "服务合同"));
        String planNo = CrmSupport.trimToNull(request.planNo());
        if (planNo == null) {
            planNo = nextNo(tenantId, "crm_service_maintenance_plan", "plan_no", "MP");
        }
        String cycleType = CrmSupport.enumValue(request.cycleType(),
                CrmSupport.MAINTENANCE_CYCLE_TYPES, "保养周期类型", "MONTHLY");
        int defaultCycleDays = switch (cycleType) {
            case "WEEKLY" -> 7;
            case "QUARTERLY" -> 90;
            case "HALF_YEAR" -> 180;
            case "YEARLY" -> 365;
            default -> 30;
        };
        int cycleDays = CrmSupport.intValue(request.cycleDays(), defaultCycleDays,
                "保养周期天数", 1, 3650);
        LocalDate lastServiceDate = CrmSupport.date(request.lastServiceDate(),
                "上次保养日期", null);
        LocalDate nextServiceDate = CrmSupport.date(request.nextServiceDate(), "下次保养日期",
                lastServiceDate == null ? LocalDate.now().plusDays(cycleDays)
                        : lastServiceDate.plusDays(cycleDays));
        String status = CrmSupport.enumValue(request.status(), CrmSupport.PLAN_STATUSES,
                "保养计划状态", "ACTIVE");
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("mp");
        try {
            jdbc.update("""
                    INSERT INTO crm_service_maintenance_plan (id, tenant_id, plan_no, name,
                        service_contract_id, account_id, account_name, equipment_name,
                        equipment_code, cycle_type, cycle_days, last_service_date,
                        next_service_date, status, owner_id, owner_name, remark, created_by,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, planNo, CrmSupport.requireText(request.name(), "保养计划名称"),
                    contract.id(), contract.accountId(), contract.accountName(),
                    CrmSupport.requireText(request.equipmentName(), "设备名称"),
                    CrmSupport.trimToNull(request.equipmentCode()), cycleType, cycleDays,
                    lastServiceDate, nextServiceDate, status,
                    defaultIfBlank(request.ownerId(), CrmSupport.operatorId()),
                    defaultIfBlank(request.ownerName(), CrmSupport.operatorName()),
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("保养计划编号已存在：" + planNo);
        }
        audit(tenantId, "CRM_SERVICE_PLAN_CREATE", id, "新建保养计划 " + planNo);
        return toMaintenancePlan(requireMaintenancePlanRow(tenantId, id));
    }

    // ---------------------------------------------------------------- 服务请求

    public ServiceRequestPage requests(String keyword, String status, String priority,
                                       String accountId, String engineerId, String page,
                                       String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(request_no) LIKE ? OR LOWER(title) LIKE ?"
                    + " OR LOWER(account_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (priority != null && !priority.isBlank()) {
            where.append(" AND priority = ?");
            args.add(priority.trim().toUpperCase());
        }
        if (accountId != null && !accountId.isBlank()) {
            where.append(" AND account_id = ?");
            args.add(accountId.trim());
        }
        if (engineerId != null && !engineerId.isBlank()) {
            where.append(" AND engineer_id = ?");
            args.add(engineerId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_service_request" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ServiceRequest> items = jdbc.query("SELECT id, tenant_id, request_no, title, description, account_id, "
                + "account_name, contact_name, contact_phone, service_type, priority, status, service_contract_id, "
                + "maintenance_plan_id, engineer_id, engineer_name, reported_at, assigned_at, started_at, "
                + "completed_at, follow_up_at, closed_at, response_minutes, resolve_minutes, response_due_at, "
                + "resolve_due_at, response_breached, resolve_breached, escalation_level, escalated_at, "
                + "satisfaction_score, satisfaction_comment, completion_summary, close_remark, cancel_reason, "
                + "created_by, created_at, updated_at FROM crm_service_request" + where
                        + " ORDER BY reported_at DESC, request_no DESC LIMIT ? OFFSET ?",
                CrmServiceRepository.SERVICE_REQUEST_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toServiceRequest(row, null, null, null)).toList();
        return new ServiceRequestPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 明细
     */
    public ServiceRequest detail(String requestId) {
        String tenantId = CrmSupport.requireTenant();
        ServiceRequestRow row = requireRequestRow(tenantId, requestId);
        return toServiceRequest(row, parts(tenantId, requestId), followUps(tenantId, requestId),
                logs(tenantId, requestId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 相关数据
     */
    public SlaView sla(String requestId) {
        String tenantId = CrmSupport.requireTenant();
        return toSla(requireRequestRow(tenantId, requestId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ServiceRequest create(CreateRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("服务请求不能为空");
        }
        String title = CrmSupport.requireText(request.title(), "工单标题");
        AccountRow account = accountService.requireAccount(tenantId,
                CrmSupport.requireText(request.accountId(), "客户"));
        String serviceType = CrmSupport.enumValue(request.serviceType(),
                CrmSupport.SERVICE_TYPES, "服务类型", "REPAIR");
        String priority = CrmSupport.enumValue(request.priority(),
                CrmSupport.SERVICE_PRIORITIES, "优先级", "NORMAL");
        ServiceContractRow contract = null;
        String contractId = CrmSupport.trimToNull(request.serviceContractId());
        if (contractId != null) {
            contract = requireServiceContractRow(tenantId, contractId);
            if (!contract.accountId().equals(account.id())) {
                throw ApiException.badRequest("服务合同不属于该客户");
            }
        }
        String planId = CrmSupport.trimToNull(request.maintenancePlanId());
        if (planId != null) {
            MaintenancePlanRow plan = requireMaintenancePlanRow(tenantId, planId);
            if (contract != null && !plan.serviceContractId().equals(contract.id())) {
                throw ApiException.badRequest("保养计划不属于所选服务合同");
            }
            if (!plan.accountId().equals(account.id())) {
                throw ApiException.badRequest("保养计划不属于该客户");
            }
        }
        int[] slaMinutes = slaMinutes(contract, priority);
        Instant reportedAt = CrmSupport.instant(request.reportedAt(), "报修时间", Instant.now());
        Instant responseDue = reportedAt.plusSeconds(slaMinutes[0] * 60L);
        Instant resolveDue = reportedAt.plusSeconds(slaMinutes[1] * 60L);
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("sr");
        String requestNo = nextNo(tenantId, "crm_service_request", "request_no", "SR");
        jdbc.update("""
                INSERT INTO crm_service_request (id, tenant_id, request_no, title, description,
                    account_id, account_name, contact_name, contact_phone, service_type, priority,
                    status, service_contract_id, maintenance_plan_id, engineer_id, engineer_name,
                    reported_at, assigned_at, started_at, completed_at, follow_up_at, closed_at,
                    response_minutes, resolve_minutes, response_due_at, resolve_due_at,
                    response_breached, resolve_breached, escalation_level, escalated_at,
                    satisfaction_score, satisfaction_comment, completion_summary, close_remark,
                    cancel_reason, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'NEW', ?, ?, NULL, NULL, ?, NULL, NULL,
                    NULL, NULL, NULL, ?, ?, ?, ?, FALSE, FALSE, 0, NULL, NULL, NULL, NULL, NULL,
                    NULL, ?, ?, ?)
                """, id, tenantId, requestNo, title,
                CrmSupport.trimToNull(request.description()), account.id(), account.name(),
                CrmSupport.trimToNull(request.contactName()),
                CrmSupport.trimToNull(request.contactPhone()), serviceType, priority, contractId,
                planId, Timestamp.from(reportedAt), slaMinutes[0], slaMinutes[1],
                Timestamp.from(responseDue), Timestamp.from(resolveDue),
                CrmSupport.operatorId(), now, now);
        appendLog(tenantId, id, "CREATE", "受理服务请求 " + requestNo + "，优先级 " + priority,
                now);
        audit(tenantId, "CRM_SERVICE_REQUEST_CREATE", id, "受理服务请求 " + requestNo);
        return detail(id);
    }

    /** 派单：新受理工单指派工程师，并回写响应超时标记。 */
    @Transactional
    public ServiceRequest dispatch(String requestId, DispatchRequest request) {
        String tenantId = CrmSupport.requireTenant();
        ServiceRequestRow row = requireRequestRow(tenantId, requestId);
        if (!"NEW".equals(row.status())) {
            throw CrmSupport.conflict("只有新受理工单可以派单，当前状态："
                    + CrmSupport.serviceRequestStatusLabel(row.status()));
        }
        if (request == null) {
            throw ApiException.badRequest("派单请求不能为空");
        }
        EngineerRow engineer = requireEngineerRow(tenantId,
                CrmSupport.requireText(request.engineerId(), "工程师"));
        if (!"ACTIVE".equals(engineer.status())) {
            throw CrmSupport.conflict("工程师当前不可派单：" + engineer.name());
        }
        Instant assignedAt = Instant.now();
        boolean responseBreached = assignedAt.isAfter(row.responseDueAt().toInstant());
        int escalationLevel = responseBreached ? Math.max(row.escalationLevel(), 1)
                : row.escalationLevel();
        Timestamp escalatedAt = responseBreached && row.escalatedAt() == null
                ? Timestamp.from(assignedAt) : row.escalatedAt();
        int updated = jdbc.update("""
                UPDATE crm_service_request SET status = 'ASSIGNED', engineer_id = ?,
                    engineer_name = ?, assigned_at = ?, response_breached = ?, escalation_level = ?,
                    escalated_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'NEW'
                """, engineer.id(), engineer.name(), Timestamp.from(assignedAt), responseBreached,
                escalationLevel, escalatedAt, Timestamp.from(assignedAt), tenantId, requestId);
        if (updated == 0) {
            throw CrmSupport.conflict("工单状态已变化，请刷新后重试");
        }
        jdbc.update("UPDATE crm_service_engineer SET open_requests = open_requests + 1,"
                + " updated_at = ? WHERE tenant_id = ? AND id = ?",
                Timestamp.from(assignedAt), tenantId, engineer.id());
        appendLog(tenantId, requestId, "DISPATCH",
                "派单给 " + engineer.name() + (responseBreached ? "（响应已超时）" : ""),
                Timestamp.from(assignedAt));
        audit(tenantId, "CRM_SERVICE_REQUEST_DISPATCH", requestId,
                "服务请求 " + row.requestNo() + " 派单给 " + engineer.name());
        return detail(requestId);
    }

    /** 接单开工：已派单 → 处理中。 */
    @Transactional
    public ServiceRequest start(String requestId) {
        String tenantId = CrmSupport.requireTenant();
        ServiceRequestRow row = requireRequestRow(tenantId, requestId);
        if (!"ASSIGNED".equals(row.status())) {
            throw CrmSupport.conflict("只有已派单工单可以开工，当前状态："
                    + CrmSupport.serviceRequestStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_service_request SET status = 'IN_PROGRESS', started_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'ASSIGNED'
                """, now, now, tenantId, requestId);
        if (updated == 0) {
            throw CrmSupport.conflict("工单状态已变化，请刷新后重试");
        }
        appendLog(tenantId, requestId, "START", "工程师到场开工", now);
        audit(tenantId, "CRM_SERVICE_REQUEST_START", requestId,
                "服务请求 " + row.requestNo() + " 开工");
        return detail(requestId);
    }

    /** 完工：处理中 → 已完工，并回写解决超时标记。 */
    @Transactional
    public ServiceRequest complete(String requestId, CompleteRequest request) {
        String tenantId = CrmSupport.requireTenant();
        ServiceRequestRow row = requireRequestRow(tenantId, requestId);
        if (!"IN_PROGRESS".equals(row.status())) {
            throw CrmSupport.conflict("只有处理中工单可以完工，当前状态："
                    + CrmSupport.serviceRequestStatusLabel(row.status()));
        }
        String summary = CrmSupport.requireText(request == null ? null
                : request.completionSummary(), "完工说明");
        Instant completedAt = Instant.now();
        boolean resolveBreached = completedAt.isAfter(row.resolveDueAt().toInstant());
        boolean responseBreached = row.responseBreached()
                || (row.assignedAt() != null && row.assignedAt().toInstant()
                .isAfter(row.responseDueAt().toInstant()));
        int escalationLevel = resolveBreached ? Math.max(row.escalationLevel(), 2)
                : Math.max(row.escalationLevel(), responseBreached ? 1 : 0);
        Timestamp escalatedAt = row.escalatedAt() == null && escalationLevel > 0
                ? Timestamp.from(completedAt) : row.escalatedAt();
        Timestamp now = Timestamp.from(completedAt);
        int updated = jdbc.update("""
                UPDATE crm_service_request SET status = 'COMPLETED', completed_at = ?,
                    completion_summary = ?, response_breached = ?, resolve_breached = ?,
                    escalation_level = ?, escalated_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'IN_PROGRESS'
                """, now, summary, responseBreached, resolveBreached, escalationLevel, escalatedAt,
                now, tenantId, requestId);
        if (updated == 0) {
            throw CrmSupport.conflict("工单状态已变化，请刷新后重试");
        }
        if (row.engineerId() != null) {
            jdbc.update("UPDATE crm_service_engineer SET open_requests ="
                            + " CASE WHEN open_requests > 0 THEN open_requests - 1 ELSE 0 END,"
                            + " updated_at = ? WHERE tenant_id = ? AND id = ?",
                    now, tenantId, row.engineerId());
        }
        appendLog(tenantId, requestId, "COMPLETE", "完工：" + summary, now);
        audit(tenantId, "CRM_SERVICE_REQUEST_COMPLETE", requestId,
                "服务请求 " + row.requestNo() + " 完工");
        return detail(requestId);
    }

    /** 回访：已完工 → 待关闭，记录满意度。 */
    @Transactional
    public ServiceRequest followUp(String requestId, FollowUpRequest request) {
        String tenantId = CrmSupport.requireTenant();
        ServiceRequestRow row = requireRequestRow(tenantId, requestId);
        if (!"COMPLETED".equals(row.status())) {
            throw CrmSupport.conflict("只有已完工工单可以回访，当前状态："
                    + CrmSupport.serviceRequestStatusLabel(row.status()));
        }
        if (request == null) {
            throw ApiException.badRequest("回访记录不能为空");
        }
        int score = CrmSupport.intValue(request.satisfactionScore(), 0, "满意度评分", 1, 5);
        String method = CrmSupport.enumValue(request.method(), CrmSupport.FOLLOW_UP_METHODS,
                "回访方式", "PHONE");
        Instant followedAt = CrmSupport.instant(request.followedAt(), "回访时间", Instant.now());
        Timestamp now = Timestamp.from(followedAt);
        jdbc.update("""
                INSERT INTO crm_service_follow_up (id, tenant_id, request_id, method,
                    contacted_name, result, satisfaction_score, comment, followed_at, operator,
                    created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, CrmSupport.id("fu"), tenantId, requestId, method,
                CrmSupport.trimToNull(request.contactedName()),
                CrmSupport.trimToNull(request.result()), score,
                CrmSupport.trimToNull(request.comment()), now, CrmSupport.operatorId(), now);
        jdbc.update("""
                UPDATE crm_service_request SET status = 'FOLLOW_UP', follow_up_at = ?,
                    satisfaction_score = ?, satisfaction_comment = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'COMPLETED'
                """, now, score, CrmSupport.trimToNull(request.comment()), now, tenantId, requestId);
        appendLog(tenantId, requestId, "FOLLOW_UP", "回访完成，满意度 " + score + " 分", now);
        audit(tenantId, "CRM_SERVICE_REQUEST_FOLLOW_UP", requestId,
                "服务请求 " + row.requestNo() + " 回访，满意度 " + score);
        return detail(requestId);
    }

    /** 关闭：待关闭 → 已关闭，发布 {@code fl.crm.service.request.closed.v1}。 */
    @Transactional
    public ServiceRequest close(String requestId, CloseRequest request) {
        String tenantId = CrmSupport.requireTenant();
        ServiceRequestRow row = requireRequestRow(tenantId, requestId);
        if (!"FOLLOW_UP".equals(row.status())) {
            throw CrmSupport.conflict("只有已回访工单可以关闭，当前状态："
                    + CrmSupport.serviceRequestStatusLabel(row.status()));
        }
        if (row.satisfactionScore() == null) {
            throw CrmSupport.conflict("关闭前必须完成回访并记录满意度");
        }
        Instant closedAt = Instant.now();
        Timestamp now = Timestamp.from(closedAt);
        int updated = jdbc.update("""
                UPDATE crm_service_request SET status = 'CLOSED', closed_at = ?, close_remark = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'FOLLOW_UP'
                """, now, request == null ? null : CrmSupport.trimToNull(request.closeRemark()), now,
                tenantId, requestId);
        if (updated == 0) {
            throw CrmSupport.conflict("工单状态已变化，请刷新后重试");
        }
        ServiceRequestRow closed = requireRequestRow(tenantId, requestId);
        SlaView sla = toSla(closed);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestId", closed.id());
        payload.put("requestNo", closed.requestNo());
        payload.put("tenantId", tenantId);
        payload.put("accountId", closed.accountId());
        payload.put("accountName", closed.accountName());
        payload.put("serviceType", closed.serviceType());
        payload.put("priority", closed.priority());
        payload.put("serviceContractId", closed.serviceContractId());
        payload.put("maintenancePlanId", closed.maintenancePlanId());
        payload.put("engineerId", closed.engineerId());
        payload.put("engineerName", closed.engineerName());
        payload.put("satisfactionScore", closed.satisfactionScore());
        payload.put("slaStatus", sla.slaStatus());
        payload.put("responseBreached", sla.responseBreached());
        payload.put("resolveBreached", sla.resolveBreached());
        payload.put("escalationLevel", sla.escalationLevel());
        payload.put("closedBy", CrmSupport.operatorId());
        payload.put("closedAt", CrmSupport.iso(closed.closedAt()));
        eventPublisher.publish(CrmTopics.SERVICE_REQUEST_CLOSED,
                CrmTopics.SERVICE_REQUEST_CLOSED, payload);
        appendLog(tenantId, requestId, "CLOSE", "工单关闭", now);
        audit(tenantId, "CRM_SERVICE_REQUEST_CLOSE", requestId,
                "关闭服务请求 " + closed.requestNo());
        return detail(requestId);
    }

    /** 取消：受理后、完工前可取消，必须填写原因。 */
    @Transactional
    public ServiceRequest cancel(String requestId, CancelRequest request) {
        String tenantId = CrmSupport.requireTenant();
        ServiceRequestRow row = requireRequestRow(tenantId, requestId);
        if (!List.of("NEW", "ASSIGNED", "IN_PROGRESS").contains(row.status())) {
            throw CrmSupport.conflict("当前状态不允许取消："
                    + CrmSupport.serviceRequestStatusLabel(row.status()));
        }
        String reason = CrmSupport.requireText(request == null ? null : request.reason(),
                "取消原因");
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_service_request SET status = 'CANCELLED', cancel_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('NEW', 'ASSIGNED', 'IN_PROGRESS')
                """, reason, now, tenantId, requestId);
        if (updated == 0) {
            throw CrmSupport.conflict("工单状态已变化，请刷新后重试");
        }
        if (row.engineerId() != null) {
            jdbc.update("UPDATE crm_service_engineer SET open_requests ="
                            + " CASE WHEN open_requests > 0 THEN open_requests - 1 ELSE 0 END,"
                            + " updated_at = ? WHERE tenant_id = ? AND id = ?",
                    now, tenantId, row.engineerId());
        }
        appendLog(tenantId, requestId, "CANCEL", "工单取消：" + reason, now);
        audit(tenantId, "CRM_SERVICE_REQUEST_CANCEL", requestId,
                "取消服务请求 " + row.requestNo());
        return detail(requestId);
    }

    /** SLA 升级：响应超时升一级、解决超时升二级，未超时拒绝。 */
    @Transactional
    public ServiceRequest escalate(String requestId) {
        String tenantId = CrmSupport.requireTenant();
        ServiceRequestRow row = requireRequestRow(tenantId, requestId);
        if (Set.of("CLOSED", "CANCELLED").contains(row.status())) {
            throw CrmSupport.conflict("已关闭或已取消工单不能升级");
        }
        SlaView sla = toSla(row);
        int targetLevel = sla.resolveBreached() ? 2 : sla.responseBreached() ? 1 : 0;
        if (targetLevel == 0) {
            throw CrmSupport.conflict("SLA 未超时，无需升级");
        }
        if (row.escalationLevel() >= targetLevel) {
            throw CrmSupport.conflict("SLA 已升级至 " + row.escalationLevel() + " 级，请勿重复操作");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_service_request SET escalation_level = ?, escalated_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, targetLevel, now, now, tenantId, requestId);
        appendLog(tenantId, requestId, "ESCALATE",
                "SLA 升级至 " + targetLevel + " 级（" + sla.slaStatusLabel() + "）", now);
        audit(tenantId, "CRM_SERVICE_REQUEST_ESCALATE", requestId,
                "服务请求 " + row.requestNo() + " SLA 升级 " + targetLevel);
        return detail(requestId);
    }

    /** 备件领用：只登记 SCM 库存引用，不写入 SCM 表。 */
    @Transactional
    public ServiceRequest usePart(String requestId, PartUsageRequest request) {
        String tenantId = CrmSupport.requireTenant();
        ServiceRequestRow row = requireRequestRow(tenantId, requestId);
        if (!List.of("ASSIGNED", "IN_PROGRESS", "COMPLETED").contains(row.status())) {
            throw CrmSupport.conflict("当前状态不允许登记备件领用："
                    + CrmSupport.serviceRequestStatusLabel(row.status()));
        }
        if (request == null) {
            throw ApiException.badRequest("备件领用信息不能为空");
        }
        BigDecimal quantity = CrmSupport.qty(request.quantity());
        if (quantity.signum() <= 0) {
            throw ApiException.badRequest("备件数量必须大于 0");
        }
        BigDecimal unitPrice = CrmSupport.unitPrice(request.unitPrice(), "备件单价");
        BigDecimal amount = CrmSupport.money(quantity, unitPrice);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO crm_service_part_usage (id, tenant_id, request_id, material_code,
                    material_name, quantity, unit, warehouse_id, stock_ref, unit_price, amount,
                    status, issued_at, remark, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ISSUED', ?, ?, ?, ?)
                """, CrmSupport.id("sp"), tenantId, requestId,
                CrmSupport.requireText(request.materialCode(), "备件编码"),
                CrmSupport.requireText(request.materialName(), "备件名称"), quantity,
                request.unit() == null || request.unit().isBlank() ? "个" : request.unit().trim(),
                CrmSupport.trimToNull(request.warehouseId()),
                CrmSupport.trimToNull(request.stockRef()), unitPrice, amount, now,
                CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now);
        appendLog(tenantId, requestId, "PART_USAGE",
                "领用备件 " + request.materialName() + " x " + quantity, now);
        audit(tenantId, "CRM_SERVICE_REQUEST_PART", requestId,
                "服务请求 " + row.requestNo() + " 领用备件 " + request.materialName());
        return detail(requestId);
    }

    // ---------------------------------------------------------------- 内部查询

    ServiceRequestRow requireRequestRow(String tenantId, String requestId) {
        return jdbc.query("SELECT id, tenant_id, request_no, title, description, account_id, account_name, "
                + "contact_name, contact_phone, service_type, priority, status, service_contract_id, "
                + "maintenance_plan_id, engineer_id, engineer_name, reported_at, assigned_at, started_at, "
                + "completed_at, follow_up_at, closed_at, response_minutes, resolve_minutes, response_due_at, "
                + "resolve_due_at, response_breached, resolve_breached, escalation_level, escalated_at, "
                + "satisfaction_score, satisfaction_comment, completion_summary, close_remark, cancel_reason, "
                + "created_by, created_at, updated_at FROM crm_service_request WHERE tenant_id = ? AND id = ?",
                        CrmServiceRepository.SERVICE_REQUEST_MAPPER, tenantId, requestId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("服务请求不存在：" + requestId));
    }

    private EngineerRow requireEngineerRow(String tenantId, String engineerId) {
        return jdbc.query("SELECT id, tenant_id, engineer_no, name, phone, email, skill_tags, region, level, status, "
                + "open_requests, created_by, created_at, "
                + "updated_at FROM crm_service_engineer WHERE tenant_id = ? AND id = ?",
                        CrmServiceRepository.ENGINEER_MAPPER, tenantId, engineerId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("服务工程师不存在：" + engineerId));
    }

    private ServiceContractRow requireServiceContractRow(String tenantId, String contractId) {
        return jdbc.query("SELECT id, tenant_id, contract_no, name, account_id, account_name, sales_contract_id, "
                + "service_level, start_date, end_date, amount, currency, response_minutes, resolve_minutes, status, "
                + "signed_at, owner_id, owner_name, remark, created_by, created_at, "
                + "updated_at FROM crm_service_contract WHERE tenant_id = ? AND id = ?",
                        CrmServiceRepository.SERVICE_CONTRACT_MAPPER, tenantId, contractId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("服务合同不存在：" + contractId));
    }

    private MaintenancePlanRow requireMaintenancePlanRow(String tenantId, String planId) {
        return jdbc.query("SELECT id, tenant_id, plan_no, name, service_contract_id, account_id, account_name, "
                + "equipment_name, equipment_code, cycle_type, cycle_days, last_service_date, next_service_date, "
                + "status, owner_id, owner_name, remark, created_by, created_at, "
                + "updated_at FROM crm_service_maintenance_plan WHERE tenant_id = ? AND id = ?",
                        CrmServiceRepository.MAINTENANCE_PLAN_MAPPER, tenantId, planId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("保养计划不存在：" + planId));
    }

    private List<PartUsageRow> parts(String tenantId, String requestId) {
        return jdbc.query("SELECT id, tenant_id, request_id, material_code, material_name, quantity, unit, "
                + "warehouse_id, stock_ref, unit_price, amount, status, issued_at, remark, created_by, "
                + "created_at FROM crm_service_part_usage WHERE tenant_id = ? AND request_id = ?"
                + " ORDER BY created_at, id", CrmServiceRepository.PART_USAGE_MAPPER, tenantId,
                requestId);
    }

    private List<FollowUpRow> followUps(String tenantId, String requestId) {
        return jdbc.query("SELECT id, tenant_id, request_id, method, contacted_name, result, satisfaction_score, "
                + "comment, followed_at, operator, "
                + "created_at FROM crm_service_follow_up WHERE tenant_id = ? AND request_id = ?"
                        + " ORDER BY followed_at, id", CrmServiceRepository.FOLLOW_UP_MAPPER,
                tenantId, requestId);
    }

    private List<LogRow> logs(String tenantId, String requestId) {
        return jdbc.query("SELECT id, tenant_id, request_id, action, detail, operator, occurred_at, "
                + "created_at FROM crm_service_request_log WHERE tenant_id = ?"
                        + " AND request_id = ? ORDER BY occurred_at, id",
                CrmServiceRepository.LOG_MAPPER, tenantId, requestId);
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("NEW", "ASSIGNED", "IN_PROGRESS", "COMPLETED", "FOLLOW_UP",
                "CLOSED", "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM crm_service_request WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private int[] slaMinutes(ServiceContractRow contract, String priority) {
        if (contract != null) {
            return new int[]{contract.responseMinutes(), contract.resolveMinutes()};
        }
        return switch (priority) {
            case "URGENT" -> new int[]{30, 120};
            case "HIGH" -> new int[]{60, 240};
            case "LOW" -> new int[]{240, 1440};
            default -> new int[]{120, 480};
        };
    }

    // ---------------------------------------------------------------- 视图转换

    private Engineer toEngineer(EngineerRow row) {
        return new Engineer(row.id(), row.engineerNo(), row.name(), row.phone(), row.email(),
                CrmSupport.splitTags(row.skillTags()), row.region(), row.level(),
                CrmSupport.engineerLevelLabel(row.level()), row.status(),
                CrmSupport.engineerStatusLabel(row.status()), row.openRequests(),
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private ServiceContract toServiceContract(ServiceContractRow row) {
        return new ServiceContract(row.id(), row.contractNo(), row.name(), row.accountId(),
                row.accountName(), row.salesContractId(), row.serviceLevel(),
                CrmSupport.dateText(row.startDate()), CrmSupport.dateText(row.endDate()),
                CrmSupport.amount(row.amount()), row.currency(), row.responseMinutes(),
                row.resolveMinutes(), row.status(),
                CrmSupport.serviceContractStatusLabel(row.status()), CrmSupport.iso(row.signedAt()),
                row.ownerId(), row.ownerName(), row.remark(), CrmSupport.iso(row.createdAt()),
                CrmSupport.iso(row.updatedAt()));
    }

    private MaintenancePlan toMaintenancePlan(MaintenancePlanRow row) {
        return new MaintenancePlan(row.id(), row.planNo(), row.name(), row.serviceContractId(),
                row.accountId(), row.accountName(), row.equipmentName(), row.equipmentCode(),
                row.cycleType(), CrmSupport.cycleTypeLabel(row.cycleType()), row.cycleDays(),
                CrmSupport.dateText(row.lastServiceDate()),
                CrmSupport.dateText(row.nextServiceDate()), row.status(),
                CrmSupport.planStatusLabel(row.status()), row.ownerId(), row.ownerName(),
                row.remark(), CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private ServiceRequest toServiceRequest(ServiceRequestRow row, List<PartUsageRow> partRows,
                                            List<FollowUpRow> followRows, List<LogRow> logRows) {
        SlaView sla = toSla(row);
        List<PartUsage> parts = partRows == null ? null : partRows.stream().map(this::toPart)
                .toList();
        List<FollowUp> followUps = followRows == null ? null : followRows.stream()
                .map(this::toFollowUp).toList();
        List<RequestLog> logs = logRows == null ? null : logRows.stream().map(this::toLog).toList();
        return new ServiceRequest(row.id(), row.requestNo(), row.title(), row.description(),
                row.accountId(), row.accountName(), row.contactName(), row.contactPhone(),
                row.serviceType(), CrmSupport.serviceTypeLabel(row.serviceType()), row.priority(),
                CrmSupport.servicePriorityLabel(row.priority()), row.status(),
                CrmSupport.serviceRequestStatusLabel(row.status()), row.serviceContractId(),
                row.maintenancePlanId(), row.engineerId(), row.engineerName(),
                CrmSupport.iso(row.reportedAt()), CrmSupport.iso(row.assignedAt()),
                CrmSupport.iso(row.startedAt()), CrmSupport.iso(row.completedAt()),
                CrmSupport.iso(row.followUpAt()), CrmSupport.iso(row.closedAt()),
                row.responseMinutes(), row.resolveMinutes(),
                CrmSupport.iso(row.responseDueAt()), CrmSupport.iso(row.resolveDueAt()),
                sla.responseBreached(), sla.resolveBreached(), sla.slaStatus(),
                sla.slaStatusLabel(), row.escalationLevel(), CrmSupport.iso(row.escalatedAt()),
                row.satisfactionScore(), row.satisfactionComment(), row.completionSummary(),
                row.closeRemark(), row.cancelReason(), row.createdBy(),
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()), parts, followUps,
                logs);
    }

    private PartUsage toPart(PartUsageRow row) {
        return new PartUsage(row.id(), row.requestId(), row.materialCode(), row.materialName(),
                CrmSupport.qty(row.quantity()), row.unit(), row.warehouseId(), row.stockRef(),
                CrmSupport.unitPriceValue(row.unitPrice()), CrmSupport.amount(row.amount()),
                row.status(), CrmSupport.partUsageStatusLabel(row.status()),
                CrmSupport.iso(row.issuedAt()), row.remark(), CrmSupport.iso(row.createdAt()));
    }

    private FollowUp toFollowUp(FollowUpRow row) {
        return new FollowUp(row.id(), row.requestId(), row.method(),
                CrmSupport.followUpMethodLabel(row.method()), row.contactedName(), row.result(),
                row.satisfactionScore(), row.comment(), CrmSupport.iso(row.followedAt()),
                row.operator(), CrmSupport.iso(row.createdAt()));
    }

    private RequestLog toLog(LogRow row) {
        return new RequestLog(row.id(), row.requestId(), row.action(), row.detail(),
                row.operator(), CrmSupport.iso(row.occurredAt()));
    }

    private SlaView toSla(ServiceRequestRow row) {
        Instant now = Instant.now();
        Instant responseDue = row.responseDueAt().toInstant();
        Instant resolveDue = row.resolveDueAt().toInstant();
        boolean terminal = TERMINAL_STATUSES.contains(row.status());
        boolean responseBreached = row.responseBreached()
                || (!terminal && now.isAfter(responseDue));
        boolean resolveBreached = row.resolveBreached()
                || (!terminal && now.isAfter(resolveDue));
        long responseRemaining = Duration.between(now, responseDue).toMinutes();
        long resolveRemaining = Duration.between(now, resolveDue).toMinutes();
        String slaStatus;
        if (row.escalationLevel() > 0) {
            slaStatus = "ESCALATED";
        } else if (resolveBreached || responseBreached) {
            slaStatus = "BREACHED";
        } else if (!terminal && resolveRemaining <= Math.max(1L, row.resolveMinutes() / 5L)) {
            slaStatus = "WARNING";
        } else {
            slaStatus = "NORMAL";
        }
        return new SlaView(row.id(), row.requestNo(), row.status(), row.priority(),
                row.responseMinutes(), row.resolveMinutes(), CrmSupport.iso(row.responseDueAt()),
                CrmSupport.iso(row.resolveDueAt()), responseRemaining, resolveRemaining,
                responseBreached, resolveBreached, slaStatus,
                CrmSupport.slaStatusLabel(slaStatus), row.escalationLevel(),
                CrmSupport.iso(row.escalatedAt()));
    }

    // ---------------------------------------------------------------- 通用

    private void appendLog(String tenantId, String requestId, String action, String detail,
                           Timestamp occurredAt) {
        jdbc.update("""
                INSERT INTO crm_service_request_log (id, tenant_id, request_id, action, detail,
                    operator, occurred_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, CrmSupport.id("slog"), tenantId, requestId, action, detail,
                CrmSupport.operatorId(), occurredAt, occurredAt);
    }

    private String nextNo(String tenantId, String table, String column, String prefix) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ?", Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsNo(tenantId, table, column, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsNo(String tenantId, String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private static String defaultIfBlank(String value, String fallback) {
        String trimmed = CrmSupport.trimToNull(value);
        return trimmed == null ? fallback : trimmed;
    }

    private static List<String> splitSkills(String value) {
        return CrmSupport.splitTags(value);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_service_request",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
