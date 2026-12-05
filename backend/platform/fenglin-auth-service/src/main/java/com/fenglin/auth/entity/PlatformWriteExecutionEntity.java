package com.fenglin.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.Instant;

/**
 * OPEN-06 二期 2.1：跨租户写执行记录。全局表。
 */
@TableName("hub_platform_write_execution")
public class PlatformWriteExecutionEntity {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long grantId;
    private Long targetTenantId;
    private String switchId;
    private String jti;
    private Long operatorId;
    private String actionCode;
    private String httpMethod;
    private String path;
    private String requestId;
    private String beforeHash;
    private String afterHash;
    private String beforeSnapshotUri;
    private Integer reversible;
    private String result;
    private String errorMsg;
    private Long rollbackOf;
    private Instant occurredAt;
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

    public Long getGrantId() {
        return grantId;
    }

    public void setGrantId(Long grantId) {
        this.grantId = grantId;
    }

    public Long getTargetTenantId() {
        return targetTenantId;
    }

    public void setTargetTenantId(Long targetTenantId) {
        this.targetTenantId = targetTenantId;
    }

    public String getSwitchId() {
        return switchId;
    }

    public void setSwitchId(String switchId) {
        this.switchId = switchId;
    }

    public String getJti() {
        return jti;
    }

    public void setJti(String jti) {
        this.jti = jti;
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }

    public String getActionCode() {
        return actionCode;
    }

    public void setActionCode(String actionCode) {
        this.actionCode = actionCode;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public String getBeforeHash() {
        return beforeHash;
    }

    public void setBeforeHash(String beforeHash) {
        this.beforeHash = beforeHash;
    }

    public String getAfterHash() {
        return afterHash;
    }

    public void setAfterHash(String afterHash) {
        this.afterHash = afterHash;
    }

    public String getBeforeSnapshotUri() {
        return beforeSnapshotUri;
    }

    public void setBeforeSnapshotUri(String beforeSnapshotUri) {
        this.beforeSnapshotUri = beforeSnapshotUri;
    }

    public Integer getReversible() {
        return reversible;
    }

    public void setReversible(Integer reversible) {
        this.reversible = reversible;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public void setErrorMsg(String errorMsg) {
        this.errorMsg = errorMsg;
    }

    public Long getRollbackOf() {
        return rollbackOf;
    }

    public void setRollbackOf(Long rollbackOf) {
        this.rollbackOf = rollbackOf;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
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
