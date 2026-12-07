package com.fenglin.intelligence.service;

import com.fenglin.intelligence.mapper.WorkbenchMapper;
import com.fenglin.intelligence.support.IntelligenceContext;
import com.fenglin.intelligence.support.Rows;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * B16 员工 AI 工作台：待办与推荐均由真实业务表派生并打分排序，不是简单拼接列表。
 */
@Service
@Transactional(readOnly = true)
public class WorkbenchService {

    private final WorkbenchMapper mapper;

    public WorkbenchService(WorkbenchMapper mapper) {
        this.mapper = mapper;
    }

    public List<Map<String, Object>> todos(Integer limit) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        int size = clamp(limit, 8);
        List<Map<String, Object>> items = new ArrayList<>();
        items.addAll(mapper.failedAgentExecutions(tenantId, userId, size));
        items.addAll(mapper.pendingInsightTasks(tenantId, userId, size));
        items.addAll(mapper.openFeedback(tenantId, userId, size));
        return rank(items, size);
    }

    public List<Map<String, Object>> recommendations(Integer limit) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        int size = clamp(limit, 8);
        List<Map<String, Object>> items = new ArrayList<>();
        items.addAll(mapper.recentConversations(tenantId, userId, size));
        items.addAll(mapper.publishedAgents(tenantId, size));
        items.addAll(mapper.knowledgeBases(tenantId, size));
        items.addAll(mapper.recentDashboards(tenantId, size));
        return rank(items, size);
    }

    private List<Map<String, Object>> rank(List<Map<String, Object>> items, int limit) {
        items.sort(Comparator
                .comparing((Map<String, Object> row) -> Rows.dec(row, "score"),
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(row -> {
                    java.time.Instant instant = Rows.instant(row, "updated_at");
                    return instant == null ? java.time.Instant.EPOCH : instant;
                }, Comparator.reverseOrder()));
        return items.size() > limit ? items.subList(0, limit) : items;
    }

    private int clamp(Integer limit, int fallback) {
        if (limit == null || limit < 1) {
            return fallback;
        }
        return Math.min(limit, 20);
    }
}
