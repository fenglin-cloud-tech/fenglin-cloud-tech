package com.fenglin.cloud.grc.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import com.fenglin.cloud.grc.dto.GrcDtos.ApprovalRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.ArchiveRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.ChangeRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.Clause;
import com.fenglin.cloud.grc.dto.GrcDtos.ClauseRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.Contract;
import com.fenglin.cloud.grc.dto.GrcDtos.ContractDetail;
import com.fenglin.cloud.grc.dto.GrcDtos.ContractPage;
import com.fenglin.cloud.grc.dto.GrcDtos.ContractType;
import com.fenglin.cloud.grc.dto.GrcDtos.ContractTypeRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.Counterparty;
import com.fenglin.cloud.grc.dto.GrcDtos.CounterpartyRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.CreateContractRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.GrcOverview;
import com.fenglin.cloud.grc.dto.GrcDtos.MetaOptions;
import com.fenglin.cloud.grc.dto.GrcDtos.Milestone;
import com.fenglin.cloud.grc.dto.GrcDtos.MilestoneCompleteRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.MilestoneRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.Reminder;
import com.fenglin.cloud.grc.dto.GrcDtos.ReminderScanRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.ReminderScanResult;
import com.fenglin.cloud.grc.dto.GrcDtos.RenewRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.SignRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.SubmitRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.Template;
import com.fenglin.cloud.grc.dto.GrcDtos.TemplateRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.TerminateRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.UpdateContractRequest;
import com.fenglin.cloud.grc.service.GrcContractService;
import com.fenglin.cloud.grc.service.GrcMasterDataService;
import com.fenglin.cloud.grc.service.GrcMilestoneService;
import com.fenglin.cloud.grc.service.GrcReminderService;
import com.fenglin.cloud.grc.service.GrcSupport;

/**
 * 丰麟云合同·合同全生命周期对外接口，契约见 ecosystem/contracts/openapi/grc.yaml。
 * 权限点：grc:read / grc:contract:write / grc:contract:approve / grc:contract:sign /
 * grc:contract:archive。
 */
@Tag(name = "治理合规 · Grc")
@RestController
@RequestMapping({"/api/v1/grc", "/api/grc"})
public class GrcController {

    private final GrcContractService contractService;
    private final GrcMasterDataService masterDataService;
    private final GrcMilestoneService milestoneService;
    private final GrcReminderService reminderService;

    public GrcController(GrcContractService contractService, GrcMasterDataService masterDataService,
                         GrcMilestoneService milestoneService, GrcReminderService reminderService) {
        this.contractService = contractService;
        this.masterDataService = masterDataService;
        this.milestoneService = milestoneService;
        this.reminderService = reminderService;
    }

    // ---------------------------------------------------------------- 合同主档

    @GetMapping("/contracts")
    @RequirePermission({"grc:read"})
    public ApiResponse<ContractPage> contracts(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String typeId,
                                               @RequestParam(required = false) String counterpartyId,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String ownerId,
                                               @RequestParam(required = false) String departmentId,
                                               @RequestParam(required = false) String expiringInDays,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(contractService.contracts(keyword, typeId, counterpartyId, status,
                ownerId, departmentId, expiringInDays, page, size));
    }

    @GetMapping("/overview")
    @RequirePermission({"grc:read"})
    public ApiResponse<GrcOverview> overview() {
        return ApiResponse.ok(contractService.overview());
    }

    /**
     * 处理合同，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 合同
     */
    @GetMapping("/contracts/{contractId}")
    @RequirePermission({"grc:read"})
    public ApiResponse<ContractDetail> contract(@PathVariable String contractId) {
        return ApiResponse.ok(contractService.detail(contractId));
    }

    /**
     * 创建合同，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 合同
     */
    @PostMapping("/contracts")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Contract> createContract(@Valid @RequestBody CreateContractRequest request) {
        return ApiResponse.ok(contractService.create(request));
    }

    @PutMapping("/contracts/{contractId}")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Contract> updateContract(@PathVariable String contractId,
                                                @Valid @RequestBody UpdateContractRequest request) {
        return ApiResponse.ok(contractService.update(contractId, request));
    }

    // ---------------------------------------------------------------- 生命周期

    @PostMapping("/contracts/{contractId}/submit")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Contract> submit(@PathVariable String contractId,
                                        @Valid @RequestBody(required = false) SubmitRequest request) {
        return ApiResponse.ok(contractService.submit(contractId, request));
    }

    @PostMapping("/contracts/{contractId}/approve")
    @RequirePermission({"grc:contract:approve"})
    public ApiResponse<Contract> approve(@PathVariable String contractId,
                                         @Valid @RequestBody(required = false) ApprovalRequest request) {
        return ApiResponse.ok(contractService.approve(contractId, request));
    }

    @PostMapping("/contracts/{contractId}/sign")
    @RequirePermission({"grc:contract:sign"})
    public ApiResponse<Contract> sign(@PathVariable String contractId,
                                      @Valid @RequestBody(required = false) SignRequest request) {
        return ApiResponse.ok(contractService.sign(contractId, request));
    }

    /**
     * 处理相关数据，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 相关数据
     */
    @PostMapping("/contracts/{contractId}/perform")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Contract> perform(@PathVariable String contractId) {
        return ApiResponse.ok(contractService.perform(contractId));
    }

    @PostMapping("/contracts/{contractId}/changes")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Contract> change(@PathVariable String contractId,
                                        @Valid @RequestBody ChangeRequest request) {
        return ApiResponse.ok(contractService.change(contractId, request));
    }

    @PostMapping("/contracts/{contractId}/renew")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Contract> renew(@PathVariable String contractId,
                                       @Valid @RequestBody(required = false) RenewRequest request) {
        return ApiResponse.ok(contractService.renew(contractId, request));
    }

    @PostMapping("/contracts/{contractId}/terminate")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Contract> terminate(@PathVariable String contractId,
                                           @Valid @RequestBody(required = false) TerminateRequest request) {
        return ApiResponse.ok(contractService.terminate(contractId, request));
    }

    @PostMapping("/contracts/{contractId}/archive")
    @RequirePermission({"grc:contract:archive"})
    public ApiResponse<Contract> archive(@PathVariable String contractId,
                                         @Valid @RequestBody(required = false) ArchiveRequest request) {
        return ApiResponse.ok(contractService.archive(contractId, request));
    }

    // ---------------------------------------------------------------- 履约里程碑

    /**
     * 处理相关数据，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 相关数据
     */
    @GetMapping("/contracts/{contractId}/milestones")
    @RequirePermission({"grc:read"})
    public ApiResponse<List<Milestone>> milestones(@PathVariable String contractId) {
        return ApiResponse.ok(milestoneService.milestones(contractId));
    }

    @PostMapping("/contracts/{contractId}/milestones")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Milestone> addMilestone(@PathVariable String contractId,
                                               @Valid @RequestBody MilestoneRequest request) {
        return ApiResponse.ok(milestoneService.add(contractId, request));
    }

    @PutMapping("/contracts/{contractId}/milestones/{milestoneId}")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Milestone> updateMilestone(@PathVariable String contractId,
                                                  @PathVariable String milestoneId,
                                                  @Valid @RequestBody MilestoneRequest request) {
        return ApiResponse.ok(milestoneService.update(contractId, milestoneId, request));
    }

    @PostMapping("/contracts/{contractId}/milestones/{milestoneId}/complete")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Milestone> completeMilestone(
            @PathVariable String contractId, @PathVariable String milestoneId,
            @Valid @RequestBody(required = false) MilestoneCompleteRequest request) {
        return ApiResponse.ok(milestoneService.complete(contractId, milestoneId, request));
    }

    // ---------------------------------------------------------------- 提醒

    @GetMapping("/reminders")
    @RequirePermission({"grc:read"})
    public ApiResponse<List<Reminder>> reminders(@RequestParam(required = false) String type,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String contractId,
                                                 @RequestParam(required = false) String days) {
        Integer withinDays = days == null || days.isBlank() ? null : GrcSupport.withinDays(days);
        return ApiResponse.ok(reminderService.reminders(type, status, contractId, withinDays));
    }

    @PostMapping("/reminders/scan")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<ReminderScanResult> scanReminders(
            @Valid @RequestBody(required = false) ReminderScanRequest request) {
        return ApiResponse.ok(reminderService.scan(request));
    }

    /**
     * 处理相关数据，入参依次为reminderId 入参。
     *
     * @param reminderId reminderId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/reminders/{reminderId}/read")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Reminder> readReminder(@PathVariable String reminderId) {
        return ApiResponse.ok(reminderService.markRead(reminderId));
    }

    // ---------------------------------------------------------------- 合同类型

    @GetMapping("/types")
    @RequirePermission({"grc:read"})
    public ApiResponse<List<ContractType>> types(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.types(keyword, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/types")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<ContractType> createType(@Valid @RequestBody ContractTypeRequest request) {
        return ApiResponse.ok(masterDataService.createType(request));
    }

    @PutMapping("/types/{typeId}")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<ContractType> updateType(@PathVariable String typeId,
                                                @Valid @RequestBody ContractTypeRequest request) {
        return ApiResponse.ok(masterDataService.updateType(typeId, request));
    }

    // ---------------------------------------------------------------- 条款库

    @GetMapping("/clauses")
    @RequirePermission({"grc:read"})
    public ApiResponse<List<Clause>> clauses(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String category,
                                             @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.clauses(keyword, category, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/clauses")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Clause> createClause(@Valid @RequestBody ClauseRequest request) {
        return ApiResponse.ok(masterDataService.createClause(request));
    }

    @PutMapping("/clauses/{clauseId}")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Clause> updateClause(@PathVariable String clauseId,
                                            @Valid @RequestBody ClauseRequest request) {
        return ApiResponse.ok(masterDataService.updateClause(clauseId, request));
    }

    // ---------------------------------------------------------------- 合同模板

    @GetMapping("/templates")
    @RequirePermission({"grc:read"})
    public ApiResponse<List<Template>> templates(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String typeId,
                                                 @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.templates(keyword, typeId, status));
    }

    /**
     * 处理相关数据，入参依次为templateId 入参。
     *
     * @param templateId templateId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/templates/{templateId}")
    @RequirePermission({"grc:read"})
    public ApiResponse<Template> template(@PathVariable String templateId) {
        return ApiResponse.ok(masterDataService.template(templateId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/templates")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Template> createTemplate(@Valid @RequestBody TemplateRequest request) {
        return ApiResponse.ok(masterDataService.createTemplate(request));
    }

    @PutMapping("/templates/{templateId}")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Template> updateTemplate(@PathVariable String templateId,
                                                @Valid @RequestBody TemplateRequest request) {
        return ApiResponse.ok(masterDataService.updateTemplate(templateId, request));
    }

    // ---------------------------------------------------------------- 相对方

    @GetMapping("/counterparties")
    @RequirePermission({"grc:read"})
    public ApiResponse<List<Counterparty>> counterparties(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.counterparties(keyword, type, status));
    }

    @PostMapping("/counterparties")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Counterparty> createCounterparty(
            @Valid @RequestBody CounterpartyRequest request) {
        return ApiResponse.ok(masterDataService.createCounterparty(request));
    }

    @PutMapping("/counterparties/{counterpartyId}")
    @RequirePermission({"grc:contract:write"})
    public ApiResponse<Counterparty> updateCounterparty(@PathVariable String counterpartyId,
                                                        @Valid @RequestBody CounterpartyRequest request) {
        return ApiResponse.ok(masterDataService.updateCounterparty(counterpartyId, request));
    }

    // ---------------------------------------------------------------- 元数据

    @GetMapping("/meta/options")
    @RequirePermission({"grc:read"})
    public ApiResponse<MetaOptions> metaOptions() {
        return ApiResponse.ok(masterDataService.metaOptions());
    }
}
