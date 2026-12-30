package com.fenglin.cloud.integration.mapping;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingError;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingResult;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingRule;
import com.fenglin.cloud.integration.mapping.MappingModels.PostCondition;

/**
 * 映射引擎：按规则顺序从源记录取值，执行白名单函数链，应用默认值与写后校验。
 * 单条映射 ≤ 1ms（不含网络），无脚本、无 SQL 拼接（设计 02 §5、§12）。
 */
@Component
public class MappingEngine {

    private final TransformFunctions functions;

    public MappingEngine(TransformFunctions functions) {
        this.functions = functions;
    }

    public MappingResult apply(MappingDocument document, Map<String, Object> source,
                               String tenantId) {
        Map<String, Object> target = new LinkedHashMap<>(document.defaults());
        List<MappingError> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (MappingRule rule : document.rules()) {
            Object raw = PathReader.read(source, rule.source());
            boolean empty = raw == null || (raw instanceof String text && text.isBlank());
            if (empty && document.defaults().containsKey(rule.target())) {
                continue;
            }
            if (empty && !rule.required() && rule.transforms().isEmpty()) {
                continue;
            }
            Object value = raw;
            try {
                for (MappingModels.Transform transform : rule.transforms()) {
                    value = functions.apply(transform, value, source, tenantId);
                }
            } catch (MappingException ex) {
                switch (rule.onError()) {
                    case "SKIP" -> warnings.add("字段映射失败已跳过：" + rule.target()
                            + "（" + ex.getMessage() + "）");
                    case "DEFAULT" -> {
                        if (document.defaults().containsKey(rule.target())) {
                            target.put(rule.target(), document.defaults().get(rule.target()));
                        } else {
                            errors.add(new MappingError(rule.source(), rule.target(),
                                    ex.getMessage()));
                        }
                    }
                    default -> errors.add(new MappingError(rule.source(), rule.target(),
                            ex.getMessage()));
                }
                continue;
            }
            if (value == null) {
                if (rule.required()) {
                    if ("SKIP".equals(rule.onError())) {
                        warnings.add("必填字段缺失已按 onError=SKIP 跳过：" + rule.target());
                    } else {
                        errors.add(new MappingError(rule.source(), rule.target(), "必填字段缺失"));
                    }
                }
                continue;
            }
            target.put(rule.target(), value);
            if (rule.pii() && !hasPiiProtection(rule)) {
                warnings.add("PII 字段未配置 mask/encrypt：" + rule.target());
            }
        }

        for (PostCondition condition : document.postConditions()) {
            try {
                if (!PostConditionEvaluator.evaluate(condition.expression(), target)) {
                    errors.add(new MappingError(null, null, condition.message() == null
                            ? "后置校验失败：" + condition.expression() : condition.message()));
                }
            } catch (MappingException ex) {
                errors.add(new MappingError(null, null, ex.getMessage()));
            }
        }
        return new MappingResult(target, errors, warnings);
    }

    private boolean hasPiiProtection(MappingRule rule) {
        return rule.transforms().stream().anyMatch(transform -> "mask".equals(transform.fn())
                || "encrypt".equals(transform.fn()));
    }
}
