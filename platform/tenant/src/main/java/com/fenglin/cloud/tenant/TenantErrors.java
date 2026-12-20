package com.fenglin.cloud.tenant;

import com.fenglin.cloud.common.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 租户/套件错误码（设计文档 04 §3.2，模块 11）。
 */
public final class TenantErrors {

    private TenantErrors() {
    }

    public static ApiException notFound(String message) {
        return new ApiException("FL110501", message, HttpStatus.NOT_FOUND);
    }

    public static ApiException state(String message) {
        return new ApiException("FL110203", message, HttpStatus.CONFLICT);
    }

    public static ApiException tenantStatus(String message) {
        return new ApiException("FL110204", message, HttpStatus.FORBIDDEN);
    }

    public static ApiException unitMissing(String message) {
        return new ApiException("FL110601", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    public static ApiException idempotency(String message) {
        return new ApiException("FL110206", message, HttpStatus.CONFLICT);
    }

    public static ApiException duplicateTenant(String message) {
        return new ApiException("FL110207", message, HttpStatus.CONFLICT);
    }

    public static ApiException versionUnavailable(String message) {
        return new ApiException("FL110201", message, HttpStatus.CONFLICT);
    }
}
