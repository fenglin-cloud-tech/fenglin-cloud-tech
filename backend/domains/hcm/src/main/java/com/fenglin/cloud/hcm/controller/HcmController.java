package com.fenglin.cloud.hcm.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.hcm.dto.HcmDtos.Contract;
import com.fenglin.cloud.hcm.dto.HcmDtos.ContractRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.CreateDepartmentRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.CreatePositionRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.Department;
import com.fenglin.cloud.hcm.dto.HcmDtos.DirectoryPage;
import com.fenglin.cloud.hcm.dto.HcmDtos.EmployeeDetail;
import com.fenglin.cloud.hcm.dto.HcmDtos.EmployeePage;
import com.fenglin.cloud.hcm.dto.HcmDtos.Headcount;
import com.fenglin.cloud.hcm.dto.HcmDtos.HeadcountRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.LegalEntity;
import com.fenglin.cloud.hcm.dto.HcmDtos.MetaOptions;
import com.fenglin.cloud.hcm.dto.HcmDtos.OffboardRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.OnboardRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.OrgTree;
import com.fenglin.cloud.hcm.dto.HcmDtos.Position;
import com.fenglin.cloud.hcm.dto.HcmDtos.RegularizeRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.Timeline;
import com.fenglin.cloud.hcm.dto.HcmDtos.TransferRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.UpdateDepartmentRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.UpdatePositionRequest;
import com.fenglin.cloud.hcm.service.HcmEmployeeService;
import com.fenglin.cloud.hcm.service.HcmOrgService;

/**
 * 丰麟云人力·组织人事对外接口，契约见 ecosystem/contracts/openapi/hcm.yaml。
 */
@Tag(name = "人力资本 · Hcm")
@RestController
@RequestMapping({"/api/v1/hcm", "/api/hcm"})
public class HcmController {

    private final HcmOrgService orgService;
    private final HcmEmployeeService employeeService;

    public HcmController(HcmOrgService orgService, HcmEmployeeService employeeService) {
        this.orgService = orgService;
        this.employeeService = employeeService;
    }

    // ---------------------------------------------------------------- 组织

    @GetMapping("/org/tree")
    @RequirePermission({"hcm:read"})
    public ApiResponse<OrgTree> tree() {
        return ApiResponse.ok(orgService.tree());
    }

    @GetMapping("/legal-entities")
    @RequirePermission({"hcm:read"})
    public ApiResponse<List<LegalEntity>> legalEntities() {
        return ApiResponse.ok(orgService.legalEntities());
    }

    @GetMapping("/departments")
    @RequirePermission({"hcm:read"})
    public ApiResponse<List<Department>> departments(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String parentId) {
        return ApiResponse.ok(orgService.departments(keyword, parentId));
    }

    @PostMapping("/departments")
    @RequirePermission({"hcm:org:write"})
    public ApiResponse<Department> createDepartment(
            @Valid @RequestBody CreateDepartmentRequest request) {
        return ApiResponse.ok(orgService.createDepartment(request));
    }

    @PutMapping("/departments/{departmentId}")
    @RequirePermission({"hcm:org:write"})
    public ApiResponse<Department> updateDepartment(
            @PathVariable String departmentId,
            @Valid @RequestBody UpdateDepartmentRequest request) {
        return ApiResponse.ok(orgService.updateDepartment(departmentId, request));
    }

    /**
     * 停用相关数据，入参依次为departmentId 入参。
     *
     * @param departmentId departmentId 入参
     *
     * @return 相关数据
     */
    @DeleteMapping("/departments/{departmentId}")
    @RequirePermission({"hcm:org:write"})
    public ApiResponse<Department> disableDepartment(@PathVariable String departmentId) {
        return ApiResponse.ok(orgService.disableDepartment(departmentId));
    }

    /**
     * 处理相关数据，入参依次为检索关键字。
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    @GetMapping("/positions")
    @RequirePermission({"hcm:read"})
    public ApiResponse<List<Position>> positions(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(orgService.positions(keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/positions")
    @RequirePermission({"hcm:org:write"})
    public ApiResponse<Position> createPosition(@Valid @RequestBody CreatePositionRequest request) {
        return ApiResponse.ok(orgService.createPosition(request));
    }

    @PutMapping("/positions/{positionId}")
    @RequirePermission({"hcm:org:write"})
    public ApiResponse<Position> updatePosition(@PathVariable String positionId,
                                                @Valid @RequestBody UpdatePositionRequest request) {
        return ApiResponse.ok(orgService.updatePosition(positionId, request));
    }

    /**
     * 停用相关数据，入参依次为positionId 入参。
     *
     * @param positionId positionId 入参
     *
     * @return 相关数据
     */
    @DeleteMapping("/positions/{positionId}")
    @RequirePermission({"hcm:org:write"})
    public ApiResponse<Position> disablePosition(@PathVariable String positionId) {
        return ApiResponse.ok(orgService.disablePosition(positionId));
    }

    @GetMapping("/headcount")
    @RequirePermission({"hcm:read"})
    public ApiResponse<List<Headcount>> headcounts(
            @RequestParam(required = false) String departmentId) {
        return ApiResponse.ok(orgService.headcounts(departmentId));
    }

    /**
     * 保存相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PutMapping("/headcount")
    @RequirePermission({"hcm:org:write"})
    public ApiResponse<Headcount> upsertHeadcount(@Valid @RequestBody HeadcountRequest request) {
        return ApiResponse.ok(orgService.upsertHeadcount(request));
    }

    // ---------------------------------------------------------------- 员工

    @GetMapping("/employees")
    @RequirePermission({"hcm:read"})
    public ApiResponse<EmployeePage> employees(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(employeeService.employees(keyword, departmentId, status, page, size));
    }

    /**
     * 处理员工，入参依次为员工标识。
     *
     * @param employeeId 员工标识
     *
     * @return 员工
     */
    @GetMapping("/employees/{employeeId}")
    @RequirePermission({"hcm:read"})
    public ApiResponse<EmployeeDetail> employee(@PathVariable String employeeId) {
        return ApiResponse.ok(employeeService.detail(employeeId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/employees")
    @RequirePermission({"hcm:employee:write"})
    public ApiResponse<EmployeeDetail> onboard(@Valid @RequestBody OnboardRequest request) {
        return ApiResponse.ok(employeeService.onboard(request));
    }

    @PostMapping("/employees/{employeeId}/regularize")
    @RequirePermission({"hcm:employee:write"})
    public ApiResponse<EmployeeDetail> regularize(
            @PathVariable String employeeId,
            @Valid @RequestBody(required = false) RegularizeRequest request) {
        return ApiResponse.ok(employeeService.regularize(employeeId, request));
    }

    @PostMapping("/employees/{employeeId}/transfer")
    @RequirePermission({"hcm:employee:write"})
    public ApiResponse<EmployeeDetail> transfer(@PathVariable String employeeId,
                                                @Valid @RequestBody TransferRequest request) {
        return ApiResponse.ok(employeeService.transfer(employeeId, request));
    }

    @PostMapping("/employees/{employeeId}/offboard")
    @RequirePermission({"hcm:employee:offboard"})
    public ApiResponse<EmployeeDetail> offboard(@PathVariable String employeeId,
                                                @Valid @RequestBody OffboardRequest request) {
        return ApiResponse.ok(employeeService.offboard(employeeId, request));
    }

    /**
     * 处理相关数据，入参依次为员工标识。
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    @GetMapping("/employees/{employeeId}/timeline")
    @RequirePermission({"hcm:read"})
    public ApiResponse<Timeline> timeline(@PathVariable String employeeId) {
        return ApiResponse.ok(employeeService.timeline(employeeId));
    }

    /**
     * 处理相关数据，入参依次为员工标识。
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    @GetMapping("/employees/{employeeId}/contracts")
    @RequirePermission({"hcm:read"})
    public ApiResponse<List<Contract>> contracts(@PathVariable String employeeId) {
        return ApiResponse.ok(employeeService.contracts(employeeId));
    }

    @PostMapping("/employees/{employeeId}/contracts")
    @RequirePermission({"hcm:employee:write"})
    public ApiResponse<Contract> addContract(@PathVariable String employeeId,
                                             @Valid @RequestBody ContractRequest request) {
        return ApiResponse.ok(employeeService.addContract(employeeId, request));
    }

    // ---------------------------------------------------------------- 通讯录 / 元数据

    @GetMapping("/directory")
    @RequirePermission({"hcm:read"})
    public ApiResponse<DirectoryPage> directory(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(employeeService.directory(keyword, departmentId, page, size));
    }

    @GetMapping("/meta/options")
    @RequirePermission({"hcm:read"})
    public ApiResponse<MetaOptions> metaOptions() {
        return ApiResponse.ok(orgService.metaOptions());
    }
}
