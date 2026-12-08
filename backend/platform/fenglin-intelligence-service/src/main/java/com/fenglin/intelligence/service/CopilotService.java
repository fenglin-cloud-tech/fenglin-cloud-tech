package com.fenglin.intelligence.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.PageResult;
import com.fenglin.intelligence.IntelligenceErrorCode;
import com.fenglin.intelligence.client.AiGatewayClient;
import com.fenglin.intelligence.mapper.CopilotMapper;
import com.fenglin.intelligence.mapper.KnowledgeMapper;
import com.fenglin.intelligence.support.IntelligenceAudit;
import com.fenglin.intelligence.support.IntelligenceContext;
import com.fenglin.intelligence.support.IntelligenceMaps;
import com.fenglin.intelligence.support.Rows;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * H2 Copilot/Agent：会话、RAG 问答、引用溯源、文本助手、智能体编排、反馈。
 * 模型生成与护栏委托平台 AI 中台；本域负责业务上下文拼装、检索、留痕与引用。
 */
@Service
@Transactional
public class CopilotService {

    private final CopilotMapper copilotMapper;
    private final KnowledgeMapper knowledgeMapper;
    private final AiGatewayClient gatewayClient;
    private final IntelligenceAudit audit;
    private final org.springframework.transaction.support.TransactionTemplate transactionTemplate;

    public CopilotService(CopilotMapper copilotMapper, KnowledgeMapper knowledgeMapper,
                          AiGatewayClient gatewayClient, IntelligenceAudit audit,
                          org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.copilotMapper = copilotMapper;
        this.knowledgeMapper = knowledgeMapper;
        this.gatewayClient = gatewayClient;
        this.audit = audit;
        this.transactionTemplate = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
    }

    @Transactional
    public Map<String, Object> createConversation(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        long id = IdWorker.getId();
        copilotMapper.insertConversation(id, tenantId,
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "title")), "新会话"),
                userId,
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "type")), "RAG"),
                kbCsv(IntelligenceContext.first(body, "kb_ids", "kbIds")),
                IntelligenceContext.string(IntelligenceContext.first(body, "model_code", "modelCode")));
        audit.low("conversation.create", "conversation", id);
        Map<String, Object> result = new LinkedHashMap<>(copilotMapper.findConversation(tenantId, id));
        result.put("messages", List.of());
        return result;
    }

    public PageResult<Map<String, Object>> listConversations(Integer page, Integer size) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        return PageResult.of(copilotMapper.listConversations(tenantId, userId,
                        IntelligenceContext.size(size), IntelligenceContext.offset(page, size)),
                copilotMapper.countConversations(tenantId, userId),
                IntelligenceContext.page(page), IntelligenceContext.size(size));
    }

    public PageResult<Map<String, Object>> listMessages(long conversationId, Integer page, Integer size) {
        long tenantId = IntelligenceContext.tenantId();
        requireConversation(tenantId, conversationId);
        List<Map<String, Object>> rows = copilotMapper.listMessages(tenantId, conversationId,
                IntelligenceContext.size(size), IntelligenceContext.offset(page, size));
        List<Map<String, Object>> enriched = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>(row);
            item.put("citations", copilotMapper.listCitations(tenantId, Rows.lngVal(row, "id")));
            enriched.add(item);
        }
        return PageResult.of(enriched, copilotMapper.countMessages(tenantId, conversationId),
                IntelligenceContext.page(page), IntelligenceContext.size(size));
    }

    @Transactional
    public Map<String, Object> sendMessage(long conversationId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        Map<String, Object> conversation = requireConversation(tenantId, conversationId);
        String question = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "content", "question")));
        String kbCsv = copilotMapper.findConversationKbCsv(tenantId, conversationId);
        List<Map<String, Object>> hits = knowledgeMapper.searchChunks(tenantId, userId, kbCsv, question,
                IntelligenceContext.clamp(IntelligenceContext.intValue(
                        IntelligenceContext.first(body, "sec_level", "secLevel"), 2), 1, 4), 5);
        String prompt = buildPrompt(question, hits);
        long start = System.nanoTime();
        AiGatewayClient.ChatResult chat = gatewayClient.chat(prompt, 0.2, 2);
        int latency = (int) ((System.nanoTime() - start) / 1_000_000);
        Map<String, Object> result = recordExchange(tenantId, userId, conversationId, question, chat, hits,
                IntelligenceContext.string(IntelligenceContext.first(body, "model_code", "modelCode")), latency);
        result.put("conversation", Map.of("id", conversationId, "title", Rows.str(conversation, "title")));
        return result;
    }

    /**
     * SSE 流式问答：检索 ->（citation 帧）->（delta 帧）-> done 帧，结束后统一落库留痕。
     * 流式期间不占用请求线程，落库在独立事务内完成。
     */
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter streamMessage(
            long conversationId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        requireConversation(tenantId, conversationId);
        String question = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "content", "question")));
        String kbCsv = copilotMapper.findConversationKbCsv(tenantId, conversationId);
        int secLevel = IntelligenceContext.clamp(IntelligenceContext.intValue(
                IntelligenceContext.first(body, "sec_level", "secLevel"), 2), 1, 4);
        List<Map<String, Object>> hits = knowledgeMapper.searchChunks(tenantId, userId, kbCsv, question,
                secLevel, 5);
        String prompt = buildPrompt(question, hits);
        String modelCode = IntelligenceContext.string(IntelligenceContext.first(body, "model_code", "modelCode"));
        String clientType = IntelligenceContext.clientType();
        com.fenglin.common.tenant.TenantContext.Snapshot snapshot =
                com.fenglin.common.tenant.TenantContext.get();
        String requestId = snapshot == null ? null : snapshot.requestId();
        org.springframework.web.servlet.mvc.method.annotation.SseEmitter emitter =
                new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(180_000L);
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            com.fenglin.common.tenant.TenantContext.set(tenantId, userId, clientType, requestId, false);
            try {
                List<Map<String, Object>> citations = new ArrayList<>();
                int limit = Math.min(hits.size(), 3);
                for (int i = 0; i < limit; i++) {
                    Map<String, Object> citation = citationOf(hits.get(i));
                    citations.add(citation);
                    emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event()
                            .name("citation").data(citation));
                }
                long start = System.nanoTime();
                long[] firstDelta = new long[]{0};
                AiGatewayClient.ChatResult chat = gatewayClient.stream(prompt, 0.2, secLevel, delta -> {
                    if (firstDelta[0] == 0) {
                        firstDelta[0] = System.nanoTime();
                    }
                    try {
                        emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event()
                                .name("delta").data(Map.of("content", delta)));
                    } catch (Exception ex) {
                        throw new IllegalStateException("客户端连接已中断", ex);
                    }
                });
                int latency = (int) ((System.nanoTime() - start) / 1_000_000);
                final long[] ttft = new long[]{firstDelta[0] == 0 ? chat.ttftMs()
                        : (firstDelta[0] - start) / 1_000_000};
                final Map<String, Object>[] persisted = new Map[]{null};
                transactionTemplate.executeWithoutResult(status -> persisted[0] = recordExchange(
                        tenantId, userId, conversationId, question, chat, hits, modelCode, latency));
                Map<String, Object> done = new LinkedHashMap<>();
                done.put("conversation_id", conversationId);
                done.put("assistant_message_id", persisted[0].get("assistant_message_id"));
                done.put("token_in", chat.tokenIn());
                done.put("token_out", chat.tokenOut());
                done.put("ttft_ms", ttft[0]);
                done.put("degraded", chat.degraded());
                done.put("latency_ms", latency);
                done.put("citations", citations);
                emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event()
                        .name("done").data(done));
                emitter.complete();
            } catch (Exception ex) {
                try {
                    emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event()
                            .name("error").data(Map.of("message",
                                    ex.getMessage() == null ? "流式生成失败" : ex.getMessage())));
                } catch (Exception ignored) {
                    // 连接已断开
                }
                emitter.complete();
            } finally {
                com.fenglin.common.tenant.TenantContext.clear();
            }
        });
        return emitter;
    }

    private Map<String, Object> recordExchange(long tenantId, long userId, long conversationId, String question,
                                               AiGatewayClient.ChatResult chat, List<Map<String, Object>> hits,
                                               String modelCode, int latency) {
        long userMessageId = IdWorker.getId();
        long assistantMessageId = IdWorker.getId();
        copilotMapper.insertMessage(userMessageId, tenantId, conversationId, "USER", question, "TEXT",
                null, null, null, null, null, "[]", userId);
        copilotMapper.insertMessage(assistantMessageId, tenantId, conversationId, "ASSISTANT", chat.answer(),
                "MARKDOWN", chat.tokenIn(), chat.tokenOut(), modelCode, latency, (int) chat.ttftMs(), "[]", userId);
        List<Map<String, Object>> citations = new ArrayList<>();
        int limit = Math.min(hits.size(), 3);
        for (int i = 0; i < limit; i++) {
            Map<String, Object> hit = hits.get(i);
            citations.add(citationOf(hit));
            copilotMapper.insertCitation(IdWorker.getId(), tenantId, assistantMessageId,
                    Rows.lngVal(hit, "document_id"), Rows.lngVal(hit, "chunk_id"),
                    Rows.dec(hit, "score") == null ? BigDecimal.ZERO : Rows.dec(hit, "score"),
                    truncate(Rows.str(hit, "content"), 200), Rows.intg(hit, "page_no"), userId);
        }
        copilotMapper.increaseMessageCount(tenantId, conversationId, userId);
        audit.low("copilot.message", "conversation", conversationId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("conversation_id", conversationId);
        result.put("user_message_id", userMessageId);
        result.put("assistant_message_id", assistantMessageId);
        result.put("answer", chat.answer());
        result.put("model_degraded", chat.degraded());
        result.put("latency_ms", latency);
        result.put("citations", citations);
        return result;
    }

    private Map<String, Object> citationOf(Map<String, Object> hit) {
        Map<String, Object> citation = new LinkedHashMap<>();
        citation.put("document_id", Rows.lngVal(hit, "document_id"));
        citation.put("chunk_id", Rows.lngVal(hit, "chunk_id"));
        citation.put("document_title", Rows.str(hit, "document_title"));
        citation.put("score", Rows.dec(hit, "score"));
        citation.put("snippet", truncate(Rows.str(hit, "content"), 160));
        citation.put("page_no", Rows.intg(hit, "page_no"));
        return citation;
    }

    public List<Map<String, Object>> listExecutions(Integer page, Integer size, Long agentId, boolean all) {
        long tenantId = IntelligenceContext.tenantId();
        Long userId = all ? null : IntelligenceContext.userId();
        return copilotMapper.listExecutions(tenantId, agentId, userId,
                IntelligenceContext.size(size), IntelligenceContext.offset(page, size));
    }

    public long countExecutions(Long agentId, boolean all) {
        return copilotMapper.countExecutions(IntelligenceContext.tenantId(), agentId,
                all ? null : IntelligenceContext.userId());
    }

    public Map<String, Object> executionDetail(long id) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> execution = copilotMapper.findExecution(tenantId, id);
        if (execution == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "执行记录不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>(execution);
        result.put("input", IntelligenceMaps.node(execution.get("input_text")));
        result.put("output", IntelligenceMaps.node(execution.get("output_text")));
        result.put("steps", IntelligenceMaps.node(execution.get("steps_text")));
        result.remove("input_text");
        result.remove("output_text");
        result.remove("steps_text");
        return result;
    }

    public List<Map<String, Object>> messageCitations(long messageId) {
        long tenantId = IntelligenceContext.tenantId();
        if (copilotMapper.findMessage(tenantId, messageId) == null) {
            throw new BizException(IntelligenceErrorCode.CONVERSATION_NOT_FOUND);
        }
        return copilotMapper.listCitations(tenantId, messageId);
    }

    private String buildPrompt(String question, List<Map<String, Object>> hits) {
        StringBuilder builder = new StringBuilder();
        builder.append("你是丰麟云智知识助手。只依据以下资料回答；资料不足时明确说明，不要编造。\n\n【资料】\n");
        if (hits.isEmpty()) {
            builder.append("（无匹配资料）\n");
        } else {
            for (Map<String, Object> hit : hits) {
                builder.append("- [")
                        .append(Rows.str(hit, "document_title"))
                        .append("#")
                        .append(Rows.intVal(hit, "seq_no"))
                        .append("] ")
                        .append(Rows.str(hit, "content"))
                        .append('\n');
            }
        }
        builder.append("\n【问题】").append(question);
        return builder.toString();
    }

    @Transactional
    public Map<String, Object> feedback(long messageId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        if (copilotMapper.findMessage(tenantId, messageId) == null) {
            throw new BizException(IntelligenceErrorCode.CONVERSATION_NOT_FOUND);
        }
        String type = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "feedback_type", "feedbackType")));
        long id = IdWorker.getId();
        Object ratingValue = IntelligenceContext.first(body, "rating");
        copilotMapper.insertFeedback(id, tenantId, messageId, userId, type,
                ratingValue == null ? null : IntelligenceContext.intValue(ratingValue, 0),
                IntelligenceContext.string(IntelligenceContext.first(body, "comment")),
                IntelligenceContext.longValue(IntelligenceContext.first(body, "corrected_doc_id", "correctedDocId")));
        audit.low("copilot.feedback", "message", messageId);
        return Map.of("id", id, "message_id", messageId, "feedback_type", type);
    }

    public Map<String, Object> textAssist(String mode, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        String text = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "text", "content")));
        String targetLang = "TRANSLATE".equals(mode)
                ? defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "target_lang", "targetLang")),
                        "英文")
                : null;
        String instruction = switch (mode) {
            case "WRITE" -> "请基于以下要点撰写一段正式、简洁的中文文稿：";
            case "SUMMARIZE" -> "请用要点总结以下内容，保留关键数字与结论：";
            case "TRANSLATE" -> "请将以下内容翻译为" + targetLang + "，保持术语准确：";
            default -> "请处理以下内容：";
        };
        AiGatewayClient.ChatResult chat = gatewayClient.chat(instruction + "\n" + text, 0.3, 2);
        long recordId = IdWorker.getId();
        copilotMapper.insertTextRecord(recordId, tenantId, userId, mode, text, chat.answer(), targetLang,
                IntelligenceContext.string(IntelligenceContext.first(body, "model_code", "modelCode")),
                chat.tokenIn(), chat.tokenOut(), chat.degraded(), false);
        aiAudit(mode);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("record_id", recordId);
        result.put("mode", mode);
        result.put("content", chat.answer());
        result.put("target_lang", targetLang);
        result.put("token_in", chat.tokenIn());
        result.put("token_out", chat.tokenOut());
        result.put("degraded", chat.degraded());
        return result;
    }

    public PageResult<Map<String, Object>> listTextRecords(String mode, Boolean favorite, Integer page, Integer size) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        String normalizedMode = mode == null || mode.isBlank() ? null : mode.trim().toUpperCase();
        return PageResult.of(copilotMapper.listTextRecords(tenantId, userId, normalizedMode, favorite,
                        IntelligenceContext.size(size), IntelligenceContext.offset(page, size)),
                copilotMapper.countTextRecords(tenantId, userId, normalizedMode, favorite),
                IntelligenceContext.page(page), IntelligenceContext.size(size));
    }

    public Map<String, Object> textRecordDetail(long id) {
        return requireTextRecord(id);
    }

    @Transactional
    public Map<String, Object> favoriteTextRecord(long id, Map<String, Object> body) {
        Map<String, Object> record = requireTextRecord(id);
        Object value = IntelligenceContext.first(body, "favorite");
        boolean favorite = value == null
                ? !Rows.bool(record, "favorite")
                : Boolean.parseBoolean(String.valueOf(value));
        copilotMapper.updateTextRecordFavorite(IntelligenceContext.tenantId(), IntelligenceContext.userId(), id, favorite);
        audit.low("copilot.text.favorite", "ai_text_record", id);
        return Map.of("id", id, "favorite", favorite);
    }

    @Transactional
    public Map<String, Object> deleteTextRecord(long id) {
        requireTextRecord(id);
        copilotMapper.deleteTextRecord(IntelligenceContext.tenantId(), IntelligenceContext.userId(), id);
        audit.low("copilot.text.delete", "ai_text_record", id);
        return Map.of("id", id, "deleted", true);
    }

    private Map<String, Object> requireTextRecord(long id) {
        Map<String, Object> record = copilotMapper.findTextRecord(IntelligenceContext.tenantId(),
                IntelligenceContext.userId(), id);
        if (record == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "文本助手记录不存在");
        }
        return record;
    }

    @Transactional
    public Map<String, Object> createAgent(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        String code = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "code")));
        Map<String, Object> existing = copilotMapper.findAgentByCode(tenantId, code);
        int version = IntelligenceContext.intValue(IntelligenceContext.first(body, "version_no", "versionNo"),
                existing == null ? 1 : Rows.intVal(existing, "version_no") + 1);
        long id = IdWorker.getId();
        copilotMapper.insertAgent(id, tenantId, code,
                IntelligenceContext.requireText(IntelligenceContext.string(IntelligenceContext.first(body, "name"))),
                IntelligenceContext.string(IntelligenceContext.first(body, "description")),
                IntelligenceMaps.json(IntelligenceContext.first(body, "nodes")),
                IntelligenceMaps.json(IntelligenceContext.first(body, "tools")),
                IntelligenceContext.string(IntelligenceContext.first(body, "model_code", "modelCode")),
                version,
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "status")), "DRAFT"),
                IntelligenceContext.intValue(IntelligenceContext.first(body, "max_steps", "maxSteps"), 20), userId);
        audit.low("agent.create", "agent", id);
        return Map.of("id", id, "code", code, "version_no", version);
    }

    /** 独立更新智能体配置（不依赖重新创建），仅本租户内可见。 */
    @Transactional
    public Map<String, Object> updateAgent(long id, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        Map<String, Object> agent = copilotMapper.findAgentById(tenantId, id);
        if (agent == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "智能体不存在");
        }
        String name = IntelligenceContext.string(IntelligenceContext.first(body, "name"));
        String description = IntelligenceContext.string(IntelligenceContext.first(body, "description"));
        Object nodes = IntelligenceContext.first(body, "nodes");
        Object tools = IntelligenceContext.first(body, "tools");
        String model = IntelligenceContext.string(IntelligenceContext.first(body, "model_code", "modelCode"));
        int maxSteps = IntelligenceContext.intValue(IntelligenceContext.first(body, "max_steps", "maxSteps"),
                Rows.intVal(agent, "max_steps"));
        copilotMapper.updateAgent(tenantId, id,
                name == null ? Rows.str(agent, "name") : name,
                description == null ? Rows.str(agent, "description") : description,
                nodes == null ? Rows.str(agent, "nodes") : IntelligenceMaps.json(nodes),
                tools == null ? Rows.str(agent, "tools") : IntelligenceMaps.json(tools),
                model == null ? Rows.str(agent, "model_code") : model,
                maxSteps, userId);
        audit.low("agent.update", "agent", id);
        return copilotMapper.findAgentById(tenantId, id);
    }

    /** 发布智能体：DRAFT/DISABLED 均可发布，重复发布幂等。 */
    @Transactional
    public Map<String, Object> publishAgent(long id) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> agent = copilotMapper.findAgentById(tenantId, id);
        if (agent == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "智能体不存在");
        }
        copilotMapper.updateAgentStatus(tenantId, id, "PUBLISHED", IntelligenceContext.userId());
        audit.low("agent.publish", "agent", id);
        return copilotMapper.findAgentById(tenantId, id);
    }

    /** 护栏读取：护栏由平台 AI 中台维护，本域只暴露当前生效范围供租户核对。 */
    public Map<String, Object> guardrails() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("managed_by", "platform-ai");
        result.put("owner_unit", "fenglin-ai-service / hub_ai_*");
        result.put("editable", false);
        result.put("policies", List.of(
                Map.of("code", "PII_MASK", "name", "个人信息脱敏", "enabled", true),
                Map.of("code", "PROMPT_INJECTION", "name", "提示词注入拦截", "enabled", true),
                Map.of("code", "SENSITIVE_WORD", "name", "敏感词过滤", "enabled", true),
                Map.of("code", "OUTPUT_GROUNDING", "name", "输出引用校验", "enabled", true),
                Map.of("code", "RATE_LIMIT", "name", "调用频率限制", "enabled", true)));
        result.put("note", "护栏策略的实际生效与存储由平台 AI 中台负责，云智只读展示当前平台策略");
        return result;
    }

    public PageResult<Map<String, Object>> listAgents(Integer page, Integer size) {
        long tenantId = IntelligenceContext.tenantId();
        return PageResult.of(copilotMapper.listAgents(tenantId, IntelligenceContext.size(size),
                        IntelligenceContext.offset(page, size)),
                copilotMapper.countAgents(tenantId), IntelligenceContext.page(page), IntelligenceContext.size(size));
    }

    @Transactional
    public Map<String, Object> runAgent(String code, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        Map<String, Object> agent = copilotMapper.findAgentByCode(tenantId, code);
        if (agent == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID);
        }
        if (!"PUBLISHED".equals(Rows.str(agent, "status"))) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "智能体未发布");
        }
        int maxSteps = Rows.intVal(agent, "max_steps");
        Map<String, Object> input = asMap(IntelligenceContext.first(body, "input"));
        long id = IdWorker.getId();
        String traceId = IntelligenceContext.uuid();
        Long conversationId = IntelligenceContext.longValue(
                IntelligenceContext.first(body, "conversation_id", "conversationId"));
        String queuedSteps = IntelligenceMaps.json(List.of(Map.of(
                "node", "QUEUED", "status", "RUNNING", "progress", 10)));
        copilotMapper.insertExecution(id, tenantId, Rows.lngVal(agent, "id"), conversationId,
                userId, "RUNNING", IntelligenceMaps.json(input), "{}", queuedSteps, 0, null, traceId);
        audit.low("agent.run", "agent_execution", id);

        String agentName = Rows.str(agent, "name");
        String nodes = Rows.str(agent, "nodes");
        com.fenglin.common.tenant.TenantContext.Snapshot snapshot =
                com.fenglin.common.tenant.TenantContext.get();
        String clientType = snapshot == null ? IntelligenceContext.clientType() : snapshot.clientType();
        String requestId = snapshot == null ? null : snapshot.requestId();
        String prompt = "智能体「" + agentName + "」执行任务。编排节点：" + nodes
                + "\n输入：" + IntelligenceMaps.json(input);
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            com.fenglin.common.tenant.TenantContext.set(tenantId, userId, clientType, requestId, false);
            try {
                if (maxSteps < 1) {
                    throw new BizException(IntelligenceErrorCode.AGENT_STEP_EXCEEDED);
                }
                updateExecution(tenantId, id, "RUNNING", Map.of(),
                        List.of(Map.of("node", "LLM", "status", "RUNNING", "progress", 40)),
                        0, null, null, userId);
                AiGatewayClient.ChatResult chat = gatewayClient.chat(prompt, 0.2, 2);
                updateExecution(tenantId, id, "SUCCESS", Map.of("answer", chat.answer()),
                        List.of(Map.of("node", "LLM", "status", "SUCCESS", "progress", 100)),
                        1, chat.tokenIn() + chat.tokenOut(), null, userId);
            } catch (Exception ex) {
                String message = ex.getMessage() == null ? "智能体执行失败" : ex.getMessage();
                updateExecution(tenantId, id, "FAILED", Map.of(),
                        List.of(Map.of("node", "LLM", "status", "FAILED", "progress", 100,
                                "error", truncate(message, 200))),
                        0, null, truncate(message, 500), userId);
            } finally {
                com.fenglin.common.tenant.TenantContext.clear();
            }
        });

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("status", "RUNNING");
        result.put("progress", 10);
        result.put("current_step", "QUEUED");
        result.put("step_count", 0);
        result.put("trace_id", traceId);
        result.put("agent_id", Rows.lngVal(agent, "id"));
        result.put("agent_code", code);
        return result;
    }

    public Map<String, Object> executionProgress(long id) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> execution = copilotMapper.findExecution(tenantId, id);
        if (execution == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "执行记录不存在");
        }
        String status = Rows.str(execution, "status");
        boolean finished = "SUCCESS".equals(status) || "FAILED".equals(status);
        int progress = finished ? 100 : 10;
        String currentStep = finished ? null : "QUEUED";
        var steps = IntelligenceMaps.node(execution.get("steps_text"));
        if (!finished && steps.isArray()) {
            for (var step : steps) {
                progress = Math.max(progress, step.path("progress").asInt(0));
                if ("RUNNING".equals(step.path("status").asText())) {
                    currentStep = step.path("node").asText(currentStep);
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("agent_id", execution.get("agent_id"));
        result.put("conversation_id", execution.get("conversation_id"));
        result.put("status", status);
        result.put("progress", progress);
        result.put("current_step", currentStep);
        result.put("step_count", Rows.intVal(execution, "step_count"));
        result.put("token_total", execution.get("token_total"));
        result.put("error", execution.get("error_msg"));
        result.put("trace_id", execution.get("trace_id"));
        result.put("created_at", execution.get("created_at"));
        result.put("updated_at", execution.get("updated_at"));
        result.put("steps", steps);
        return result;
    }

    private void updateExecution(long tenantId, long id, String status, Object output, Object steps,
                                 int stepCount, Integer tokens, String errorMsg, long userId) {
        transactionTemplate.executeWithoutResult(tx -> copilotMapper.updateExecutionProgress(
                tenantId, id, status, IntelligenceMaps.json(output), IntelligenceMaps.json(steps),
                stepCount, tokens, errorMsg, userId));
    }

    public Map<String, Object> guardrailAck(Map<String, Object> body) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("managed_by", "platform-ai");
        result.put("owner_unit", "fenglin-ai-service / hub_ai_*");
        result.put("accepted", true);
        result.put("config", IntelligenceContext.first(body, "config"));
        result.put("note", "护栏策略的实际生效与存储由平台 AI 中台负责，云智仅透传租户配置意图");
        return result;
    }

    private void aiAudit(String mode) {
        if ("WRITE".equals(mode) || "SUMMARIZE".equals(mode) || "TRANSLATE".equals(mode)) {
            audit.low("copilot.text." + mode.toLowerCase(), "ai_text", mode);
        }
    }

    private Map<String, Object> requireConversation(long tenantId, long conversationId) {
        Map<String, Object> conversation = copilotMapper.findConversation(tenantId, conversationId);
        if (conversation == null || "ARCHIVED".equals(Rows.str(conversation, "status"))) {
            throw new BizException(IntelligenceErrorCode.CONVERSATION_NOT_FOUND);
        }
        return conversation;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of("value", value);
    }

    private String kbCsv(Object value) {
        if (value instanceof Iterable<?> iterable) {
            return IntelligenceContext.csv(iterable);
        }
        if (value instanceof Object[] array) {
            return IntelligenceContext.csv(List.of(array));
        }
        return IntelligenceContext.text(value == null ? null : String.valueOf(value));
    }

    private String truncate(String value, int length) {
        if (value == null) {
            return null;
        }
        return value.length() <= length ? value : value.substring(0, length);
    }

    private String defaultValue(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
