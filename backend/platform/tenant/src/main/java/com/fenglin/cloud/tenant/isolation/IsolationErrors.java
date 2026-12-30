package com.fenglin.cloud.tenant.isolation;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 隔离/路由/迁移错误码（设计 04 §2.1、契约 isolation-license.openapi.yaml）。
 */
public final class IsolationErrors {

    private IsolationErrors() {
    }

    /** 目标等级不支持或租户状态不允许。 */
    public static ApiException targetUnsupported(String message) {
        return new ApiException("FL170101", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** 已有进行中的迁移或状态冲突。 */
    public static ApiException migrationConflict(String message) {
        return new ApiException("FL170102", message, HttpStatus.CONFLICT);
    }

    /** 资源不足（L1 实例满、L2 规格不足、连接预算不足）。 */
    public static ApiException insufficientCapacity(String message) {
        return new ApiException("FL170103", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** 租户或路由不存在（数据面 fail-closed）。 */
    public static ApiException routeNotFound(String message) {
        return new ApiException("FL170104", message, HttpStatus.NOT_FOUND);
    }

    /** 迁移未就绪/校验未通过/令牌无效，不可切流。 */
    public static ApiException cutoverRejected(String message) {
        return new ApiException("FL170105", message, HttpStatus.CONFLICT);
    }

    /** 回滚窗口已过或状态不可回滚。 */
    public static ApiException rollbackRejected(String message) {
        return new ApiException("FL170106", message, HttpStatus.CONFLICT);
    }

    /** 租户迁移中（写冻结），写请求应返回 409。 */
    public static ApiException tenantMigrating(String message) {
        return new ApiException("FL170107", message, HttpStatus.CONFLICT);
    }

    /** 连接/并发预算耗尽。 */
    public static ApiException capacityExhausted(String message) {
        return new ApiException("FL170108", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    /** 幂等键冲突（同 key 不同请求）。 */
    public static ApiException idempotencyConflict(String message) {
        return new ApiException("FL170109", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException migrationNotFound(String message) {
        return new ApiException("FL170110", message, HttpStatus.NOT_FOUND);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException backupNotFound(String message) {
        return new ApiException("FL170111", message, HttpStatus.NOT_FOUND);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException backupFailed(String message) {
        return new ApiException("FL170112", message, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
