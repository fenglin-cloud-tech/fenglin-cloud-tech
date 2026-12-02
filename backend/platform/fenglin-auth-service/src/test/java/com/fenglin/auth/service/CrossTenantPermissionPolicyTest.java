package com.fenglin.auth.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CrossTenantPermissionPolicyTest {

    @Test
    void governanceKeepsReadOnlySurface() {
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("hub:iam:user:read")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("hub:audit:read")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("tenant:iam:org:manage")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("platform:tenant:manage")).isFalse();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("hub:iam:user:create")).isFalse();
    }

    @Test
    void businessDomainsKeepReadEndpointsCovered() {
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("crm:customer:view")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("biz:collab:doc:read")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("talent:admin:employee:list")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("biz:finance:ledger:view")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("biz:devops:board:view")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("service:ticket:view")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("legal:contract:view")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("ai:bi:view")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("biz:talent:employee:view")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("biz:report:view")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("admin:legal:report:contract")).isTrue();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("tenant:legal:dlp:policy:view")).isTrue();
        // GET 接口以 manage/design 命名的读端点也必须覆盖，避免列表可读、详情 403
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("service:lowcode:app:create")).isTrue();
    }

    @Test
    void sensitivePiiAndPayrollAmountAreNotGranted() {
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("talent:employee:pii:view")).isFalse();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("talent:payroll:amount:view")).isFalse();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("legal:party:pii:view")).isFalse();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("service:ticket:pii:view")).isFalse();
    }

    @Test
    void nonBusinessPermissionsAreRejected() {
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("platform:openapi:app:review")).isFalse();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable("misc:unknown:view")).isFalse();
        assertThat(CrossTenantPermissionPolicy.isCrossTenantReadable(null)).isFalse();
    }
}
