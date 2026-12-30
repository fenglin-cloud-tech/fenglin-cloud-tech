package com.fenglin.cloud.hcm.service;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.hcm.dao.HcmRepository;

/**
 * 培训与学习数据范围：HR 管理员/租户管理员看全租户，HR 经理看本部门子树，员工仅本人。
 * 课程、讲师与班次目录允许员工浏览；计划、排课与审批必须是非自助范围。
 */
@Component
public class TrainingAccess {

    private final HcmScopeResolver scopeResolver;
    private final HcmRepository hcmRepository;

    public TrainingAccess(HcmScopeResolver scopeResolver, HcmRepository hcmRepository) {
        this.scopeResolver = scopeResolver;
        this.hcmRepository = hcmRepository;
    }

    /**
     * 处理目录，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 目录
     */
    public HcmScope catalogScope(String tenantId) {
        return scopeResolver.resolve(tenantId);
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public HcmScope manageScope(String tenantId) {
        HcmScope scope = scopeResolver.resolve(tenantId);
        if (scope.level() == HcmScope.Level.SELF) {
            throw ApiException.forbidden("员工自助无权管理培训计划、班次与审批");
        }
        return scope;
    }

    public HcmRepository.EmployeeRow requireVisibleEmployee(String tenantId, HcmScope scope,
                                                            String employeeId) {
        HcmRepository.EmployeeRow employee = hcmRepository.findEmployee(tenantId, employeeId)
                .orElseThrow(() -> ApiException.badRequest("员工不存在：" + employeeId));
        if (!scope.canView(employee)) {
            throw ApiException.forbidden("无权操作该员工的培训数据");
        }
        return employee;
    }

    /**
     * 员工自助只能操作本人；管理员可指定可见员工，未指定时默认本人。
     */
    public String effectiveEmployeeId(String tenantId, HcmScope scope, String requestedEmployeeId) {
        String trimmed = HcmSupport.trimToNull(requestedEmployeeId);
        if (scope.level() == HcmScope.Level.SELF) {
            if (scope.selfEmployeeId() == null) {
                throw ApiException.forbidden("当前账号未绑定员工档案，无法使用培训自助功能");
            }
            if (trimmed != null && !trimmed.equals(scope.selfEmployeeId())) {
                throw ApiException.forbidden("员工自助仅能查看本人培训数据");
            }
            return scope.selfEmployeeId();
        }
        if (trimmed == null) {
            return null;
        }
        requireVisibleEmployee(tenantId, scope, trimmed);
        return trimmed;
    }
}
