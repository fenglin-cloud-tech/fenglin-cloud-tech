package com.fenglin.cloud.eventbus.event;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一搜索索引投影事件：业务域在写入事实数据后，把「可检索投影」发布到搜索中台。
 *
 * <p>与业务事件分开：业务事件描述状态迁移，供流程联动消费；本事件只描述索引文档，
 * 由 {@code fl-mid-search} 的 {@code /internal/events} 消费并按 docId+version 幂等收敛。
 * 对象类型必须先在 {@code search_index_def} 注册，否则搜索端安全丢弃（不影响业务事务）。</p>
 *
 * <p>四层 ACL 字段约定：租户由事件信封携带；{@code unitCode} 对应已订阅单元；
 * {@code permissionCode}/{@code ownerId}/{@code orgPath} 对应权限码与数据范围。</p>
 */
public final class SearchIndexEvents {

    /** 索引事件 topic：所有对象共用，docId 内已含对象前缀。 */
    public static final String TOPIC = "fl.search.document.changed.v1";

    /** 新增或更新（搜索端按 docId + version 外部版本控制，旧版本丢弃）。 */
    public static final String UPDATED = "fl.search.document.updated.v1";

    /** 删除：写墓碑，查询默认过滤。 */
    public static final String DELETED = "fl.search.document.deleted.v1";

    private SearchIndexEvents() {
    }

    /**
     * 构造索引文档最小集：对象类型、业务主键、标题、摘要、单元与权限码。
     *
     * <p>返回可变 Map，调用方继续补充 {@code body/ownerId/orgPath/status/tags/url/version} 等字段。</p>
     */
    public static Map<String, Object> document(String objectType, String businessId, String title,
                                               String summary, String unitCode,
                                               String permissionCode) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", objectType);
        payload.put("docId", objectType + ":" + businessId);
        payload.put("title", title == null || title.isBlank() ? businessId : title);
        payload.put("summary", summary == null ? "" : summary);
        payload.put("unitCode", unitCode);
        payload.put("permissionCode", permissionCode);
        return payload;
    }

    /** 补充索引字段，忽略 null 与空字符串，避免把空值写成可检索内容。 */
    public static Map<String, Object> with(Map<String, Object> payload, String key, Object value) {
        if (value == null) {
            return payload;
        }
        if (value instanceof String text && text.isBlank()) {
            return payload;
        }
        payload.put(key, value);
        return payload;
    }

    /** 删除事件载荷：只需对象类型、docId 与版本（版本至少为原版本 + 1）。 */
    public static Map<String, Object> tombstone(String objectType, String businessId,
                                                long version) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", objectType);
        payload.put("docId", objectType + ":" + businessId);
        payload.put("version", version);
        payload.put("updatedAt", Instant.now().toString());
        return payload;
    }

    /** 关键字数组：搜索摘要/正文的补充召回，去重且忽略空值。 */
    public static List<String> keywords(String... values) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.isBlank() && !result.contains(value.trim())) {
                result.add(value.trim());
            }
        }
        return result;
    }
}
