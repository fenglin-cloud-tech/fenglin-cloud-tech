package com.fenglin.cloud.iam.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.iam.dao.IamRepository;

/**
 * 演示/种子账号凭据引导（CE-10）：仓库内不再保存任何可登录的演示口令。
 *
 * <p>迁移 V106 把内置摘要统一替换为不可用占位串并置 {@code must_change_password=true}，
 * 因此默认部署下这些账号**无法登录**。真实口令只能由部署侧注入：</p>
 *
 * <pre>
 * FL_SEED_CREDENTIALS=platformadmin=***,tenantadmin=***
 * FL_SEED_REQUIRE_CHANGE=true      # 注入后是否强制首次改密（生产默认 true）
 * </pre>
 *
 * <p>未注入的账号保持不可登录，需由平台管理员通过控制台签发一次性激活令牌完成首次设置。
 * 每次注入都写审计（只记录账号名，不记录口令）。</p>
 */
@Component
public class SeedCredentialBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedCredentialBootstrap.class);

    private final IamRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuditClient auditClient;
    private final String credentials;
    private final boolean requireChange;

    public SeedCredentialBootstrap(IamRepository repository, PasswordEncoder passwordEncoder,
                                   AuditClient auditClient,
                                   @Value("${fl.security.seed-credentials:}") String credentials,
                                   @Value("${fl.security.seed-require-change:true}") boolean requireChange) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.auditClient = auditClient;
        this.credentials = credentials;
        this.requireChange = requireChange;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> disabled = repository.usernamesWithDisabledSeedCredential();
        if (disabled.isEmpty()) {
            return;
        }
        Map<String, String> injected = parse(credentials);
        List<String> notInjected = new ArrayList<>();
        for (String username : disabled) {
            String password = injected.get(username);
            if (password == null) {
                notInjected.add(username);
                continue;
            }
            try {
                PasswordPolicy.validate(username, password);
            } catch (ApiException ex) {
                log.error("种子账号 {} 的注入口令不符合口令策略，保持不可登录：{}", username, ex.getMessage());
                audit(username, "IAM_SEED_CREDENTIAL_REJECTED",
                        "注入口令未通过口令策略，账号仍不可登录");
                notInjected.add(username);
                continue;
            }
            repository.updatePasswordHashOnly(
                    repository.findUser(username).orElseThrow().id(),
                    passwordEncoder.encode(password));
            if (requireChange) {
                repository.setMustChangePassword(username);
            }
            audit(username, "IAM_SEED_CREDENTIAL_INJECTED",
                    "部署侧环境变量注入初始口令" + (requireChange ? "，并要求首次改密" : ""));
        }
        if (!notInjected.isEmpty()) {
            log.warn("仍有 {} 个种子账号未注入口令，处于不可登录状态（{}）：需管理员签发激活令牌",
                    notInjected.size(), String.join(",", notInjected));
            audit(null, "IAM_SEED_CREDENTIAL_DISABLED",
                    "共 " + notInjected.size() + " 个种子账号未注入口令，保持不可登录，需激活令牌");
        }
    }

    private Map<String, String> parse(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) {
            return map;
        }
        for (String item : raw.split(",")) {
            int idx = item.indexOf('=');
            if (idx <= 0 || idx == item.length() - 1) {
                continue;
            }
            map.put(item.substring(0, idx).trim(), item.substring(idx + 1).trim());
        }
        return map;
    }

    private void audit(String username, String action, String detail) {
        auditClient.record(new AuditEvent(null, null, null, username, "fl-admin",
                action, "session", username, "SUCCESS", detail, null, null, Instant.now()));
    }
}
