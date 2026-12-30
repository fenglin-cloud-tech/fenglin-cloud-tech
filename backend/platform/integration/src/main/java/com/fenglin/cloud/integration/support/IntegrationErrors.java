package com.fenglin.cloud.integration.support;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 连接器域错误码（14 段，设计 02 §11.4 / contracts/README §2.4）。
 */
public final class IntegrationErrors {

    private IntegrationErrors() {
    }

    /** FL140101 实例配置非法（endpoint / 认证 / 限流）。 */
    public static ApiException invalidInstance(String message) {
        return new ApiException("FL140101", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** FL140102 映射非法（字段不存在、函数不在白名单、类型不符）。 */
    public static ApiException invalidMapping(String message) {
        return new ApiException("FL140102", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** FL140103 任务执行中，禁止并发触发。 */
    public static ApiException jobRunning(String message) {
        return new ApiException("FL140103", message, HttpStatus.CONFLICT);
    }

    /** FL140104 对端不可达或认证失败。 */
    public static ApiException peerUnavailable(String message) {
        return new ApiException("FL140104", message, HttpStatus.FAILED_DEPENDENCY);
    }

    /** FL140105 凭据轮换中（旧凭据双活窗口未结束）。 */
    public static ApiException credentialRotating(String message) {
        return new ApiException("FL140105", message, HttpStatus.CONFLICT);
    }

    /** FL140106 版本回退：旧事件/旧记录被丢弃。 */
    public static ApiException versionRollback(String message) {
        return new ApiException("FL140106", message, HttpStatus.CONFLICT);
    }

    /** FL140107 出口域名不在白名单。 */
    public static ApiException egressDenied(String message) {
        return new ApiException("FL140107", message, HttpStatus.FORBIDDEN);
    }

    /** FL140108 实例限流或配额超限。 */
    public static ApiException quotaExceeded(String message) {
        return new ApiException("FL140108", message, HttpStatus.TOO_MANY_REQUESTS);
    }

    /** FL140109 死信重放前置校验失败（payload 缺失/已成功）。 */
    public static ApiException replayRejected(String message) {
        return new ApiException("FL140109", message, HttpStatus.CONFLICT);
    }

    /** FL140109 的 422 变体：payload 缺失等参数型前置校验失败。 */
    public static ApiException replayInvalid(String message) {
        return new ApiException("FL140109", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }
}
