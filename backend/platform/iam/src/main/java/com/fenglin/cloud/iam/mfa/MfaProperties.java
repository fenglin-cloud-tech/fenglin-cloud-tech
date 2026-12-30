package com.fenglin.cloud.iam.mfa;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MFA 开关：本地开发默认关闭（不阻塞登录），postgres / 生产 profile 默认开启。
 * required-for-admin=true 时未绑定 MFA 的平台管理员只能拿到绑定令牌。
 */
@ConfigurationProperties(prefix = "fl.mfa")
public class MfaProperties {

    private boolean enabled = false;
    private boolean requiredForAdmin = false;
    /** 平台三员（系统/安全/审计管理员）强制 MFA，默认开启且不受 required-for-admin 影响。 */
    private boolean requiredForPlatformRoles = true;
    private String issuer = "丰麟云枢";
    private long challengeTtlSeconds = 300;
    private int window = 1;

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 处理相关数据，入参依次为enabled 入参。
     *
     * @param enabled enabled 入参
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isRequiredForAdmin() {
        return requiredForAdmin;
    }

    /**
     * 处理管理端，入参依次为管理端。
     *
     * @param requiredForAdmin 管理端
     */
    public void setRequiredForAdmin(boolean requiredForAdmin) {
        this.requiredForAdmin = requiredForAdmin;
    }

    public boolean isRequiredForPlatformRoles() {
        return requiredForPlatformRoles;
    }

    /**
     * 处理平台，入参依次为平台。
     *
     * @param requiredForPlatformRoles 平台
     */
    public void setRequiredForPlatformRoles(boolean requiredForPlatformRoles) {
        this.requiredForPlatformRoles = requiredForPlatformRoles;
    }

    public String getIssuer() {
        return issuer;
    }

    /**
     * 处理相关数据，入参依次为issuer 入参。
     *
     * @param issuer issuer 入参
     */
    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public long getChallengeTtlSeconds() {
        return challengeTtlSeconds;
    }

    /**
     * 处理相关数据，入参依次为challengeTtlSeconds 入参。
     *
     * @param challengeTtlSeconds challengeTtlSeconds 入参
     */
    public void setChallengeTtlSeconds(long challengeTtlSeconds) {
        this.challengeTtlSeconds = challengeTtlSeconds;
    }

    public int getWindow() {
        return window;
    }

    /**
     * 处理相关数据，入参依次为window 入参。
     *
     * @param window window 入参
     */
    public void setWindow(int window) {
        this.window = window;
    }
}
