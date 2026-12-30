package com.fenglin.cloud.oac.controller;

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
import com.fenglin.cloud.oac.dto.OacArchiveDtos.AccessLog;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveCategory;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveCategoryRequest;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveMetaOptions;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchivePage;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveRecordDetail;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveRequest;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.ArchiveVersion;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.Borrow;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.BorrowPage;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.BorrowRejectRequest;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.BorrowRequest;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.RetentionReminder;
import com.fenglin.cloud.oac.dto.OacArchiveDtos.RetentionRenewRequest;
import com.fenglin.cloud.oac.service.OacArchiveService;

/**
 * 丰麟云协同·档案管理对外接口，契约见 ecosystem/contracts/openapi/oac.yaml 的 archive 部分。
 * 权限点：oac:archive:read / oac:archive:write / oac:archive:borrow。
 */
@Tag(name = "协同办公 · OacArchive")
@RestController
@RequestMapping({"/api/v1/oac", "/api/oac"})
public class OacArchiveController {

    private final OacArchiveService archiveService;

    public OacArchiveController(OacArchiveService archiveService) {
        this.archiveService = archiveService;
    }

    // ---------------------------------------------------------------- 元数据

    @GetMapping("/archive-meta/options")
    @RequirePermission({"oac:archive:read"})
    public ApiResponse<ArchiveMetaOptions> metaOptions() {
        return ApiResponse.ok(archiveService.metaOptions());
    }

    // ---------------------------------------------------------------- 分类

    @GetMapping("/archive-categories")
    @RequirePermission({"oac:archive:read"})
    public ApiResponse<List<ArchiveCategory>> categories() {
        return ApiResponse.ok(archiveService.categories());
    }

    @PostMapping("/archive-categories")
    @RequirePermission({"oac:archive:write"})
    public ApiResponse<ArchiveCategory> createCategory(
            @Valid @RequestBody ArchiveCategoryRequest request) {
        return ApiResponse.ok(archiveService.createCategory(request));
    }

    // ---------------------------------------------------------------- 档案

    @GetMapping("/archives")
    @RequirePermission({"oac:archive:read"})
    public ApiResponse<ArchivePage> archives(@RequestParam(required = false) String categoryId,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String archiveLevel,
                                             @RequestParam(required = false) String securityLevel,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(archiveService.list(categoryId, status, archiveLevel, securityLevel,
                keyword, page, size));
    }

    @GetMapping("/archives/search")
    @RequirePermission({"oac:archive:read"})
    public ApiResponse<ArchivePage> searchArchives(@RequestParam(required = false) String q,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(archiveService.search(q, page, size));
    }

    @GetMapping("/archives/retention-reminders")
    @RequirePermission({"oac:archive:read"})
    public ApiResponse<List<RetentionReminder>> retentionReminders(
            @RequestParam(required = false, defaultValue = "90") int withinDays) {
        return ApiResponse.ok(archiveService.retentionReminders(withinDays));
    }

    /**
     * 归档相关数据，入参依次为recordId 入参。
     *
     * @param recordId recordId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/archives/{recordId}")
    @RequirePermission({"oac:archive:read"})
    public ApiResponse<ArchiveRecordDetail> archive(@PathVariable String recordId) {
        return ApiResponse.ok(archiveService.detail(recordId));
    }

    /**
     * 创建档案，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 档案
     */
    @PostMapping("/archives")
    @RequirePermission({"oac:archive:write"})
    public ApiResponse<ArchiveRecordDetail> createArchive(@Valid @RequestBody ArchiveRequest request) {
        return ApiResponse.ok(archiveService.create(request));
    }

    @PutMapping("/archives/{recordId}")
    @RequirePermission({"oac:archive:write"})
    public ApiResponse<ArchiveRecordDetail> updateArchive(@PathVariable String recordId,
                                                          @Valid @RequestBody ArchiveRequest request) {
        return ApiResponse.ok(archiveService.update(recordId, request));
    }

    /**
     * 归档相关数据，入参依次为recordId 入参。
     *
     * @param recordId recordId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/archives/{recordId}/archive")
    @RequirePermission({"oac:archive:write"})
    public ApiResponse<ArchiveRecordDetail> archiveRecord(@PathVariable String recordId) {
        return ApiResponse.ok(archiveService.archive(recordId));
    }

    @PostMapping("/archives/{recordId}/retention/renew")
    @RequirePermission({"oac:archive:write"})
    public ApiResponse<ArchiveRecordDetail> renewRetention(
            @PathVariable String recordId,
            @Valid @RequestBody(required = false) RetentionRenewRequest request) {
        return ApiResponse.ok(archiveService.renewRetention(recordId,
                request == null ? new RetentionRenewRequest(1, null) : request));
    }

    /**
     * 处理相关数据，入参依次为recordId 入参。
     *
     * @param recordId recordId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/archives/{recordId}/versions")
    @RequirePermission({"oac:archive:read"})
    public ApiResponse<List<ArchiveVersion>> versions(@PathVariable String recordId) {
        return ApiResponse.ok(archiveService.versions(recordId));
    }

    /**
     * 处理相关数据，入参依次为recordId 入参。
     *
     * @param recordId recordId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/archives/{recordId}/access-logs")
    @RequirePermission({"oac:archive:read"})
    public ApiResponse<List<AccessLog>> accessLogs(@PathVariable String recordId) {
        return ApiResponse.ok(archiveService.accessLogs(recordId));
    }

    // ---------------------------------------------------------------- 借阅

    @GetMapping("/archive-borrows")
    @RequirePermission({"oac:archive:read"})
    public ApiResponse<BorrowPage> borrows(@RequestParam(required = false) String status,
                                           @RequestParam(required = false) String recordId,
                                           @RequestParam(required = false) String borrowerId,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(archiveService.borrows(status, recordId, borrowerId, page, size));
    }

    /**
     * 处理请求体，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @PostMapping("/archive-borrows")
    @RequirePermission({"oac:archive:borrow"})
    public ApiResponse<Borrow> requestBorrow(@Valid @RequestBody BorrowRequest request) {
        return ApiResponse.ok(archiveService.requestBorrow(request));
    }

    /**
     * 审批通过相关数据，入参依次为borrowId 入参。
     *
     * @param borrowId borrowId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/archive-borrows/{borrowId}/approve")
    @RequirePermission({"oac:archive:borrow"})
    public ApiResponse<Borrow> approveBorrow(@PathVariable String borrowId) {
        return ApiResponse.ok(archiveService.approveBorrow(borrowId));
    }

    @PostMapping("/archive-borrows/{borrowId}/reject")
    @RequirePermission({"oac:archive:borrow"})
    public ApiResponse<Borrow> rejectBorrow(@PathVariable String borrowId,
                                            @Valid @RequestBody(required = false)
                                            BorrowRejectRequest request) {
        return ApiResponse.ok(archiveService.rejectBorrow(borrowId, request));
    }

    /**
     * 处理相关数据，入参依次为borrowId 入参。
     *
     * @param borrowId borrowId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/archive-borrows/{borrowId}/return")
    @RequirePermission({"oac:archive:borrow"})
    public ApiResponse<Borrow> returnBorrow(@PathVariable String borrowId) {
        return ApiResponse.ok(archiveService.returnBorrow(borrowId));
    }
}
