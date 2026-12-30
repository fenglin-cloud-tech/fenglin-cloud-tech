package com.fenglin.cloud.ai.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.ai.dto.AiDtos.AskRequest;
import com.fenglin.cloud.ai.dto.AiDtos.AssistantAnswer;
import com.fenglin.cloud.ai.dto.AiDtos.CatalogEntry;
import com.fenglin.cloud.ai.dto.AiDtos.QuestionPage;
import com.fenglin.cloud.ai.service.AiAssistantService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 智能问答接口，契约见 ecosystem/contracts/openapi/ai.yaml。
 * 权限点：ai:assistant:ask（检索口径、提问与查看本人可见的问答记录）。
 * 答案只基于租户内数据与口径，检索不到时返回 NO_DATA。
 */
@Tag(name = "智能助手 · AiAssistant")
@RestController
@RequestMapping({"/api/v1/ai/assistant", "/api/ai/assistant"})
public class AiAssistantController {

    private final AiAssistantService assistantService;

    public AiAssistantController(AiAssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @GetMapping("/catalog")
    @RequirePermission({"ai:assistant:ask"})
    public ApiResponse<List<CatalogEntry>> catalog(@RequestParam(required = false) String category,
                                                   @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(assistantService.catalog(category, keyword));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/questions")
    @RequirePermission({"ai:assistant:ask"})
    public ApiResponse<AssistantAnswer> ask(@Valid @RequestBody AskRequest request) {
        return ApiResponse.ok(assistantService.ask(request));
    }

    @GetMapping("/questions")
    @RequirePermission({"ai:assistant:ask"})
    public ApiResponse<QuestionPage> questions(@RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(assistantService.questions(page, size));
    }

    /**
     * 处理相关数据，入参依次为questionId 入参。
     *
     * @param questionId questionId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/questions/{questionId}")
    @RequirePermission({"ai:assistant:ask"})
    public ApiResponse<AssistantAnswer> question(@PathVariable String questionId) {
        return ApiResponse.ok(assistantService.question(questionId));
    }
}
