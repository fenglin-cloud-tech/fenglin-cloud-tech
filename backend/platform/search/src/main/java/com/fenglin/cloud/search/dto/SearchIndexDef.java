package com.fenglin.cloud.search.dto;

/**
 * 对象注册表一行：type → 索引族、默认应用/单元、可过滤字段白名单与卡片模板。
 */
public record SearchIndexDef(String objectType, String indexFamily, String appId,
                             String unitCode, String filterableFields, String defaultSort,
                             String status) {
}
