package com.fenglin.intelligence.web;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.core.ApiResponse;
import com.fenglin.intelligence.mapper.KnowledgeMapper;
import com.fenglin.intelligence.support.IntelligenceContext;
import com.fenglin.intelligence.support.Rows;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PLAT-26 二期 / AI-16：云智域内部检索导出与向量索引元数据。
 * 只暴露检索所需字段（doc_id/title/content/secret_level），租户内只读；
 * 支持 id 游标全量导出与 (updated_at, id) 复合游标增量导出。
 * 向量版本写入既有 {@code ai_vector_index_meta}，供 search-service 维护增量游标与对账结果。
 * 网关只路由 /api/intelligence/v1/**，本接口供 search-service 内部拉取。
 */
@RestController
public class InternalSearchExportController {

    private static final int DEFAULT_LIMIT = 200;
    private static final int MAX_LIMIT = 500;
    private static final String HOST_PRODUCT = "intelligence";
    private static final String DEFAULT_STATUS = "READY";

    private final KnowledgeMapper knowledgeMapper;
    private final ObjectMapper objectMapper;

    public InternalSearchExportController(KnowledgeMapper knowledgeMapper, ObjectMapper objectMapper) {
        this.knowledgeMapper = knowledgeMapper;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/internal/search-export")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> export(
            @RequestParam(required = false) Long cursor,
            @RequestParam(name = "updated_after", required = false) String updatedAfter,
            @RequestParam(name = "after_id", required = false) Long afterId,
            @RequestParam(defaultValue = "200") Integer limit) {
        long tenantId = IntelligenceContext.tenantId();
        int size = Math.min(Math.max(limit == null ? DEFAULT_LIMIT : limit, 1), MAX_LIMIT);
        String afterUpdatedAt = updatedAfter == null || updatedAfter.isBlank() ? null : updatedAfter.trim();
        long after = afterId == null ? 0L : afterId;
        List<Map<String, Object>> rows;
        if (afterUpdatedAt == null) {
            after = cursor == null ? 0L : cursor;
            rows = knowledgeMapper.exportSearchChunks(tenantId, after, size);
        } else {
            rows = knowledgeMapper.exportSearchChunksIncremental(tenantId, afterUpdatedAt, after, size);
        }
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            String title = Rows.str(row, "title");
            String section = Rows.str(row, "section_path");
            if (section != null && !section.isBlank()) {
                title = (title == null ? "" : title) + " · " + section;
            }
            items.add(doc(Rows.lngVal(row, "chunk_id"), Rows.lngVal(row, "knowledge_base_id"), title,
                    Rows.str(row, "content"), Rows.intVal(row, "sec_level"),
                    Rows.str(row, "updated_at")));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("next_cursor", rows.isEmpty() ? after : Rows.lngVal(rows.get(rows.size() - 1), "chunk_id"));
        result.put("next_updated_at", rows.isEmpty()
                ? afterUpdatedAt : Rows.str(rows.get(rows.size() - 1), "updated_at"));
        result.put("has_more", rows.size() == size);
        return ApiResponse.success(result);
    }

    @GetMapping("/internal/vector-index-meta")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> vectorIndexMeta(@RequestParam("collection_name") String collectionName) {
        long tenantId = IntelligenceContext.tenantId();
        return ApiResponse.success(toMetaView(knowledgeMapper.findVectorIndexMeta(tenantId, collectionName)));
    }

    @PostMapping("/internal/vector-index-meta")
    @Transactional
    public ApiResponse<Map<String, Object>> upsertVectorIndexMeta(
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestBody Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        String collectionName = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "collection_name", "collectionName")));
        String hostProduct = IntelligenceContext.string(
                IntelligenceContext.first(body, "host_product", "hostProduct"));
        String embeddingModel = IntelligenceContext.string(
                IntelligenceContext.first(body, "embedding_model", "embeddingModel"));
        int dimension = IntelligenceContext.intValue(
                IntelligenceContext.first(body, "dimension"), 0);
        Long vectorCountValue = IntelligenceContext.longValue(
                IntelligenceContext.first(body, "vector_count", "vectorCount"));
        long vectorCount = vectorCountValue == null ? 0L : vectorCountValue;
        String status = IntelligenceContext.string(IntelligenceContext.first(body, "status"));
        Object params = IntelligenceContext.first(body, "index_params", "indexParams");
        knowledgeMapper.upsertVectorIndexMeta(IdWorker.getId(), tenantId,
                hostProduct == null ? HOST_PRODUCT : hostProduct, collectionName,
                embeddingModel == null ? "" : embeddingModel, Math.max(dimension, 0),
                json(params), vectorCount, status == null ? DEFAULT_STATUS : status,
                userId == null ? 0L : userId);
        return ApiResponse.success(toMetaView(
                knowledgeMapper.findVectorIndexMeta(tenantId, collectionName)));
    }

    private Map<String, Object> toMetaView(Map<String, Object> row) {
        if (row == null) {
            return null;
        }
        Map<String, Object> view = new LinkedHashMap<>(row);
        Object params = row.get("index_params");
        if (params instanceof String text) {
            try {
                view.put("index_params", text.isBlank() ? Map.of() : objectMapper.readValue(text, Map.class));
            } catch (JsonProcessingException ex) {
                view.put("index_params", Map.of());
            }
        }
        return view;
    }

    private String json(Object value) {
        if (value == null) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private Map<String, Object> doc(Long chunkId, long knowledgeBaseId, String title, String content,
                                    int secretLevel, String updatedAt) {
        String docId = "ai-chunk:" + chunkId;
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("doc_id", docId);
        doc.put("chunk_id", chunkId);
        doc.put("knowledge_base_id", knowledgeBaseId);
        doc.put("title", title == null || title.isBlank() ? docId : title);
        doc.put("content", content == null ? "" : content);
        doc.put("secret_level", secretLevel);
        doc.put("updated_at", updatedAt);
        return doc;
    }
}
