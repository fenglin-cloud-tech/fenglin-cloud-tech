package com.fenglin.cloud.integration.mapping;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 字段映射领域模型（设计 02 §5.1，contracts Mapping / MappingRule）。
 * 映射只允许白名单函数，参数只能是字面量；禁止脚本/SQL。
 */
public final class MappingModels {

    private MappingModels() {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Transform(String fn, Map<String, Object> args) {
        public Transform {
            args = args == null ? Map.of() : Map.copyOf(args);
        }
    }

    /**
     * 映射记录，作为集成平台域内部传递的数据载体。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MappingRule(String source, String target, List<Transform> transforms,
                              boolean required, boolean pii, String onError) {
        public MappingRule {
            transforms = transforms == null ? List.of() : List.copyOf(transforms);
            onError = onError == null || onError.isBlank() ? "FAIL" : onError.toUpperCase();
        }
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PostCondition(String expression, String message) {
    }

    /**
     * 幂等密钥记录，作为集成平台域内部传递的数据载体。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IdempotencyKey(List<String> fields) {
        public IdempotencyKey {
            fields = fields == null ? List.of() : List.copyOf(fields);
        }
    }

    /**
     * 映射文档记录，作为集成平台域内部传递的数据载体。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MappingDocument(String objectCode, String direction, int version, String mode,
                                  IdempotencyKey idempotencyKey, List<MappingRule> rules,
                                  Map<String, Object> defaults,
                                  List<PostCondition> postConditions) {
        public MappingDocument {
            mode = mode == null || mode.isBlank() ? "UPSERT" : mode.toUpperCase();
            rules = rules == null ? List.of() : List.copyOf(rules);
            defaults = defaults == null ? Map.of() : new LinkedHashMap<>(defaults);
            postConditions = postConditions == null ? List.of() : List.copyOf(postConditions);
        }

        /**
         * 处理相关数据，入参依次为newVersion 入参。
         *
         * @param newVersion newVersion 入参
         *
         * @return 相关数据
         */
        public MappingDocument withVersion(int newVersion) {
            return new MappingDocument(objectCode, direction, newVersion, mode, idempotencyKey,
                    rules, defaults, postConditions);
        }
    }

    /**
     * 错误记录，作为集成平台域内部传递的数据载体。
     */
    public record ValidationError(String sourcePath, String targetField, String reason) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record ValidationResult(boolean passed, List<ValidationError> errors,
                                   List<String> warnings) {
    }

    /**
     * 映射错误记录，作为集成平台域内部传递的数据载体。
     */
    public record MappingError(String sourcePath, String targetField, String reason) {
    }

    /**
     * 映射记录，作为集成平台域内部传递的数据载体。
     */
    public record MappingResult(Map<String, Object> target, List<MappingError> errors,
                                List<String> warnings) {
    }
}
