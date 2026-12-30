package com.fenglin.cloud.audit.controller;

import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.audit.service.AuditAnchorService;
import com.fenglin.cloud.audit.service.AuditChainVerifier;
import com.fenglin.cloud.audit.service.AuditHashChain;
import com.fenglin.cloud.audit.service.AuditIngestService;
import com.fenglin.cloud.audit.service.AuditQueryService;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * audit 对外接口控制器，路径与参数遵循 ecosystem/contracts/openapi 契约。
 */
@Tag(name = "审计 · Audit")
@RestController
public class AuditController {

    private static final String CSV_HEADER = "id,tenantId,actorId,actorName,clientId,action,"
            + "objectType,objectId,result,detail,requestId,ip,occurredAt,chainSeq,prevHash,recordHash";

    private final JdbcTemplate jdbc;
    private final AuditIngestService ingestService;
    private final AuditQueryService queryService;
    private final AuditChainVerifier chainVerifier;
    private final AuditAnchorService anchorService;

    public AuditController(JdbcTemplate jdbc, AuditIngestService ingestService,
                           AuditQueryService queryService, AuditChainVerifier chainVerifier,
                           AuditAnchorService anchorService) {
        this.jdbc = jdbc;
        this.ingestService = ingestService;
        this.queryService = queryService;
        this.chainVerifier = chainVerifier;
        this.anchorService = anchorService;
    }

    /**
     * 处理采集，入参依次为事件。
     *
     * @param event 事件
     *
     * @return 采集
     */
    @PostMapping({"/api/v1/audit/events", "/api/audit/events"})
    @InternalEndpoint
    public ApiResponse<Map<String, String>> ingest(@RequestBody AuditEvent event) {
        AuditIngestService.IngestOutcome outcome = ingestService.ingest(event);
        return outcome.duplicate()
                ? ApiResponse.ok(Map.of("id", outcome.id(), "duplicate", "true"))
                : ApiResponse.ok(Map.of("id", outcome.id()));
    }

    /**
     * 查询列表相关数据，入参依次为limit 入参。
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    @GetMapping("/api/audit/events")
    @RequirePermission({"audit.read", "admin.audit.read"})
    public ApiResponse<List<AuditRow>> list(@RequestParam(defaultValue = "50") int limit) {
        int size = Math.max(1, Math.min(limit, 200));
        List<AuditRow> rows;
        if (TenantContext.isPlatformOperator()) {
            rows = jdbc.query("""
                            SELECT id, tenant_id, actor_id, actor_name, client_id, action, object_type, object_id,
                                   result, detail, request_id, ip, occurred_at, chain_scope, chain_seq, prev_hash,
                                   record_hash, hash_algo FROM audit_event ORDER BY occurred_at DESC LIMIT ?
                            """,
                    (rs, i) -> map(rs), size);
        } else {
            rows = jdbc.query("""
                            SELECT id, tenant_id, actor_id, actor_name, client_id, action, object_type, object_id,
                                   result, detail, request_id, ip, occurred_at, chain_scope, chain_seq, prev_hash,
                                   record_hash, hash_algo FROM audit_event WHERE tenant_id = ?
                            ORDER BY occurred_at DESC LIMIT ?
                            """,
                    (rs, i) -> map(rs), TenantContext.tenantId(), size);
        }
        return ApiResponse.ok(rows);
    }

    /**
     * 管理端审计检索：租户用户强制限定本租户；平台管理员可按参数跨租户检索。
     */
    @GetMapping("/api/audit/search")
    @RequirePermission({"audit.read", "admin.audit.read"})
    public ApiResponse<AuditQueryService.AuditPage> search(
            @RequestParam(required = false) String tenantId,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String objectType,
            @RequestParam(required = false) String objectId,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        AuditQueryService.Filter filter = new AuditQueryService.Filter(
                scopedTenant(tenantId), actor, action, objectType, objectId, result, keyword,
                parseInstant(from, "from"), parseInstant(to, "to"));
        return ApiResponse.ok(queryService.search(filter, page, size));
    }

    /**
     * 管理端审计导出（CSV，UTF-8 BOM，便于 Excel 直接打开）。导出行为本身应可追溯，
     * 由网关访问日志与操作审计共同留痕。
     */
    @GetMapping("/api/audit/export")
    @RequirePermission({"audit.read", "admin.audit.read"})
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String tenantId,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String objectType,
            @RequestParam(required = false) String objectId,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        AuditQueryService.Filter filter = new AuditQueryService.Filter(
                scopedTenant(tenantId), actor, action, objectType, objectId, result, keyword,
                parseInstant(from, "from"), parseInstant(to, "to"));
        List<AuditQueryService.AuditRecord> rows = queryService.export(filter);
        StringBuilder csv = new StringBuilder("\uFEFF").append(CSV_HEADER).append("\r\n");
        for (AuditQueryService.AuditRecord row : rows) {
            csv.append(csvRow(row)).append("\r\n");
        }
        String filename = "audit-export-" + Instant.now().toString().replace(":", "-") + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .header("X-FL-Audit-Rows", Integer.toString(rows.size()))
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 哈希链校验：不传 tenantId 时，平台管理员校验全部作用域；租户用户只能校验本租户。
     */
    @GetMapping("/api/audit/chain/verify")
    @RequirePermission({"audit.read", "admin.audit.read"})
    public ApiResponse<List<AuditChainVerifier.ChainReport>> verify(
            @RequestParam(required = false) String tenantId) {
        boolean platformOperator = TenantContext.isPlatformOperator();
        if (!platformOperator) {
            String scope = AuditHashChain.scopeOf(TenantContext.tenantId());
            return ApiResponse.ok(List.of(chainVerifier.verify(scope)));
        }
        if (tenantId != null && !tenantId.isBlank()) {
            return ApiResponse.ok(List.of(chainVerifier.verify(AuditHashChain.scopeOf(tenantId))));
        }
        return ApiResponse.ok(chainVerifier.verifyAll());
    }

    /**
     * 按区间校验：重算到 to 的链，并与覆盖该区间的日终锚定比对。
     */
    @GetMapping("/api/audit/chain/verify/range")
    @RequirePermission({"audit.read", "admin.audit.read"})
    public ApiResponse<AuditAnchorService.RangeReport> verifyRange(
            @RequestParam String scope,
            @RequestParam long fromSeq,
            @RequestParam long toSeq) {
        if (!TenantContext.isPlatformOperator()) {
            String allowed = AuditHashChain.scopeOf(TenantContext.tenantId());
            if (!allowed.equals(scope)) {
                throw ApiException.forbidden("仅可校验本租户的审计区间");
            }
        }
        return ApiResponse.ok(anchorService.verifyRange(scope, fromSeq, toSeq));
    }

    /** 日终锚定（可手工补采；定时任务见 AuditAnchorScheduler）。 */
    @PostMapping("/api/audit/anchor/run")
    @RequirePermission({"audit.anchor.run"})
    public ApiResponse<List<AuditAnchorService.AnchorRow>> runAnchor(
            @RequestParam(required = false) String date,
            @RequestParam(defaultValue = "manual") String trigger) {
        LocalDate anchorDate = date == null || date.isBlank()
                ? LocalDate.now(ZoneOffset.UTC)
                : LocalDate.parse(date.trim());
        return ApiResponse.ok(anchorService.anchor(anchorDate,
                TenantContext.userId() == null ? trigger : TenantContext.userId()));
    }

    @GetMapping("/api/audit/anchors")
    @RequirePermission({"audit.anchor.read", "admin.audit.read"})
    public ApiResponse<List<AuditAnchorService.AnchorRow>> anchors(
            @RequestParam(required = false) String scope) {
        return ApiResponse.ok(anchorService.anchors(scope));
    }

    /** 锚定比对：逐条校验链尾哈希、签名与锚定链连续性。 */
    @GetMapping("/api/audit/anchor/verify")
    @RequirePermission({"audit.anchor.read", "admin.audit.read"})
    public ApiResponse<List<AuditAnchorService.RangeReport>> verifyAnchors(
            @RequestParam(required = false) String scope) {
        List<AuditAnchorService.RangeReport> reports = new ArrayList<>();
        for (AuditAnchorService.AnchorRow row : anchorService.anchors(scope)) {
            reports.add(anchorService.verifyAnchor(row));
        }
        return ApiResponse.ok(reports);
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    @GetMapping("/api/audit/summary")
    @RequirePermission({"audit.read", "admin.audit.read"})
    public ApiResponse<Summary> summary() {
        boolean all = TenantContext.isPlatformOperator();
        String where = all ? "" : " WHERE tenant_id = ?";
        Object[] args = all ? new Object[]{} : new Object[]{TenantContext.tenantId()};
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_event" + where, Long.class, args);
        Long failures = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_event" + where + (where.isEmpty() ? " WHERE " : " AND ")
                        + "result = 'FAILURE'", Long.class, args);
        return ApiResponse.ok(new Summary(total == null ? 0 : total,
                failures == null ? 0 : failures));
    }

    private static String scopedTenant(String requestedTenant) {
        if (TenantContext.isPlatformOperator()) {
            return requestedTenant;
        }
        return TenantContext.tenantId();
    }

    private static Instant parseInstant(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 需为 ISO-8601 时间（如 2026-01-01T00:00:00Z）");
        }
    }

    private static String csvRow(AuditQueryService.AuditRecord row) {
        List<String> values = new ArrayList<>(16);
        values.add(row.id());
        values.add(row.tenantId());
        values.add(row.actorId());
        values.add(row.actorName());
        values.add(row.clientId());
        values.add(row.action());
        values.add(row.objectType());
        values.add(row.objectId());
        values.add(row.result());
        values.add(row.detail());
        values.add(row.requestId());
        values.add(row.ip());
        values.add(row.occurredAt());
        values.add(row.chainSeq() == null ? "" : Long.toString(row.chainSeq()));
        values.add(row.prevHash());
        values.add(row.recordHash());
        List<String> escaped = new ArrayList<>(values.size());
        for (String value : values) {
            escaped.add(escape(value));
        }
        return String.join(",", escaped);
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        String sanitized = value.replace("\r", " ").replace("\n", " ");
        return '"' + sanitized.replace("\"", "\"\"") + '"';
    }

    private static AuditRow map(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("occurred_at");
        return new AuditRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("actor_name"), rs.getString("client_id"), rs.getString("action"),
                rs.getString("object_type"), rs.getString("object_id"), rs.getString("result"),
                rs.getString("detail"), rs.getString("request_id"), rs.getString("ip"),
                ts == null ? null : ts.toInstant().toString());
    }

    /**
     * 审计记录，作为审计域内部传递的数据载体。
     */
    public record AuditRow(String id, String tenantId, String actorName, String clientId,
                           String action, String objectType, String objectId, String result,
                           String detail, String requestId, String ip, String occurredAt) {
    }

    /**
     * 审计记录，作为审计域内部传递的数据载体。
     */
    public record Summary(long total, long failures) {
    }
}
