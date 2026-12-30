package com.fenglin.cloud.hcm.service;

import java.util.Map;

import com.fenglin.cloud.hcm.dao.HcmRepository;

/**
 * 组织人事数据范围：HR 管理员看全租户，HR 经理看本人所在部门子树，员工只看本人。
 * 先按组织树与直属上级收敛，后续可平滑扩展为角色-组织-岗位三维授权。
 */
public record HcmScope(Level level, String departmentPath, String selfEmployeeId,
                       String iamUserId, Map<String, String> departmentPaths) {

    /**
     * 人力资源枚举，限定字段取值集合。
     */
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

    /**
     * 员工自助范围：只能看自己的员工档案，但组织树需要展示本人所在部门的祖先链
     * （集团总部 → 研发中心 → 本人部门），否则员工端组织架构为空白。
     */
    public static HcmScope self(String selfEmployeeId, String iamUserId, String departmentPath,
                                Map<String, String> departmentPaths) {
        return new HcmScope(Level.SELF, departmentPath, selfEmployeeId, iamUserId,
                departmentPaths);
    }

    public boolean isAll() {
        return level == Level.ALL;
    }

    /**
     * 判断相关数据，入参依次为path 入参。
     *
     * @param path path 入参
     *
     * @return 相关数据
     */
    public boolean canAccessDepartment(String path) {
        if (level == Level.ALL) {
            return true;
        }
        if (level == Level.SUBTREE) {
            return path != null && departmentPath != null && path.startsWith(departmentPath);
        }
        // SELF：仅放行本人部门的祖先链（含本人部门），不展开兄弟部门
        return path != null && departmentPath != null && departmentPath.startsWith(path);
    }

    /**
     * 判断视图，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 视图
     */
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
