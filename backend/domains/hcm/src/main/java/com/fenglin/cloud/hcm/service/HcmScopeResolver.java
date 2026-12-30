package com.fenglin.cloud.hcm.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.hcm.dao.HcmRepository;

/**
 * 由登录态角色解析数据范围：平台/租户管理员与 HR 管理员为全部；
 * HR 经理为本人所在部门子树；其余员工为本人。
 */
@Component
public class HcmScopeResolver {

    private static final Set<String> FULL_SCOPE_ROLES =
            Set.of("PLATFORM_ADMIN", "TENANT_ADMIN", "HR_ADMIN");

    private final HcmRepository repository;

    public HcmScopeResolver(HcmRepository repository) {
        this.repository = repository;
    }

    /**
     * 解析相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public HcmScope resolve(String tenantId) {
        Map<String, String> paths = departmentPaths(tenantId);
        Set<String> roles = TenantContext.roles();
        if (roles.stream().anyMatch(FULL_SCOPE_ROLES::contains)) {
            return HcmScope.all();
        }
        HcmRepository.EmployeeRow self = repository
                .findEmployeeByIamUser(tenantId, TenantContext.userId()).orElse(null);
        if (self == null) {
            return HcmScope.self(null, TenantContext.userId(), null, paths);
        }
        if (roles.contains("HR_MANAGER") && self.departmentId() != null) {
            String path = paths.get(self.departmentId());
            if (path != null) {
                return HcmScope.subtree(path, self.id(), self.iamUserId(), paths);
            }
        }
        return HcmScope.self(self.id(), self.iamUserId(),
                self.departmentId() == null ? null : paths.get(self.departmentId()), paths);
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Map<String, String> departmentPaths(String tenantId) {
        Map<String, String> paths = new LinkedHashMap<>();
        repository.findDepartments(tenantId).forEach(department ->
                paths.put(department.id(), department.path()));
        return paths;
    }
}
