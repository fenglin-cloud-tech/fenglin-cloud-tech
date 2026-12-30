package com.fenglin.cloud.oac;

import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

import com.fenglin.cloud.oac.OacDtos.Attachment;

/**
 * 知识库接口出参/入参：与 ecosystem/contracts/openapi/oac.yaml 的 knowledge 部分一一对应。
 */
public final class OacKnowledgeDtos {

    private OacKnowledgeDtos() {
    }

    public record KnowledgeSpace(String id, String code, String name, String description,
                                 String visibility, String visibilityLabel, String departmentId,
                                 String ownerId, String ownerName, String status,
                                 int articleCount, String createdAt, String updatedAt) {
    }

    public record KnowledgeSpaceRequest(@NotBlank String code, @NotBlank String name, String description,
                                        String visibility, String departmentId) {
    }

    public record KnowledgeCategory(String id, String spaceId, String name, int sortOrder) {
    }

    public record KnowledgeCategoryRequest(@NotBlank String name, Integer sortOrder) {
    }

    public record ArticleSummary(String id, String spaceId, String spaceName, String categoryId,
                                 String categoryName, String title, String summary,
                                 String keywords, String visibility, String visibilityLabel,
                                 String authorId, String authorName, int currentVersion,
                                 String status, String statusLabel, String publishedAt,
                                 int viewCount, String updatedAt) {
    }

    public record ArticleDetail(String id, String spaceId, String spaceName, String categoryId,
                                String categoryName, String title, String summary, String content,
                                String keywords, String visibility, String visibilityLabel,
                                String departmentId, String authorId, String authorName,
                                int currentVersion, String status, String statusLabel,
                                String publishedAt, String reviewerId, String reviewerName,
                                String reviewedAt, String rejectReason, int viewCount,
                                String createdAt, String updatedAt,
                                List<ArticleVersion> versions, List<Attachment> attachments,
                                List<KnowledgeComment> comments) {
    }

    public record ArticlePage(List<ArticleSummary> items, int total, int page, int size,
                              Map<String, Integer> statusCounts) {
    }

    public record ArticleRequest(@NotBlank String spaceId, String categoryId, @NotBlank String title, String summary,
                                 @NotBlank String content, String keywords, String visibility,
                                 String departmentId, String changeNote) {
    }

    public record ArticleVersion(int versionNo, String title, String content, String changeNote,
                                 String createdBy, String createdByName, String createdAt) {
    }

    public record KnowledgeComment(String id, String articleId, String authorId,
                                   String authorName, String content, String createdAt) {
    }

    public record KnowledgeCommentRequest(@NotBlank String content) {
    }

    public record RejectRequest(String reason) {
    }

    public record KnowledgeMetaOptions(List<Option> visibilities, List<Option> statuses,
                                       List<Option> spaceVisibilities) {
    }

    public record Option(String code, String label) {
    }
}
