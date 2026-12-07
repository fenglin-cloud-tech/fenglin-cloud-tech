package com.fenglin.message.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.message.mapper.MessageTemplateMapper;
import com.fenglin.message.web.dto.TemplateRequest;
import com.fenglin.message.web.dto.TemplateView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class MessageTemplateService {

    private final MessageTemplateMapper templateMapper;

    public MessageTemplateService(MessageTemplateMapper templateMapper) {
        this.templateMapper = templateMapper;
    }

    @Transactional(readOnly = true)
    public List<TemplateView> list() {
        long tenantId = TenantContext.requireTenantId();
        return templateMapper.list(tenantId).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional
    public TemplateView toggle(String code, boolean enabled) {
        long tenantId = TenantContext.requireTenantId();
        String status = enabled ? "ENABLED" : "DISABLED";
        int updated = templateMapper.updateStatus(tenantId, code, status, currentOperatorId());
        if (updated == 0) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "消息模板不存在: " + code);
        }
        return toView(templateMapper.find(tenantId, code));
    }

    @Transactional
    public void delete(String code) {
        long tenantId = TenantContext.requireTenantId();
        int deleted = templateMapper.softDelete(tenantId, code, currentOperatorId());
        if (deleted == 0) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "消息模板不存在: " + code);
        }
    }

    private TemplateView toView(Map<String, Object> row) {
        return new TemplateView((String) row.get("code"), (String) row.get("name"),
                (String) row.get("channel"), (String) row.get("title_tpl"),
                (String) row.get("content_tpl"), (String) row.get("variables"),
                (String) row.get("locale"), (String) row.get("status"));
    }

    private Long currentOperatorId() {
        TenantContext.Snapshot snapshot = TenantContext.get();
        return snapshot == null ? null : snapshot.userId();
    }

    @Transactional
    public TemplateView upsert(TemplateRequest request) {
        long tenantId = TenantContext.requireTenantId();
        Long operatorId = currentOperatorId();
        templateMapper.upsert(IdWorker.getId(), tenantId, request.code().trim(), request.name().trim(),
                request.channel().trim(), request.titleTpl(), request.contentTpl(),
                request.variables() == null ? null : String.join(",", request.variables()),
                request.locale() == null || request.locale().isBlank() ? "zh-CN" : request.locale(),
                request.status() == null || request.status().isBlank() ? "ENABLED" : request.status(),
                operatorId);
        Map<String, Object> row = templateMapper.find(tenantId, request.code().trim());
        if (row == null) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "模板写入失败: " + request.code());
        }
        return toView(row);
    }
}
