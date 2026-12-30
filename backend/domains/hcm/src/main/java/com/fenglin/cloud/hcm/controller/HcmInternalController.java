package com.fenglin.cloud.hcm.controller;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dto.HcmDtos.EmployeeOrgProjection;
import com.fenglin.cloud.hcm.service.AttSummaryService;

/**
 * 服务间内部接口：向费用等业务域提供员工组织投影（部门、成本中心、直属上级、在职状态）。
 * 不经过用户端网关，调用方通过受信头携带租户；单次同步返回当前租户在职与离职全量，
 * 由消费端按 employeeId 覆盖更新，便于离职阻断与调岗后重新路由。
 */
@Tag(name = "人力资本 · HcmInternal")
@RestController
@InternalEndpoint
@RequestMapping({"/internal/v1/hcm", "/internal/hcm"})
public class HcmInternalController {

    private final HcmRepository repository;
    private final AttSummaryService summaryService;

    public HcmInternalController(HcmRepository repository, AttSummaryService summaryService) {
        this.repository = repository;
        this.summaryService = summaryService;
    }

    @GetMapping("/employees")
    public ApiResponse<List<EmployeeOrgProjection>> employees(
            @RequestParam(required = false) String tenantId) {
        String contextTenant = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            tenantId = contextTenant;
        } else if (contextTenant != null && !contextTenant.isBlank()
                && !contextTenant.equals(tenantId)) {
            throw ApiException.forbidden(
                    "内部员工投影接口不允许跨租户读取");
        }
        List<EmployeeOrgProjection> items = repository.findEmployeeOrgProjections(tenantId).stream()
                .map(row -> new EmployeeOrgProjection(row.tenantId(), row.employeeId(),
                        row.employeeNo(), row.name(), row.iamUserId(), row.status(),
                        row.departmentId(), row.departmentName(), row.costCenter(),
                        row.managerId(), row.managerName(), row.managerIamUserId(),
                        row.managerStatus()))
                .toList();
        return ApiResponse.ok(items);
    }

    /**
     * 薪酬域内部接口：按月份返回每名在职员工的考勤口径（缺勤/请假/无薪假/加班）。
     * 不经过用户端网关；调用方通过受信头携带租户，禁止跨租户读取。
     */
    @GetMapping("/attendance/payroll-summaries")
    public ApiResponse<Map<String, Object>> payrollSummaries(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String tenantId) {
        String contextTenant = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            tenantId = contextTenant;
        } else if (contextTenant != null && !contextTenant.isBlank()
                && !contextTenant.equals(tenantId)) {
            throw ApiException.forbidden(
                    "内部考勤汇总接口不允许跨租户读取");
        }
        YearMonth period = month == null || month.isBlank() ? YearMonth.now()
                : YearMonth.parse(month.trim());
        return ApiResponse.ok(summaryService.payrollSummaries(tenantId, period));
    }
}
