package com.fenglin.cloud.hcm;

import java.util.Map;

/**
 * 组织人事数据范围：HR 管理员看全租户，HR 经理看本人所在部门子树，员工只看本人。
 * 先按组织树与直属上级收敛，后续可平滑扩展为角色-组织-岗位三维授权。
 */
public record HcmScope(Level level, String departmentPath, String selfEmployeeId,
                       String iamUserId, Map<String, String> departmentPaths) {

    public enum Level {
        ALL, SUBTREE, SELF
    }

    public HcmScope {
        departmentPaths = departmentPaths == null ? Map.of() : Map.copyOf(departmentPaths);
    }

    public static HcmScope all() {
        return new HcmScope(Level.ALL, null, null, null, Map.of());
    }

    public static HcmScope subtree(String departmentPath, String selfEmployeeId, String iamUserId,
                                   Map<String, String> departmentPaths) {
        return new HcmScope(Level.SUBTREE, departmentPath, selfEmployeeId, iamUserId,
                departmentPaths);
    }

    public static HcmScope self(String selfEmployeeId, String iamUserId,
                                Map<String, String> departmentPaths) {
        return new HcmScope(Level.SELF, null, selfEmployeeId, iamUserId, departmentPaths);
    }

    public boolean isAll() {
        return level == Level.ALL;
    }

    public boolean canAccessDepartment(String path) {
        if (level == Level.ALL) {
            return true;
        }
        if (level == Level.SUBTREE) {
            return path != null && departmentPath != null && path.startsWith(departmentPath);
        }
        return false;
    }

    public boolean canView(HcmRepository.EmployeeRow row) {
        if (level == Level.ALL) {
            return true;
        }
        if (level == Level.SELF) {
            return iamUserId != null && iamUserId.equals(row.iamUserId());
        }
        return canAccessDepartment(departmentPaths.get(row.departmentId()));
    }
}
