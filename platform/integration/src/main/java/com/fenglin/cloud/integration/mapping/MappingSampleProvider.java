package com.fenglin.cloud.integration.mapping;

import java.util.List;
import java.util.Map;

/**
 * 映射预览的真实样本来源：由同步运行时实现（读取对端前 limit 条）。
 * 预览不落业务库（AC-02-03）。
 */
public interface MappingSampleProvider {

    List<Map<String, Object>> fetch(String tenantId, String instanceId, String objectCode,
                                    int limit);
}
