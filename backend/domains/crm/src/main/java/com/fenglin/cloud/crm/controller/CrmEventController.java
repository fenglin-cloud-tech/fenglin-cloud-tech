package com.fenglin.cloud.crm.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.crm.event.CrmFinanceProjectionConsumer;
import com.fenglin.cloud.crm.event.CrmGrcProjectionConsumer;

/**
 * 内部事件入口：接收 FIN 发票/收款与 GRC 合同事件，按 eventType 分发给对应消费者。
 * 不通过用户端网关暴露。
 */
@Tag(name = "客户关系 · CrmEvent")
@RestController
@InternalEndpoint
public class CrmEventController {

    private final CrmFinanceProjectionConsumer financeConsumer;
    private final CrmGrcProjectionConsumer grcConsumer;

    public CrmEventController(CrmFinanceProjectionConsumer financeConsumer,
                              CrmGrcProjectionConsumer grcConsumer) {
        this.financeConsumer = financeConsumer;
        this.grcConsumer = grcConsumer;
    }

    @PostMapping({"/internal/v1/events", "/internal/events"})
    public ApiResponse<Map<String, Object>> ingest(
            @Valid @RequestBody String body,
            @RequestHeader(value = "X-FL-Event-Topic", required = false) String topic) {
        if (topic != null && topic.startsWith("fl.grc.")) {
            return ApiResponse.ok(grcConsumer.ingest(body, topic));
        }
        return ApiResponse.ok(financeConsumer.ingest(body, topic));
    }
}
