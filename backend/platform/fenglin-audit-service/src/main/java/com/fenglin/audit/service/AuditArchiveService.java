package com.fenglin.audit.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.audit.mapper.AuditRetentionMapper;
import com.fenglin.audit.storage.AuditArchiveStorage;
import com.fenglin.audit.web.dto.ArchiveView;
import com.fenglin.audit.web.dto.RestoreDrillResult;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 审计归档：按 (租户, 月份) 生成 logs.csv.gz / chain.jsonl.gz / manifest.json，
 * 写入对象存储后立即读回复算 SHA-256；任一校验失败即抛异常，由退役流程回滚为“不 DETACH”。
 */
@Service
public class AuditArchiveService {

    private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");
    private static final String LOGS_FILE = "logs.csv.gz";
    private static final String CHAIN_FILE = "chain.jsonl.gz";
    private static final String MANIFEST_FILE = "manifest.json";

    private static final String[] LOG_HEADERS = {
            "id", "tenant_id", "log_no", "event_type", "module", "action", "operator_id", "operator_name",
            "target_type", "target_id", "request_id", "trace_id", "client_type", "ip_enc", "result",
            "risk_level", "detail", "occurred_at", "created_by", "created_at", "deleted", "version"
    };
    private static final String[] CHAIN_HEADERS = {
            "id", "tenant_id", "log_id", "partition_key", "seq_no", "content_hash", "prev_hash",
            "chain_hash", "anchor_at", "created_at", "updated_at", "deleted", "version"
    };

    private final AuditArchiveReader reader;
    private final AuditArchiveStorage storage;
    private final AuditRetentionMapper mapper;
    private final ObjectMapper objectMapper;

    public AuditArchiveService(AuditArchiveReader reader, AuditArchiveStorage storage,
                               AuditRetentionMapper mapper, ObjectMapper objectMapper) {
        this.reader = reader;
        this.storage = storage;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 归档单个租户的整月数据，返回写入后的归档记录。
     */
    @Transactional
    public ArchiveView archiveTenant(YearMonth month, String eventClass, long tenantId,
                                     boolean chainVerified, int archiveYears, Long operatorId) {
        List<Map<String, Object>> logs = reader.logs(tenantId, month);
        List<Map<String, Object>> chainRows = reader.chainRows(tenantId, month);

        byte[] logsGz = gzip(csv(logs, LOG_HEADERS));
        byte[] chainGz = gzip(jsonl(chainRows, CHAIN_HEADERS));

        String base = "audit/" + tenantId + "/" + month.format(SUFFIX);
        String logsKey = base + "/" + LOGS_FILE;
        String chainKey = base + "/" + CHAIN_FILE;
        String manifestKey = base + "/" + MANIFEST_FILE;
        Instant now = Instant.now();
        Instant retainUntil = now.plus(archiveYears * 365L, ChronoUnit.DAYS);

        String firstHash = chainRows.isEmpty() ? null : (String) chainRows.get(0).get("chain_hash");
        String lastHash = chainRows.isEmpty() ? null : (String) chainRows.get(chainRows.size() - 1).get("chain_hash");

        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("schema_version", "1.0");
        manifest.put("tenant_id", tenantId);
        manifest.put("partition_key", month.format(SUFFIX));
        manifest.put("partition_name", "hub_audit_log_" + month.format(SUFFIX));
        manifest.put("period_from", periodFrom(month).toString());
        manifest.put("period_to", periodTo(month).toString());
        manifest.put("max_event_class", eventClass);
        manifest.put("log_count", logs.size());
        manifest.put("chain_count", chainRows.size());
        manifest.put("first_chain_hash", firstHash);
        manifest.put("last_chain_hash", lastHash);
        manifest.put("log_min_id", minLogId(logs));
        manifest.put("log_max_id", maxLogId(logs));
        manifest.put("logs_key", logsKey);
        manifest.put("chain_key", chainKey);
        manifest.put("logs_sha256", sha256Hex(logsGz));
        manifest.put("chain_sha256", sha256Hex(chainGz));
        manifest.put("worm_mode", storage.wormMode());
        manifest.put("retain_until", retainUntil.toString());
        manifest.put("exported_at", now.toString());
        manifest.put("operator_id", operatorId);
        byte[] manifestBytes;
        try {
            manifestBytes = objectMapper.writeValueAsBytes(manifest);
        } catch (IOException ex) {
            throw new IllegalStateException("归档 manifest 序列化失败", ex);
        }

        AuditArchiveStorage.StoredObject logsObject = storage.put(logsKey, logsGz, retainUntil);
        AuditArchiveStorage.StoredObject chainObject = storage.put(chainKey, chainGz, retainUntil);
        AuditArchiveStorage.StoredObject manifestObject = storage.put(manifestKey, manifestBytes, retainUntil);
        verifyReadBack(logsObject);
        verifyReadBack(chainObject);
        verifyReadBack(manifestObject);

        long id = IdWorker.getId();
        mapper.upsertArchive(id, tenantId, month.format(SUFFIX), "hub_audit_log_" + month.format(SUFFIX),
                periodFrom(month), periodTo(month), eventClass, logs.size(), chainRows.size(),
                chainVerified ? 1 : 0, firstHash, lastHash, logsObject.uri(), manifestObject.uri(),
                logsObject.sha256(), manifestObject.sha256(), storage.wormMode(), retainUntil,
                logsObject.versionId(), operatorId);
        return toView(mapper.findArchives(month.format(SUFFIX), tenantId, null).get(0));
    }

    @Transactional(readOnly = true)
    public List<ArchiveView> list(String partitionKey, Long tenantId, String status) {
        return mapper.findArchives(blankToNull(partitionKey), tenantId, blankToNull(status))
                .stream().map(this::toView).toList();
    }

    /**
     * 恢复演练：下载归档对象、复算 SHA-256、复算链连续性并校验日志/链一一对应。
     * 只读演练，不把数据写回在线分区。
     */
    @Transactional
    public RestoreDrillResult restoreDrill(long archiveId, Long operatorId) {
        Map<String, Object> archive = mapper.findArchiveById(archiveId);
        if (archive == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "归档记录不存在: " + archiveId);
        }
        String manifestUri = (String) archive.get("manifest_uri");
        byte[] manifestBytes = storage.get(storage.objectKey(manifestUri));
        boolean manifestOk = sha256Hex(manifestBytes).equals(archive.get("manifest_sha256"));
        if (!manifestOk) {
            throw new BizException(CommonErrorCode.CONFLICT, "归档 manifest 校验和不一致，拒绝恢复演练");
        }
        JsonNode manifest;
        try {
            manifest = objectMapper.readTree(manifestBytes);
        } catch (IOException ex) {
            throw new IllegalStateException("归档 manifest 解析失败", ex);
        }
        String logsKey = manifest.path("logs_key").asText();
        String chainKey = manifest.path("chain_key").asText();
        byte[] logsGz = storage.get(logsKey);
        byte[] chainGz = storage.get(chainKey);
        boolean checksumVerified = sha256Hex(logsGz).equals(archive.get("archive_sha256"))
                && sha256Hex(chainGz).equals(manifest.path("chain_sha256").asText());
        if (!checksumVerified) {
            throw new BizException(CommonErrorCode.CONFLICT, "归档对象校验和不一致，拒绝恢复演练");
        }

        List<Map<String, String>> logRows = parseCsv(gunzip(logsGz));
        List<Map<String, String>> chainRows = parseJsonl(gunzip(chainGz));
        boolean chainOk = verifyChain(chainRows);
        Set<Long> logIds = new LinkedHashSet<>();
        for (Map<String, String> row : logRows) {
            logIds.add(Long.parseLong(row.get("id")));
        }
        boolean matched = chainRows.size() <= logRows.size();
        for (Map<String, String> row : chainRows) {
            Long logId = parseLong(row.get("log_id"));
            if (logId == null || !logIds.contains(logId)) {
                matched = false;
                break;
            }
        }
        Instant restoredAt = Instant.now();
        mapper.markArchiveRestored(archiveId, restoredAt);

        long tenantId = ((Number) archive.get("tenant_id")).longValue();
        String message = "恢复演练完成：日志 " + logRows.size() + " 行，链 " + chainRows.size()
                + " 行，校验和一致=" + checksumVerified + "，链连续=" + chainOk + "，日志链对应=" + matched;
        return new RestoreDrillResult(archiveId, tenantId, (String) archive.get("partition_key"),
                logRows.size(), chainRows.size(), checksumVerified, chainOk, matched, restoredAt, message);
    }

    @Transactional
    public void markPurged(String partitionKey, Instant purgedAt) {
        mapper.markArchivesPurged(partitionKey, purgedAt);
    }

    private void verifyReadBack(AuditArchiveStorage.StoredObject object) {
        byte[] stored = storage.get(object.objectKey());
        if (!sha256Hex(stored).equals(object.sha256())) {
            throw new IllegalStateException("归档对象读回校验失败: " + object.objectKey());
        }
    }

    private byte[] gzip(byte[] content) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             GZIPOutputStream gzip = new GZIPOutputStream(output)) {
            gzip.write(content);
            gzip.finish();
            return output.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("归档压缩失败", ex);
        }
    }

    private byte[] gunzip(byte[] content) {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(content))) {
            return gzip.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("归档解压失败", ex);
        }
    }

    private byte[] csv(List<Map<String, Object>> rows, String[] headers) {
        StringBuilder builder = new StringBuilder();
        builder.append(String.join(",", headers)).append('\n');
        for (Map<String, Object> row : rows) {
            for (int i = 0; i < headers.length; i++) {
                if (i > 0) {
                    builder.append(',');
                }
                builder.append(escapeCsv(stringValue(row.get(headers[i]))));
            }
            builder.append('\n');
        }
        return builder.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] jsonl(List<Map<String, Object>> rows, String[] headers) {
        StringBuilder builder = new StringBuilder();
        try {
            for (Map<String, Object> row : rows) {
                Map<String, Object> ordered = new LinkedHashMap<>();
                for (String header : headers) {
                    ordered.put(header, row.get(header) instanceof Instant instant ? instant.toString()
                            : row.get(header) instanceof OffsetDateTime odt ? odt.toInstant().toString()
                            : row.get(header));
                }
                builder.append(objectMapper.writeValueAsString(ordered)).append('\n');
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("归档链 JSONL 序列化失败", ex);
        }
        return builder.toString().getBytes(StandardCharsets.UTF_8);
    }

    private List<Map<String, String>> parseCsv(byte[] content) {
        List<List<String>> rows = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        String text = new String(content, StandardCharsets.UTF_8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                current.add(field.toString());
                field.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                current.add(field.toString());
                field.setLength(0);
                rows.add(current);
                current = new ArrayList<>();
            } else {
                field.append(c);
            }
        }
        if (field.length() > 0 || !current.isEmpty()) {
            current.add(field.toString());
            rows.add(current);
        }
        if (rows.isEmpty()) {
            return List.of();
        }
        List<String> headers = rows.get(0);
        List<Map<String, String>> result = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            List<String> values = rows.get(r);
            Map<String, String> row = new LinkedHashMap<>();
            for (int i = 0; i < headers.size(); i++) {
                row.put(headers.get(i), i < values.size() ? values.get(i) : "");
            }
            result.add(row);
        }
        return result;
    }

    private List<Map<String, String>> parseJsonl(byte[] content) {
        List<Map<String, String>> rows = new ArrayList<>();
        String text = new String(content, StandardCharsets.UTF_8);
        for (String line : text.split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            try {
                JsonNode node = objectMapper.readTree(line);
                Map<String, String> row = new LinkedHashMap<>();
                node.fields().forEachRemaining(entry -> row.put(entry.getKey(),
                        entry.getValue().isNull() ? null : entry.getValue().asText()));
                rows.add(row);
            } catch (IOException ex) {
                throw new IllegalStateException("归档链行解析失败", ex);
            }
        }
        return rows;
    }

    private boolean verifyChain(List<Map<String, String>> chainRows) {
        long expectedSeq = 1L;
        String expectedPrev = AuditChainHasher.ZERO_HASH;
        for (Map<String, String> row : chainRows) {
            Long seq = parseLong(row.get("seq_no"));
            String contentHash = row.get("content_hash");
            String prevHash = row.get("prev_hash");
            String chainHash = row.get("chain_hash");
            if (seq == null || seq != expectedSeq || contentHash == null
                    || !expectedPrev.equals(prevHash)
                    || !AuditChainHasher.chainHash(prevHash, contentHash).equals(chainHash)) {
                return false;
            }
            expectedSeq++;
            expectedPrev = chainHash;
        }
        return true;
    }

    private Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String stringValue(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Instant instant) {
            return instant.toString();
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant().toString();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant().toString();
        }
        return String.valueOf(value);
    }

    private String escapeCsv(String value) {
        if (value.indexOf('"') < 0 && value.indexOf(',') < 0
                && value.indexOf('\n') < 0 && value.indexOf('\r') < 0) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    private String sha256Hex(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    private Object minLogId(List<Map<String, Object>> logs) {
        return logs.stream().map(row -> ((Number) row.get("id")).longValue())
                .min(Long::compareTo).orElse(null);
    }

    private Object maxLogId(List<Map<String, Object>> logs) {
        return logs.stream().map(row -> ((Number) row.get("id")).longValue())
                .max(Long::compareTo).orElse(null);
    }

    private Instant periodFrom(YearMonth month) {
        return month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private Instant periodTo(YearMonth month) {
        return month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private ArchiveView toView(Map<String, Object> row) {
        return new ArchiveView(
                ((Number) row.get("id")).longValue(),
                ((Number) row.get("tenant_id")).longValue(),
                (String) row.get("partition_key"),
                (String) row.get("partition_name"),
                toInstant(row.get("period_from")),
                toInstant(row.get("period_to")),
                (String) row.get("max_event_class"),
                ((Number) row.get("log_count")).longValue(),
                ((Number) row.get("chain_count")).longValue(),
                ((Number) row.get("chain_verified")).intValue() == 1,
                (String) row.get("first_chain_hash"),
                (String) row.get("last_chain_hash"),
                (String) row.get("archive_uri"),
                (String) row.get("manifest_uri"),
                (String) row.get("archive_sha256"),
                (String) row.get("manifest_sha256"),
                (String) row.get("worm_mode"),
                toInstant(row.get("retain_until")),
                (String) row.get("object_version_id"),
                (String) row.get("status"),
                toInstant(row.get("archived_at")),
                toInstant(row.get("purged_at")),
                (String) row.get("failure_reason"),
                toInstant(row.get("restored_at")));
    }

    private Instant toInstant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        return null;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
