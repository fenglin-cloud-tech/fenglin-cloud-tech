package com.fenglin.cloud.tenant.isolation;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.TenantRow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 容量与连接预算保护：L1 单实例 100 租户上限、L2 实例档位容量。
 */
class IsolationCapacityServiceTest {

    private final IsolationRepository repository = mock(IsolationRepository.class);
    private final IsolationProperties properties = new IsolationProperties();
    private final IsolationCapacityService service =
            new IsolationCapacityService(repository, properties);
    private final TenantRow tenant = new TenantRow("tnt_cap", "cap", "容量测试", 0, "ACTIVE", "PRO");

    @Test
    void l1RejectsWhenClusterIsFull() {
        properties.setL1MaxTenantsPerCluster(100);
        when(repository.countRoutesByLevelAndCluster(anyInt(), anyString())).thenReturn(100);

        assertThatThrownBy(() -> service.planTarget(tenant, 1, "cn-east-1"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("FL170103");
    }

    @Test
    void l1PlacementUsesSchemaNamingAndConnectionBudget() {
        when(repository.countRoutesByLevelAndCluster(anyInt(), anyString())).thenReturn(0);

        var placement = service.planTarget(tenant, 1, "cn-east-1");

        assertThat(placement.schemaName()).isEqualTo("t_cap");
        assertThat(placement.maxPoolSize()).isEqualTo(10);
        assertThat(placement.level()).isEqualTo(1);
    }

    @Test
    void longTenantCodeFallsBackToStableHash() {
        TenantRow longTenant = new TenantRow("tnt_very_long_identifier_0001",
                "very_long_tenant_code_over_24_chars", "长编码", 0, "ACTIVE", "PRO");
        when(repository.countRoutesByLevelAndCluster(anyInt(), anyString())).thenReturn(0);

        var placement = service.planTarget(longTenant, 1, "cn-east-1");

        assertThat(placement.schemaName()).startsWith("t_").hasSize(14);
        assertThat(placement.schemaName())
                .isEqualTo(SchemaNaming.schemaFor(longTenant.tenantCode(), longTenant.tenantId()));
    }

    @Test
    void routeBudgetCannotExceedTenantConcurrencyLimit() {
        IsolationRepository.RouteRow route = new IsolationRepository.RouteRow("r1", "t1", 1,
                "pg-cluster-a", "fl_tenant", "t_x", 0, "", 11, "ACTIVE", "", "cn-east-1", 1,
                Instant.now());

        assertThatThrownBy(() -> service.assertConnectionBudget(route))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("FL170103");
    }
}
