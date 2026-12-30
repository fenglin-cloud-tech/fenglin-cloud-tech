package com.fenglin.cloud.iam;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.iam.service.TenantEntitlementClient;
import com.fenglin.cloud.iam.service.TenantSubscriptionGuard;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 席位硬校验与订阅状态登录拦截（IAM 拦截点 1/2）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iam_seat_quota;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.mfa.enabled=false"
})
@AutoConfigureMockMvc
class SeatQuotaEnforcementTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private AuditClient auditClient;

    @MockBean
    private TenantEntitlementClient entitlementClient;

    @Test
    void provisionRejectedWhenSeatsExhausted() throws Exception {
        int active = currentSeats("tnt_demo");
        when(entitlementClient.snapshot("tnt_demo")).thenReturn(Optional.of(snapshot(
                "tnt_demo", "ACTIVE", "ACTIVE", active)));

        mockMvc.perform(post("/api/internal/iam/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "fl-biz-hcm")
                        .header("X-FL-Tenant", "tnt_demo")
                        .content(account("seat_over", "emp_seat_over")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120601"));

        when(entitlementClient.snapshot("tnt_demo")).thenReturn(Optional.of(snapshot(
                "tnt_demo", "ACTIVE", "ACTIVE", active + 1)));
        mockMvc.perform(post("/api/internal/iam/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "fl-biz-hcm")
                        .header("X-FL-Tenant", "tnt_demo")
                        .content(account("seat_ok", "emp_seat_ok")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(get("/api/internal/iam/tenants/tnt_demo/seat-usage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeSeats").value(active + 1))
                .andExpect(jsonPath("$.data.seatQuota").value(active + 1));
    }

    @Test
    void suspendedTenantBlocksEmployeeButAllowsAdmin() throws Exception {
        when(entitlementClient.snapshot(anyString())).thenReturn(Optional.of(snapshot(
                "tnt_second", "ACTIVE", "SUSPENDED", 10)));

        mockMvc.perform(post("/api/auth/switch-tenant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "u_lisi")
                        .header("X-FL-User-Name", "李四")
                        .header("X-FL-Tenant", "tnt_second")
                        .content("{\"tenantId\":\"tnt_second\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL110204"));

        when(entitlementClient.snapshot("tnt_demo")).thenReturn(Optional.of(snapshot(
                "tnt_demo", "SUSPENDED", "SUSPENDED", 10)));
        mockMvc.perform(post("/api/auth/switch-tenant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "u_platform")
                        .header("X-FL-User-Name", "平台管理员")
                        .header("X-FL-Tenant", "tnt_demo")
                        .content("{\"tenantId\":\"tnt_demo\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("tnt_demo"));
    }

    @Test
    void readOnlyPermissionRule() {
        Assertions.assertTrue(
                TenantSubscriptionGuard.isReadPermission("billing:read"));
        Assertions.assertTrue(
                TenantSubscriptionGuard.isReadPermission("workbench.access"));
        Assertions.assertFalse(
                TenantSubscriptionGuard.isReadPermission("tenant.user.write"));
        Assertions.assertFalse(
                TenantSubscriptionGuard.isReadPermission("admin.billing.write"));
    }

    @Test
    void expiredSubscriptionBlocksLoginEntry() throws Exception {
        when(entitlementClient.snapshot(anyString())).thenReturn(Optional.of(snapshot(
                "tnt_second", "ACTIVE", "EXPIRED", 10)));
        mockMvc.perform(post("/api/auth/switch-tenant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-FL-User", "u_lisi")
                        .header("X-FL-Tenant", "tnt_second")
                        .content("{\"tenantId\":\"tnt_second\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL110204"));
    }

    private int currentSeats(String tenantId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT u.id) FROM app_user u
                JOIN tenant_membership m ON m.user_id = u.id
                WHERE m.tenant_id = ? AND u.status IN ('ACTIVE','PENDING')
                """, Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    private static TenantEntitlementClient.Snapshot snapshot(String tenantId, String tenantStatus,
                                                             String subscriptionStatus, int seatQuota) {
        return new TenantEntitlementClient.Snapshot(tenantId, tenantStatus, "PRO",
                subscriptionStatus, seatQuota, 7, List.of("P0-1", "P2-01"),
                Map.of("workbench.enabled", true));
    }

    private static String account(String username, String employeeId) {
        return """
                {"tenantId":"tnt_demo","username":"%s","displayName":"席位测试",
                 "employeeId":"%s"}
                """.formatted(username, employeeId);
    }
}
