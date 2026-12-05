package com.fenglin.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.Instant;

/**
 * OPEN-06 二期 2.1：跨租户写动作目录。全局表，只读。
 */
@TableName("hub_platform_write_action")
public class PlatformWriteActionEntity {

    @TableId(value = "action_code", type = IdType.INPUT)
    private String actionCode;
    private String domain;
    private String httpMethod;
    private String pathPattern;
    private String riskClass;
    private Integer reversible;
    private String rollbackActionCode;
    private Integer maxBatch;
    private Integer enabled;
    private Instant createdAt;
    private Instant updatedAt;
    private Integer deleted;
    private Integer version;

    public String getActionCode() {
        return actionCode;
    }

    public void setActionCode(String actionCode) {
        this.actionCode = actionCode;
    }

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public String getPathPattern() {
        return pathPattern;
    }

    public void setPathPattern(String pathPattern) {
        this.pathPattern = pathPattern;
    }

    public String getRiskClass() {
        return riskClass;
    }

    public void setRiskClass(String riskClass) {
        this.riskClass = riskClass;
    }

    public Integer getReversible() {
        return reversible;
    }

    public void setReversible(Integer reversible) {
        this.reversible = reversible;
    }

    public String getRollbackActionCode() {
        return rollbackActionCode;
    }

    public void setRollbackActionCode(String rollbackActionCode) {
        this.rollbackActionCode = rollbackActionCode;
    }

    public Integer getMaxBatch() {
        return maxBatch;
    }

    public void setMaxBatch(Integer maxBatch) {
        this.maxBatch = maxBatch;
    }

    public Integer getEnabled() {
        return enabled;
    }

    public void setEnabled(Integer enabled) {
        this.enabled = enabled;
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
