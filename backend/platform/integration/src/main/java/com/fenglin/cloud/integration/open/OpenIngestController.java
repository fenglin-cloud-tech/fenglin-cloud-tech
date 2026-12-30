package com.fenglin.cloud.integration.open;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.PublicEndpoint;

/**
 * 连接器开放入站端点（PUSH 接入，设计 02 §11.2）。
 * 由实例级 HMAC-SHA256 签名、时间窗与 nonce 去重保护，不经用户身份。
 */
@Tag(name = "集成中台 · OpenIngest")
@RestController
@PublicEndpoint
@RequestMapping({"/api/v1/open/connectors/{instanceId}/ingest", "/api/open/connectors/{instanceId}/ingest"})
public class OpenIngestController {

    private final OpenIngestService service;

    public OpenIngestController(OpenIngestService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> ingest(
            @PathVariable String instanceId,
            @RequestHeader(value = "X-FL-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-FL-Nonce", required = false) String nonce,
            @RequestHeader(value = "X-FL-Signature", required = false) String signature,
            @Valid @RequestBody(required = false) byte[] body) {
        // 以原始字节按 UTF-8 解码，保证签名校验覆盖客户端发送的原始报文
        return ApiResponse.ok(service.ingest(instanceId, timestamp, nonce, signature,
                body == null ? "" : new String(body, StandardCharsets.UTF_8)));
    }
}
