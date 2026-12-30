package com.fenglin.cloud.tenant.suite;

import java.util.List;
import java.util.Map;

/**
 * 套件安装过程中对下游域的调用边界（工作台应用物化、IAM 角色下发）。
 *
 * <p>实现为 HTTP 内部接口；未配置下游地址时返回 {@code executed=false} 并记录步骤产物，
 * 保证单服务本地（H2）也能完成安装编排与幂等验证。</p>
 */
public interface SuiteIntegrationGateway {

    record AppSpec(String appId, String name, String brand, String domain, String description,
                   String entryPath, String unitCode, boolean required, int sortOrder) {
    }

    record RoleSpec(String roleCode, String roleName, String roleType,
                    List<String> permissions, Map<String, Object> dataScope) {
    }

    record IntegrationResult(boolean executed, String summary, Map<String, Object> payload) {
        /**
         * 处理相关数据，入参依次为变更原因。
         *
         * @param reason 变更原因
         *
         * @return 相关数据
         */
        public static IntegrationResult skipped(String reason) {
            return new IntegrationResult(false, reason, Map.of("skipped", true, "reason", reason));
        }
    }

    IntegrationResult materializeApps(String tenantId, String suiteCode, String version,
                                      List<AppSpec> apps, String idempotencyKey);

    IntegrationResult disableApps(String tenantId, String suiteCode, List<String> appIds,
                                  String reason, String idempotencyKey);

    IntegrationResult applyRoles(String tenantId, String suiteCode, String version,
                                 List<RoleSpec> roles, String idempotencyKey);

    IntegrationResult disableRoles(String tenantId, String suiteCode, String idempotencyKey);
}
