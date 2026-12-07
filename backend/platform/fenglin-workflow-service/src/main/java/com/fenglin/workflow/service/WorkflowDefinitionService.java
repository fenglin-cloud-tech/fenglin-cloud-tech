package com.fenglin.workflow.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.workflow.mapper.WorkflowDefinitionMapper;
import com.fenglin.workflow.web.dto.DefinitionDetailView;
import com.fenglin.workflow.web.dto.DefinitionView;
import com.fenglin.workflow.web.dto.DeployDefinitionRequest;
import com.fenglin.workflow.web.dto.SaveDraftRequest;
import com.fenglin.workflow.web.dto.ValidateBpmnRequest;
import com.fenglin.workflow.web.dto.WorkflowValidationResult;
import org.flowable.common.engine.api.FlowableException;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.ProcessDefinition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class WorkflowDefinitionService {

    private static final Pattern PROCESS_KEY = Pattern.compile("[A-Za-z0-9_]{1,128}");
    private static final int MAX_PAGE_SIZE = 200;

    private final WorkflowDefinitionMapper definitionMapper;
    private final RepositoryService repositoryService;
    private final WorkflowAuditor auditor;

    public WorkflowDefinitionService(WorkflowDefinitionMapper definitionMapper,
                                     RepositoryService repositoryService,
                                     WorkflowAuditor auditor) {
        this.definitionMapper = definitionMapper;
        this.repositoryService = repositoryService;
        this.auditor = auditor;
    }

    @Transactional
    public DefinitionView deploy(DeployDefinitionRequest request) {
        long tenantId = TenantContext.requireTenantId();
        Long operatorId = currentUserId();
        String processKey = request == null ? null : request.processKey();
        String bpmnXml = request == null ? null : request.bpmnXml();
        if (processKey == null || !PROCESS_KEY.matcher(processKey).matches()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "processKey 必须为 1~128 位字母、数字或下划线");
        }
        if (bpmnXml == null || bpmnXml.isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "bpmnXml 不能为空");
        }

        ProcessDefinition processDefinition = deployToFlowable(tenantId, processKey, bpmnXml);

        definitionMapper.suspendPublished(tenantId, processKey, operatorId);
        String name = request.name() == null || request.name().isBlank()
                ? (processDefinition.getName() == null ? processKey : processDefinition.getName())
                : request.name();
        // Flowable 侧无历史部署时会重新从 v1 计数，与平台已登记的版本号冲突
        // （uk_hub_wf_definition: tenant + process_key + def_version），此处取两者较大值保证版本单调。
        Map<String, Object> draft = definitionMapper.findDraft(tenantId, processKey);
        int defVersion;
        if (draft != null) {
            defVersion = Math.max(processDefinition.getVersion(),
                    Math.max(intValue(draft.get("def_version")),
                            definitionMapper.maxNonDraftVersion(tenantId, processKey) + 1));
        } else {
            defVersion = Math.max(processDefinition.getVersion(),
                    definitionMapper.maxVersion(tenantId, processKey) + 1);
        }
        long definitionId;
        if (draft != null) {
            // 草稿直接转正，避免在唯一键 (tenant, process_key, def_version) 上再插入同版本行。
            definitionId = longValue(draft.get("id"));
            definitionMapper.publishDraft(definitionId, tenantId, name, request.category(),
                    defVersion, bpmnXml, request.formKey(), operatorId);
        } else {
            definitionId = IdWorker.getId();
            definitionMapper.insert(definitionId, tenantId, processKey, name, request.category(),
                    defVersion, bpmnXml, request.formKey(), operatorId);
        }
        auditor.publish(tenantId, "WF_DEFINITION_DEPLOYED", "WORKFLOW_DEFINITION",
                processKey + ":" + defVersion, "MEDIUM");
        return new DefinitionView(definitionId, processKey, name, request.category(),
                defVersion, "PUBLISHED", request.formKey(), Instant.now());
    }

    /**
     * 保存流程定义草稿。不触达 Flowable，仅落 hub_wf_definition(DRAFT)；
     * 同一 process_key 仅保留一条草稿，发布时直接转为 PUBLISHED。
     */
    @Transactional
    public DefinitionDetailView saveDraft(SaveDraftRequest request) {
        long tenantId = TenantContext.requireTenantId();
        Long operatorId = currentUserId();
        String processKey = request == null ? null : request.processKey();
        String bpmnXml = request == null ? null : request.bpmnXml();
        requireProcessKey(processKey);
        WorkflowValidationResult validation = BpmnXmlValidator.validate(processKey, bpmnXml);
        if (!validation.valid()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST,
                    "流程草稿校验失败: " + String.join("；", validation.errors()));
        }
        String name = request.name() == null || request.name().isBlank() ? processKey : request.name();
        Map<String, Object> draft = definitionMapper.findDraft(tenantId, processKey);
        long definitionId;
        int defVersion;
        if (draft != null) {
            definitionId = longValue(draft.get("id"));
            defVersion = intValue(draft.get("def_version"));
            int updated = definitionMapper.updateDraft(definitionId, tenantId, name,
                    request.category(), bpmnXml, request.formKey(), operatorId);
            if (updated == 0) {
                throw new BizException(CommonErrorCode.CONFLICT, "流程草稿已被更新，请刷新后重试");
            }
        } else {
            definitionId = IdWorker.getId();
            defVersion = definitionMapper.maxVersion(tenantId, processKey) + 1;
            definitionMapper.insertDraft(definitionId, tenantId, processKey, name,
                    request.category(), defVersion, bpmnXml, request.formKey(), operatorId);
        }
        auditor.publish(tenantId, "WF_DEFINITION_DRAFT_SAVED", "WORKFLOW_DEFINITION",
                processKey + ":" + defVersion, "LOW");
        Map<String, Object> saved = definitionMapper.findById(tenantId, definitionId);
        return new DefinitionDetailView(definitionId, processKey, name, request.category(),
                defVersion, "DRAFT", request.formKey(), bpmnXml,
                saved == null ? Instant.now() : toInstant(saved.get("created_at")));
    }

    @Transactional(readOnly = true)
    public DefinitionDetailView draft(String processKey) {
        long tenantId = TenantContext.requireTenantId();
        requireProcessKey(processKey);
        Map<String, Object> draft = definitionMapper.findDraft(tenantId, processKey);
        if (draft == null) {
            return null;
        }
        return new DefinitionDetailView(
                longValue(draft.get("id")),
                (String) draft.get("process_key"),
                (String) draft.get("name"),
                (String) draft.get("category"),
                intValue(draft.get("def_version")),
                (String) draft.get("status"),
                (String) draft.get("form_key"),
                (String) draft.get("bpmn_xml"),
                toInstant(draft.get("updated_at")));
    }

    @Transactional(readOnly = true)
    public WorkflowValidationResult validate(ValidateBpmnRequest request) {
        TenantContext.requireTenantId();
        String processKey = request == null ? null : request.processKey();
        requireProcessKey(processKey);
        return BpmnXmlValidator.validate(processKey, request == null ? null : request.bpmnXml());
    }

    @Transactional(readOnly = true)
    public List<DefinitionView> versions(String processKey) {
        long tenantId = TenantContext.requireTenantId();
        requireProcessKey(processKey);
        return definitionMapper.versions(tenantId, processKey).stream()
                .map(row -> new DefinitionView(
                        longValue(row.get("id")),
                        (String) row.get("process_key"),
                        (String) row.get("name"),
                        (String) row.get("category"),
                        intValue(row.get("def_version")),
                        (String) row.get("status"),
                        (String) row.get("form_key"),
                        toInstant(row.get("created_at"))))
                .toList();
    }

    /** 回滚：把目标历史版本的 BPMN 重新部署到 Flowable，并将该版本恢复为 PUBLISHED。 */
    @Transactional
    public DefinitionView rollback(long definitionId) {
        long tenantId = TenantContext.requireTenantId();
        Long operatorId = currentUserId();
        Map<String, Object> target = definitionMapper.findById(tenantId, definitionId);
        if (target == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "流程定义不存在: " + definitionId);
        }
        String processKey = (String) target.get("process_key");
        String bpmnXml = (String) target.get("bpmn_xml");
        String status = (String) target.get("status");
        if (!"PUBLISHED".equals(status)) {
            deployToFlowable(tenantId, processKey, bpmnXml);
            definitionMapper.suspendPublished(tenantId, processKey, operatorId);
            definitionMapper.markPublishedById(tenantId, definitionId, operatorId);
            auditor.publish(tenantId, "WF_DEFINITION_ROLLED_BACK", "WORKFLOW_DEFINITION",
                    processKey + ":" + target.get("def_version"), "HIGH");
            return new DefinitionView(definitionId, processKey, (String) target.get("name"),
                    (String) target.get("category"), intValue(target.get("def_version")),
                    "PUBLISHED", (String) target.get("form_key"), toInstant(target.get("created_at")));
        }
        return new DefinitionView(definitionId, processKey, (String) target.get("name"),
                (String) target.get("category"), intValue(target.get("def_version")),
                status, (String) target.get("form_key"), toInstant(target.get("created_at")));
    }

    private ProcessDefinition deployToFlowable(long tenantId, String processKey, String bpmnXml) {
        Deployment deployment;
        ProcessDefinition processDefinition;
        try {
            deployment = repositoryService.createDeployment()
                    .name(processKey + "#" + System.currentTimeMillis())
                    .tenantId(String.valueOf(tenantId))
                    .addString(processKey + ".bpmn20.xml", bpmnXml)
                    .deploy();
            processDefinition = repositoryService.createProcessDefinitionQuery()
                    .deploymentId(deployment.getId())
                    .singleResult();
        } catch (FlowableException ex) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "流程定义部署失败: " + rootMessage(ex));
        }
        if (processDefinition == null) {
            repositoryService.deleteDeployment(deployment.getId(), true);
            throw new BizException(CommonErrorCode.BAD_REQUEST, "BPMN 中未找到可执行流程定义");
        }
        if (!processKey.equals(processDefinition.getKey())) {
            repositoryService.deleteDeployment(deployment.getId(), true);
            throw new BizException(CommonErrorCode.BAD_REQUEST,
                    "processKey 与 BPMN process id 不一致: " + processDefinition.getKey());
        }
        return processDefinition;
    }

    private void requireProcessKey(String processKey) {
        if (processKey == null || !PROCESS_KEY.matcher(processKey).matches()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "processKey 必须为 1~128 位字母、数字或下划线");
        }
    }

    @Transactional(readOnly = true)
    public PageResult<DefinitionView> list(String category, String status, Integer page, Integer size) {
        long tenantId = TenantContext.requireTenantId();
        int currentPage = page == null || page < 1 ? 1 : page;
        int currentSize = size == null || size < 1 ? 20 : Math.min(size, MAX_PAGE_SIZE);
        List<Map<String, Object>> rows = definitionMapper.page(tenantId, blankToNull(category),
                blankToNull(status), currentSize, (currentPage - 1) * currentSize);
        long total = definitionMapper.count(tenantId, blankToNull(category), blankToNull(status));
        List<DefinitionView> views = rows.stream()
                .map(row -> new DefinitionView(
                        longValue(row.get("id")),
                        (String) row.get("process_key"),
                        (String) row.get("name"),
                        (String) row.get("category"),
                        intValue(row.get("def_version")),
                        (String) row.get("status"),
                        (String) row.get("form_key"),
                        toInstant(row.get("created_at"))))
                .toList();
        return PageResult.of(views, total, currentPage, currentSize);
    }

    private Long currentUserId() {
        TenantContext.Snapshot snapshot = TenantContext.get();
        return snapshot == null ? null : snapshot.userId();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private int intValue(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private long longValue(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toInstant();
        }
        return Instant.parse(value.toString());
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }
}
