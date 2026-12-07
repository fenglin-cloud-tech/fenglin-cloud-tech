package com.fenglin.iam.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.RequestContext;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.iam.mapper.IamAccessMapper;
import com.fenglin.iam.mapper.OrgMapper;
import com.fenglin.iam.mapper.RoleMapper;
import com.fenglin.iam.web.dto.IamAccessDtos.DataScopeRequest;
import com.fenglin.iam.web.dto.IamAccessDtos.DataScopeView;
import com.fenglin.iam.web.dto.IamAccessDtos.FieldPermissionItem;
import com.fenglin.iam.web.dto.IamAccessDtos.FieldPermissionRequest;
import com.fenglin.iam.web.dto.IamAccessDtos.FieldPermissionView;
import com.fenglin.iam.web.dto.IamAccessDtos.OrgMemberView;
import com.fenglin.iam.web.dto.IamAccessDtos.PositionRequest;
import com.fenglin.iam.web.dto.IamAccessDtos.PositionView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * B3 IAM 扩展：岗位 CRUD、数据权限、字段权限与组织成员列表。
 * 全部基于 V1_0_27 已有表，无新增 DDL。
 */
@Service
public class IamAccessService {

    private static final Set<String> POSITION_STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final Set<String> SUBJECT_TYPES = Set.of("ROLE", "USER");
    private static final Set<String> SCOPE_TYPES = Set.of("ALL", "DEPT_AND_CHILD", "DEPT", "SELF", "CUSTOM");
    private static final Set<String> FIELD_ACCESSES = Set.of("HIDDEN", "READONLY", "READ", "WRITE");

    private final IamAccessMapper accessMapper;
    private final OrgMapper orgMapper;
    private final RoleMapper roleMapper;
    private final AuditSink auditSink;

    public IamAccessService(IamAccessMapper accessMapper, OrgMapper orgMapper, RoleMapper roleMapper,
                            AuditSink auditSink) {
        this.accessMapper = accessMapper;
        this.orgMapper = orgMapper;
        this.roleMapper = roleMapper;
        this.auditSink = auditSink;
    }

    // ------------------------------------------------------------ 岗位

    @Transactional(readOnly = true)
    public List<PositionView> listPositions(String keyword, String status, int limit, int offset) {
        long tenantId = TenantContext.requireTenantId();
        return accessMapper.listPositions(tenantId, normalize(keyword), normalize(status), limit, offset)
                .stream().map(this::toPositionView).toList();
    }

    @Transactional(readOnly = true)
    public long countPositions(String keyword, String status) {
        return accessMapper.countPositions(TenantContext.requireTenantId(), normalize(keyword),
                normalize(status));
    }

    @Transactional
    public PositionView createPosition(PositionRequest request) {
        long tenantId = TenantContext.requireTenantId();
        String code = normalize(request == null ? null : request.code());
        String name = normalize(request == null ? null : request.name());
        if (code == null || name == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "岗位编码与名称不能为空");
        }
        if (accessMapper.countPositionCode(tenantId, code) > 0) {
            throw new BizException(CommonErrorCode.CONFLICT, "岗位编码已存在: " + code);
        }
        if (request.orgId() != null && orgMapper.findById(tenantId, request.orgId()) == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "组织不存在: " + request.orgId());
        }
        long id = IdWorker.getId();
        accessMapper.insertPosition(id, tenantId, code, name, normalize(request.rank()), request.orgId(),
                operatorId());
        audit("IAM_POSITION_CREATED", "POSITION", String.valueOf(id));
        return toPositionView(accessMapper.findPosition(tenantId, id));
    }

    @Transactional
    public PositionView updatePosition(long id, PositionRequest request) {
        long tenantId = TenantContext.requireTenantId();
        if (accessMapper.findPosition(tenantId, id) == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "岗位不存在: " + id);
        }
        String status = normalize(request == null ? null : request.status());
        if (status != null) {
            status = status.toUpperCase(Locale.ROOT);
            if (!POSITION_STATUSES.contains(status)) {
                throw new BizException(CommonErrorCode.BAD_REQUEST, "status 仅支持 ACTIVE/DISABLED");
            }
        }
        boolean orgIdSet = request != null && request.orgId() != null;
        if (orgIdSet && orgMapper.findById(tenantId, request.orgId()) == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "组织不存在: " + request.orgId());
        }
        accessMapper.updatePosition(tenantId, id, normalize(request == null ? null : request.name()),
                normalize(request == null ? null : request.rank()), orgIdSet,
                request == null ? null : request.orgId(), status, operatorId());
        audit("IAM_POSITION_UPDATED", "POSITION", String.valueOf(id));
        return toPositionView(accessMapper.findPosition(tenantId, id));
    }

    @Transactional
    public void deletePosition(long id) {
        long tenantId = TenantContext.requireTenantId();
        if (accessMapper.findPosition(tenantId, id) == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "岗位不存在: " + id);
        }
        if (accessMapper.countPositionMembers(tenantId, id) > 0) {
            throw new BizException(CommonErrorCode.CONFLICT, "岗位下仍有用户，不能删除");
        }
        accessMapper.softDeletePosition(tenantId, id, operatorId());
        audit("IAM_POSITION_DELETED", "POSITION", String.valueOf(id));
    }

    // ------------------------------------------------------------ 数据权限

    @Transactional(readOnly = true)
    public List<DataScopeView> listDataScopes(String subjectType, Long subjectId, String resourceType,
                                              int limit) {
        long tenantId = TenantContext.requireTenantId();
        return accessMapper.listDataScopes(tenantId, upper(subjectType), subjectId, normalize(resourceType),
                limit).stream().map(this::toDataScopeView).toList();
    }

    @Transactional
    public DataScopeView upsertDataScope(DataScopeRequest request) {
        long tenantId = TenantContext.requireTenantId();
        if (request == null || request.subjectId() == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "subject_id 不能为空");
        }
        String subjectType = requireSubjectType(request.subjectType());
        String resourceType = normalize(request.resourceType());
        String scopeType = upper(request.scopeType());
        if (resourceType == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "resource_type 不能为空");
        }
        if (scopeType == null || !SCOPE_TYPES.contains(scopeType)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST,
                    "scope_type 仅支持 " + String.join("/", SCOPE_TYPES));
        }
        String customDeptIds = normalize(request.customDeptIds());
        if ("CUSTOM".equals(scopeType) && customDeptIds == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "CUSTOM 范围必须提供 custom_dept_ids");
        }
        accessMapper.upsertDataScope(IdWorker.getId(), tenantId, subjectType, request.subjectId(),
                resourceType, scopeType, customDeptIds, normalize(request.ruleExpr()), operatorId());
        audit("IAM_DATA_SCOPE_UPSERTED", "DATA_SCOPE",
                subjectType + ":" + request.subjectId() + ":" + resourceType);
        return accessMapper.listDataScopes(tenantId, subjectType, request.subjectId(), resourceType, 1)
                .stream().map(this::toDataScopeView).findFirst().orElseThrow();
    }

    @Transactional
    public void deleteDataScope(long id) {
        long tenantId = TenantContext.requireTenantId();
        if (accessMapper.findDataScope(tenantId, id) == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "数据权限不存在: " + id);
        }
        accessMapper.softDeleteDataScope(tenantId, id, operatorId());
        audit("IAM_DATA_SCOPE_DELETED", "DATA_SCOPE", String.valueOf(id));
    }

    // ------------------------------------------------------------ 字段权限

    @Transactional(readOnly = true)
    public List<FieldPermissionView> listFieldPermissions(String subjectType, Long subjectId,
                                                          String resourceType, int limit) {
        long tenantId = TenantContext.requireTenantId();
        return accessMapper.listFieldPermissions(tenantId, upper(subjectType), subjectId,
                normalize(resourceType), limit).stream().map(this::toFieldPermissionView).toList();
    }

    /**
     * 按 subject + resource 全量替换字段权限；fields 为空表示清空。
     */
    @Transactional
    public List<FieldPermissionView> replaceFieldPermissions(FieldPermissionRequest request) {
        long tenantId = TenantContext.requireTenantId();
        if (request == null || request.subjectId() == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "subject_id 不能为空");
        }
        String subjectType = requireSubjectType(request.subjectType());
        String resourceType = normalize(request.resourceType());
        if (resourceType == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "resource_type 不能为空");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        for (FieldPermissionItem item : request.fields() == null ? List.<FieldPermissionItem>of() : request.fields()) {
            String fieldName = normalize(item == null ? null : item.fieldName());
            String access = upper(item == null ? null : item.access());
            if (fieldName == null) {
                throw new BizException(CommonErrorCode.BAD_REQUEST, "field_name 不能为空");
            }
            if (access == null || !FIELD_ACCESSES.contains(access)) {
                throw new BizException(CommonErrorCode.BAD_REQUEST,
                        "access 仅支持 " + String.join("/", FIELD_ACCESSES));
            }
            fields.put(fieldName, access);
        }
        accessMapper.clearFieldPermissions(tenantId, subjectType, request.subjectId(), resourceType,
                operatorId());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            accessMapper.upsertFieldPermission(IdWorker.getId(), tenantId, subjectType, request.subjectId(),
                    resourceType, entry.getKey(), entry.getValue(), operatorId());
        }
        rows.addAll(accessMapper.listFieldPermissions(tenantId, subjectType, request.subjectId(),
                resourceType, 500));
        audit("IAM_FIELD_PERMISSION_REPLACED", "FIELD_PERMISSION",
                subjectType + ":" + request.subjectId() + ":" + resourceType);
        return rows.stream().map(this::toFieldPermissionView).toList();
    }

    @Transactional
    public void deleteFieldPermission(long id) {
        long tenantId = TenantContext.requireTenantId();
        if (accessMapper.findFieldPermission(tenantId, id) == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "字段权限不存在: " + id);
        }
        accessMapper.softDeleteFieldPermission(tenantId, id, operatorId());
        audit("IAM_FIELD_PERMISSION_DELETED", "FIELD_PERMISSION", String.valueOf(id));
    }

    // ------------------------------------------------------------ 组织成员

    @Transactional(readOnly = true)
    public List<OrgMemberView> listOrgMembers(long orgId, String keyword, int limit, int offset) {
        long tenantId = TenantContext.requireTenantId();
        if (orgMapper.findById(tenantId, orgId) == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "组织不存在: " + orgId);
        }
        List<Map<String, Object>> rows = accessMapper.listOrgMembers(tenantId, orgId, normalize(keyword),
                limit, offset);
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> userIds = rows.stream().map(row -> ((Number) row.get("id")).longValue()).toList();
        Map<Long, List<String>> roles = new HashMap<>();
        for (Map<String, Object> row : roleMapper.listRoleCodesByUsers(tenantId, userIds)) {
            long userId = ((Number) row.get("user_id")).longValue();
            roles.computeIfAbsent(userId, key -> new ArrayList<>()).add((String) row.get("code"));
        }
        return rows.stream().map(row -> {
            long userId = ((Number) row.get("id")).longValue();
            return new OrgMemberView(userId, str(row.get("username")), str(row.get("employee_no")),
                    str(row.get("real_name")), str(row.get("status")),
                    ((Number) row.get("is_primary")).intValue() == 1,
                    List.copyOf(roles.getOrDefault(userId, List.of())));
        }).toList();
    }

    @Transactional(readOnly = true)
    public long countOrgMembers(long orgId, String keyword) {
        long tenantId = TenantContext.requireTenantId();
        if (orgMapper.findById(tenantId, orgId) == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "组织不存在: " + orgId);
        }
        return accessMapper.countOrgMembers(tenantId, orgId, normalize(keyword));
    }

    // ------------------------------------------------------------ helpers

    private PositionView toPositionView(Map<String, Object> row) {
        return new PositionView(lng(row.get("id")), str(row.get("code")), str(row.get("name")),
                str(row.get("rank")), row.get("org_id") == null ? null : lng(row.get("org_id")),
                str(row.get("status")),
                row.get("member_count") == null ? 0L : ((Number) row.get("member_count")).longValue());
    }

    private DataScopeView toDataScopeView(Map<String, Object> row) {
        return new DataScopeView(lng(row.get("id")), str(row.get("subject_type")), lng(row.get("subject_id")),
                str(row.get("resource_type")), str(row.get("scope_type")), str(row.get("custom_dept_ids")),
                str(row.get("rule_expr")));
    }

    private FieldPermissionView toFieldPermissionView(Map<String, Object> row) {
        return new FieldPermissionView(lng(row.get("id")), str(row.get("subject_type")),
                lng(row.get("subject_id")), str(row.get("resource_type")), str(row.get("field_name")),
                str(row.get("access")));
    }

    private String requireSubjectType(String value) {
        String subjectType = upper(value);
        if (subjectType == null || !SUBJECT_TYPES.contains(subjectType)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "subject_type 仅支持 ROLE/USER");
        }
        return subjectType;
    }

    private static long lng(Object value) {
        return ((Number) value).longValue();
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String upper(String value) {
        String normalized = normalize(value);
        return normalized == null ? null : normalized.toUpperCase(Locale.ROOT);
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Long operatorId() {
        TenantContext.Snapshot snapshot = TenantContext.get();
        return snapshot == null ? null : snapshot.userId();
    }

    private void audit(String eventType, String resourceType, String resourceId) {
        TenantContext.Snapshot snapshot = TenantContext.get();
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(), eventType, "iam", eventType, "HIGH",
                snapshot == null ? null : snapshot.tenantId(),
                snapshot == null ? null : snapshot.userId(),
                snapshot == null ? null : snapshot.clientType(),
                RequestContext.requestId(), resourceType, resourceId, Instant.now(),
                null));
    }
}
