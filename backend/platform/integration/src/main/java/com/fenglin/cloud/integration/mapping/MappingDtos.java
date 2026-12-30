package com.fenglin.cloud.integration.mapping;

import java.util.List;
import java.util.Map;

/**
 * 映射 API DTO（contracts/connector.openapi.yaml MappingPreview）。
 */
public final class MappingDtos {

    private MappingDtos() {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record PreviewRequest(Integer limit, String direction, List<Map<String, Object>> sample) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record PreviewRow(Map<String, Object> source, Map<String, Object> target,
                             List<String> errors) {
    }

    /**
     * 映射记录，作为集成平台域内部传递的数据载体。
     */
    public record MappingPreview(int sampled, int mapped, int failed, List<PreviewRow> rows) {
    }
}
