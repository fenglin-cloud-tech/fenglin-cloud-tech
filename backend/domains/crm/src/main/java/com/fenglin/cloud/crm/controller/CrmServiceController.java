package com.fenglin.cloud.crm.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.CancelRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.CloseRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.CompleteRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.CreateRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.DispatchRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.Engineer;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.EngineerRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.FollowUpRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.MaintenancePlan;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.MaintenancePlanRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.PartUsageRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.ServiceContract;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.ServiceContractRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.ServiceRequest;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.ServiceRequestPage;
import com.fenglin.cloud.crm.dto.CrmServiceDtos.SlaView;
import com.fenglin.cloud.crm.service.CrmServiceService;

/**
 * 售后服务与工单对外接口，契约见 ecosystem/contracts/openapi/crm.yaml。
 * 权限点：crm:service:read/write/dispatch。
 */
@Tag(name = "客户关系 · CrmService")
@RestController
@RequestMapping({"/api/v1/crm", "/api/crm"})
public class CrmServiceController {

    private final CrmServiceService serviceService;

    public CrmServiceController(CrmServiceService serviceService) {
        this.serviceService = serviceService;
    }

    // ---------------------------------------------------------------- 工程师

    @GetMapping("/service-engineers")
    @RequirePermission({"crm:service:read"})
    public ApiResponse<List<Engineer>> engineers(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String status) {
        return ApiResponse.ok(serviceService.engineers(keyword, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/service-engineers")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<Engineer> createEngineer(@Valid @RequestBody EngineerRequest request) {
        return ApiResponse.ok(serviceService.createEngineer(request));
    }

    // ---------------------------------------------------------------- 服务合同与保养计划

    @GetMapping("/service-contracts")
    @RequirePermission({"crm:service:read"})
    public ApiResponse<List<ServiceContract>> serviceContracts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String accountId) {
        return ApiResponse.ok(serviceService.serviceContracts(keyword, status, accountId));
    }

    @PostMapping("/service-contracts")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<ServiceContract> createServiceContract(
            @Valid @RequestBody ServiceContractRequest request) {
        return ApiResponse.ok(serviceService.createServiceContract(request));
    }

    /**
     * 处理服务合同，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 服务合同
     */
    @GetMapping("/service-contracts/{contractId}")
    @RequirePermission({"crm:service:read"})
    public ApiResponse<ServiceContract> serviceContract(@PathVariable String contractId) {
        return ApiResponse.ok(serviceService.serviceContract(contractId));
    }

    @GetMapping("/maintenance-plans")
    @RequirePermission({"crm:service:read"})
    public ApiResponse<List<MaintenancePlan>> maintenancePlans(
            @RequestParam(required = false) String serviceContractId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(serviceService.maintenancePlans(serviceContractId, status));
    }

    @PostMapping("/maintenance-plans")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<MaintenancePlan> createMaintenancePlan(
            @Valid @RequestBody MaintenancePlanRequest request) {
        return ApiResponse.ok(serviceService.createMaintenancePlan(request));
    }

    // ---------------------------------------------------------------- 服务请求

    @GetMapping("/service-requests")
    @RequirePermission({"crm:service:read"})
    public ApiResponse<ServiceRequestPage> serviceRequests(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String accountId,
            @RequestParam(required = false) String engineerId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(serviceService.requests(keyword, status, priority, accountId,
                engineerId, page, size));
    }

    /**
     * 创建服务请求体，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 服务请求体
     */
    @PostMapping("/service-requests")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<ServiceRequest> createServiceRequest(@Valid @RequestBody CreateRequest request) {
        return ApiResponse.ok(serviceService.create(request));
    }

    /**
     * 处理服务请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 服务请求体
     */
    @GetMapping("/service-requests/{requestId}")
    @RequirePermission({"crm:service:read"})
    public ApiResponse<ServiceRequest> serviceRequest(@PathVariable String requestId) {
        return ApiResponse.ok(serviceService.detail(requestId));
    }

    /**
     * 处理服务请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 服务请求体
     */
    @GetMapping("/service-requests/{requestId}/sla")
    @RequirePermission({"crm:service:read"})
    public ApiResponse<SlaView> serviceRequestSla(@PathVariable String requestId) {
        return ApiResponse.ok(serviceService.sla(requestId));
    }

    @PostMapping("/service-requests/{requestId}/dispatch")
    @RequirePermission({"crm:service:dispatch"})
    public ApiResponse<ServiceRequest> dispatchServiceRequest(@PathVariable String requestId,
                                                              @Valid @RequestBody DispatchRequest request) {
        return ApiResponse.ok(serviceService.dispatch(requestId, request));
    }

    /**
     * 启动服务请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 服务请求体
     */
    @PostMapping("/service-requests/{requestId}/start")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<ServiceRequest> startServiceRequest(@PathVariable String requestId) {
        return ApiResponse.ok(serviceService.start(requestId));
    }

    @PostMapping("/service-requests/{requestId}/complete")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<ServiceRequest> completeServiceRequest(@PathVariable String requestId,
                                                              @Valid @RequestBody CompleteRequest request) {
        return ApiResponse.ok(serviceService.complete(requestId, request));
    }

    @PostMapping("/service-requests/{requestId}/follow-ups")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<ServiceRequest> followUpServiceRequest(@PathVariable String requestId,
                                                              @Valid @RequestBody FollowUpRequest request) {
        return ApiResponse.ok(serviceService.followUp(requestId, request));
    }

    @PostMapping("/service-requests/{requestId}/close")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<ServiceRequest> closeServiceRequest(@PathVariable String requestId,
                                                           @Valid @RequestBody(required = false)
                                                           CloseRequest request) {
        return ApiResponse.ok(serviceService.close(requestId, request));
    }

    @PostMapping("/service-requests/{requestId}/cancel")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<ServiceRequest> cancelServiceRequest(@PathVariable String requestId,
                                                            @Valid @RequestBody CancelRequest request) {
        return ApiResponse.ok(serviceService.cancel(requestId, request));
    }

    /**
     * 处理服务请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 服务请求体
     */
    @PostMapping("/service-requests/{requestId}/escalate")
    @RequirePermission({"crm:service:dispatch"})
    public ApiResponse<ServiceRequest> escalateServiceRequest(@PathVariable String requestId) {
        return ApiResponse.ok(serviceService.escalate(requestId));
    }

    @PostMapping("/service-requests/{requestId}/parts")
    @RequirePermission({"crm:service:write"})
    public ApiResponse<ServiceRequest> usePart(@PathVariable String requestId,
                                               @Valid @RequestBody PartUsageRequest request) {
        return ApiResponse.ok(serviceService.usePart(requestId, request));
    }
}
