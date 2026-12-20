package com.fenglin.cloud.common.api;

import org.springframework.http.HttpStatus;

/**
 * 套件工厂/市场错误码（契约 contracts/README.md §2.4，模块段 13）。
 *
 * <p>由 fl-mid-suite（制品/市场/评审）与 fl-mid-tenant（租户自定义/生效配置）共用，
 * 避免两个服务各写一套码表导致前后端口径漂移。</p>
 */
public final class SuiteFactoryErrors {

    private SuiteFactoryErrors() {
    }

    /** FL130101：套件包格式/清单/配置 schema 非法（400）。 */
    public static ApiException manifestInvalid(String message) {
        return new ApiException("FL130101", message, HttpStatus.BAD_REQUEST);
    }

    /** FL130101 的 422 变体：结构合法但内容校验不通过（如租户自定义越界）。 */
    public static ApiException validationFailed(String message) {
        return new ApiException("FL130101", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** FL130102：校验和不符或签名验签失败（422）。 */
    public static ApiException signatureInvalid(String message) {
        return new ApiException("FL130102", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** FL130103：版本/对象冲突（409）。 */
    public static ApiException conflict(String message) {
        return new ApiException("FL130103", message, HttpStatus.CONFLICT);
    }

    /** FL130104：升级预检或依赖不满足（409）。 */
    public static ApiException upgradeBlocked(String message) {
        return new ApiException("FL130104", message, HttpStatus.CONFLICT);
    }

    /** FL130105：沙箱试装失败（422）。 */
    public static ApiException sandboxFailed(String message) {
        return new ApiException("FL130105", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** FL130106：平台/依赖版本不兼容（422）。 */
    public static ApiException incompatible(String message) {
        return new ApiException("FL130106", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** FL130107：评审权限不足或阶段越权（403）。 */
    public static ApiException reviewForbidden(String message) {
        return new ApiException("FL130107", message, HttpStatus.FORBIDDEN);
    }

    /** FL130108：导入/试装并发超限（429）。 */
    public static ApiException tooManyRequests(String message) {
        return new ApiException("FL130108", message, HttpStatus.TOO_MANY_REQUESTS);
    }
}
