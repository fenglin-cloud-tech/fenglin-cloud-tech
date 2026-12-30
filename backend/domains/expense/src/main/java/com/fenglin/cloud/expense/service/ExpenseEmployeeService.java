package com.fenglin.cloud.expense.service;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.expense.service.EmployeeProjectionService.Projection;

/**
 * 报销申请人组织解析与审批路由：
 * 1) 当前登录人 → HCM 员工投影（缺失时按租户从 HCM API 兜底同步）；
 * 2) 员工已离职或档案不存在 → 拒绝提交（409/422）；
 * 3) 直属上级可审批时优先由上级审批，否则回退租户管理员/HR 管理员；
 * 4) 金额阈值可配置，默认 0 表示不启用，启用后超阈值直接升级到回退审批人。
 */
@Service
public class ExpenseEmployeeService {

    private final EmployeeProjectionService projectionService;
    private final HcmEmployeeClient hcmEmployeeClient;
    private final TenantApproverClient approverClient;
    private final BigDecimal amountThreshold;

    public ExpenseEmployeeService(EmployeeProjectionService projectionService,
                                  HcmEmployeeClient hcmEmployeeClient,
                                  TenantApproverClient approverClient,
                                  @Value("${fl.expense.approval.amount-threshold:0}")
                                  BigDecimal amountThreshold) {
        this.projectionService = projectionService;
        this.hcmEmployeeClient = hcmEmployeeClient;
        this.approverClient = approverClient;
        this.amountThreshold = amountThreshold == null ? BigDecimal.ZERO : amountThreshold;
    }

    /**
     * 处理视图。
     *
     * @return 视图
     */
    public EmployeeOrgView view() {
        String tenantId = requireTenant();
        String userId = TenantContext.userId();
        Optional<Projection> projection = findProjection(tenantId, userId);
        if (projection.isEmpty()) {
            return blocked(null, "未找到当前登录人的员工档案，请联系 HR 维护员工与账号绑定关系");
        }
        Projection employee = projection.get();
        if (employee.left()) {
            return blocked(employee, "员工已于 HCM 办理离职，费用报销已停止受理");
        }
        Optional<Approver> approver = resolveApprover(tenantId, employee, null);
        if (approver.isEmpty()) {
            return blocked(employee, "未找到可用审批人（直属上级与租户管理员/HR 管理员均不可用）");
        }
        return new EmployeeOrgView(employee.employeeId(), employee.employeeNo(), employee.name(),
                employee.departmentId(), employee.departmentName(), employee.costCenter(),
                employee.managerId(), employee.managerName(), employee.status(),
                approver.get().approverId(), approver.get().approverName(),
                approver.get().approverSource(), true, null,
                amountThreshold.compareTo(BigDecimal.ZERO) > 0, amountThreshold);
    }

    /**
     * 提交时解析员工与审批人；员工不存在 422，已离职或无审批人 409。
     */
    public SubmissionEmployee requireForSubmit(BigDecimal amount) {
        String tenantId = requireTenant();
        String userId = TenantContext.userId();
        Projection employee = findProjection(tenantId, userId)
                .orElseThrow(() -> ApiException.unprocessable(
                        "未找到当前登录人的员工档案，无法提交报销单"));
        if (employee.left()) {
            throw ApiException.conflict("员工已离职，费用报销已停止受理");
        }
        Approver approver = resolveApprover(tenantId, employee, amount)
                .orElseThrow(() -> ApiException.conflict(
                        "未找到可用审批人，请联系管理员维护直属上级或审批角色"));
        return new SubmissionEmployee(employee, approver);
    }

    private Optional<Projection> findProjection(String tenantId, String userId) {
        Optional<Projection> projection =
                projectionService.findByIamUserId(tenantId, userId);
        if (projection.isPresent() || !hcmEmployeeClient.configured()) {
            return projection;
        }
        // 启动同步可能早于 HCM 就绪或事件尚未投递：首次访问按租户兜底同步一次。
        hcmEmployeeClient.fetchAndStore(projectionService, tenantId);
        return projectionService.findByIamUserId(tenantId, userId);
    }

    private Optional<Approver> resolveApprover(String tenantId, Projection employee,
                                               BigDecimal amount) {
        boolean escalate = amountThreshold.compareTo(BigDecimal.ZERO) > 0
                && amount != null && amount.compareTo(amountThreshold) >= 0;
        if (!escalate) {
            Optional<Approver> manager = resolveManager(tenantId, employee);
            if (manager.isPresent()) {
                return manager;
            }
        }
        return approverClient.findFallback(tenantId, employee.iamUserId())
                .map(candidate -> new Approver(candidate.userId(), candidate.displayName(),
                        candidate.source()));
    }

    private Optional<Approver> resolveManager(String tenantId, Projection employee) {
        if (employee.managerId() == null || employee.managerId().isBlank()
                || employee.managerId().equals(employee.employeeId())) {
            return Optional.empty();
        }
        Optional<Projection> manager =
                projectionService.findByEmployeeId(tenantId, employee.managerId());
        if (manager.isEmpty()) {
            return Optional.empty();
        }
        Projection row = manager.get();
        if (row.left() || row.iamUserId() == null || row.iamUserId().isBlank()) {
            return Optional.empty();
        }
        String name = row.name() != null && !row.name().isBlank()
                ? row.name() : employee.managerName();
        return Optional.of(new Approver(row.iamUserId(), name, "MANAGER"));
    }

    private static EmployeeOrgView blocked(Projection employee, String reason) {
        return new EmployeeOrgView(employee == null ? null : employee.employeeId(),
                employee == null ? null : employee.employeeNo(),
                employee == null ? null : employee.name(),
                employee == null ? null : employee.departmentId(),
                employee == null ? null : employee.departmentName(),
                employee == null ? null : employee.costCenter(),
                employee == null ? null : employee.managerId(),
                employee == null ? null : employee.managerName(),
                employee == null ? null : employee.status(),
                null, null, null, false, reason, false, BigDecimal.ZERO);
    }

    private static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("尚未选择租户，请先完成租户选择");
        }
        return tenantId;
    }

    /**
     * 费用报销记录，作为费用报销域内部传递的数据载体。
     */
    public record Approver(String approverId, String approverName, String approverSource) {
    }

    /**
     * 员工记录，作为费用报销域内部传递的数据载体。
     */
    public record SubmissionEmployee(Projection employee, Approver approver) {
    }

    /**
     * 员工组织视图对象，仅承载对外展示字段。
     */
    public record EmployeeOrgView(String employeeId, String employeeNo, String name,
                                  String departmentId, String departmentName, String costCenter,
                                  String managerId, String managerName, String status,
                                  String approverId, String approverName, String approverSource,
                                  boolean canSubmit, String blockedReason,
                                  boolean approvalThresholdEnabled, BigDecimal approvalThreshold) {
    }
}
