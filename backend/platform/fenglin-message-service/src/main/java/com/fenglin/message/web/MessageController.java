package com.fenglin.message.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.message.service.MessageService;
import com.fenglin.message.web.dto.MessageListResult;
import com.fenglin.message.web.dto.PreferenceRequest;
import com.fenglin.message.web.dto.PreferenceView;
import com.fenglin.message.web.dto.ReadResult;
import com.fenglin.message.web.dto.WsTicketResult;
import com.fenglin.message.ws.WsTicketService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class MessageController {

    private static final String PREFERENCE_PERMISSION = "biz:message:preference:manage";

    private final MessageService messageService;
    private final WsTicketService wsTicketService;

    public MessageController(MessageService messageService, WsTicketService wsTicketService) {
        this.messageService = messageService;
        this.wsTicketService = wsTicketService;
    }

    /**
     * 站内信 WebSocket 握手票据：身份取自网关注入的租户/用户上下文，票据绑定两者且 60 秒过期。
     * 浏览器无法在 WebSocket 握手里设置 Authorization，因此用一次性票据替代裸传 user_id/tenant_id。
     */
    @PostMapping("/api/hub/v1/messages/ws-ticket")
    public ApiResponse<WsTicketResult> wsTicket() {
        TenantContext.Snapshot snapshot = TenantContext.get();
        if (snapshot == null || snapshot.userId() == null) {
            throw new com.fenglin.common.core.BizException(
                    com.fenglin.common.core.CommonErrorCode.UNAUTHORIZED, "缺少用户上下文");
        }
        String ticket = wsTicketService.issue(TenantContext.requireTenantId(), snapshot.userId());
        return ApiResponse.success(new WsTicketResult(ticket, wsTicketService.ttlSeconds()));
    }

    @GetMapping("/api/hub/v1/messages")
    public ApiResponse<MessageListResult> list(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String channel,
                                               @RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer size) {
        return ApiResponse.success(messageService.list(status, channel, page, size));
    }

    @PostMapping("/api/hub/v1/messages/{id}:read")
    public ApiResponse<ReadResult> read(@PathVariable long id) {
        return ApiResponse.success(messageService.markRead(id));
    }

    @GetMapping("/api/hub/v1/messages/preferences")
    public ApiResponse<List<PreferenceView>> preferences() {
        return ApiResponse.success(messageService.preferences());
    }

    @PutMapping("/api/hub/v1/messages/preferences")
    public ApiResponse<List<PreferenceView>> updatePreferences(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @Valid @RequestBody PreferenceRequest request) {
        PermissionGuard.require(permissions, PREFERENCE_PERMISSION);
        return ApiResponse.success(messageService.updatePreferences(request));
    }
}
