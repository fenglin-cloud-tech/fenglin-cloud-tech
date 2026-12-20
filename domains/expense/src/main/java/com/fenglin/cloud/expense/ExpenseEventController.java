package com.fenglin.cloud.expense;

import com.fenglin.cloud.common.api.ApiResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 内部事件入口：接收工作台的待办审批结果事件，不通过用户端网关暴露。
 */
@RestController
public class ExpenseEventController {

    private final ExpenseEventConsumer consumer;

    public ExpenseEventController(ExpenseEventConsumer consumer) {
        this.consumer = consumer;
    }

    @PostMapping("/internal/events")
    public ApiResponse<Map<String, Object>> ingest(
            @RequestBody String body,
            @RequestHeader(value = "X-FL-Event-Topic", required = false) String topic) {
        return ApiResponse.ok(consumer.ingest(body, topic));
    }
}
