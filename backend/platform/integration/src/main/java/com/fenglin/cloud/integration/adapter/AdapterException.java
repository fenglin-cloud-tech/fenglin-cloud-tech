package com.fenglin.cloud.integration.adapter;

/**
 * 适配器失败分类（设计 02 §8.1），决定是否重试与进入死信。
 */
public class AdapterException extends RuntimeException {

    /**
     * 集成平台枚举，限定字段取值集合。
     */
    public enum FailureType {
        /** 连接超时、5xx、429、连接池耗尽：可重试。 */
        TRANSIENT,
        /** 401/403、token 失效：刷新凭据一次后仍失败则降级。 */
        AUTH,
        /** 字段/参数/404 等明确拒绝：不可重试。 */
        PERMANENT,
        /** 平台限流或配额：按 Retry-After 延迟。 */
        QUOTA
    }

    private final FailureType failureType;
    private final Integer httpStatus;
    private final Long retryAfterSeconds;

    public AdapterException(FailureType failureType, String message) {
        this(failureType, message, null, null);
    }

    public AdapterException(FailureType failureType, String message, Integer httpStatus,
                            Long retryAfterSeconds) {
        super(message);
        this.failureType = failureType;
        this.httpStatus = httpStatus;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public FailureType failureType() {
        return failureType;
    }

    public Integer httpStatus() {
        return httpStatus;
    }

    public Long retryAfterSeconds() {
        return retryAfterSeconds;
    }

    public boolean retryable() {
        return failureType == FailureType.TRANSIENT || failureType == FailureType.QUOTA;
    }
}
