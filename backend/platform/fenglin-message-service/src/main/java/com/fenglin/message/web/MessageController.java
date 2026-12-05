package com.fenglin.message.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.message.service.MessageService;
import com.fenglin.message.web.dto.MessageListResult;
import com.fenglin.message.web.dto.PreferenceRequest;
import com.fenglin.message.web.dto.PreferenceView;
import com.fenglin.message.web.dto.ReadResult;
import com.fenglin.message.web.dto.WsTicketRequest;
import com.fenglin.message.web.dto.WsTicketResult;
import com.fenglin.message.ws.WsTicketRateLimiter;
import com.fenglin.message.ws.WsTicketService;
import jakarta.servlet.http.HttpServletResponse;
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
import java.util.Locale;
import java.util.Set;

@RestController
public class MessageController {

    private static final String PREFERENCE_PERMISSION = "biz:message:preference:manage";
    private static final Set<String> CLIENT_TYPES = Set.of("ADMIN", "PORTAL");

    private final MessageService messageService;
    private final WsTicketService wsTicketService;
    private final WsTicketRateLimiter wsTicketRateLimiter;

    public MessageController(MessageService messageService, WsTicketService wsTicketService,
                             WsTicketRateLimiter wsTicketRateLimiter) {
        this.messageService = messageService;
        this.wsTicketService = wsTicketService;
        this.wsTicketRateLimiter = wsTicketRateLimiter;
    }

    /**
     * 站内信 WebSocket 握手票据：身份取自网关注入的租户/用户上下文，票据绑定租户、用户、端别且 60 秒过期。
     * 调用方必须显式声明端别，且必须与网关注入的端别一致，避免同一登录身份替其它端取票；
     * 浏览器无法在 WebSocket 握手里设置 Authorization，因此用一次性票据替代裸传身份。
     */
    @PostMapping("/api/hub/v1/messages/ws-ticket")
    public ApiResponse<WsTicketResult> wsTicket(@Valid @RequestBody WsTicketRequest request,
                                                HttpServletResponse response) {
        TenantContext.Snapshot snapshot = TenantContext.get();
        if (snapshot == null || snapshot.userId() == null) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "缺少用户上下文");
        }
        String declared = request.clientType().trim().toUpperCase(Locale.ROOT);
        if (!CLIENT_TYPES.contains(declared)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "client_type 不合法，仅支持 ADMIN / PORTAL");
        }
        String actual = snapshot.clientType();
        if (actual == null || actual.isBlank()) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "缺少可信端别");
        }
        if (!actual.equalsIgnoreCase(declared)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "端别与登录身份不一致");
        }
        long tenantId = TenantContext.requireTenantId();
        WsTicketRateLimiter.Decision decision = wsTicketRateLimiter.acquire(tenantId, snapshot.userId());
        if (!decision.allowed()) {
            wsTicketRateLimiter.auditDenied(decision);
            response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
            String reason = "TENANT".equals(decision.scope())
                    ? "租户取票请求过于频繁，请稍后再试"
                    : "取票请求过于频繁，请稍后再试";
            throw new BizException(CommonErrorCode.TOO_MANY_REQUESTS, reason);
        }
        String ticket = wsTicketService.issue(tenantId, snapshot.userId(), declared);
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
