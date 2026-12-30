package com.fenglin.cloud.tenant.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.tenant.dao.TenantAdminAccountRepository;
import com.fenglin.cloud.tenant.suite.SuiteDtos;
import com.fenglin.cloud.tenant.suite.SuiteErrors;

/**
 * 租户开通自动建管理员账号：调用 IAM 内部契约取一次性激活令牌，
 * 拼装激活链接并落地，供管理端在开通结果中交付给客户管理员。
 *
 * <p>链接含一次性令牌，仅管理端（admin.tenant.read）可读；重复开通/重试会覆盖为最新链接。</p>
 */
@Service
public class TenantAdminAccountService {

    static final String INITIAL_ADMIN_EMPLOYEE_ID = "tenant-admin";

    private final TenantAdminAccountClient client;
    private final TenantAdminAccountRepository repository;
    private final String portalBaseUrl;

    public TenantAdminAccountService(TenantAdminAccountClient client,
                                     TenantAdminAccountRepository repository,
                                     @Value("${fl.tenant.portal-base-url:http://localhost:5173}")
                                     String portalBaseUrl) {
        this.client = client;
        this.repository = repository;
        this.portalBaseUrl = stripTrailingSlash(portalBaseUrl);
    }

    /** 开通步骤：建号并生成激活链接；IAM 已有同 employeeId 账号时补发令牌。 */
    public TenantAdminAccountRepository.Row provision(String tenantId, String tenantName,
                                                      String provisioningId,
                                                      String username, String displayName,
                                                      String mobile, String email) {
        TenantAdminAccountClient.Result result = client.ensureAdmin(tenantId, tenantName, username,
                displayName, INITIAL_ADMIN_EMPLOYEE_ID, mobile, email);
        return persist(tenantId, provisioningId, result);
    }

    /** 重新签发激活链接（原令牌立即失效）。 */
    public SuiteDtos.AdminAccountView reissue(String tenantId) {
        TenantAdminAccountRepository.Row current = repository.find(tenantId)
                .orElseThrow(() -> SuiteErrors.notFound("租户尚未开通管理员账号：" + tenantId));
        TenantAdminAccountClient.Result result = client.reissue(tenantId, current.userId());
        return view(persist(tenantId, current.provisioningId(),
                new TenantAdminAccountClient.Result(current.userId(), current.username(),
                        current.employeeId(), current.status(), result.activationToken(),
                        result.activationExpiresAt(), "TENANT_ADMIN")));
    }

    /**
     * 处理视图，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 视图
     */
    public SuiteDtos.AdminAccountView view(String tenantId) {
        return view(repository.find(tenantId)
                .orElseThrow(() -> SuiteErrors.notFound("租户尚未开通管理员账号：" + tenantId)));
    }

    private SuiteDtos.AdminAccountView view(TenantAdminAccountRepository.Row row) {
        return new SuiteDtos.AdminAccountView(row.tenantId(), row.userId(), row.username(),
                row.employeeId(), row.status(), row.activationLink(),
                row.activationExpiresAt() == null ? null : row.activationExpiresAt().toString(),
                row.updatedAt() == null ? null : row.updatedAt().toString());
    }

    private TenantAdminAccountRepository.Row persist(String tenantId, String provisioningId,
                                                     TenantAdminAccountClient.Result result) {
        Instant now = Instant.now();
        TenantAdminAccountRepository.Row row = new TenantAdminAccountRepository.Row(tenantId,
                result.userId(), result.username(), result.employeeId(),
                result.status() == null ? "PENDING" : result.status(),
                activationLink(result.activationToken()), parse(result.activationExpiresAt()),
                provisioningId, now, now);
        repository.upsert(row);
        return row;
    }

    private String activationLink(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        return portalBaseUrl + "/activate?token="
                + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    private static Instant parse(String value) {
        try {
            return value == null || value.isBlank() ? null : Instant.parse(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String stripTrailingSlash(String value) {
        String base = value == null || value.isBlank() ? "http://localhost:5173" : value.trim();
        while (base.endsWith("/") && base.length() > 1) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }
}
