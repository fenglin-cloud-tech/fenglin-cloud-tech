package com.fenglin.cloud.oac.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.ArticleDetail;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.ArticlePage;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.ArticleRequest;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.ArticleVersion;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeCategory;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeCategoryRequest;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeComment;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeCommentRequest;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeMetaOptions;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeSpace;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeSpaceRequest;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.RejectRequest;
import com.fenglin.cloud.oac.service.OacKnowledgeService;

/**
 * 丰麟云协同·知识库对外接口，契约见 ecosystem/contracts/openapi/oac.yaml 的 knowledge 部分。
 * 权限点：oac:knowledge:read / oac:knowledge:write / oac:knowledge:publish。
 */
@Tag(name = "协同办公 · OacKnowledge")
@RestController
@RequestMapping({"/api/v1/oac", "/api/oac"})
public class OacKnowledgeController {

    private final OacKnowledgeService knowledgeService;

    public OacKnowledgeController(OacKnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    // ---------------------------------------------------------------- 元数据

    @GetMapping("/knowledge-meta/options")
    @RequirePermission({"oac:knowledge:read"})
    public ApiResponse<KnowledgeMetaOptions> metaOptions() {
        return ApiResponse.ok(knowledgeService.metaOptions());
    }

    // ---------------------------------------------------------------- 空间与分类

    @GetMapping("/knowledge-spaces")
    @RequirePermission({"oac:knowledge:read"})
    public ApiResponse<List<KnowledgeSpace>> spaces() {
        return ApiResponse.ok(knowledgeService.spaces());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/knowledge-spaces")
    @RequirePermission({"oac:knowledge:write"})
    public ApiResponse<KnowledgeSpace> createSpace(@Valid @RequestBody KnowledgeSpaceRequest request) {
        return ApiResponse.ok(knowledgeService.createSpace(request));
    }

    /**
     * 处理相关数据，入参依次为spaceId 入参。
     *
     * @param spaceId spaceId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/knowledge-spaces/{spaceId}/categories")
    @RequirePermission({"oac:knowledge:read"})
    public ApiResponse<List<KnowledgeCategory>> categories(@PathVariable String spaceId) {
        return ApiResponse.ok(knowledgeService.categories(spaceId));
    }

    @PostMapping("/knowledge-spaces/{spaceId}/categories")
    @RequirePermission({"oac:knowledge:write"})
    public ApiResponse<KnowledgeCategory> createCategory(
            @PathVariable String spaceId, @Valid @RequestBody KnowledgeCategoryRequest request) {
        return ApiResponse.ok(knowledgeService.createCategory(spaceId, request));
    }

    // ---------------------------------------------------------------- 文章

    @GetMapping("/knowledge/articles")
    @RequirePermission({"oac:knowledge:read"})
    public ApiResponse<ArticlePage> articles(@RequestParam(required = false) String spaceId,
                                             @RequestParam(required = false) String categoryId,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String visibility,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(knowledgeService.list(spaceId, categoryId, status, visibility,
                keyword, page, size));
    }

    @GetMapping("/knowledge/articles/search")
    @RequirePermission({"oac:knowledge:read"})
    public ApiResponse<ArticlePage> searchArticles(@RequestParam(required = false) String q,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(knowledgeService.search(q, page, size));
    }

    /**
     * 处理相关数据，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/knowledge/articles/{articleId}")
    @RequirePermission({"oac:knowledge:read"})
    public ApiResponse<ArticleDetail> article(@PathVariable String articleId) {
        return ApiResponse.ok(knowledgeService.detail(articleId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/knowledge/articles")
    @RequirePermission({"oac:knowledge:write"})
    public ApiResponse<ArticleDetail> createArticle(@Valid @RequestBody ArticleRequest request) {
        return ApiResponse.ok(knowledgeService.create(request));
    }

    @PutMapping("/knowledge/articles/{articleId}")
    @RequirePermission({"oac:knowledge:write"})
    public ApiResponse<ArticleDetail> updateArticle(@PathVariable String articleId,
                                                    @Valid @RequestBody ArticleRequest request) {
        return ApiResponse.ok(knowledgeService.update(articleId, request));
    }

    /**
     * 提交相关数据，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/knowledge/articles/{articleId}/submit")
    @RequirePermission({"oac:knowledge:write"})
    public ApiResponse<ArticleDetail> submitArticle(@PathVariable String articleId) {
        return ApiResponse.ok(knowledgeService.submit(articleId));
    }

    /**
     * 发布相关数据，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/knowledge/articles/{articleId}/publish")
    @RequirePermission({"oac:knowledge:publish"})
    public ApiResponse<ArticleDetail> publishArticle(@PathVariable String articleId) {
        return ApiResponse.ok(knowledgeService.publish(articleId));
    }

    @PostMapping("/knowledge/articles/{articleId}/reject")
    @RequirePermission({"oac:knowledge:publish"})
    public ApiResponse<ArticleDetail> rejectArticle(@PathVariable String articleId,
                                                    @Valid @RequestBody(required = false)
                                                    RejectRequest request) {
        return ApiResponse.ok(knowledgeService.reject(articleId, request));
    }

    /**
     * 处理相关数据，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/knowledge/articles/{articleId}/versions")
    @RequirePermission({"oac:knowledge:read"})
    public ApiResponse<List<ArticleVersion>> versions(@PathVariable String articleId) {
        return ApiResponse.ok(knowledgeService.versions(articleId));
    }

    @GetMapping("/knowledge/articles/{articleId}/versions/{versionNo}")
    @RequirePermission({"oac:knowledge:read"})
    public ApiResponse<ArticleVersion> version(@PathVariable String articleId,
                                               @PathVariable int versionNo) {
        return ApiResponse.ok(knowledgeService.version(articleId, versionNo));
    }

    // ---------------------------------------------------------------- 评论

    /**
     * 处理相关数据，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/knowledge/articles/{articleId}/comments")
    @RequirePermission({"oac:knowledge:read"})
    public ApiResponse<List<KnowledgeComment>> comments(@PathVariable String articleId) {
        return ApiResponse.ok(knowledgeService.comments(articleId));
    }

    @PostMapping("/knowledge/articles/{articleId}/comments")
    @RequirePermission({"oac:knowledge:write"})
    public ApiResponse<KnowledgeComment> comment(@PathVariable String articleId,
                                                 @Valid @RequestBody KnowledgeCommentRequest request) {
        return ApiResponse.ok(knowledgeService.comment(articleId, request));
    }
}
