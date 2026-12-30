package com.fenglin.cloud.workbench.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.workbench.service.MessageCenterService;

/**
 * 内部消息投递：由各业务域在事务提交后调用，dedupeKey 24 小时内幂等。
 */
@Tag(name = "统一工作台 · WorkbenchMessageInternal")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/workbench/messages", "/api/internal/workbench/messages"})
public class WorkbenchMessageInternalController {

    private final MessageCenterService messageService;

    public WorkbenchMessageInternalController(MessageCenterService messageService) {
        this.messageService = messageService;
    }

    @PostMapping
    public ApiResponse<MessageCenterService.MessageCreateResult> create(
            @Valid @RequestBody(required = false) MessageCenterService.MessageCreate request) {
        return ApiResponse.ok(messageService.create(request));
    }
}
