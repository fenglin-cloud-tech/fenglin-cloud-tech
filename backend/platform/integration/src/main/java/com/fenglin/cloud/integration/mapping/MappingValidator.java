package com.fenglin.cloud.integration.mapping;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorObject;
import com.fenglin.cloud.integration.catalog.CatalogModels.ObjectField;
import com.fenglin.cloud.integration.catalog.ConnectorCatalogRepository;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingRule;
import com.fenglin.cloud.integration.mapping.MappingModels.PostCondition;
import com.fenglin.cloud.integration.mapping.MappingModels.Transform;
import com.fenglin.cloud.integration.mapping.MappingModels.ValidationError;
import com.fenglin.cloud.integration.mapping.MappingModels.ValidationResult;

/**
 * 映射静态校验（AC-02-03）：字段存在性、函数白名单、必填/幂等键、后置校验语法、PII 提示。
 * 不通过一律 FL140102，不做"静默降级"。
 */
@Component
public class MappingValidator {

    private final ConnectorCatalogRepository catalogRepository;

    public MappingValidator(ConnectorCatalogRepository catalogRepository) {
        this.catalogRepository = catalogRepository;
    }

    /**
     * 校验相关数据，入参依次为文档、连接器编码。
     *
     * @param document 文档
     *
     * @param connectorCode 连接器编码
     *
     * @return 相关数据
     */
    public ValidationResult validate(MappingDocument document, String connectorCode) {
        List<ValidationError> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (document.objectCode() == null || document.objectCode().isBlank()) {
            errors.add(new ValidationError(null, null, "objectCode 必填"));
        }
        if (!"INBOUND".equals(document.direction()) && !"OUTBOUND".equals(document.direction())) {
            errors.add(new ValidationError(null, null, "direction 只能是 INBOUND / OUTBOUND"));
        }
        if (!List.of("APPEND", "UPSERT", "REPLACE").contains(document.mode())) {
            errors.add(new ValidationError(null, null, "mode 只能是 APPEND / UPSERT / REPLACE"));
        }
        if (document.rules().isEmpty()) {
            errors.add(new ValidationError(null, null, "rules 至少需要 1 条"));
        }

        ConnectorDefinition definition = catalogRepository.find(connectorCode).orElse(null);
        ConnectorObject object = definition == null ? null : definition.object(document.objectCode());
        if (definition != null && object == null) {
            errors.add(new ValidationError(null, null,
                    "连接器 " + connectorCode + " 未声明对象：" + document.objectCode()));
        }

        Set<String> targets = new HashSet<>();
        for (MappingRule rule : document.rules()) {
            if (rule.source() == null || rule.source().isBlank()) {
                errors.add(new ValidationError(null, rule.target(), "source 必填"));
            }
            if (rule.target() == null || rule.target().isBlank()) {
                errors.add(new ValidationError(rule.source(), null, "target 必填"));
                continue;
            }
            if (!targets.add(rule.target())) {
                errors.add(new ValidationError(rule.source(), rule.target(), "target 重复映射"));
            }
            if (!List.of("FAIL", "SKIP", "DEFAULT").contains(rule.onError())) {
                errors.add(new ValidationError(rule.source(), rule.target(),
                        "onError 只能是 FAIL / SKIP / DEFAULT"));
            }
            if (object != null && !rule.source().startsWith("const:")) {
                String path = "OUTBOUND".equals(document.direction()) ? rule.target() : rule.source();
                if (object.fieldByPath(path) == null && object.fieldByPath("$." + path) == null) {
                    errors.add(new ValidationError(rule.source(), rule.target(),
                            "字段不在目录对象声明中：" + path));
                }
            }
            for (Transform transform : rule.transforms()) {
                boolean known = transform.fn() != null
                        && TransformFunctions.WHITELIST.stream()
                                .anyMatch(name -> name.equalsIgnoreCase(transform.fn()));
                if (!known) {
                    errors.add(new ValidationError(rule.source(), rule.target(),
                            "函数不在白名单：" + transform.fn()));
                }
            }
        }

        if (document.idempotencyKey() != null) {
            for (String field : document.idempotencyKey().fields()) {
                if (!targets.contains(field)) {
                    errors.add(new ValidationError(null, field,
                            "idempotencyKey 字段必须是已映射的 target"));
                }
            }
        }

        for (PostCondition condition : document.postConditions()) {
            if (!PostConditionEvaluator.valid(condition.expression())) {
                errors.add(new ValidationError(null, null,
                        "后置校验表达式非法：" + condition.expression()));
            }
        }

        if (object != null) {
            for (MappingRule rule : document.rules()) {
                if (rule.pii() && rule.transforms().stream()
                        .noneMatch(transform -> "mask".equals(transform.fn())
                                || "encrypt".equals(transform.fn()))) {
                    warnings.add("PII 字段建议配置 mask/encrypt：" + rule.target());
                }
                if ("INBOUND".equals(document.direction())) {
                    ObjectField field = object.fieldByPath(rule.source());
                    if (field != null && "DATETIME".equals(field.type())
                            && rule.transforms().stream()
                                    .noneMatch(transform -> "dateFormat".equals(transform.fn()))) {
                        warnings.add("DATETIME 字段未显式 dateFormat，按实例时区解释：" + rule.source());
                    }
                }
            }
        }

        return new ValidationResult(errors.isEmpty(), errors, warnings);
    }
}
