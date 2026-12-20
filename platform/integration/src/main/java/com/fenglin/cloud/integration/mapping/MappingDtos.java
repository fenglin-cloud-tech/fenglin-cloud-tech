package com.fenglin.cloud.integration.mapping;

import java.util.List;
import java.util.Map;

/**
 * 映射 API DTO（contracts/connector.openapi.yaml MappingPreview）。
 */
public final class MappingDtos {

    private MappingDtos() {
    }

    public record PreviewRequest(Integer limit, String direction, List<Map<String, Object>> sample) {
    }

    public record PreviewRow(Map<String, Object> source, Map<String, Object> target,
                             List<String> errors) {
    }

    public record MappingPreview(int sampled, int mapped, int failed, List<PreviewRow> rows) {
    }
}
