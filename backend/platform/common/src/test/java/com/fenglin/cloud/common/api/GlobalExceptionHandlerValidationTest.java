package com.fenglin.cloud.common.api;

import java.util.Set;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 参数校验统一映射：字段错误汇总为 400 + FL100400，且文案包含字段名，便于调用方定位。
 */
class GlobalExceptionHandlerValidationTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    /** 校验用请求体。 */
    record OrderCreateRequest(@NotBlank(message = "不能为空") String orderNo, String remark) {
    }

    @Test
    void invalidBodyMapsToBadRequestWithFieldDetail() {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new OrderCreateRequest(null, null),
                "orderCreateRequest");
        binding.addError(new FieldError("orderCreateRequest", "orderNo", null, false, null, null, "不能为空"));
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(null, binding);

        ResponseEntity<ApiResponse<Void>> response = handler.handleInvalidBody(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("FL100400", response.getBody().code());
        assertTrue(response.getBody().message().contains("orderNo"));
        assertTrue(response.getBody().message().contains("不能为空"));
    }

    @Test
    void constraintViolationOnMethodParameterMapsToBadRequest() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        Set<ConstraintViolation<OrderCreateRequest>> violations = validator.validate(new OrderCreateRequest("", null));
        ConstraintViolationException ex = new ConstraintViolationException(violations);

        ResponseEntity<ApiResponse<Void>> response = handler.handleConstraint(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("FL100400", response.getBody().code());
        assertTrue(response.getBody().message().contains("orderNo"));
    }

    @Test
    void multipleFieldErrorsAreSortedDeterministically() {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new OrderCreateRequest(null, null),
                "orderCreateRequest");
        binding.addError(new FieldError("orderCreateRequest", "remark", null, false, null, null, "过长"));
        binding.addError(new FieldError("orderCreateRequest", "orderNo", null, false, null, null, "不能为空"));
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(null, binding);

        String message = handler.handleInvalidBody(ex).getBody().message();

        int orderNoAt = message.indexOf("orderNo");
        int remarkAt = message.indexOf("remark");
        assertTrue(orderNoAt >= 0 && remarkAt >= 0 && orderNoAt < remarkAt);
    }
}
