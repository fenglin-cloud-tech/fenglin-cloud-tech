package com.fenglin.gateway.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlatformAccessPolicyTest {

    @Test
    void governanceAndBusinessReadPathsAreAllowed() {
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/hub/v1/admin/users")).isTrue();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/crm/v1/customers")).isTrue();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/collab/v1/docs")).isTrue();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/talent/v1/employees")).isTrue();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/finance/v1/ledgers")).isTrue();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/rnd/v1/boards")).isTrue();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/service/v1/tickets")).isTrue();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/legal/v1/contracts")).isTrue();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/intelligence/v1/bi/dashboards")).isTrue();
    }

    @Test
    void pathsOutsideWhitelistAreRejected() {
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/file/v1/files/1")).isFalse();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/mdm/v1/customers")).isFalse();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath("/api/crm/v1/internal/quotations/1/approval"))
                .isFalse();
        assertThat(PlatformAccessPolicy.isCrossTenantReadablePath(null)).isFalse();
    }

    @Test
    void onlySafeMethodsAreAllowed() {
        assertThat(PlatformAccessPolicy.isSafeMethod("GET")).isTrue();
        assertThat(PlatformAccessPolicy.isSafeMethod("head")).isTrue();
        assertThat(PlatformAccessPolicy.isSafeMethod("OPTIONS")).isTrue();
        assertThat(PlatformAccessPolicy.isSafeMethod("POST")).isFalse();
        assertThat(PlatformAccessPolicy.isSafeMethod("PUT")).isFalse();
        assertThat(PlatformAccessPolicy.isSafeMethod("PATCH")).isFalse();
        assertThat(PlatformAccessPolicy.isSafeMethod("DELETE")).isFalse();
    }

    @Test
    void domainIsResolvedForAudit() {
        assertThat(PlatformAccessPolicy.domainOf("/api/crm/v1/customers")).isEqualTo("crm");
        assertThat(PlatformAccessPolicy.domainOf("/api/service/v1/tickets")).isEqualTo("service");
        assertThat(PlatformAccessPolicy.domainOf("/api/hub/v1/admin/users")).isNull();
    }
}
