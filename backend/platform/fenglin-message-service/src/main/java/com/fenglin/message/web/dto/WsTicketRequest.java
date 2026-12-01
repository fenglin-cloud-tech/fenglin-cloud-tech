package com.fenglin.message.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 领取 WebSocket 握手票据的请求：调用方必须声明端别，服务端会与网关注入的端别比对，
 * 避免同一登录身份擅自领取其它端的票据。
 */
public record WsTicketRequest(@NotBlank @Size(max = 16) String clientType) {
}
