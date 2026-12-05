package com.fenglin.collab.service;

import com.fenglin.collab.CollabErrorCode;
import com.fenglin.collab.mapper.DocImageMapper;
import com.fenglin.collab.mapper.DocMapper;
import com.fenglin.collab.support.CollabAudit;
import com.fenglin.collab.support.CollabContext;
import com.fenglin.collab.support.CollabCrypto;
import com.fenglin.collab.support.Rows;
import com.fenglin.collab.web.dto.CollabDtos.DocImageOrphanSummaryView;
import com.fenglin.collab.web.dto.CollabDtos.DocImageOrphanView;
import com.fenglin.common.core.BizException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * COL-19 文档图片孤儿识别：只扫描、报表与人工标记，不物理删除文件。
 *
 * <p>存活口径：图片 fileId 出现在文档当前正文或任一历史版本（RICH_JSON）中即视为被引用。
 * 只有超过宽限期（默认 7 天）仍未被任何版本引用的 AVAILABLE 图片才进入孤儿清单。</p>
 */
@Service
public class DocImageOrphanService {

    private static final Pattern FILE_ID_PATTERN =
            Pattern.compile("\"(?:fileId|file_id)\"\\s*:\\s*\"?(\\d+)\"?");
    private static final String FORMAT_RICH_JSON = "RICH_JSON";
    private static final Set<String> MARKABLE = Set.of("ORPHAN_CONFIRMED", "AVAILABLE");
    private static final int MAX_LIMIT = 2000;
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DocImageMapper imageMapper;
    private final DocMapper docMapper;
    private final CollabCrypto crypto;
    private final CollabAudit audit;

    public DocImageOrphanService(DocImageMapper imageMapper, DocMapper docMapper, CollabCrypto crypto,
                                 CollabAudit audit) {
        this.imageMapper = imageMapper;
        this.docMapper = docMapper;
        this.crypto = crypto;
        this.audit = audit;
    }

    /**
     * 扫描孤儿图片：graceDays 默认 7 天（0~365），limit 控制单次返回上限（1~2000）。
     */
    @Transactional(readOnly = true)
    public DocImageOrphanSummaryView scan(int graceDays, int limit) {
        long tenantId = CollabContext.tenantId();
        int grace = Math.min(Math.max(graceDays, 0), 365);
        int capped = Math.min(Math.max(limit, 1), MAX_LIMIT);
        long candidates = imageMapper.countOrphanCandidates(tenantId, grace);
        List<Map<String, Object>> rows = imageMapper.listOrphanCandidates(tenantId, grace, capped);

        Set<String> docIds = new LinkedHashSet<>();
        for (Map<String, Object> row : rows) {
            docIds.add(Rows.str(row, "docId"));
        }
        Map<String, Set<Long>> referenced = new HashMap<>();
        for (String docId : docIds) {
            referenced.put(docId, loadReferencedFileIds(tenantId, docId));
        }

        List<DocImageOrphanView> orphans = new ArrayList<>();
        long orphanBytes = 0;
        for (Map<String, Object> row : rows) {
            long fileId = Rows.lngVal(row, "fileId");
            String docId = Rows.str(row, "docId");
            Set<Long> alive = referenced.getOrDefault(docId, Set.of());
            if (alive.contains(fileId)) {
                continue;
            }
            Map<String, Object> doc = docMapper.findDocument(tenantId, docId);
            orphans.add(new DocImageOrphanView(Rows.lngVal(row, "imageId"), fileId, docId,
                    doc == null ? null : Rows.str(doc, "title"), Rows.str(row, "mime"),
                    Rows.lngVal(row, "sizeBytes"), Rows.str(row, "status"), Rows.str(row, "createdAt"),
                    Rows.lngVal(row, "ageDays")));
            orphanBytes += Rows.lngVal(row, "sizeBytes");
        }
        return new DocImageOrphanSummaryView(grace, candidates, docIds.size(), orphans.size(), orphanBytes,
                orphans, LocalDateTime.now().format(TS));
    }

    /**
     * 人工标记孤儿状态：ORPHAN_CONFIRMED 表示确认待清理（仍不删除），AVAILABLE 表示误报恢复。
     */
    @Transactional
    public void mark(long imageId, String status) {
        long tenantId = CollabContext.tenantId();
        long userId = CollabContext.userId();
        String normalized = status == null ? "" : status.trim().toUpperCase();
        if (!MARKABLE.contains(normalized)) {
            throw new BizException(CollabErrorCode.PARAM_INVALID, "仅支持 ORPHAN_CONFIRMED 或 AVAILABLE");
        }
        if (imageMapper.updateStatus(tenantId, imageId, normalized, userId) == 0) {
            throw new BizException(CollabErrorCode.RESOURCE_NOT_FOUND, "图片不存在");
        }
        audit.publish("COLLAB_DOC_IMAGE_ORPHAN_MARKED", "UPDATE", "collab_doc_image",
                String.valueOf(imageId), "MEDIUM");
    }

    private Set<Long> loadReferencedFileIds(long tenantId, String docId) {
        Set<Long> ids = new HashSet<>();
        Map<String, Object> doc = docMapper.findDocument(tenantId, docId);
        if (doc != null) {
            collect(tenantId, Rows.str(doc, "contentFormat"), Rows.str(doc, "contentCipher"), ids);
        }
        for (Map<String, Object> version : docMapper.listVersionContents(tenantId, docId)) {
            collect(tenantId, Rows.str(version, "contentFormat"), Rows.str(version, "contentCipher"), ids);
        }
        return ids;
    }

    private void collect(long tenantId, String format, String cipher, Set<Long> ids) {
        if (!FORMAT_RICH_JSON.equals(format) || cipher == null || cipher.isBlank()) {
            return;
        }
        String plain = crypto.decrypt(tenantId, "collab_document", "content", cipher);
        if (plain == null || plain.isBlank()) {
            return;
        }
        Matcher matcher = FILE_ID_PATTERN.matcher(plain);
        while (matcher.find()) {
            try {
                ids.add(Long.parseLong(matcher.group(1)));
            } catch (NumberFormatException ignored) {
                // 非数字 fileId 不参与存活判定
            }
        }
    }
}
