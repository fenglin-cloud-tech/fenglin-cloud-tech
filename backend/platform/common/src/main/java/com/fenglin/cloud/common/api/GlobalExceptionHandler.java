package com.fenglin.cloud.common.api;

import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常出口：把业务异常、参数错误与未预期异常统一转换为 {@link ApiResponse}，
 * 保证对外错误结构稳定且不泄露堆栈细节。
 *
 * <p>参数校验失败统一映射为 HTTP 400 + {@code FL100400}，message 中给出具体字段与约束原因，
 * 便于调用方定位；字段顺序按字典序固定，避免同一请求重试返回不同文案。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 参数校验失败的统一业务码，与手工抛出的参数错误保持一致。 */
    private static final String PARAM_INVALID_CODE = "FL100400";

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常：保留异常自带的 HTTP 状态与业务码。
     *
     * @param ex 业务异常
     * @return 与异常一致的状态码与错误体
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(ApiResponse.fail(ex.getCode(), ex.getMessage()));
    }

    /**
     * 参数非法（服务层手工校验）：统一按 400 + {@code FL100400} 返回。
     *
     * @param ex 参数异常
     * @return 400 错误体
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(ApiResponse.fail(PARAM_INVALID_CODE, ex.getMessage()));
    }

    /**
     * {@code @Valid} 校验失败（请求体）：汇总所有字段错误，按字段名字典序拼接。
     *
     * @param ex 方法参数校验异常
     * @return 400 与字段级错误说明
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidBody(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::describe)
                .sorted()
                .collect(Collectors.joining("；"));
        return invalid(detail);
    }

    /**
     * 表单/查询参数绑定校验失败。
     *
     * @param ex 绑定异常
     * @return 400 与字段级错误说明
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<Void>> handleBind(BindException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::describe)
                .sorted()
                .collect(Collectors.joining("；"));
        return invalid(detail);
    }

    /**
     * 方法级约束校验失败（{@code @RequestParam}/{@code @PathVariable} 上的约束注解）。
     *
     * @param ex 约束违规异常
     * @return 400 与字段级错误说明
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraint(ConstraintViolationException ex) {
        String detail = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + " " + v.getMessage())
                .sorted()
                .collect(Collectors.joining("；"));
        return invalid(detail);
    }

    /**
     * 请求语法层错误：参数类型不匹配、请求体不可解析、必填头/参数缺失。
     *
     * @param ex 请求解析异常
     * @return 400 错误体
     */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class,
            MissingRequestHeaderException.class, MissingServletRequestParameterException.class})
    /**
     * 处理请求体，入参依次为ex 入参。
     *
     * @param ex ex 入参
     *
     * @return 请求体
     */
    public ResponseEntity<ApiResponse<Void>> handleMalformedRequest(Exception ex) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(PARAM_INVALID_CODE, "请求参数或请求体格式非法"));
    }

    /**
     * 未匹配的接口路径：返回 404 而非 500，避免误导排障方向。
     *
     * @param ex 资源不存在异常
     * @return 404 错误体
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.fail("FL100404", "接口不存在：" + ex.getResourcePath()));
    }

    /**
     * 兜底出口：记录完整堆栈，对外只暴露通用错误码。
     *
     * @param ex      未预期异常
     * @param request 当前请求
     * @return 500 错误体
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleOther(Exception ex, HttpServletRequest request) {
        log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return ResponseEntity.internalServerError()
                .body(ApiResponse.fail("FL100500", "服务内部错误，请联系管理员并提供 requestId"));
    }

    private static ResponseEntity<ApiResponse<Void>> invalid(String detail) {
        String message = detail == null || detail.isBlank() ? "请求参数校验失败" : "请求参数校验失败：" + detail;
        return ResponseEntity.badRequest().body(ApiResponse.fail(PARAM_INVALID_CODE, message));
    }

    private static String describe(FieldError error) {
        return error.getField() + " " + error.getDefaultMessage();
    }
}
