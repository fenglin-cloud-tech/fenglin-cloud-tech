package com.fenglin.iam.web.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.util.List;

/**
 * B3 IAM 岗位、数据权限、字段权限与组织成员列表 DTO。
 */
public final class IamAccessDtos {

    private IamAccessDtos() {
    }

    public record PositionView(
            @JsonSerialize(using = ToStringSerializer.class) long id,
            String code,
            String name,
            String rank,
            @JsonSerialize(using = ToStringSerializer.class) Long orgId,
            String status,
            long memberCount) {
    }

    public record PositionRequest(String code, String name, String rank, Long orgId, String status) {
    }

    public record DataScopeView(
            @JsonSerialize(using = ToStringSerializer.class) long id,
            String subjectType,
            @JsonSerialize(using = ToStringSerializer.class) Long subjectId,
            String resourceType,
            String scopeType,
            String customDeptIds,
            String ruleExpr) {
    }

    public record DataScopeRequest(String subjectType, Long subjectId, String resourceType,
                                   String scopeType, String customDeptIds, String ruleExpr) {
    }

    public record FieldPermissionView(
            @JsonSerialize(using = ToStringSerializer.class) long id,
            String subjectType,
            @JsonSerialize(using = ToStringSerializer.class) Long subjectId,
            String resourceType,
            String fieldName,
            String access) {
    }

    public record FieldPermissionItem(String fieldName, String access) {
    }

    public record FieldPermissionRequest(String subjectType, Long subjectId, String resourceType,
                                         List<FieldPermissionItem> fields) {
    }

    public record OrgMemberView(
            @JsonSerialize(using = ToStringSerializer.class) long userId,
            String username,
            String employeeNo,
            String realName,
            String status,
            boolean primary,
            List<String> roles) {
    }
}
