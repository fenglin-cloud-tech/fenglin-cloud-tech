package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ConsolidationRun;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ConsolidationRunPage;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ConsolidationRunRequest;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ConsolidationStatement;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ConsolidationStatementLine;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.EliminationEntry;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.EntityFigure;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.EntityFigureRequest;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.GroupEntity;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.GroupEntityList;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.GroupEntityRequest;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.InternalReconciliation;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.InternalTransaction;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.InternalTransactionCreate;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.InternalTransactionPage;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ReconciliationReport;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.StatementSection;
import com.fenglin.cloud.fin.event.FinTopics;

/**
 * 集团合并：合并架构与持股比例、主体报表数、内部交易与往来对账、抵消分录（内部交易、
 * 内部往来、权益抵消与商誉/少数股东权益）、合并资产负债表/利润表/现金流量表与多口径披露。
 *
 * <p>合并批次完成发布 {@code fl.fin.consolidation.completed.v1}；每次运行生成独立批次，
 * 保留抵消分录与两口径（法定 STATUTORY / 管理 MANAGEMENT）合并报表行，支持追溯。</p>
 */
@Service
public class FinConsolidationService {

    private static final Set<String> METHODS = Set.of("FULL", "EQUITY", "NONE");
    private static final Set<String> STATEMENTS = Set.of("BS", "PL", "CF");
    private static final Set<String> CALIBERS = Set.of("STATUTORY", "MANAGEMENT");
    private static final Set<String> TRANSACTION_TYPES =
            Set.of("GOODS", "SERVICE", "ASSET", "FUND", "LOAN");
    private static final Set<String> TRANSACTION_STATUSES =
            Set.of("OPEN", "MATCHED", "DIFFERENT", "ELIMINATED", "CANCELLED");
    private static final Set<String> BS_SECTIONS = Set.of("ASSET_CURRENT", "ASSET_NONCURRENT",
            "LIABILITY_CURRENT", "LIABILITY_NONCURRENT", "EQUITY");
    private static final Set<String> PL_SECTIONS = Set.of("REVENUE", "COST", "EXPENSE");
    private static final Set<String> CF_SECTIONS = Set.of("OPERATING", "INVESTING", "FINANCING");
    private static final List<String> BS_ORDER = List.of("ASSET_CURRENT", "ASSET_NONCURRENT",
            "LIABILITY_CURRENT", "LIABILITY_NONCURRENT", "EQUITY");
    private static final List<String> PL_ORDER = List.of("REVENUE", "COST", "EXPENSE");
    private static final List<String> CF_ORDER = List.of("OPERATING", "INVESTING", "FINANCING");
    private static final Map<String, String> SECTION_NAMES = Map.ofEntries(
            Map.entry("ASSET_CURRENT", "流动资产"), Map.entry("ASSET_NONCURRENT", "非流动资产"),
            Map.entry("LIABILITY_CURRENT", "流动负债"),
            Map.entry("LIABILITY_NONCURRENT", "非流动负债"), Map.entry("EQUITY", "所有者权益"),
            Map.entry("REVENUE", "营业收入"), Map.entry("COST", "营业成本"),
            Map.entry("EXPENSE", "期间费用"), Map.entry("OPERATING", "经营活动"),
            Map.entry("INVESTING", "投资活动"), Map.entry("FINANCING", "筹资活动"));
    private static final Map<String, String> STATEMENT_NAMES = Map.of("BS", "合并资产负债表",
            "PL", "合并利润表", "CF", "合并现金流量表");
    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    private record AccountMeta(String statement, String section, String lineCode,
                               String lineName) {
    }

    private static final Map<String, AccountMeta> ACCOUNTS = Map.ofEntries(
            Map.entry("6001", new AccountMeta("PL", "REVENUE", "6001", "主营业务收入")),
            Map.entry("6401", new AccountMeta("PL", "COST", "6401", "主营业务成本")),
            Map.entry("6602", new AccountMeta("PL", "EXPENSE", "6602", "管理费用")),
            Map.entry("1122", new AccountMeta("BS", "ASSET_CURRENT", "1122", "应收账款")),
            Map.entry("2202", new AccountMeta("BS", "LIABILITY_CURRENT", "2202", "应付账款")),
            Map.entry("1511", new AccountMeta("BS", "ASSET_NONCURRENT", "1511", "长期股权投资")),
            Map.entry("1801", new AccountMeta("BS", "ASSET_NONCURRENT", "1801", "商誉")),
            Map.entry("4001", new AccountMeta("BS", "EQUITY", "4001", "实收资本")),
            Map.entry("4104", new AccountMeta("BS", "EQUITY", "4104", "利润分配")),
            Map.entry("4201", new AccountMeta("BS", "EQUITY", "4201", "少数股东权益")),
            Map.entry("4202", new AccountMeta("BS", "EQUITY", "4202", "资本公积")));

    private record EntityRow(String id, String tenantId, String code, String name,
                             String parentCode, BigDecimal ownershipPct, String method,
                             BigDecimal investmentAmount, String currency, String status,
                             int sortOrder, Timestamp createdAt, Timestamp updatedAt) {
    }

    private record FigureRow(String id, String entityId, String periodNo, String statement,
                             String section, String lineCode, String lineName, String caliber,
                             BigDecimal amount) {
    }

    private record LineKey(String statement, String section, String lineCode, String lineName) {
    }

    private record Elim(String type, AccountMeta debit, AccountMeta credit, BigDecimal amount,
                        String sourceRef, String description) {
    }

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public FinConsolidationService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                   AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 合并架构

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public GroupEntityList entities() {
        String tenantId = FinSupport.requireTenant();
        List<EntityRow> rows = entityRows(tenantId);
        Map<String, EntityRow> byCode = new LinkedHashMap<>();
        for (EntityRow row : rows) {
            byCode.put(row.code(), row);
        }
        List<GroupEntity> items = rows.stream().map(row -> toGroupEntity(row, byCode)).toList();
        BigDecimal ownership = items.stream()
                .filter(item -> item.parentCode() != null)
                .filter(item -> "FULL".equals(item.consolidationMethod()))
                .map(GroupEntity::effectivePct).reduce(FinSupport.ZERO, FinSupport::sum);
        int full = (int) items.stream().filter(item -> "FULL".equals(item.consolidationMethod()))
                .count();
        int equity = (int) items.stream()
                .filter(item -> "EQUITY".equals(item.consolidationMethod())).count();
        return new GroupEntityList(items, items.size(), FinSupport.money(ownership), full, equity);
    }

    /**
     * 处理相关数据，入参依次为entityId 入参。
     *
     * @param entityId entityId 入参
     *
     * @return 相关数据
     */
    public GroupEntity entity(String entityId) {
        String tenantId = FinSupport.requireTenant();
        EntityRow row = requireEntity(tenantId, entityId);
        Map<String, EntityRow> byCode = new LinkedHashMap<>();
        for (EntityRow value : entityRows(tenantId)) {
            byCode.put(value.code(), value);
        }
        return toGroupEntity(row, byCode);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public GroupEntity createEntity(GroupEntityRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String code = requireText(request.code(), "主体编码");
        String name = requireText(request.name(), "主体名称");
        String method = normalizeMethod(request.consolidationMethod());
        String parentCode = text(request.parentCode());
        if (parentCode != null) {
            ensureParentExists(tenantId, parentCode, code);
        }
        BigDecimal pct = ownershipPct(request.ownershipPct());
        String id = FinSupport.id("ge");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO fin_group_entity (id, tenant_id, code, name, parent_code,
                        ownership_pct, consolidation_method, investment_amount, currency, status,
                        sort_order, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, code, name, parentCode, pct, method,
                    FinSupport.money(request.investmentAmount()),
                    currency(request.currency()),
                    request.status() == null || request.status().isBlank() ? "ACTIVE"
                            : request.status().trim().toUpperCase(),
                    request.sortOrder() == null ? 10 : request.sortOrder(), now, now);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("合并主体编码已存在：" + code);
        }
        audit(tenantId, "FIN_CONSOLIDATION_ENTITY_CREATE", id,
                "新增合并主体 " + code + "，持股 " + pct + "%，方法 " + method);
        return entity(id);
    }

    /**
     * 更新相关数据，入参依次为entityId 入参、请求体。
     *
     * @param entityId entityId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public GroupEntity updateEntity(String entityId, GroupEntityRequest request) {
        String tenantId = FinSupport.requireTenant();
        EntityRow row = requireEntity(tenantId, entityId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String parentCode = request.parentCode() == null ? row.parentCode()
                : text(request.parentCode());
        if (parentCode != null) {
            ensureParentExists(tenantId, parentCode, row.code());
        }
        jdbc.update("""
                UPDATE fin_group_entity SET name = ?, parent_code = ?, ownership_pct = ?,
                    consolidation_method = ?, investment_amount = ?, currency = ?, status = ?,
                    sort_order = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                parentCode,
                request.ownershipPct() == null ? row.ownershipPct()
                        : ownershipPct(request.ownershipPct()),
                request.consolidationMethod() == null || request.consolidationMethod().isBlank()
                        ? row.method() : normalizeMethod(request.consolidationMethod()),
                request.investmentAmount() == null ? row.investmentAmount()
                        : FinSupport.money(request.investmentAmount()),
                request.currency() == null || request.currency().isBlank() ? row.currency()
                        : currency(request.currency()),
                request.status() == null || request.status().isBlank() ? row.status()
                        : request.status().trim().toUpperCase(),
                request.sortOrder() == null ? row.sortOrder() : request.sortOrder(),
                Timestamp.from(Instant.now()), tenantId, entityId);
        audit(tenantId, "FIN_CONSOLIDATION_ENTITY_UPDATE", entityId, "修改合并主体 " + row.code());
        return entity(entityId);
    }

    // ---------------------------------------------------------------- 主体报表数

    public List<EntityFigure> figures(String periodNo, String entityId, String statement,
                                      String caliber) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(normalizePeriod(periodNo));
        }
        if (entityId != null && !entityId.isBlank()) {
            where.append(" AND entity_id = ?");
            args.add(entityId.trim());
        }
        if (statement != null && !statement.isBlank()) {
            where.append(" AND statement = ?");
            args.add(normalizeStatement(statement));
        }
        if (caliber != null && !caliber.isBlank()) {
            where.append(" AND caliber = ?");
            args.add(normalizeCaliber(caliber));
        }
        return jdbc.query("""
                        SELECT id, tenant_id, entity_id, period_no, statement, section, line_code,
                               line_name, caliber, amount
                        FROM fin_entity_figure""" + where
                        + " ORDER BY period_no DESC, entity_id, statement, line_code",
                FinConsolidationService::mapFigure, args.toArray()).stream()
                .map(this::toFigure).toList();
    }

    /**
     * 导入主体报表数：按 (主体, 期间, 报表, 报表行, 口径) 覆盖写入，用于合并前收集子报表。
     */
    @Transactional
    public List<EntityFigure> importFigures(List<EntityFigureRequest> requests) {
        String tenantId = FinSupport.requireTenant();
        if (requests == null || requests.isEmpty()) {
            throw ApiException.badRequest("报表数不能为空");
        }
        Timestamp now = Timestamp.from(Instant.now());
        Set<String> periods = new LinkedHashSet<>();
        for (EntityFigureRequest request : requests) {
            if (request == null) {
                continue;
            }
            EntityRow entity = requireEntity(tenantId,
                    requireText(request.entityId(), "主体"));
            String periodNo = normalizePeriod(requireText(request.periodNo(), "期间"));
            String statement = normalizeStatement(request.statement());
            String section = normalizeSection(statement, request.section());
            String lineCode = requireText(request.lineCode(), "报表行编码");
            String caliber = normalizeCaliber(request.caliber());
            jdbc.update("""
                    DELETE FROM fin_entity_figure WHERE tenant_id = ? AND entity_id = ?
                      AND period_no = ? AND statement = ? AND line_code = ? AND caliber = ?
                    """, tenantId, entity.id(), periodNo, statement, lineCode, caliber);
            jdbc.update("""
                    INSERT INTO fin_entity_figure (id, tenant_id, entity_id, period_no, statement,
                        section, line_code, line_name, caliber, amount, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, FinSupport.id("ef"), tenantId, entity.id(), periodNo, statement, section,
                    lineCode,
                    request.lineName() == null || request.lineName().isBlank() ? lineCode
                            : request.lineName().trim(),
                    caliber, FinSupport.money(request.amount()), now);
            periods.add(entity.code() + "@" + periodNo);
        }
        audit(tenantId, "FIN_CONSOLIDATION_FIGURE_IMPORT", String.join(",", periods),
                "导入主体报表数 " + requests.size() + " 行");
        return figures(null, null, null, null);
    }

    // ---------------------------------------------------------------- 内部交易与对账

    /**
     * 处理内部，入参依次为periodNo 入参、状态。
     *
     * @param periodNo periodNo 入参
     *
     * @param status 状态
     *
     * @return 内部
     */
    public InternalTransactionPage internalTransactions(String periodNo, String status) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE t.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND t.period_no = ?");
            args.add(normalizePeriod(periodNo));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND t.status = ?");
            args.add(normalizeTransactionStatus(status));
        }
        List<InternalTransaction> items = jdbc.query("""
                        SELECT t.id, t.period_no, t.transaction_no, t.from_entity_id,
                               f.name AS from_name, t.to_entity_id, s.name AS to_name,
                               t.transaction_type, t.amount, t.counterparty_amount, t.currency,
                               t.status, t.description, t.created_at, t.updated_at
                        FROM fin_internal_transaction t
                        LEFT JOIN fin_group_entity f ON f.tenant_id = t.tenant_id
                            AND f.id = t.from_entity_id
                        LEFT JOIN fin_group_entity s ON s.tenant_id = t.tenant_id
                            AND s.id = t.to_entity_id""" + where
                        + " ORDER BY t.period_no DESC, t.transaction_no",
                FinConsolidationService::mapTransaction, args.toArray()).stream()
                .map(this::toTransaction).toList();
        BigDecimal total = items.stream().map(InternalTransaction::amount)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        Map<String, Integer> statusCounts = new LinkedHashMap<>();
        for (String value : List.of("OPEN", "MATCHED", "DIFFERENT", "ELIMINATED", "CANCELLED")) {
            statusCounts.put(value, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_internal_transaction"
                + " WHERE tenant_id = ? GROUP BY status", rs -> {
            statusCounts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return new InternalTransactionPage(items, items.size(), total, statusCounts);
    }

    /**
     * 创建内部，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 内部
     */
    @Transactional
    public InternalTransaction createInternalTransaction(InternalTransactionCreate request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String periodNo = normalizePeriod(requireText(request.periodNo(), "期间"));
        EntityRow from = requireEntity(tenantId,
                requireText(request.fromEntityId(), "交易出让方"));
        EntityRow to = requireEntity(tenantId, requireText(request.toEntityId(), "交易受让方"));
        if (from.id().equals(to.id())) {
            throw ApiException.badRequest("内部交易双方不能为同一主体");
        }
        String type = normalizeTransactionType(request.transactionType());
        BigDecimal amount = FinSupport.money(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("内部交易金额必须大于 0");
        }
        BigDecimal counterparty = request.counterpartyAmount() == null ? amount
                : FinSupport.money(request.counterpartyAmount());
        if (counterparty.signum() < 0) {
            throw ApiException.badRequest("对手方确认金额不能为负数");
        }
        String revenueAccount = accountCode(request.revenueAccount(), "6001");
        String costAccount = accountCode(request.costAccount(), "6401");
        String receivableAccount = accountCode(request.receivableAccount(), "1122");
        String payableAccount = accountCode(request.payableAccount(), "2202");
        String status = amount.subtract(counterparty).abs().compareTo(TOLERANCE) <= 0
                ? "MATCHED" : "DIFFERENT";
        String id = FinSupport.id("it");
        String transactionNo = request.transactionNo() == null || request.transactionNo().isBlank()
                ? nextTransactionNo(tenantId, periodNo) : request.transactionNo().trim();
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO fin_internal_transaction (id, tenant_id, period_no, transaction_no,
                        from_entity_id, to_entity_id, transaction_type, amount, counterparty_amount,
                        currency, revenue_account, cost_account, receivable_account,
                        payable_account, status, description, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, periodNo, transactionNo, from.id(), to.id(), type, amount,
                    counterparty, currency(request.currency()), revenueAccount, costAccount,
                    receivableAccount, payableAccount, status,
                    FinSupport.clip(text(request.description()), 500), now, now);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("内部交易编号已存在：" + transactionNo);
        }
        audit(tenantId, "FIN_CONSOLIDATION_INTERNAL_TRANSACTION_CREATE", id,
                "登记内部交易 " + transactionNo + "，" + from.code() + "→" + to.code() + "，金额 "
                        + amount);
        return internalTransactions(periodNo, null).items().stream()
                .filter(item -> item.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.notFound("内部交易不存在：" + id));
    }

    /**
     * 内部往来对账：按期间 + 交易双方汇总己方金额与对手确认金额，差异为 0 记 MATCHED。
     */
    @Transactional
    public ReconciliationReport reconcile(String periodNo) {
        String tenantId = FinSupport.requireTenant();
        String period = normalizePeriod(requireText(periodNo, "期间"));
        List<Map<String, Object>> groups = jdbc.queryForList("""
                SELECT from_entity_id, to_entity_id, SUM(amount) AS our_amount,
                       SUM(counterparty_amount) AS counterparty_amount
                FROM fin_internal_transaction
                WHERE tenant_id = ? AND period_no = ? AND status <> 'CANCELLED'
                GROUP BY from_entity_id, to_entity_id
                ORDER BY from_entity_id, to_entity_id
                """, tenantId, period);
        Timestamp now = Timestamp.from(Instant.now());
        for (Map<String, Object> group : groups) {
            String fromId = String.valueOf(group.get("from_entity_id"));
            String toId = String.valueOf(group.get("to_entity_id"));
            BigDecimal ours = FinSupport.money((BigDecimal) group.get("our_amount"));
            BigDecimal counterpart = FinSupport.money(
                    (BigDecimal) group.get("counterparty_amount"));
            BigDecimal difference = FinSupport.money(ours.subtract(counterpart));
            String status = difference.abs().compareTo(TOLERANCE) <= 0 ? "MATCHED" : "DIFFERENT";
            jdbc.update("""
                    DELETE FROM fin_internal_reconciliation
                    WHERE tenant_id = ? AND period_no = ? AND from_entity_id = ? AND to_entity_id = ?
                    """, tenantId, period, fromId, toId);
            jdbc.update("""
                    INSERT INTO fin_internal_reconciliation (id, tenant_id, period_no,
                        from_entity_id, to_entity_id, our_amount, counterparty_amount, difference,
                        status, reconciled_at, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, FinSupport.id("ir"), tenantId, period, fromId, toId, ours, counterpart,
                    difference, status, now, now);
            jdbc.update("""
                    UPDATE fin_internal_transaction SET status = ?, updated_at = ?
                    WHERE tenant_id = ? AND period_no = ? AND from_entity_id = ?
                      AND to_entity_id = ? AND status <> 'CANCELLED'
                    """, status, now, tenantId, period, fromId, toId);
        }
        audit(tenantId, "FIN_CONSOLIDATION_RECONCILE", period, "内部往来对账 " + period + "，"
                + groups.size() + " 组");
        return reconciliation(period);
    }

    /**
     * 处理相关数据，入参依次为periodNo 入参。
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    public ReconciliationReport reconciliation(String periodNo) {
        String tenantId = FinSupport.requireTenant();
        String period = normalizePeriod(requireText(periodNo, "期间"));
        List<InternalReconciliation> items = jdbc.query("""
                        SELECT r.id, r.period_no, r.from_entity_id, f.name AS from_name,
                               r.to_entity_id, s.name AS to_name, r.our_amount,
                               r.counterparty_amount, r.difference, r.status, r.reconciled_at
                        FROM fin_internal_reconciliation r
                        LEFT JOIN fin_group_entity f ON f.tenant_id = r.tenant_id
                            AND f.id = r.from_entity_id
                        LEFT JOIN fin_group_entity s ON s.tenant_id = r.tenant_id
                            AND s.id = r.to_entity_id
                        WHERE r.tenant_id = ? AND r.period_no = ?
                        ORDER BY r.from_entity_id, r.to_entity_id
                        """, (rs, index) -> new InternalReconciliation(rs.getString("id"),
                        rs.getString("period_no"), rs.getString("from_entity_id"),
                        rs.getString("from_name"), rs.getString("to_entity_id"),
                        rs.getString("to_name"), rs.getBigDecimal("our_amount"),
                        rs.getBigDecimal("counterparty_amount"), rs.getBigDecimal("difference"),
                        rs.getString("status"), FinSupport.iso(rs.getTimestamp("reconciled_at"))),
                tenantId, period);
        int matched = (int) items.stream().filter(item -> "MATCHED".equals(item.status())).count();
        BigDecimal totalAmount = items.stream().map(InternalReconciliation::ourAmount)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        BigDecimal totalDifference = items.stream()
                .map(item -> item.difference().abs()).reduce(FinSupport.ZERO, FinSupport::sum);
        return new ReconciliationReport(period, items.size(), matched,
                items.size() - matched, totalAmount, totalDifference, items);
    }

    // ---------------------------------------------------------------- 合并批次与报表

    /**
     * 处理相关数据，入参依次为periodNo 入参、状态。
     *
     * @param periodNo periodNo 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public ConsolidationRunPage runs(String periodNo, String status) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(normalizePeriod(periodNo));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        List<ConsolidationRun> items = jdbc.query("""
                        SELECT id, tenant_id, run_no, period_no, calibers, status, entity_count,
                               elimination_count, total_assets, total_liabilities, total_equity,
                               revenue, profit, started_at, completed_at, completed_by,
                               completed_by_name, remark, created_at, updated_at
                        FROM fin_consolidation_run""" + where
                        + " ORDER BY period_no DESC, run_no DESC",
                FinConsolidationService::mapRun, args.toArray()).stream()
                .map(row -> toRun(row, false)).toList();
        Map<String, Integer> statusCounts = new LinkedHashMap<>();
        for (String value : List.of("RUNNING", "COMPLETED", "FAILED")) {
            statusCounts.put(value, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_consolidation_run"
                + " WHERE tenant_id = ? GROUP BY status", rs -> {
            statusCounts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return new ConsolidationRunPage(items, items.size(), statusCounts);
    }

    /**
     * 执行相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    public ConsolidationRun run(String runId) {
        String tenantId = FinSupport.requireTenant();
        return toRun(requireRunRow(tenantId, runId), true);
    }

    /**
     * 执行合并：按 FULL 方法主体汇总报表数，生成内部交易/内部往来/权益抵消分录，
     * 输出多口径合并报表并发布 {@code fl.fin.consolidation.completed.v1}。
     */
    @Transactional
    public ConsolidationRun runConsolidation(ConsolidationRunRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String periodNo = normalizePeriod(requireText(request.periodNo(), "合并期间"));
        List<String> calibers = normalizeCalibers(request.calibers());
        List<EntityRow> all = entityRows(tenantId);
        List<EntityRow> full = all.stream()
                .filter(row -> "FULL".equals(row.method()) && "ACTIVE".equals(row.status()))
                .toList();
        if (full.isEmpty()) {
            throw ApiException.unprocessable("没有 FULL 合并方法的主体，请先维护合并架构");
        }
        List<Elim> eliminations = buildEliminations(tenantId, periodNo, all, full);
        String runId = FinSupport.id("cr");
        String runNo = nextRunNo(tenantId, periodNo);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_consolidation_run (id, tenant_id, run_no, period_no, calibers,
                    status, entity_count, elimination_count, total_assets, total_liabilities,
                    total_equity, revenue, profit, started_at, completed_at, completed_by,
                    completed_by_name, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'RUNNING', ?, ?, 0.0000, 0.0000, 0.0000, 0.0000, 0.0000,
                        ?, NULL, NULL, NULL, ?, ?, ?)
                """, runId, tenantId, runNo, periodNo, String.join(",", calibers), full.size(),
                eliminations.size(), now,
                request.remark() == null ? null : FinSupport.clip(request.remark(), 500), now,
                now);
        int lineNo = 1;
        for (Elim elim : eliminations) {
            persistElimination(tenantId, runId, periodNo, elim, lineNo++, now);
        }
        Map<LineKey, BigDecimal> eliminationDelta = eliminationDelta(eliminations);
        boolean primarySet = false;
        BigDecimal totalAssets = FinSupport.ZERO;
        BigDecimal totalLiabilities = FinSupport.ZERO;
        BigDecimal totalEquity = FinSupport.ZERO;
        BigDecimal revenue = FinSupport.ZERO;
        BigDecimal profit = FinSupport.ZERO;
        for (String caliber : calibers) {
            Map<LineKey, BigDecimal> entityAmount = aggregate(tenantId, periodNo, full, caliber);
            Map<LineKey, BigDecimal> consolidated = new LinkedHashMap<>(entityAmount);
            for (Map.Entry<LineKey, BigDecimal> entry : eliminationDelta.entrySet()) {
                consolidated.merge(entry.getKey(), entry.getValue(), FinSupport::sum);
            }
            persistStatements(tenantId, runId, periodNo, caliber, entityAmount, eliminationDelta,
                    now);
            if (!primarySet) {
                primarySet = true;
                for (Map.Entry<LineKey, BigDecimal> entry : consolidated.entrySet()) {
                    LineKey key = entry.getKey();
                    BigDecimal amount = entry.getValue();
                    if (!"BS".equals(key.statement())) {
                        if ("PL".equals(key.statement()) && "REVENUE".equals(key.section())) {
                            revenue = FinSupport.sum(revenue, amount);
                        }
                        continue;
                    }
                    if (key.section().startsWith("ASSET")) {
                        totalAssets = FinSupport.sum(totalAssets, amount);
                    } else if (key.section().startsWith("LIABILITY")) {
                        totalLiabilities = FinSupport.sum(totalLiabilities, amount);
                    } else if ("EQUITY".equals(key.section())) {
                        totalEquity = FinSupport.sum(totalEquity, amount);
                    }
                }
                profit = FinSupport.money(profitOf(consolidated));
            }
        }
        jdbc.update("""
                UPDATE fin_consolidation_run SET status = 'COMPLETED', total_assets = ?,
                    total_liabilities = ?, total_equity = ?, revenue = ?, profit = ?,
                    completed_at = ?, completed_by = ?, completed_by_name = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, totalAssets, totalLiabilities, totalEquity, revenue, profit,
                Timestamp.from(Instant.now()), FinSupport.operatorId(),
                FinSupport.operatorName(), Timestamp.from(Instant.now()), tenantId, runId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", runId);
        payload.put("runNo", runNo);
        payload.put("tenantId", tenantId);
        payload.put("periodNo", periodNo);
        payload.put("calibers", calibers);
        payload.put("entityCount", full.size());
        payload.put("eliminationCount", eliminations.size());
        payload.put("totalAssets", totalAssets);
        payload.put("totalLiabilities", totalLiabilities);
        payload.put("totalEquity", totalEquity);
        payload.put("revenue", revenue);
        payload.put("profit", profit);
        payload.put("completedAt", FinSupport.iso(Instant.now()));
        eventPublisher.publish(FinTopics.CONSOLIDATION_COMPLETED,
                FinTopics.CONSOLIDATION_COMPLETED, payload);
        audit(tenantId, "FIN_CONSOLIDATION_RUN", runId, "执行合并 " + periodNo + "，主体 "
                + full.size() + "，抵消分录 " + eliminations.size() + "，资产 " + totalAssets);
        return run(runId);
    }

    // ---------------------------------------------------------------- 内部实现

    private List<Elim> buildEliminations(String tenantId, String periodNo, List<EntityRow> all,
                                         List<EntityRow> full) {
        Set<String> consolidated = new LinkedHashSet<>();
        for (EntityRow row : full) {
            consolidated.add(row.id());
        }
        List<Elim> elims = new ArrayList<>();
        List<Map<String, Object>> transactions = jdbc.queryForList("""
                SELECT transaction_no, transaction_type, amount, counterparty_amount,
                       revenue_account, cost_account, receivable_account, payable_account,
                       from_entity_id, to_entity_id
                FROM fin_internal_transaction
                WHERE tenant_id = ? AND period_no = ? AND status <> 'CANCELLED'
                ORDER BY transaction_no
                """, tenantId, periodNo);
        for (Map<String, Object> transaction : transactions) {
            if (!consolidated.contains(String.valueOf(transaction.get("from_entity_id")))
                    || !consolidated.contains(String.valueOf(transaction.get("to_entity_id")))) {
                continue;
            }
            BigDecimal amount = FinSupport.money((BigDecimal) transaction.get("amount"));
            BigDecimal counterparty = FinSupport.money(
                    (BigDecimal) transaction.get("counterparty_amount"));
            BigDecimal matched = amount.min(counterparty);
            if (matched.signum() <= 0) {
                continue;
            }
            String type = String.valueOf(transaction.get("transaction_type"));
            String sourceRef = String.valueOf(transaction.get("transaction_no"));
            if (!"FUND".equals(type) && !"LOAN".equals(type)) {
                AccountMeta revenueMeta = meta(accountCode(
                        (String) transaction.get("revenue_account"), "6001"));
                AccountMeta costMeta = meta(accountCode(
                        (String) transaction.get("cost_account"), "6401"));
                elims.add(new Elim("INTERNAL_TRANSACTION", revenueMeta, costMeta, matched,
                        sourceRef, "内部交易收入与成本抵消：" + sourceRef));
            }
            AccountMeta payableMeta = meta(accountCode(
                    (String) transaction.get("payable_account"), "2202"));
            AccountMeta receivableMeta = meta(accountCode(
                    (String) transaction.get("receivable_account"), "1122"));
            elims.add(new Elim("INTERNAL_BALANCE", payableMeta, receivableMeta, matched,
                    sourceRef, "内部往来应付与应收抵消：" + sourceRef));
        }
        Map<String, EntityRow> byCode = new LinkedHashMap<>();
        for (EntityRow row : all) {
            byCode.put(row.code(), row);
        }
        AccountMeta investmentMeta = meta("1511");
        AccountMeta goodwillMeta = meta("1801");
        AccountMeta minorityMeta = meta("4201");
        AccountMeta capitalReserveMeta = meta("4202");
        for (EntityRow entity : full) {
            if (entity.parentCode() == null) {
                continue;
            }
            List<FigureRow> equityFigures = figureRows(tenantId, entity.id(), periodNo,
                    "STATUTORY").stream()
                    .filter(figure -> "BS".equals(figure.statement())
                            && "EQUITY".equals(figure.section()))
                    .toList();
            if (equityFigures.isEmpty()) {
                continue;
            }
            BigDecimal pct = effectivePct(entity, byCode)
                    .divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
            BigDecimal parentShare = FinSupport.ZERO;
            for (FigureRow figure : equityFigures) {
                BigDecimal parentPart = FinSupport.money(figure.amount().multiply(pct));
                BigDecimal minorityPart = FinSupport.money(figure.amount().subtract(parentPart));
                AccountMeta equityMeta = new AccountMeta("BS", "EQUITY", figure.lineCode(),
                        figure.lineName());
                if (parentPart.signum() > 0) {
                    elims.add(new Elim("EQUITY", equityMeta, investmentMeta, parentPart,
                            entity.code(), "权益抵消：" + entity.name() + " " + figure.lineName()));
                    parentShare = FinSupport.sum(parentShare, parentPart);
                }
                if (minorityPart.signum() > 0) {
                    elims.add(new Elim("EQUITY", equityMeta, minorityMeta, minorityPart,
                            entity.code(), "少数股东权益：" + entity.name() + " "
                                    + figure.lineName()));
                }
            }
            BigDecimal difference = FinSupport.money(entity.investmentAmount()
                    .subtract(parentShare));
            if (difference.signum() > 0) {
                elims.add(new Elim("EQUITY", goodwillMeta, investmentMeta, difference,
                        entity.code(), "长期股权投资差额确认商誉：" + entity.name()));
            } else if (difference.signum() < 0) {
                elims.add(new Elim("EQUITY", investmentMeta, capitalReserveMeta,
                        difference.abs(), entity.code(), "长期股权投资差额计入资本公积："
                        + entity.name()));
            }
        }
        return elims;
    }

    private void persistElimination(String tenantId, String runId, String periodNo, Elim elim,
                                    int lineNo, Timestamp now) {
        jdbc.update("""
                INSERT INTO fin_elimination_entry (id, tenant_id, run_id, period_no,
                    elimination_type, line_no, debit_account, debit_account_name, credit_account,
                    credit_account_name, amount, debit_statement, debit_section, debit_line_code,
                    debit_line_name, credit_statement, credit_section, credit_line_code,
                    credit_line_name, source_ref, description, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, FinSupport.id("el"), tenantId, runId, periodNo, elim.type(), lineNo,
                elim.debit().lineCode(), elim.debit().lineName(), elim.credit().lineCode(),
                elim.credit().lineName(), elim.amount(), elim.debit().statement(),
                elim.debit().section(), elim.debit().lineCode(), elim.debit().lineName(),
                elim.credit().statement(), elim.credit().section(), elim.credit().lineCode(),
                elim.credit().lineName(), elim.sourceRef(), elim.description(), now);
    }

    private Map<LineKey, BigDecimal> eliminationDelta(List<Elim> eliminations) {
        Map<LineKey, BigDecimal> delta = new LinkedHashMap<>();
        for (Elim elim : eliminations) {
            int debitSign = normalSign(elim.debit().section());
            int creditSign = normalSign(elim.credit().section());
            LineKey debitKey = new LineKey(elim.debit().statement(), elim.debit().section(),
                    elim.debit().lineCode(), elim.debit().lineName());
            LineKey creditKey = new LineKey(elim.credit().statement(), elim.credit().section(),
                    elim.credit().lineCode(), elim.credit().lineName());
            delta.merge(debitKey, FinSupport.money(elim.amount()
                    .multiply(BigDecimal.valueOf(debitSign))), FinSupport::sum);
            delta.merge(creditKey, FinSupport.money(elim.amount()
                    .multiply(BigDecimal.valueOf(-creditSign))), FinSupport::sum);
        }
        return delta;
    }

    private static int normalSign(String section) {
        if (section.startsWith("ASSET") || "COST".equals(section) || "EXPENSE".equals(section)) {
            return 1;
        }
        if ("OPERATING".equals(section) || "INVESTING".equals(section)
                || "FINANCING".equals(section)) {
            return 1;
        }
        return -1;
    }

    private Map<LineKey, BigDecimal> aggregate(String tenantId, String periodNo,
                                               List<EntityRow> entities, String caliber) {
        Map<LineKey, BigDecimal> amounts = new LinkedHashMap<>();
        for (EntityRow entity : entities) {
            for (FigureRow figure : figureRows(tenantId, entity.id(), periodNo, caliber)) {
                amounts.merge(new LineKey(figure.statement(), figure.section(),
                        figure.lineCode(), figure.lineName()), figure.amount(), FinSupport::sum);
            }
        }
        return amounts;
    }

    private void persistStatements(String tenantId, String runId, String periodNo, String caliber,
                                   Map<LineKey, BigDecimal> entityAmount,
                                   Map<LineKey, BigDecimal> eliminationDelta, Timestamp now) {
        Set<LineKey> keys = new LinkedHashSet<>(entityAmount.keySet());
        keys.addAll(eliminationDelta.keySet());
        for (LineKey key : keys) {
            BigDecimal entity = FinSupport.money(entityAmount.get(key));
            BigDecimal eliminated = FinSupport.money(eliminationDelta.get(key));
            jdbc.update("""
                    INSERT INTO fin_consolidation_statement (id, tenant_id, run_id, period_no,
                        statement, section, line_code, line_name, caliber, entity_amount,
                        eliminated_amount, consolidated_amount, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, FinSupport.id("cs"), tenantId, runId, periodNo, key.statement(),
                    key.section(), key.lineCode(), key.lineName(), caliber, entity, eliminated,
                    FinSupport.sum(entity, eliminated), now);
        }
    }

    private List<FigureRow> figureRows(String tenantId, String entityId, String periodNo,
                                       String caliber) {
        List<FigureRow> statutory = jdbc.query("""
                        SELECT id, tenant_id, entity_id, period_no, statement, section, line_code,
                               line_name, caliber, amount
                        FROM fin_entity_figure
                        WHERE tenant_id = ? AND entity_id = ? AND period_no = ?
                          AND caliber = 'STATUTORY'
                        """, FinConsolidationService::mapFigure, tenantId, entityId, periodNo);
        if ("STATUTORY".equals(caliber)) {
            return statutory;
        }
        List<FigureRow> specific = jdbc.query("""
                        SELECT id, tenant_id, entity_id, period_no, statement, section, line_code,
                               line_name, caliber, amount
                        FROM fin_entity_figure
                        WHERE tenant_id = ? AND entity_id = ? AND period_no = ? AND caliber = ?
                        """, FinConsolidationService::mapFigure, tenantId, entityId, periodNo,
                caliber);
        if (specific.isEmpty()) {
            return statutory;
        }
        Set<String> covered = new LinkedHashSet<>();
        for (FigureRow figure : specific) {
            covered.add(figure.statement());
        }
        List<FigureRow> merged = new ArrayList<>();
        for (FigureRow figure : statutory) {
            if (!covered.contains(figure.statement())) {
                merged.add(figure);
            }
        }
        merged.addAll(specific);
        return merged;
    }

    private BigDecimal profitOf(Map<LineKey, BigDecimal> consolidated) {
        BigDecimal revenue = FinSupport.ZERO;
        BigDecimal cost = FinSupport.ZERO;
        BigDecimal expense = FinSupport.ZERO;
        for (Map.Entry<LineKey, BigDecimal> entry : consolidated.entrySet()) {
            if (!"PL".equals(entry.getKey().statement())) {
                continue;
            }
            switch (entry.getKey().section()) {
                case "REVENUE" -> revenue = FinSupport.sum(revenue, entry.getValue());
                case "COST" -> cost = FinSupport.sum(cost, entry.getValue());
                case "EXPENSE" -> expense = FinSupport.sum(expense, entry.getValue());
                default -> {
                }
            }
        }
        return FinSupport.money(revenue.subtract(cost).subtract(expense));
    }

    private ConsolidationRun toRun(Map<String, Object> row, boolean includeDetail) {
        String tenantId = String.valueOf(row.get("tenant_id"));
        String runId = String.valueOf(row.get("id"));
        List<String> calibers = new ArrayList<>();
        String caliberText = String.valueOf(row.get("calibers"));
        for (String caliber : caliberText.split(",")) {
            if (!caliber.isBlank()) {
                calibers.add(caliber.trim());
            }
        }
        List<EliminationEntry> eliminations = includeDetail ? jdbc.query("""
                        SELECT id, elimination_type, line_no, debit_account, debit_account_name,
                               credit_account, credit_account_name, amount, source_ref, description
                        FROM fin_elimination_entry WHERE tenant_id = ? AND run_id = ?
                        ORDER BY line_no
                        """, (rs, index) -> new EliminationEntry(rs.getString("id"),
                        rs.getString("elimination_type"), rs.getInt("line_no"),
                        rs.getString("debit_account"), rs.getString("debit_account_name"),
                        rs.getString("credit_account"), rs.getString("credit_account_name"),
                        rs.getBigDecimal("amount"), rs.getString("source_ref"),
                        rs.getString("description")), tenantId, runId) : List.of();
        List<ConsolidationStatement> statements = includeDetail
                ? statementsOf(tenantId, runId, calibers) : List.of();
        BigDecimal totalAssets = FinSupport.money((BigDecimal) row.get("total_assets"));
        BigDecimal totalLiabilities = FinSupport.money((BigDecimal) row.get("total_liabilities"));
        BigDecimal totalEquity = FinSupport.money((BigDecimal) row.get("total_equity"));
        BigDecimal totalLiabilitiesAndEquity = FinSupport.sum(totalLiabilities, totalEquity);
        return new ConsolidationRun(runId, String.valueOf(row.get("run_no")),
                String.valueOf(row.get("period_no")), calibers, String.valueOf(row.get("status")),
                ((Number) row.get("entity_count")).intValue(),
                ((Number) row.get("elimination_count")).intValue(), totalAssets, totalLiabilities,
                totalEquity, totalLiabilitiesAndEquity,
                FinSupport.money((BigDecimal) row.get("revenue")),
                FinSupport.money((BigDecimal) row.get("profit")),
                totalAssets.subtract(totalLiabilitiesAndEquity).abs().compareTo(TOLERANCE) <= 0,
                FinSupport.iso((Timestamp) row.get("started_at")),
                FinSupport.iso((Timestamp) row.get("completed_at")),
                (String) row.get("completed_by"), (String) row.get("completed_by_name"),
                (String) row.get("remark"), eliminations, statements,
                FinSupport.iso((Timestamp) row.get("created_at")),
                FinSupport.iso((Timestamp) row.get("updated_at")));
    }

    private List<ConsolidationStatement> statementsOf(String tenantId, String runId,
                                                      List<String> calibers) {
        List<ConsolidationStatementLine> lines = jdbc.query("""
                        SELECT statement, section, line_code, line_name, caliber, entity_amount,
                               eliminated_amount, consolidated_amount
                        FROM fin_consolidation_statement
                        WHERE tenant_id = ? AND run_id = ?
                        ORDER BY statement, section, line_code
                        """, (rs, index) -> new ConsolidationStatementLine(rs.getString("statement"),
                        rs.getString("section"), rs.getString("line_code"),
                        rs.getString("line_name"), rs.getString("caliber"),
                        rs.getBigDecimal("entity_amount"), rs.getBigDecimal("eliminated_amount"),
                        rs.getBigDecimal("consolidated_amount")), tenantId, runId);
        List<ConsolidationStatement> statements = new ArrayList<>();
        for (String caliber : calibers) {
            for (String statement : List.of("BS", "PL", "CF")) {
                List<ConsolidationStatementLine> statementLines = lines.stream()
                        .filter(line -> statement.equals(line.statement())
                                && caliber.equals(line.caliber()))
                        .toList();
                if (statementLines.isEmpty()) {
                    continue;
                }
                List<StatementSection> sections = new ArrayList<>();
                for (String section : sectionOrder(statement)) {
                    List<ConsolidationStatementLine> sectionLines = statementLines.stream()
                            .filter(line -> section.equals(line.section()))
                            .sorted(Comparator.comparing(ConsolidationStatementLine::lineCode))
                            .toList();
                    if (sectionLines.isEmpty()) {
                        continue;
                    }
                    BigDecimal total = sectionLines.stream()
                            .map(ConsolidationStatementLine::consolidatedAmount)
                            .reduce(FinSupport.ZERO, FinSupport::sum);
                    sections.add(new StatementSection(section,
                            SECTION_NAMES.getOrDefault(section, section), sectionLines, total));
                }
                BigDecimal totalAmount;
                if ("BS".equals(statement)) {
                    totalAmount = sections.stream()
                            .filter(section -> section.section().startsWith("ASSET"))
                            .map(StatementSection::total).reduce(FinSupport.ZERO, FinSupport::sum);
                } else if ("PL".equals(statement)) {
                    totalAmount = sections.stream()
                            .filter(section -> "REVENUE".equals(section.section()))
                            .map(StatementSection::total).reduce(FinSupport.ZERO, FinSupport::sum)
                            .subtract(sections.stream()
                                    .filter(section -> "COST".equals(section.section())
                                            || "EXPENSE".equals(section.section()))
                                    .map(StatementSection::total)
                                    .reduce(FinSupport.ZERO, FinSupport::sum));
                } else {
                    totalAmount = sections.stream().map(StatementSection::total)
                            .reduce(FinSupport.ZERO, FinSupport::sum);
                }
                statements.add(new ConsolidationStatement(statement,
                        STATEMENT_NAMES.getOrDefault(statement, statement), caliber, sections,
                        FinSupport.money(totalAmount)));
            }
        }
        return statements;
    }

    private static List<String> sectionOrder(String statement) {
        return switch (statement) {
            case "BS" -> BS_ORDER;
            case "PL" -> PL_ORDER;
            default -> CF_ORDER;
        };
    }

    private GroupEntity toGroupEntity(EntityRow row, Map<String, EntityRow> byCode) {
        BigDecimal effective = effectivePct(row, byCode);
        return new GroupEntity(row.id(), row.code(), row.name(), row.parentCode(),
                row.ownershipPct(), row.method(), row.investmentAmount(), row.currency(),
                row.status(), row.sortOrder(), effective, "FULL".equals(row.method()),
                FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private BigDecimal effectivePct(EntityRow entity, Map<String, EntityRow> byCode) {
        BigDecimal pct = entity.ownershipPct();
        String parentCode = entity.parentCode();
        int guard = 0;
        while (parentCode != null && guard++ < 10) {
            EntityRow parent = byCode.get(parentCode);
            if (parent == null) {
                break;
            }
            pct = pct.multiply(parent.ownershipPct()).divide(BigDecimal.valueOf(100), 6,
                    RoundingMode.HALF_UP);
            parentCode = parent.parentCode();
        }
        return pct.setScale(4, RoundingMode.HALF_UP);
    }

    private List<EntityRow> entityRows(String tenantId) {
        return jdbc.query("""
                SELECT id, tenant_id, code, name, parent_code, ownership_pct,
                       consolidation_method, investment_amount, currency, status, sort_order,
                       created_at, updated_at
                FROM fin_group_entity WHERE tenant_id = ? ORDER BY sort_order, code
                """, FinConsolidationService::mapEntity, tenantId);
    }

    private EntityRow requireEntity(String tenantId, String entityId) {
        return entityRows(tenantId).stream().filter(row -> row.id().equals(entityId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("合并主体不存在：" + entityId));
    }

    private Map<String, Object> requireRunRow(String tenantId, String runId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, tenant_id, run_no, period_no, calibers, status, entity_count,
                       elimination_count, total_assets, total_liabilities, total_equity, revenue,
                       profit, started_at, completed_at, completed_by, completed_by_name, remark,
                       created_at, updated_at
                FROM fin_consolidation_run WHERE tenant_id = ? AND id = ?
                """, tenantId, runId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("合并批次不存在：" + runId);
        }
        return rows.get(0);
    }

    private void ensureParentExists(String tenantId, String parentCode, String code) {
        if (parentCode.equals(code)) {
            throw ApiException.badRequest("上级主体不能是自身");
        }
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_group_entity"
                + " WHERE tenant_id = ? AND code = ?", Integer.class, tenantId, parentCode);
        if (count == null || count == 0) {
            throw ApiException.unprocessable("上级主体不存在：" + parentCode);
        }
    }

    private static AccountMeta meta(String code) {
        AccountMeta meta = ACCOUNTS.get(code);
        if (meta == null) {
            throw ApiException.unprocessable("内部交易/抵消科目不在合并报表映射范围：" + code);
        }
        return meta;
    }

    private static String accountCode(String value, String fallback) {
        String code = value == null || value.isBlank() ? fallback : value.trim().toUpperCase();
        meta(code);
        return code;
    }

    private String nextRunNo(String tenantId, String periodNo) {
        String prefix = "CR-" + periodNo.replace("-", "") + "-";
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_consolidation_run"
                + " WHERE tenant_id = ? AND run_no LIKE ?", Integer.class, tenantId,
                prefix + "%");
        return prefix + String.format("%03d", (count == null ? 0 : count) + 1);
    }

    private String nextTransactionNo(String tenantId, String periodNo) {
        String prefix = "IT-" + periodNo.replace("-", "") + "-";
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_internal_transaction"
                + " WHERE tenant_id = ? AND transaction_no LIKE ?", Integer.class, tenantId,
                prefix + "%");
        return prefix + String.format("%04d", (count == null ? 0 : count) + 1);
    }

    private static String normalizePeriod(String value) {
        try {
            return YearMonth.parse(value.trim()).toString();
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest("期间必须为 yyyy-MM 格式：" + value);
        }
    }

    private static String normalizeMethod(String value) {
        if (value == null || value.isBlank()) {
            return "FULL";
        }
        String normalized = value.trim().toUpperCase();
        if (!METHODS.contains(normalized)) {
            throw ApiException.badRequest("合并方法仅支持 FULL/EQUITY/NONE：" + value);
        }
        return normalized;
    }

    private static String normalizeStatement(String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("报表类型不能为空");
        }
        String normalized = value.trim().toUpperCase();
        if (!STATEMENTS.contains(normalized)) {
            throw ApiException.badRequest("报表类型仅支持 BS/PL/CF：" + value);
        }
        return normalized;
    }

    private static String normalizeSection(String statement, String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("报表小节不能为空");
        }
        String normalized = value.trim().toUpperCase();
        boolean valid = switch (statement) {
            case "BS" -> BS_SECTIONS.contains(normalized);
            case "PL" -> PL_SECTIONS.contains(normalized);
            default -> CF_SECTIONS.contains(normalized);
        };
        if (!valid) {
            throw ApiException.badRequest("报表小节与报表类型不匹配：" + statement + "/" + value);
        }
        return normalized;
    }

    private static String normalizeCaliber(String value) {
        if (value == null || value.isBlank()) {
            return "STATUTORY";
        }
        String normalized = value.trim().toUpperCase();
        if (!CALIBERS.contains(normalized)) {
            throw ApiException.badRequest("披露口径仅支持 STATUTORY/MANAGEMENT：" + value);
        }
        return normalized;
    }

    private static List<String> normalizeCalibers(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of("STATUTORY", "MANAGEMENT");
        }
        Set<String> calibers = new LinkedHashSet<>();
        for (String value : values) {
            calibers.add(normalizeCaliber(value));
        }
        return new ArrayList<>(calibers);
    }

    private static String normalizeTransactionType(String value) {
        if (value == null || value.isBlank()) {
            return "GOODS";
        }
        String normalized = value.trim().toUpperCase();
        if (!TRANSACTION_TYPES.contains(normalized)) {
            throw ApiException.badRequest("内部交易类型仅支持 GOODS/SERVICE/ASSET/FUND/LOAN："
                    + value);
        }
        return normalized;
    }

    private static String normalizeTransactionStatus(String value) {
        String normalized = value.trim().toUpperCase();
        if (!TRANSACTION_STATUSES.contains(normalized)) {
            throw ApiException.badRequest("内部交易状态取值非法：" + value);
        }
        return normalized;
    }

    private static BigDecimal ownershipPct(BigDecimal value) {
        BigDecimal pct = value == null ? BigDecimal.valueOf(100) : value;
        if (pct.signum() < 0 || pct.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw ApiException.badRequest("持股比例必须在 0-100 之间：" + value);
        }
        return pct.setScale(4, RoundingMode.HALF_UP);
    }

    private static String currency(String value) {
        if (value == null || value.isBlank()) {
            return FinSupport.DEFAULT_CURRENCY;
        }
        String code = value.trim().toUpperCase();
        if (!code.matches("[A-Z]{3}")) {
            throw ApiException.badRequest("币种必须为 3 位字母代码：" + value);
        }
        return code;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return value.trim();
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private EntityFigure toFigure(FigureRow row) {
        return new EntityFigure(row.id(), row.entityId(), row.periodNo(), row.statement(),
                row.section(), row.lineCode(), row.lineName(), row.caliber(), row.amount());
    }

    private InternalTransaction toTransaction(InternalTransaction row) {
        return row;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "fin_consolidation",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static EntityRow mapEntity(ResultSet rs, int index) throws SQLException {
        return new EntityRow(rs.getString("id"), rs.getString("tenant_id"), rs.getString("code"),
                rs.getString("name"), rs.getString("parent_code"),
                rs.getBigDecimal("ownership_pct"), rs.getString("consolidation_method"),
                rs.getBigDecimal("investment_amount"), rs.getString("currency"),
                rs.getString("status"), rs.getInt("sort_order"), rs.getTimestamp("created_at"),
                rs.getTimestamp("updated_at"));
    }

    private static FigureRow mapFigure(ResultSet rs, int index) throws SQLException {
        return new FigureRow(rs.getString("id"), rs.getString("entity_id"),
                rs.getString("period_no"), rs.getString("statement"), rs.getString("section"),
                rs.getString("line_code"), rs.getString("line_name"), rs.getString("caliber"),
                rs.getBigDecimal("amount"));
    }

    private static Map<String, Object> mapRun(ResultSet rs, int index) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getString("id"));
        row.put("tenant_id", rs.getString("tenant_id"));
        row.put("run_no", rs.getString("run_no"));
        row.put("period_no", rs.getString("period_no"));
        row.put("calibers", rs.getString("calibers"));
        row.put("status", rs.getString("status"));
        row.put("entity_count", rs.getInt("entity_count"));
        row.put("elimination_count", rs.getInt("elimination_count"));
        row.put("total_assets", rs.getBigDecimal("total_assets"));
        row.put("total_liabilities", rs.getBigDecimal("total_liabilities"));
        row.put("total_equity", rs.getBigDecimal("total_equity"));
        row.put("revenue", rs.getBigDecimal("revenue"));
        row.put("profit", rs.getBigDecimal("profit"));
        row.put("started_at", rs.getTimestamp("started_at"));
        row.put("completed_at", rs.getTimestamp("completed_at"));
        row.put("completed_by", rs.getString("completed_by"));
        row.put("completed_by_name", rs.getString("completed_by_name"));
        row.put("remark", rs.getString("remark"));
        row.put("created_at", rs.getTimestamp("created_at"));
        row.put("updated_at", rs.getTimestamp("updated_at"));
        return row;
    }

    private static InternalTransaction mapTransaction(ResultSet rs, int index)
            throws SQLException {
        BigDecimal amount = rs.getBigDecimal("amount");
        BigDecimal counterparty = rs.getBigDecimal("counterparty_amount");
        return new InternalTransaction(rs.getString("id"), rs.getString("period_no"),
                rs.getString("transaction_no"), rs.getString("from_entity_id"),
                rs.getString("from_name"), rs.getString("to_entity_id"), rs.getString("to_name"),
                rs.getString("transaction_type"), amount, counterparty,
                FinSupport.money(amount.subtract(counterparty)), rs.getString("currency"),
                rs.getString("status"), rs.getString("description"),
                FinSupport.iso(rs.getTimestamp("created_at")),
                FinSupport.iso(rs.getTimestamp("updated_at")));
    }
}
