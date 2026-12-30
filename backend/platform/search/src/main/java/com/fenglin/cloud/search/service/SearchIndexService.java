package com.fenglin.cloud.search.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.search.dao.SearchRepository;
import com.fenglin.cloud.search.dto.SearchDocumentRecord;
import com.fenglin.cloud.search.dto.SearchIndexDef;

/**
 * 索引写入：docId + version 外部版本控制，重复/乱序事件按 max(version) 收敛；
 * 删除写墓碑（version 至少 +1），30 天后由清理任务物理删除。
 */
@Service
public class SearchIndexService {

    private static final Logger log = LoggerFactory.getLogger(SearchIndexService.class);
    static final int MAX_BODY_LENGTH = 20000;

    private final SearchRepository repository;

    public SearchIndexService(SearchRepository repository) {
        this.repository = repository;
    }

    /**
     * 保存相关数据，入参依次为doc 入参、partial 入参。
     *
     * @param doc doc 入参
     *
     * @param partial partial 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Outcome upsert(SearchDocumentRecord doc, boolean partial) {
        SearchIndexDef def = repository.findIndexDef(doc.type())
                .orElseThrow(() -> new ApiException("FL150101",
                        "未注册的对象类型：" + doc.type(), HttpStatus.BAD_REQUEST));
        SearchDocumentRecord existing = repository.findDocumentForUpdate(doc.tenantId(), doc.docId())
                .orElse(null);
        if (existing != null && doc.version() < existing.version()) {
            return new Outcome(false, existing.version(), true);
        }
        SearchDocumentRecord resolved = normalize(doc, def);
        if (partial && existing != null) {
            resolved = resolved.mergeFrom(existing);
        }
        String tokens = tokens(resolved);
        String pinyin = SearchText.latinTokens(resolved.title());
        if (existing == null) {
            int inserted = repository.insertDocument(resolved, tokens, pinyin);
            if (inserted > 0) {
                return new Outcome(true, resolved.version(), false);
            }
            // 并发首次写入：回读后按版本控制更新（不使用异常，避免 PostgreSQL 事务被标记 aborted）
            existing = repository.findDocumentForUpdate(doc.tenantId(), doc.docId())
                    .orElse(null);
            if (existing == null) {
                return new Outcome(false, resolved.version(), false);
            }
            if (doc.version() < existing.version()) {
                return new Outcome(false, existing.version(), true);
            }
            if (partial) {
                resolved = resolved.mergeFrom(existing);
                tokens = tokens(resolved);
                pinyin = SearchText.latinTokens(resolved.title());
            }
        }
        repository.updateDocument(resolved, tokens, pinyin);
        return new Outcome(true, resolved.version(), false);
    }

    /**
     * 删除相关数据，入参依次为租户标识、docId 入参、类型、版本号。
     *
     * @param tenantId 租户标识
     *
     * @param docId docId 入参
     *
     * @param type 类型
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public Outcome delete(String tenantId, String docId, String type, long version) {
        SearchDocumentRecord existing = repository.findDocumentForUpdate(tenantId, docId)
                .orElse(null);
        if (existing == null) {
            // 没有文档可删：不创建无主墓碑，避免污染索引
            return new Outcome(false, Math.max(0, version), false);
        }
        if (version > 0 && version < existing.version()) {
            return new Outcome(false, existing.version(), true);
        }
        long tombstoneVersion = Math.max(version, existing.version() + (existing.deleted() ? 0 : 1));
        repository.tombstone(tenantId, docId, tombstoneVersion);
        log.debug("索引墓碑：tenant={}, docId={}, version={}", tenantId, docId, tombstoneVersion);
        return new Outcome(true, tombstoneVersion, false);
    }

    /**
     * 刷新相关数据，入参依次为租户标识、docId 入参、doc 入参。
     *
     * @param tenantId 租户标识
     *
     * @param docId docId 入参
     *
     * @param doc doc 入参
     */
    public void refreshTokens(String tenantId, String docId, SearchDocumentRecord doc) {
        repository.updateTokens(tenantId, docId, tokens(doc), SearchText.latinTokens(doc.title()));
    }

    private SearchDocumentRecord normalize(SearchDocumentRecord doc, SearchIndexDef def) {
        String body = doc.body();
        boolean truncated = doc.truncated();
        if (body != null && body.length() > MAX_BODY_LENGTH) {
            body = body.substring(0, MAX_BODY_LENGTH);
            truncated = true;
        }
        Instant updatedAt = doc.updatedAt() == null ? Instant.now() : doc.updatedAt();
        return new SearchDocumentRecord(
                doc.tenantId(),
                doc.docId(),
                doc.type(),
                doc.indexFamily() == null || doc.indexFamily().isBlank()
                        ? def.indexFamily() : doc.indexFamily(),
                doc.appId() == null || doc.appId().isBlank() ? def.appId() : doc.appId(),
                doc.appName(),
                doc.unitCode() == null || doc.unitCode().isBlank() ? def.unitCode() : doc.unitCode(),
                doc.permissionCode(),
                doc.ownerId(),
                doc.orgId(),
                doc.orgPath(),
                doc.status(),
                doc.tags(),
                doc.title(),
                doc.summary(),
                body,
                doc.keywords(),
                doc.url(),
                doc.amount(),
                doc.currency(),
                Math.max(1, doc.version()),
                updatedAt,
                doc.createdAt(),
                doc.deleted(),
                truncated,
                doc.extraJson());
    }

    private static String tokens(SearchDocumentRecord doc) {
        return SearchText.tokens(String.join(" ",
                nullSafe(doc.title()), nullSafe(doc.docId()), nullSafe(doc.summary()),
                String.join(" ", doc.keywords()), nullSafe(doc.body())));
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }

    /**
     * 统一搜索记录，作为统一搜索域内部传递的数据载体。
     */
    public record Outcome(boolean indexed, long version, boolean stale) {
    }
}
