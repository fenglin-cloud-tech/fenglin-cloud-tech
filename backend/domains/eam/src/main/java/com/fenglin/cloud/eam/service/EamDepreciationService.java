package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eam.dao.EamRepository;
import com.fenglin.cloud.eam.dao.EamRepository.AssetRow;
import com.fenglin.cloud.eam.dao.EamRepository.DetailRow;
import com.fenglin.cloud.eam.dao.EamRepository.RunRow;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationDetailPage;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationLine;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationPreview;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationRun;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationRunPage;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationRunRequest;
import com.fenglin.cloud.eam.event.EamTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 固定资产折旧：直线法与双倍余额递减法、残值率、使用年限、月度计提、折旧明细，
 * 计提完成后发布 {@code fl.eam.depreciation.run.v1} 由财务会计生成折旧凭证。
 *
 * <p>计提口径：当月增加的固定资产下月起计提，已处置/盘亏资产停止计提；
 * 直线法按「(原值 − 预计净残值) ÷ 使用月数」均摊，双倍余额递减法按
 * 「期初净值 × 2 ÷ 使用年数 ÷ 12」计提，最后两年改为按剩余可折旧金额均摊，
 * 任何方法均不会使净值低于预计净残值。</p>
 */
@Service
public class EamDepreciationService {

    private static final String ASSET_COLUMNS = """
            id, asset_no, name, category_id, category_code, category_name, spec, purchase_date,
            original_cost, residual_rate, useful_life_months, depreciation_method, department_id,
            department_name, custodian_id, custodian_name, location_id, location_name, source_id,
            source_name, status, accumulated_depreciation, net_value, depreciated_months,
            last_depreciation_period, disposed_at, dispose_type, remark, created_at, updated_at
            """;

    private static final String DEFAULT_EXPENSE_ACCOUNT = "660206";
    private static final String DEFAULT_ACCUMULATED_ACCOUNT = "1602";

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public EamDepreciationService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                  AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    record AccountMapping(String categoryId, String expenseAccountCode,
                          String accumulatedAccountCode) {
    }

    record Computed(AssetRow asset, BigDecimal amount, BigDecimal accumulatedAfter,
                    BigDecimal netAfter, String expenseAccountCode, String accumulatedAccountCode) {
    }

    // ---------------------------------------------------------------- 预览与计提

    /**
     * 处理相关数据，入参依次为期间。
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public DepreciationPreview preview(String period) {
        String tenantId = EamSupport.requireTenant();
        YearMonth month = EamSupport.period(period);
        String periodNo = month.toString();
        List<RunRow> existing = jdbc.query("""
                SELECT id, period_no, run_at, status, asset_count, total_amount, event_id, operator,
                       remark FROM eam_depreciation_run WHERE tenant_id = ? AND period_no = ?
                """, EamRepository.RUN_MAPPER, tenantId, periodNo);
        // 期间已计提时回放批次明细，保证预览与已过账结果同口径
        if (!existing.isEmpty()) {
            RunRow row = existing.get(0);
            return new DepreciationPreview(periodNo, row.assetCount(),
                    EamSupport.money(row.totalAmount()),
                    loadLines(tenantId, " AND run_id = ?", row.id()), true);
        }
        List<Computed> computed = compute(tenantId, month);
        return new DepreciationPreview(periodNo, computed.size(), total(computed),
                computed.stream().map(this::toLine).toList(), false);
    }

    /**
     * 执行相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DepreciationRun run(DepreciationRunRequest request) {
        String tenantId = EamSupport.requireTenant();
        YearMonth month = EamSupport.period(request == null ? null : request.period());
        String periodNo = month.toString();
        List<RunRow> existing = jdbc.query("""
                SELECT id, period_no, run_at, status, asset_count, total_amount, event_id, operator,
                       remark FROM eam_depreciation_run WHERE tenant_id = ? AND period_no = ?
                """, EamRepository.RUN_MAPPER, tenantId, periodNo);
        if (!existing.isEmpty()) {
            throw EamSupport.conflict("期间 " + periodNo + " 已计提折旧（批次 "
                    + existing.get(0).id() + "），如需重算请先调整资产数据");
        }
        List<Computed> computed = compute(tenantId, month);
        if (computed.isEmpty()) {
            throw ApiException.unprocessable("期间 " + periodNo + " 没有需要计提折旧的资产");
        }
        String runId = EamSupport.id("dep");
        Timestamp now = Timestamp.from(Instant.now());
        BigDecimal total = total(computed);
        jdbc.update("""
                        INSERT INTO eam_depreciation_run (id, tenant_id, period_no, run_at, status,
                            asset_count, total_amount, event_id, operator, remark, created_at,
                            updated_at)
                        VALUES (?, ?, ?, ?, 'POSTED', ?, ?, NULL, ?, ?, ?, ?)
                        """,
                runId, tenantId, periodNo, now, computed.size(), total,
                EamSupport.operatorName(), EamSupport.trimToNull(request.remark()), now, now);
        for (Computed item : computed) {
            jdbc.update("""
                            INSERT INTO eam_depreciation_detail (id, tenant_id, run_id, asset_id,
                                asset_no, asset_name, category_code, period_no, method,
                                original_cost, net_before, amount, accumulated_after, net_after,
                                created_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    EamSupport.id("depd"), tenantId, runId, item.asset().id(),
                    item.asset().assetNo(), item.asset().name(), item.asset().categoryCode(),
                    periodNo, item.asset().method(), item.asset().originalCost(),
                    item.asset().netValue(), item.amount(), item.accumulatedAfter(), item.netAfter(),
                    now);
            jdbc.update("""
                            UPDATE eam_asset SET accumulated_depreciation = ?, net_value = ?,
                                depreciated_months = depreciated_months + 1,
                                last_depreciation_period = ?, updated_at = ?
                            WHERE tenant_id = ? AND id = ?
                            """,
                    item.accumulatedAfter(), item.netAfter(), periodNo, now, tenantId,
                    item.asset().id());
        }
        String eventId = publish(tenantId, runId, periodNo, total, computed, now);
        jdbc.update("UPDATE eam_depreciation_run SET event_id = ?, updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", eventId, now, tenantId, runId);
        audit(tenantId, "EAM_DEPRECIATION_RUN", runId, "计提 " + periodNo + " 折旧，资产 "
                + computed.size() + " 项，金额=" + total + "，事件=" + eventId);
        return runDetail(runId);
    }

    // ---------------------------------------------------------------- 查询

    /**
     * 处理相关数据，入参依次为期间、页码、每页条数。
     *
     * @param period 期间
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public DepreciationRunPage runs(String period, String page, String size) {
        String tenantId = EamSupport.requireTenant();
        int currentPage = EamSupport.page(page);
        int pageSize = EamSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (period != null && !period.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(EamSupport.period(period).toString());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_depreciation_run" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<DepreciationRun> items = jdbc.query("""
                        SELECT id, period_no, run_at, status, asset_count, total_amount, event_id,
                               operator, remark FROM eam_depreciation_run
                        """ + where + " ORDER BY period_no DESC LIMIT ? OFFSET ?",
                EamRepository.RUN_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toRun(row, null))
                .toList();
        return new DepreciationRunPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 执行明细，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 明细
     */
    public DepreciationRun runDetail(String runId) {
        String tenantId = EamSupport.requireTenant();
        RunRow row = jdbc.query("""
                        SELECT id, period_no, run_at, status, asset_count, total_amount, event_id,
                               operator, remark FROM eam_depreciation_run
                        WHERE tenant_id = ? AND id = ?
                        """, EamRepository.RUN_MAPPER, tenantId, runId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("折旧批次不存在：" + runId));
        return toRun(row, loadLines(tenantId, " AND run_id = ?", row.id()));
    }

    /**
     * 处理相关数据，入参依次为期间、assetId 入参、页码、每页条数。
     *
     * @param period 期间
     *
     * @param assetId assetId 入参
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public DepreciationDetailPage details(String period, String assetId, String page, String size) {
        String tenantId = EamSupport.requireTenant();
        int currentPage = EamSupport.page(page);
        int pageSize = EamSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (period != null && !period.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(EamSupport.period(period).toString());
        }
        if (assetId != null && !assetId.isBlank()) {
            where.append(" AND asset_id = ?");
            args.add(assetId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_depreciation_detail" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<DepreciationLine> items = jdbc.query("""
                        SELECT id, run_id, asset_id, asset_no, asset_name, category_code, period_no,
                               method, original_cost, net_before, amount, accumulated_after, net_after
                        FROM eam_depreciation_detail
                        """ + where + " ORDER BY period_no DESC, asset_no LIMIT ? OFFSET ?",
                EamRepository.DETAIL_MAPPER, pageArgs.toArray()).stream()
                .map(this::toLine)
                .toList();
        return new DepreciationDetailPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    // ---------------------------------------------------------------- 内部

    private List<Computed> compute(String tenantId, YearMonth month) {
        LocalDate periodStart = month.atDay(1);
        Map<String, AccountMapping> mappings = new LinkedHashMap<>();
        jdbc.query("""
                        SELECT id, expense_account_code, accumulated_account_code
                        FROM eam_asset_category WHERE tenant_id = ?
                        """, (rs, index) -> new AccountMapping(rs.getString("id"),
                        rs.getString("expense_account_code"), rs.getString("accumulated_account_code")),
                tenantId).forEach(mapping -> mappings.put(mapping.categoryId(), mapping));
        List<AssetRow> assets = jdbc.query("SELECT " + ASSET_COLUMNS + " FROM eam_asset"
                        + " WHERE tenant_id = ? AND status NOT IN ('DISPOSED', 'LOST')"
                        + " AND purchase_date < ? AND net_value > 0 ORDER BY asset_no",
                EamRepository.ASSET_MAPPER, tenantId, periodStart);
        List<Computed> result = new ArrayList<>();
        for (AssetRow asset : assets) {
            BigDecimal amount = monthlyAmount(asset);
            BigDecimal residualValue = EamSupport.money(
                    asset.originalCost().multiply(asset.residualRate()));
            BigDecimal maxDepreciable = asset.netValue().subtract(residualValue);
            if (amount.signum() <= 0 || maxDepreciable.signum() <= 0) {
                continue;
            }
            if (amount.compareTo(maxDepreciable) > 0) {
                amount = maxDepreciable;
            }
            amount = EamSupport.money(amount);
            if (amount.signum() <= 0) {
                continue;
            }
            AccountMapping mapping = mappings.get(asset.categoryId());
            result.add(new Computed(asset, amount,
                    EamSupport.money(asset.accumulatedDepreciation().add(amount)),
                    EamSupport.money(asset.netValue().subtract(amount)),
                    mapping == null || mapping.expenseAccountCode() == null
                            ? DEFAULT_EXPENSE_ACCOUNT : mapping.expenseAccountCode(),
                    mapping == null || mapping.accumulatedAccountCode() == null
                            ? DEFAULT_ACCUMULATED_ACCOUNT : mapping.accumulatedAccountCode()));
        }
        return result;
    }

    private BigDecimal monthlyAmount(AssetRow asset) {
        int remaining = asset.usefulLifeMonths() - asset.depreciatedMonths();
        if (remaining <= 0) {
            return EamSupport.ZERO;
        }
        if (EamSupport.METHOD_DOUBLE_DECLINING.equals(asset.method())) {
            if (remaining <= 24) {
                BigDecimal residualValue = EamSupport.money(
                        asset.originalCost().multiply(asset.residualRate()));
                BigDecimal remainingNet = asset.netValue().subtract(residualValue);
                if (remainingNet.signum() <= 0) {
                    return EamSupport.ZERO;
                }
                return remainingNet.divide(BigDecimal.valueOf(remaining), 2, RoundingMode.HALF_UP);
            }
            return asset.netValue().multiply(BigDecimal.valueOf(2))
                    .divide(BigDecimal.valueOf(asset.usefulLifeMonths()), 2, RoundingMode.HALF_UP);
        }
        BigDecimal base = asset.originalCost()
                .multiply(BigDecimal.ONE.subtract(asset.residualRate()));
        return base.divide(BigDecimal.valueOf(asset.usefulLifeMonths()), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal total(List<Computed> computed) {
        BigDecimal total = EamSupport.ZERO;
        for (Computed item : computed) {
            total = total.add(item.amount());
        }
        return EamSupport.money(total);
    }

    private List<DepreciationLine> loadLines(String tenantId, String condition, String runId) {
        return jdbc.query("""
                        SELECT id, run_id, asset_id, asset_no, asset_name, category_code, period_no,
                               method, original_cost, net_before, amount, accumulated_after, net_after
                        FROM eam_depreciation_detail WHERE tenant_id = ?
                        """ + condition + " ORDER BY asset_no",
                EamRepository.DETAIL_MAPPER, tenantId, runId).stream()
                .map(this::toLine)
                .toList();
    }

    private String publish(String tenantId, String runId, String periodNo, BigDecimal total,
                           List<Computed> computed, Timestamp now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", runId);
        payload.put("period", periodNo);
        payload.put("tenantId", tenantId);
        payload.put("currency", EamSupport.CURRENCY);
        payload.put("entryCount", computed.size());
        payload.put("totalAmount", total);
        payload.put("runAt", now.toInstant().toString());
        payload.put("operator", EamSupport.operatorName());
        List<Map<String, Object>> lines = new ArrayList<>();
        for (Computed item : computed) {
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("assetId", item.asset().id());
            line.put("assetNo", item.asset().assetNo());
            line.put("assetName", item.asset().name());
            line.put("categoryCode", item.asset().categoryCode());
            line.put("method", item.asset().method());
            line.put("expenseAccountCode", item.expenseAccountCode());
            line.put("accumulatedAccountCode", item.accumulatedAccountCode());
            line.put("amount", item.amount());
            lines.add(line);
        }
        payload.put("lines", lines);
        return eventPublisher.publish(EamTopics.DEPRECIATION_RUN, EamTopics.DEPRECIATION_RUN, payload);
    }

    private DepreciationRun toRun(RunRow row, List<DepreciationLine> items) {
        return new DepreciationRun(row.id(), row.periodNo(), row.status(), row.assetCount(),
                EamSupport.money(row.totalAmount()), row.eventId(), row.operator(),
                EamSupport.iso(row.runAt()), row.remark(), items);
    }

    private DepreciationLine toLine(Computed item) {
        return new DepreciationLine(item.asset().id(), item.asset().assetNo(),
                item.asset().name(), item.asset().categoryCode(), item.asset().method(),
                EamSupport.methodLabel(item.asset().method()),
                EamSupport.money(item.asset().originalCost()),
                EamSupport.money(item.asset().netValue()), item.amount(),
                item.accumulatedAfter(), item.netAfter());
    }

    private DepreciationLine toLine(DetailRow row) {
        return new DepreciationLine(row.assetId(), row.assetNo(), row.assetName(),
                row.categoryCode(), row.method(), EamSupport.methodLabel(row.method()),
                EamSupport.money(row.originalCost()), EamSupport.money(row.netBefore()),
                EamSupport.money(row.amount()), EamSupport.money(row.accumulatedAfter()),
                EamSupport.money(row.netAfter()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "eam_depreciation",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
