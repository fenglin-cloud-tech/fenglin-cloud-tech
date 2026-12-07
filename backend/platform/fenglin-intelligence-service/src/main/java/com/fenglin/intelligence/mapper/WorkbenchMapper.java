package com.fenglin.intelligence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * B16 员工 AI 工作台：从真实业务表派生待办与推荐，分数/理由在 SQL 内计算。
 */
@Mapper
public interface WorkbenchMapper {

    @Select("""
            SELECT e.id, 'AGENT_EXECUTION_FAILED' AS item_type,
                   COALESCE(a.name, '智能体执行') || ' 执行失败' AS title,
                   COALESCE(e.error_msg, '执行失败，请检查输入或重试') AS description,
                   e.status, 'AGENT_EXECUTION' AS ref_type, e.id AS ref_id,
                   ROUND((0.98 - LEAST(0.15,
                       EXTRACT(EPOCH FROM (now() - e.updated_at)) / 86400.0 * 0.01))::numeric, 4) AS score,
                   '你触发的智能体执行失败，需要处理' AS reason,
                   e.updated_at
              FROM ai_agent_execution e
              LEFT JOIN ai_agent_definition a ON a.id = e.agent_id
             WHERE e.tenant_id = #{tenantId} AND e.trigger_user_id = #{userId}
               AND e.status = 'FAILED' AND e.deleted = 0
             ORDER BY e.updated_at DESC LIMIT #{limit}
            """)
    List<Map<String, Object>> failedAgentExecutions(@Param("tenantId") long tenantId,
                                                    @Param("userId") long userId,
                                                    @Param("limit") int limit);

    @Select("""
            SELECT t.id, 'INSIGHT_TASK' AS item_type, t.name AS title,
                   t.target_type || ' / ' || t.trigger_type AS description,
                   t.status, 'INSIGHT_TASK' AS ref_type, t.id AS ref_id,
                   ROUND((CASE t.status WHEN 'FAILED' THEN 0.92 WHEN 'RUNNING' THEN 0.84 ELSE 0.76 END
                       - LEAST(0.12, EXTRACT(EPOCH FROM (now() - t.updated_at)) / 86400.0 * 0.008))::numeric, 4) AS score,
                   CASE t.status WHEN 'FAILED' THEN '洞察任务失败，需要重跑'
                                 WHEN 'RUNNING' THEN '洞察任务运行中，关注结果'
                                 ELSE '洞察任务待触发' END AS reason,
                   t.updated_at
              FROM ai_insight_task t
             WHERE t.tenant_id = #{tenantId} AND t.created_by = #{userId}
               AND t.status IN ('PENDING', 'RUNNING', 'FAILED') AND t.deleted = 0
             ORDER BY t.updated_at DESC LIMIT #{limit}
            """)
    List<Map<String, Object>> pendingInsightTasks(@Param("tenantId") long tenantId,
                                                  @Param("userId") long userId,
                                                  @Param("limit") int limit);

    @Select("""
            SELECT f.id, 'QA_FEEDBACK_OPEN' AS item_type,
                   '待复核问答 #' || f.message_id AS title,
                   COALESCE(f.comment, '对回答点了不满意，尚未提交纠正') AS description,
                   'OPEN' AS status, 'QA_FEEDBACK' AS ref_type, f.id AS ref_id,
                   ROUND((0.9 - LEAST(0.15,
                       EXTRACT(EPOCH FROM (now() - f.updated_at)) / 86400.0 * 0.01))::numeric, 4) AS score,
                   '你标记了不满意的回答，可补充纠正以优化召回' AS reason,
                   f.updated_at
              FROM ai_qa_feedback f
             WHERE f.tenant_id = #{tenantId} AND f.user_id = #{userId}
               AND f.feedback_type = 'DISLIKE' AND f.corrected_doc_id IS NULL AND f.deleted = 0
             ORDER BY f.updated_at DESC LIMIT #{limit}
            """)
    List<Map<String, Object>> openFeedback(@Param("tenantId") long tenantId,
                                           @Param("userId") long userId,
                                           @Param("limit") int limit);

    @Select("""
            SELECT c.id, 'CONVERSATION_CONTINUE' AS item_type, c.title,
                   c.type || ' · ' || c.message_count || ' 条消息' AS description,
                   c.status, 'CONVERSATION' AS ref_type, c.id AS ref_id,
                   ROUND((0.72 + LEAST(0.15, c.message_count * 0.01)
                       + GREATEST(0, 0.08 - EXTRACT(EPOCH FROM (now() - c.updated_at)) / 86400.0 * 0.01))::numeric, 4) AS score,
                   '最近活跃的会话，可继续追问' AS reason,
                   c.updated_at
              FROM ai_conversation c
             WHERE c.tenant_id = #{tenantId} AND c.user_id = #{userId}
               AND c.status = 'ACTIVE' AND c.deleted = 0
             ORDER BY c.updated_at DESC LIMIT #{limit}
            """)
    List<Map<String, Object>> recentConversations(@Param("tenantId") long tenantId,
                                                  @Param("userId") long userId,
                                                  @Param("limit") int limit);

    @Select("""
            SELECT a.id, 'AGENT_PUBLISHED' AS item_type, a.name AS title,
                   COALESCE(a.description, a.code) AS description,
                   a.status, 'AGENT' AS ref_type, a.id AS ref_id,
                   0.70::numeric AS score,
                   '已发布的智能体，可直接发起执行' AS reason,
                   a.updated_at
              FROM ai_agent_definition a
             WHERE a.tenant_id = #{tenantId} AND a.status = 'PUBLISHED' AND a.deleted = 0
             ORDER BY a.updated_at DESC LIMIT #{limit}
            """)
    List<Map<String, Object>> publishedAgents(@Param("tenantId") long tenantId,
                                              @Param("limit") int limit);

    @Select("""
            SELECT k.id, 'KNOWLEDGE_BASE' AS item_type, k.name AS title,
                   k.code || ' · ' || cnt.doc_count || ' 篇文档' AS description,
                   k.status, 'KNOWLEDGE_BASE' AS ref_type, k.id AS ref_id,
                   ROUND((0.6 + LEAST(0.15, cnt.doc_count * 0.01))::numeric, 4) AS score,
                   '文档较多的知识库，适合作为问答检索范围' AS reason,
                   k.updated_at
              FROM ai_knowledge_base k
              JOIN (SELECT knowledge_base_id AS kb_id, count(1) AS doc_count FROM ai_document
                     WHERE tenant_id = #{tenantId} AND deleted = 0 GROUP BY knowledge_base_id) cnt
                ON cnt.kb_id = k.id
             WHERE k.tenant_id = #{tenantId} AND k.status = 'ENABLED' AND k.deleted = 0
             ORDER BY cnt.doc_count DESC, k.updated_at DESC LIMIT #{limit}
            """)
    List<Map<String, Object>> knowledgeBases(@Param("tenantId") long tenantId,
                                             @Param("limit") int limit);

    @Select("""
            SELECT d.id, 'DASHBOARD' AS item_type, d.name AS title,
                   d.code || ' · ' || d.status AS description,
                   d.status, 'DASHBOARD' AS ref_type, d.id AS ref_id,
                   ROUND((0.55 + GREATEST(0, 0.1 - EXTRACT(EPOCH FROM (now() - d.updated_at)) / 86400.0 * 0.01))::numeric, 4) AS score,
                   '最近更新的数据看板' AS reason,
                   d.updated_at
              FROM ai_dashboard d
             WHERE d.tenant_id = #{tenantId} AND d.deleted = 0
             ORDER BY d.updated_at DESC LIMIT #{limit}
            """)
    List<Map<String, Object>> recentDashboards(@Param("tenantId") long tenantId,
                                               @Param("limit") int limit);
}
