package com.fenglin.cloud.expense.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.expense.event.ExpenseEventConsumer;

/**
 * 内部事件入口：接收工作台的待办审批结果事件，不通过用户端网关暴露。
 */
@Tag(name = "费用报销 · ExpenseEvent")
@RestController
@InternalEndpoint
public class ExpenseEventController {

    private final ExpenseEventConsumer consumer;

    public ExpenseEventController(ExpenseEventConsumer consumer) {
        this.consumer = consumer;
    }

    @PostMapping({"/internal/v1/events", "/internal/events"})
    public ApiResponse<Map<String, Object>> ingest(
            @Valid @RequestBody String body,
            @RequestHeader(value = "X-FL-Event-Topic", required = false) String topic) {
        return ApiResponse.ok(consumer.ingest(body, topic));
    }
}
