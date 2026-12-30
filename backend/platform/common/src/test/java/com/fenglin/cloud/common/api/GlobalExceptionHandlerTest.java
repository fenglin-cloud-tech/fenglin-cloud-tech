package com.fenglin.cloud.common.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void unmatchedApiPathReturns404InsteadOf500() {
        NoResourceFoundException ex = new NoResourceFoundException(
                HttpMethod.GET, "api/hcm/org/departments");

        ResponseEntity<ApiResponse<Void>> response = handler.handleNotFound(ex);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("FL100404", response.getBody().code());
    }

    @Test
    void apiExceptionKeepsItsOwnStatus() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleApi(
                new ApiException("FL110602", "单元未订阅", HttpStatus.FORBIDDEN));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("FL110602");
    }
}
