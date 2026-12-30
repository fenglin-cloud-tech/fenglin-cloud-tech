package com.fenglin.cloud.crm.controller;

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
import com.fenglin.cloud.crm.dto.CrmDtos.Account;
import com.fenglin.cloud.crm.dto.CrmDtos.Account360;
import com.fenglin.cloud.crm.dto.CrmDtos.AccountPage;
import com.fenglin.cloud.crm.dto.CrmDtos.AccountRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Activity;
import com.fenglin.cloud.crm.dto.CrmDtos.ActivityRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Contact;
import com.fenglin.cloud.crm.dto.CrmDtos.ContactRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Contract;
import com.fenglin.cloud.crm.dto.CrmDtos.ContractPage;
import com.fenglin.cloud.crm.dto.CrmDtos.ContractRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Conversion;
import com.fenglin.cloud.crm.dto.CrmDtos.ConvertRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.CrmActionRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Lead;
import com.fenglin.cloud.crm.dto.CrmDtos.LeadPage;
import com.fenglin.cloud.crm.dto.CrmDtos.LeadRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.LoseRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Opportunity;
import com.fenglin.cloud.crm.dto.CrmDtos.OpportunityPage;
import com.fenglin.cloud.crm.dto.CrmDtos.OpportunityRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Pipeline;
import com.fenglin.cloud.crm.dto.CrmDtos.Quote;
import com.fenglin.cloud.crm.dto.CrmDtos.QuotePage;
import com.fenglin.cloud.crm.dto.CrmDtos.QuoteRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.StageRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.WinRequest;
import com.fenglin.cloud.crm.service.CrmAccount360Service;
import com.fenglin.cloud.crm.service.CrmAccountService;
import com.fenglin.cloud.crm.service.CrmContractService;
import com.fenglin.cloud.crm.service.CrmLeadService;
import com.fenglin.cloud.crm.service.CrmOpportunityService;
import com.fenglin.cloud.crm.service.CrmQuoteService;

/**
 * 丰麟云客户域对外接口，契约见 ecosystem/contracts/openapi/crm.yaml。
 * 权限点：crm:account:read/write、crm:lead:read/write、crm:opportunity:read/write、
 * crm:quote:read/write/approve、crm:contract:read/write。
 */
@Tag(name = "客户关系 · Crm")
@RestController
@RequestMapping({"/api/v1/crm", "/api/crm"})
public class CrmController {

    private final CrmAccountService accountService;
    private final CrmAccount360Service account360Service;
    private final CrmLeadService leadService;
    private final CrmOpportunityService opportunityService;
    private final CrmQuoteService quoteService;
    private final CrmContractService contractService;

    public CrmController(CrmAccountService accountService, CrmAccount360Service account360Service,
                         CrmLeadService leadService, CrmOpportunityService opportunityService,
                         CrmQuoteService quoteService, CrmContractService contractService) {
        this.accountService = accountService;
        this.account360Service = account360Service;
        this.leadService = leadService;
        this.opportunityService = opportunityService;
        this.quoteService = quoteService;
        this.contractService = contractService;
    }

    // ---------------------------------------------------------------- 客户主数据与 360

    @GetMapping("/accounts")
    @RequirePermission({"crm:account:read"})
    public ApiResponse<AccountPage> accounts(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String level,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String industry,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(accountService.accounts(keyword, level, status, industry, page, size));
    }

    /**
     * 创建账号，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 账号
     */
    @PostMapping("/accounts")
    @RequirePermission({"crm:account:write"})
    public ApiResponse<Account> createAccount(@Valid @RequestBody AccountRequest request) {
        return ApiResponse.ok(accountService.create(request));
    }

    /**
     * 处理账号，入参依次为账号。
     *
     * @param accountId 账号
     *
     * @return 账号
     */
    @GetMapping("/accounts/{accountId}")
    @RequirePermission({"crm:account:read"})
    public ApiResponse<Account> account(@PathVariable String accountId) {
        return ApiResponse.ok(accountService.detail(accountId));
    }

    @PutMapping("/accounts/{accountId}")
    @RequirePermission({"crm:account:write"})
    public ApiResponse<Account> updateAccount(@PathVariable String accountId,
                                              @Valid @RequestBody AccountRequest request) {
        return ApiResponse.ok(accountService.update(accountId, request));
    }

    /**
     * 处理相关数据，入参依次为账号。
     *
     * @param accountId 账号
     *
     * @return 相关数据
     */
    @GetMapping("/accounts/{accountId}/360")
    @RequirePermission({"crm:account:read"})
    public ApiResponse<Account360> account360(@PathVariable String accountId) {
        return ApiResponse.ok(account360Service.view(accountId));
    }

    /**
     * 处理相关数据，入参依次为账号。
     *
     * @param accountId 账号
     *
     * @return 相关数据
     */
    @GetMapping("/accounts/{accountId}/contacts")
    @RequirePermission({"crm:account:read"})
    public ApiResponse<List<Contact>> contacts(@PathVariable String accountId) {
        return ApiResponse.ok(accountService.contacts(accountId));
    }

    @PostMapping("/accounts/{accountId}/contacts")
    @RequirePermission({"crm:account:write"})
    public ApiResponse<Contact> createContact(@PathVariable String accountId,
                                              @Valid @RequestBody ContactRequest request) {
        return ApiResponse.ok(accountService.createContact(accountId, request));
    }

    @PutMapping("/accounts/{accountId}/contacts/{contactId}")
    @RequirePermission({"crm:account:write"})
    public ApiResponse<Contact> updateContact(@PathVariable String accountId,
                                              @PathVariable String contactId,
                                              @Valid @RequestBody ContactRequest request) {
        return ApiResponse.ok(accountService.updateContact(accountId, contactId, request));
    }

    @GetMapping("/accounts/{accountId}/activities")
    @RequirePermission({"crm:account:read"})
    public ApiResponse<List<Activity>> activities(@PathVariable String accountId,
                                                  @RequestParam(required = false) String limit) {
        return ApiResponse.ok(accountService.activities(accountId, limit));
    }

    @PostMapping("/accounts/{accountId}/activities")
    @RequirePermission({"crm:account:write"})
    public ApiResponse<Activity> createActivity(@PathVariable String accountId,
                                                @Valid @RequestBody ActivityRequest request) {
        return ApiResponse.ok(accountService.createActivity(accountId, request));
    }

    // ---------------------------------------------------------------- 线索

    @GetMapping("/leads")
    @RequirePermission({"crm:lead:read"})
    public ApiResponse<LeadPage> leads(@RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String source,
                                       @RequestParam(required = false) String ownerId,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size) {
        return ApiResponse.ok(leadService.leads(keyword, status, source, ownerId, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/leads")
    @RequirePermission({"crm:lead:write"})
    public ApiResponse<Lead> createLead(@Valid @RequestBody LeadRequest request) {
        return ApiResponse.ok(leadService.create(request));
    }

    /**
     * 处理相关数据，入参依次为leadId 入参。
     *
     * @param leadId leadId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/leads/{leadId}")
    @RequirePermission({"crm:lead:read"})
    public ApiResponse<Lead> lead(@PathVariable String leadId) {
        return ApiResponse.ok(leadService.detail(leadId));
    }

    @PutMapping("/leads/{leadId}")
    @RequirePermission({"crm:lead:write"})
    public ApiResponse<Lead> updateLead(@PathVariable String leadId,
                                        @Valid @RequestBody LeadRequest request) {
        return ApiResponse.ok(leadService.update(leadId, request));
    }

    /**
     * 处理相关数据，入参依次为leadId 入参。
     *
     * @param leadId leadId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/leads/{leadId}/qualify")
    @RequirePermission({"crm:lead:write"})
    public ApiResponse<Lead> qualifyLead(@PathVariable String leadId) {
        return ApiResponse.ok(leadService.qualify(leadId));
    }

    @PostMapping("/leads/{leadId}/invalid")
    @RequirePermission({"crm:lead:write"})
    public ApiResponse<Lead> invalidateLead(@PathVariable String leadId,
                                            @Valid @RequestBody CrmActionRequest request) {
        return ApiResponse.ok(leadService.invalidate(leadId, request));
    }

    @PostMapping("/leads/{leadId}/convert")
    @RequirePermission({"crm:lead:write"})
    public ApiResponse<Conversion> convertLead(@PathVariable String leadId,
                                               @Valid @RequestBody(required = false) ConvertRequest request) {
        return ApiResponse.ok(leadService.convert(leadId, request));
    }

    // ---------------------------------------------------------------- 商机

    @GetMapping("/opportunities")
    @RequirePermission({"crm:opportunity:read"})
    public ApiResponse<OpportunityPage> opportunities(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) String accountId,
            @RequestParam(required = false) String ownerId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(opportunityService.opportunities(keyword, stage, accountId, ownerId,
                page, size));
    }

    /**
     * 处理相关数据，入参依次为ownerId 入参。
     *
     * @param ownerId ownerId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/opportunities/pipeline")
    @RequirePermission({"crm:opportunity:read"})
    public ApiResponse<Pipeline> pipeline(@RequestParam(required = false) String ownerId) {
        return ApiResponse.ok(opportunityService.pipeline(ownerId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/opportunities")
    @RequirePermission({"crm:opportunity:write"})
    public ApiResponse<Opportunity> createOpportunity(@Valid @RequestBody OpportunityRequest request) {
        return ApiResponse.ok(opportunityService.create(request));
    }

    /**
     * 处理相关数据，入参依次为opportunityId 入参。
     *
     * @param opportunityId opportunityId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/opportunities/{opportunityId}")
    @RequirePermission({"crm:opportunity:read"})
    public ApiResponse<Opportunity> opportunity(@PathVariable String opportunityId) {
        return ApiResponse.ok(opportunityService.detail(opportunityId));
    }

    @PutMapping("/opportunities/{opportunityId}")
    @RequirePermission({"crm:opportunity:write"})
    public ApiResponse<Opportunity> updateOpportunity(@PathVariable String opportunityId,
                                                       @Valid @RequestBody OpportunityRequest request) {
        return ApiResponse.ok(opportunityService.update(opportunityId, request));
    }

    @PostMapping("/opportunities/{opportunityId}/advance")
    @RequirePermission({"crm:opportunity:write"})
    public ApiResponse<Opportunity> advanceOpportunity(@PathVariable String opportunityId,
                                                        @Valid @RequestBody StageRequest request) {
        return ApiResponse.ok(opportunityService.advance(opportunityId, request));
    }

    @PostMapping("/opportunities/{opportunityId}/win")
    @RequirePermission({"crm:opportunity:write"})
    public ApiResponse<Opportunity> winOpportunity(@PathVariable String opportunityId,
                                                    @Valid @RequestBody WinRequest request) {
        return ApiResponse.ok(opportunityService.win(opportunityId, request));
    }

    @PostMapping("/opportunities/{opportunityId}/lose")
    @RequirePermission({"crm:opportunity:write"})
    public ApiResponse<Opportunity> loseOpportunity(@PathVariable String opportunityId,
                                                     @Valid @RequestBody LoseRequest request) {
        return ApiResponse.ok(opportunityService.lose(opportunityId, request));
    }

    // ---------------------------------------------------------------- 报价

    @GetMapping("/quotes")
    @RequirePermission({"crm:quote:read"})
    public ApiResponse<QuotePage> quotes(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String accountId,
                                         @RequestParam(required = false) String opportunityId,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        return ApiResponse.ok(quoteService.quotes(keyword, status, accountId, opportunityId,
                page, size));
    }

    /**
     * 创建报价，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 报价
     */
    @PostMapping("/quotes")
    @RequirePermission({"crm:quote:write"})
    public ApiResponse<Quote> createQuote(@Valid @RequestBody QuoteRequest request) {
        return ApiResponse.ok(quoteService.create(request));
    }

    /**
     * 处理报价，入参依次为报价。
     *
     * @param quoteId 报价
     *
     * @return 报价
     */
    @GetMapping("/quotes/{quoteId}")
    @RequirePermission({"crm:quote:read"})
    public ApiResponse<Quote> quote(@PathVariable String quoteId) {
        return ApiResponse.ok(quoteService.detail(quoteId));
    }

    /**
     * 处理报价，入参依次为报价。
     *
     * @param quoteId 报价
     *
     * @return 报价
     */
    @PostMapping("/quotes/{quoteId}/versions")
    @RequirePermission({"crm:quote:write"})
    public ApiResponse<Quote> newQuoteVersion(@PathVariable String quoteId) {
        return ApiResponse.ok(quoteService.newVersion(quoteId));
    }

    /**
     * 提交报价，入参依次为报价。
     *
     * @param quoteId 报价
     *
     * @return 报价
     */
    @PostMapping("/quotes/{quoteId}/submit")
    @RequirePermission({"crm:quote:write"})
    public ApiResponse<Quote> submitQuote(@PathVariable String quoteId) {
        return ApiResponse.ok(quoteService.submit(quoteId));
    }

    @PostMapping("/quotes/{quoteId}/approve")
    @RequirePermission({"crm:quote:approve"})
    public ApiResponse<Quote> approveQuote(@PathVariable String quoteId,
                                           @Valid @RequestBody(required = false) CrmActionRequest request) {
        return ApiResponse.ok(quoteService.approve(quoteId, request));
    }

    @PostMapping("/quotes/{quoteId}/reject")
    @RequirePermission({"crm:quote:approve"})
    public ApiResponse<Quote> rejectQuote(@PathVariable String quoteId,
                                          @Valid @RequestBody CrmActionRequest request) {
        return ApiResponse.ok(quoteService.reject(quoteId, request));
    }

    @PostMapping("/quotes/{quoteId}/convert")
    @RequirePermission({"crm:contract:write"})
    public ApiResponse<Contract> convertQuote(@PathVariable String quoteId,
                                              @Valid @RequestBody(required = false) ContractRequest request) {
        return ApiResponse.ok(contractService.createFromQuote(quoteId, request));
    }

    // ---------------------------------------------------------------- 销售合同

    @GetMapping("/contracts")
    @RequirePermission({"crm:contract:read"})
    public ApiResponse<ContractPage> contracts(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String accountId,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(contractService.contracts(keyword, status, accountId, page, size));
    }

    /**
     * 创建合同，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 合同
     */
    @PostMapping("/contracts")
    @RequirePermission({"crm:contract:write"})
    public ApiResponse<Contract> createContract(@Valid @RequestBody ContractRequest request) {
        return ApiResponse.ok(contractService.create(request));
    }

    /**
     * 处理合同，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 合同
     */
    @GetMapping("/contracts/{contractId}")
    @RequirePermission({"crm:contract:read"})
    public ApiResponse<Contract> contract(@PathVariable String contractId) {
        return ApiResponse.ok(contractService.detail(contractId));
    }

    @PutMapping("/contracts/{contractId}")
    @RequirePermission({"crm:contract:write"})
    public ApiResponse<Contract> updateContract(@PathVariable String contractId,
                                                @Valid @RequestBody ContractRequest request) {
        return ApiResponse.ok(contractService.update(contractId, request));
    }

    /**
     * 提交合同，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 合同
     */
    @PostMapping("/contracts/{contractId}/submit")
    @RequirePermission({"crm:contract:write"})
    public ApiResponse<Contract> submitContract(@PathVariable String contractId) {
        return ApiResponse.ok(contractService.submit(contractId));
    }

    @PostMapping("/contracts/{contractId}/sign")
    @RequirePermission({"crm:contract:write"})
    public ApiResponse<Contract> signContract(@PathVariable String contractId,
                                              @Valid @RequestBody(required = false) CrmActionRequest request) {
        return ApiResponse.ok(contractService.sign(contractId, request));
    }

    /**
     * 处理合同，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 合同
     */
    @PostMapping("/contracts/{contractId}/perform")
    @RequirePermission({"crm:contract:write"})
    public ApiResponse<Contract> performContract(@PathVariable String contractId) {
        return ApiResponse.ok(contractService.perform(contractId));
    }

    /**
     * 处理合同，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 合同
     */
    @PostMapping("/contracts/{contractId}/complete")
    @RequirePermission({"crm:contract:write"})
    public ApiResponse<Contract> completeContract(@PathVariable String contractId) {
        return ApiResponse.ok(contractService.complete(contractId));
    }

    @PostMapping("/contracts/{contractId}/terminate")
    @RequirePermission({"crm:contract:write"})
    public ApiResponse<Contract> terminateContract(@PathVariable String contractId,
                                                   @Valid @RequestBody CrmActionRequest request) {
        return ApiResponse.ok(contractService.terminate(contractId, request));
    }
}
