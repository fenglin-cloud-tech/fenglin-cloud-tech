package com.fenglin.cloud.workbench.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos;
import com.fenglin.cloud.workbench.service.MessageCenterService;

/**
 * 消息中心接口：详情（打开即已读）、归档、订阅偏好与内部投递。
 * 列表/单条已读/全部已读由历史 WorkbenchController 承载并委托 MessageCenterService。
 */
@Tag(name = "统一工作台 · WorkbenchMessage")
@RestController
@RequestMapping({"/api/v1/workbench/messages", "/api/workbench/messages"})
public class WorkbenchMessageController {

    private final MessageCenterService messageService;

    public WorkbenchMessageController(MessageCenterService messageService) {
        this.messageService = messageService;
    }

    /**
     * 处理明细，入参依次为消息。
     *
     * @param messageId 消息
     *
     * @return 明细
     */
    @GetMapping("/{messageId}")
    @RequirePermission({"workbench:read"})
    public ApiResponse<WorkbenchDtos.Message> detail(@PathVariable String messageId) {
        return ApiResponse.ok(messageService.detail(messageId));
    }

    /**
     * 归档相关数据，入参依次为消息。
     *
     * @param messageId 消息
     *
     * @return 相关数据
     */
    @PostMapping("/{messageId}/archive")
    @RequirePermission({"workbench:read"})
    public ApiResponse<WorkbenchDtos.Message> archive(@PathVariable String messageId) {
        return ApiResponse.ok(messageService.archive(messageId, true));
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param messageId 消息
     *
     * @return 相关数据
     */
    @DeleteMapping("/{messageId}/archive")
    @RequirePermission({"workbench:read"})
    public ApiResponse<WorkbenchDtos.Message> unarchive(@PathVariable String messageId) {
        return ApiResponse.ok(messageService.archive(messageId, false));
    }

    @GetMapping("/preferences")
    @RequirePermission({"workbench:read"})
    public ApiResponse<Map<String, Object>> preferences() {
        return ApiResponse.ok(messageService.preferences());
    }

    @PutMapping("/preferences")
    @RequirePermission({"workbench:read"})
    public ApiResponse<Map<String, Object>> savePreferences(
            @Valid @RequestBody(required = false) Map<String, Object> preferences) {
        return ApiResponse.ok(messageService.savePreferences(preferences));
    }
}
