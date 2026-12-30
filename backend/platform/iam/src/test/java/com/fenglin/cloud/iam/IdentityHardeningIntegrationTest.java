package com.fenglin.cloud.iam;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.iam.dao.IamRepository;
import com.fenglin.cloud.iam.service.AuthService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 身份类缺口闭环的回归用例：失败锁定（CE-04）、口令历史与最长使用期（CE-03）、
 * 以及演示账号不可直接登录（CE-10）。
 */
@SpringBootTest
@AutoConfigureMockMvc
class IdentityHardeningIntegrationTest {

    private static final String PASSWORD = "Local-Fixture@2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private AuditClient auditClient;

    @BeforeEach
    void resetAccount() {
        jdbc.update("""
                UPDATE app_user SET failed_login_count = 0, locked_until = NULL,
                       last_failed_login_at = NULL, must_change_password = FALSE,
                       password_changed_at = CURRENT_TIMESTAMP
                WHERE username = 'zhangsan'
                """);
    }

    @Test
    void locksAccountAfterMaxFailuresAndKeepsGenericMessage() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(body("zhangsan", "Wrong-Password-@2026")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("FL100401"))
                    .andExpect(jsonPath("$.message").value(AuthService.GENERIC_LOGIN_FAILURE));
        }

        Integer failures = jdbc.queryForObject(
                "SELECT failed_login_count FROM app_user WHERE username = 'zhangsan'",
                Integer.class);
        assertThat(failures).isEqualTo(5);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM app_user WHERE username = 'zhangsan'
                  AND locked_until IS NOT NULL AND locked_until > CURRENT_TIMESTAMP
                """, Integer.class)).isEqualTo(1);

        // 锁定窗口内即使口令正确也拒绝，且话术与“口令错误”一致（不泄露账号状态）
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("zhangsan", PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("FL100401"))
                .andExpect(jsonPath("$.message").value(AuthService.GENERIC_LOGIN_FAILURE));

        // 不存在的账号返回完全相同的话术
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("no-such-user", PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(AuthService.GENERIC_LOGIN_FAILURE));

        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditClient, atLeastOnce()).record(captor.capture());
        List<String> actions = captor.getAllValues().stream().map(AuditEvent::action).toList();
        assertThat(actions).contains("AUTH_ACCOUNT_LOCKED");
    }

    @Test
    void lockedAccountUnlocksAutomaticallyAfterWindow() throws Exception {
        jdbc.update("""
                UPDATE app_user SET failed_login_count = 5, locked_until = ?
                WHERE username = 'zhangsan'
                """, Timestamp.from(Instant.now().minusSeconds(60)));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("zhangsan", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passwordChangeRequired").value(false));

        assertThat(jdbc.queryForObject(
                "SELECT locked_until FROM app_user WHERE username = 'zhangsan'",
                Timestamp.class)).isNull();
        assertThat(jdbc.queryForObject(
                "SELECT failed_login_count FROM app_user WHERE username = 'zhangsan'",
                Integer.class)).isZero();

        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditClient, atLeastOnce()).record(captor.capture());
        assertThat(captor.getAllValues().stream().map(AuditEvent::action).toList())
                .contains("AUTH_ACCOUNT_UNLOCKED");
    }

    @Test
    void passwordHistoryRejectsReuseOfRecentPasswords() throws Exception {
        // 用独立账号，避免改密结果影响其它用例
        jdbc.update("UPDATE app_user SET must_change_password = TRUE WHERE username = 'zhengshuang'");
        String first = "First-Changed@2026";
        String second = "Second-Changed@2026";

        changePassword(currentTicket("zhengshuang", PASSWORD), PASSWORD, first);

        jdbc.update("UPDATE app_user SET must_change_password = TRUE WHERE username = 'zhengshuang'");
        // 复用最早的口令（已进入历史）必须被拒绝
        mockMvc.perform(post("/api/auth/password/change").contentType(MediaType.APPLICATION_JSON)
                        .content(changeBody(currentTicket("zhengshuang", first), first, PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        Matchers.containsString("最近 5 次")));

        // 换一个未使用过的口令可以成功，并使 token_version 自增
        Integer before = jdbc.queryForObject(
                "SELECT token_version FROM app_user WHERE username = 'zhengshuang'", Integer.class);
        changePassword(currentTicket("zhengshuang", first), first, second);
        Integer after = jdbc.queryForObject(
                "SELECT token_version FROM app_user WHERE username = 'zhengshuang'", Integer.class);
        assertThat(after).isEqualTo(before + 1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM iam_password_history h
                  JOIN app_user u ON u.id = h.user_id
                 WHERE u.username = 'zhengshuang'
                """, Integer.class)).isGreaterThanOrEqualTo(2);
    }

    @Test
    void expiredPasswordRequiresChangeBeforeToken() throws Exception {
        jdbc.update("""
                UPDATE app_user SET password_changed_at = ?
                WHERE username = 'zhangsan'
                """, Timestamp.from(Instant.now().minusSeconds(91L * 24 * 3600)));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("zhangsan", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").doesNotExist())
                .andExpect(jsonPath("$.data.passwordChangeRequired").value(true))
                .andExpect(jsonPath("$.data.passwordChangeToken").isNotEmpty());

        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditClient, atLeastOnce()).record(captor.capture());
        assertThat(captor.getAllValues().stream()
                .filter(e -> "AUTH_PASSWORD_CHANGE_REQUIRED".equals(e.action()))
                .map(AuditEvent::detail).toList())
                .anyMatch(detail -> detail != null && detail.contains("最长使用期"));
    }

    @Test
    void seedAccountWithoutInjectedCredentialCannotLogin() throws Exception {
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE username = 'lisi'",
                IamRepository.SEED_CREDENTIAL_DISABLED);
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("lisi", PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(AuthService.GENERIC_LOGIN_FAILURE));
    }

    private String body(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password
                + "\",\"clientId\":\"fl-work\"}";
    }

    private String changeBody(String ticket, String oldPassword, String newPassword) {
        return "{\"passwordChangeToken\":\"" + ticket + "\",\"oldPassword\":\"" + oldPassword
                + "\",\"newPassword\":\"" + newPassword + "\"}";
    }

    private String currentTicket(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
        String ticket = data.path("passwordChangeToken").asText(null);
        assertThat(ticket).as("登录应返回受限改密令牌").isNotBlank();
        return ticket;
    }

    private void changePassword(String ticket, String oldPassword, String newPassword)
            throws Exception {
        mockMvc.perform(post("/api/auth/password/change").contentType(MediaType.APPLICATION_JSON)
                        .content(changeBody(ticket, oldPassword, newPassword)))
                .andExpect(status().isOk());
    }
}
