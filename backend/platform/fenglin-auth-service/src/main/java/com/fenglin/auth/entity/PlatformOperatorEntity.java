package com.fenglin.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.Instant;

/**
 * OPEN-06：平台运维白名单。全局表（无 tenant_id、无租户 RLS），
 * 是跨租户只读切换的唯一授权来源。
 */
@TableName("hub_platform_operator")
public class PlatformOperatorEntity {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long userId;
    private Long homeTenantId;
    private String status;
    private Integer writeEnabled;
    private Instant effectiveAt;
    private Instant expireAt;
    private Long appointmentId;
    private Long grantedBy;
    private Instant revokedAt;
    private Long revokedBy;
    private String revokeReason;
    private Instant createdAt;
    private Instant updatedAt;
    private Integer deleted;
    private Integer version;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getHomeTenantId() {
        return homeTenantId;
    }

    public void setHomeTenantId(Long homeTenantId) {
        this.homeTenantId = homeTenantId;
    }

    public String getStatus() {
        return status;
    }

    public Integer getWriteEnabled() {
        return writeEnabled;
    }

    public void setWriteEnabled(Integer writeEnabled) {
        this.writeEnabled = writeEnabled;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getEffectiveAt() {
        return effectiveAt;
    }

    public void setEffectiveAt(Instant effectiveAt) {
        this.effectiveAt = effectiveAt;
    }

    public Instant getExpireAt() {
        return expireAt;
    }

    public void setExpireAt(Instant expireAt) {
        this.expireAt = expireAt;
    }

    public Long getAppointmentId() {
        return appointmentId;
    }

    public void setAppointmentId(Long appointmentId) {
        this.appointmentId = appointmentId;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }

    public Long getRevokedBy() {
        return revokedBy;
    }

    public void setRevokedBy(Long revokedBy) {
        this.revokedBy = revokedBy;
    }

    public String getRevokeReason() {
        return revokeReason;
    }

    public void setRevokeReason(String revokeReason) {
        this.revokeReason = revokeReason;
    }

    public Long getGrantedBy() {
        return grantedBy;
    }

    public void setGrantedBy(Long grantedBy) {
        this.grantedBy = grantedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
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
}
