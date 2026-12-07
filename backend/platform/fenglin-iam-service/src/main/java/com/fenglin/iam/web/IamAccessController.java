package com.fenglin.iam.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.iam.service.IamAccessService;
import com.fenglin.iam.web.dto.IamAccessDtos.DataScopeRequest;
import com.fenglin.iam.web.dto.IamAccessDtos.DataScopeView;
import com.fenglin.iam.web.dto.IamAccessDtos.FieldPermissionRequest;
import com.fenglin.iam.web.dto.IamAccessDtos.FieldPermissionView;
import com.fenglin.iam.web.dto.IamAccessDtos.OrgMemberView;
import com.fenglin.iam.web.dto.IamAccessDtos.PositionRequest;
import com.fenglin.iam.web.dto.IamAccessDtos.PositionView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * B3 IAM 岗位、数据权限、字段权限与组织成员列表 REST。
 * 岗位归入组织管理权限，数据/字段权限归入角色管理权限，复用既有权限码，不新增权限种子。
 */
@RestController
public class IamAccessController {

    private static final String ORG_MANAGE = "tenant:iam:org:manage";
    private static final String ROLE_MANAGE = "tenant:iam:role:manage";

    private final IamAccessService accessService;

    public IamAccessController(IamAccessService accessService) {
        this.accessService = accessService;
    }

    // ------------------------------------------------------------ 岗位

    @GetMapping("/api/hub/v1/admin/positions")
    public ApiResponse<PageResult<PositionView>> listPositions(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        PermissionGuard.require(permissions, ORG_MANAGE);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int safePage = Math.max(page, 1);
        List<PositionView> records = accessService.listPositions(keyword, status, safeSize,
                (safePage - 1) * safeSize);
        return ApiResponse.success(PageResult.of(records, accessService.countPositions(keyword, status),
                safePage, safeSize));
    }

    @PostMapping("/api/hub/v1/admin/positions")
    public ApiResponse<PositionView> createPosition(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody PositionRequest request) {
        PermissionGuard.require(permissions, ORG_MANAGE);
        return ApiResponse.success(accessService.createPosition(request));
    }

    @PutMapping("/api/hub/v1/admin/positions/{id}")
    public ApiResponse<PositionView> updatePosition(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id,
            @RequestBody PositionRequest request) {
        PermissionGuard.require(permissions, ORG_MANAGE);
        return ApiResponse.success(accessService.updatePosition(id, request));
    }

    @DeleteMapping("/api/hub/v1/admin/positions/{id}")
    public ApiResponse<Void> deletePosition(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id) {
        PermissionGuard.require(permissions, ORG_MANAGE);
        accessService.deletePosition(id);
        return ApiResponse.success();
    }

    // ------------------------------------------------------------ 数据权限

    @GetMapping("/api/hub/v1/admin/data-scopes")
    public ApiResponse<List<DataScopeView>> listDataScopes(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) String subjectType,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) String resourceType) {
        PermissionGuard.require(permissions, ROLE_MANAGE);
        return ApiResponse.success(accessService.listDataScopes(subjectType, subjectId, resourceType, 500));
    }

    @PutMapping("/api/hub/v1/admin/data-scopes")
    public ApiResponse<DataScopeView> upsertDataScope(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody DataScopeRequest request) {
        PermissionGuard.require(permissions, ROLE_MANAGE);
        return ApiResponse.success(accessService.upsertDataScope(request));
    }

    @DeleteMapping("/api/hub/v1/admin/data-scopes/{id}")
    public ApiResponse<Void> deleteDataScope(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id) {
        PermissionGuard.require(permissions, ROLE_MANAGE);
        accessService.deleteDataScope(id);
        return ApiResponse.success();
    }

    // ------------------------------------------------------------ 字段权限

    @GetMapping("/api/hub/v1/admin/field-permissions")
    public ApiResponse<List<FieldPermissionView>> listFieldPermissions(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) String subjectType,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) String resourceType) {
        PermissionGuard.require(permissions, ROLE_MANAGE);
        return ApiResponse.success(accessService.listFieldPermissions(subjectType, subjectId, resourceType, 500));
    }

    @PutMapping("/api/hub/v1/admin/field-permissions")
    public ApiResponse<List<FieldPermissionView>> replaceFieldPermissions(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody FieldPermissionRequest request) {
        PermissionGuard.require(permissions, ROLE_MANAGE);
        return ApiResponse.success(accessService.replaceFieldPermissions(request));
    }

    @DeleteMapping("/api/hub/v1/admin/field-permissions/{id}")
    public ApiResponse<Void> deleteFieldPermission(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id) {
        PermissionGuard.require(permissions, ROLE_MANAGE);
        accessService.deleteFieldPermission(id);
        return ApiResponse.success();
    }

    // ------------------------------------------------------------ 组织成员

    @GetMapping("/api/hub/v1/admin/orgs/{id}/members")
    public ApiResponse<PageResult<OrgMemberView>> listOrgMembers(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        PermissionGuard.require(permissions, ORG_MANAGE);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int safePage = Math.max(page, 1);
        List<OrgMemberView> records = accessService.listOrgMembers(id, keyword, safeSize,
                (safePage - 1) * safeSize);
        return ApiResponse.success(PageResult.of(records, accessService.countOrgMembers(id, keyword),
                safePage, safeSize));
    }
}
