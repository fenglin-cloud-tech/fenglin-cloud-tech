package com.fenglin.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.Instant;

@TableName("hub_user")
public class UserEntity {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long tenantId;
    private String employeeNo;
    private String username;
    private String nickname;
    private String realName;
    /** COL-21：在线成员展示头像；库列已存在，历史数据多为空，前端回退首字母。 */
    private String avatar;
    private String mobileEnc;
    private String emailEnc;
    private Long primaryOrgId;
    private Long primaryPositionId;
    private String userType;
    private String status;
    private Integer mfaEnabled;
    /** OPEN-06 P2-2：平台受保护账号，租户管理员不得停用/改凭据/重置 MFA/改角色 */
    private Integer platformProtected;
    private Instant platformProtectedAt;
    private Instant lastLoginAt;
    private Integer deleted;
    private Integer version;
    private Long permissionVersion;
    /** PLAT-22：用户令牌版本，改密/重置递增，旧 access token 立即失效 */
    private Long tokenVersion;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public String getEmployeeNo() {
        return employeeNo;
    }

    public void setEmployeeNo(String employeeNo) {
        this.employeeNo = employeeNo;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public String getMobileEnc() {
        return mobileEnc;
    }

    public void setMobileEnc(String mobileEnc) {
        this.mobileEnc = mobileEnc;
    }

    public String getEmailEnc() {
        return emailEnc;
    }

    public void setEmailEnc(String emailEnc) {
        this.emailEnc = emailEnc;
    }

    public Long getPrimaryOrgId() {
        return primaryOrgId;
    }

    public void setPrimaryOrgId(Long primaryOrgId) {
        this.primaryOrgId = primaryOrgId;
    }

    public Long getPrimaryPositionId() {
        return primaryPositionId;
    }

    public void setPrimaryPositionId(Long primaryPositionId) {
        this.primaryPositionId = primaryPositionId;
    }

    public String getUserType() {
        return userType;
    }

    public void setUserType(String userType) {
        this.userType = userType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getMfaEnabled() {
        return mfaEnabled;
    }

    public void setMfaEnabled(Integer mfaEnabled) {
        this.mfaEnabled = mfaEnabled;
    }

    public Integer getPlatformProtected() {
        return platformProtected;
    }

    public void setPlatformProtected(Integer platformProtected) {
        this.platformProtected = platformProtected;
    }

    public Instant getPlatformProtectedAt() {
        return platformProtectedAt;
    }

    public void setPlatformProtectedAt(Instant platformProtectedAt) {
        this.platformProtectedAt = platformProtectedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(Instant lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public Integer getDeleted() {
        return deleted;
    }

    public void setDeleted(Integer deleted) {
        this.deleted = deleted;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public Long getPermissionVersion() {
        return permissionVersion;
    }

    public void setPermissionVersion(Long permissionVersion) {
        this.permissionVersion = permissionVersion;
    }

    public Long getTokenVersion() {
        return tokenVersion;
    }

    public void setTokenVersion(Long tokenVersion) {
        this.tokenVersion = tokenVersion;
    }
}
