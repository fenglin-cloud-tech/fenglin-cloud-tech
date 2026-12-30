package com.fenglin.cloud.grc.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.grc.dao.GrcRepository;
import com.fenglin.cloud.grc.dao.GrcRepository.ReminderRow;
import com.fenglin.cloud.grc.dto.GrcDtos.Reminder;
import com.fenglin.cloud.grc.dto.GrcDtos.ReminderScanRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.ReminderScanResult;
import com.fenglin.cloud.grc.event.GrcTopics;

/**
 * 到期与续签提醒：扫描临近到期的履约中合同，生成提醒并发布
 * {@code fl.grc.contract.renewal.due.v1}；同时识别逾期履约里程碑。
 *
 * <p>提醒以 (tenant_id, contract_id, reminder_type, due_date) 唯一，重复扫描不会重复生成，
 * 续签事件仅在提醒首次落库时发布，保证 Outbox 事件幂等。</p>
 */
@Service
public class GrcReminderService {

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public GrcReminderService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                              AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    /**
     * 处理相关数据，入参依次为类型、状态、合同、days 入参。
     *
     * @param type 类型
     *
     * @param status 状态
     *
     * @param contractId 合同
     *
     * @param days days 入参
     *
     * @return 相关数据
     */
    public List<Reminder> reminders(String type, String status, String contractId, Integer days) {
        String tenantId = GrcSupport.requireTenant();
        refreshMilestoneOverdue(tenantId);
        StringBuilder sql = new StringBuilder("""
                SELECT r.id, r.contract_id, r.contract_no, r.contract_name, r.reminder_type,
                       r.due_date, r.remind_at, r.status, r.message, r.event_id, r.created_at,
                       k.counterparty_name, k.owner_name, k.amount
                FROM grc_contract_reminder r
                LEFT JOIN grc_contract k ON k.tenant_id = r.tenant_id AND k.id = r.contract_id
                WHERE r.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (type != null && !type.isBlank()) {
            sql.append(" AND r.reminder_type = ?");
            args.add(type.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND r.status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (contractId != null && !contractId.isBlank()) {
            sql.append(" AND r.contract_id = ?");
            args.add(contractId.trim());
        }
        if (days != null) {
            sql.append(" AND r.due_date BETWEEN ? AND ?");
            args.add(LocalDate.now().minusDays(30));
            args.add(LocalDate.now().plusDays(days));
        }
        sql.append(" ORDER BY r.due_date, r.created_at DESC");
        return jdbc.query(sql.toString(), GrcRepository.REMINDER_MAPPER, args.toArray()).stream()
                .map(this::toReminder)
                .toList();
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ReminderScanResult scan(ReminderScanRequest request) {
        String tenantId = GrcSupport.requireTenant();
        int withinDays = request == null || request.withinDays() == null ? 30
                : GrcSupport.intValue(request.withinDays(), 30, "扫描天数", 1, 365);
        LocalDate today = LocalDate.now();
        LocalDate limit = today.plusDays(withinDays);
        refreshMilestoneOverdue(tenantId);

        List<Reminder> generated = new ArrayList<>();
        List<Map<String, Object>> dueContracts = jdbc.query("""
                        SELECT id, contract_no, name, counterparty_name, amount, currency, end_date
                        FROM grc_contract
                        WHERE tenant_id = ? AND status IN ('SIGNED', 'PERFORMING')
                          AND end_date BETWEEN ? AND ?
                        ORDER BY end_date
                        """,
                (rs, index) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getString("id"));
                    row.put("contractNo", rs.getString("contract_no"));
                    row.put("name", rs.getString("name"));
                    row.put("counterpartyName", rs.getString("counterparty_name"));
                    row.put("amount", rs.getBigDecimal("amount"));
                    row.put("currency", rs.getString("currency"));
                    row.put("endDate", rs.getDate("end_date").toLocalDate());
                    return row;
                }, tenantId, today, limit);

        for (Map<String, Object> contract : dueContracts) {
            String contractId = String.valueOf(contract.get("id"));
            LocalDate endDate = (LocalDate) contract.get("endDate");
            String contractNo = String.valueOf(contract.get("contractNo"));
            String name = String.valueOf(contract.get("name"));
            long days = ChronoUnit.DAYS.between(today, endDate);
            String message = "合同 " + name + "（" + contractNo + "）将于 " + endDate
                    + " 到期，剩余 " + days + " 天，请评估是否续签。";
            Reminder reminder = createReminder(tenantId, contractId, contractNo, name, "RENEWAL",
                    endDate, today, message, contract);
            if (reminder != null) {
                generated.add(reminder);
            }
        }

        List<Map<String, Object>> dueMilestones = jdbc.query("""
                        SELECT m.id, m.contract_id, m.name, m.due_date, k.contract_no, k.name AS
                               contract_name
                        FROM grc_contract_milestone m
                        JOIN grc_contract k ON k.tenant_id = m.tenant_id AND k.id = m.contract_id
                        WHERE m.tenant_id = ? AND m.status IN ('PENDING', 'OVERDUE')
                          AND k.status IN ('SIGNED', 'PERFORMING')
                          AND m.due_date BETWEEN ? AND ?
                        ORDER BY m.due_date
                        """,
                (rs, index) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("contractId", rs.getString("contract_id"));
                    row.put("contractNo", rs.getString("contract_no"));
                    row.put("contractName", rs.getString("contract_name"));
                    row.put("milestoneName", rs.getString("name"));
                    row.put("dueDate", rs.getDate("due_date").toLocalDate());
                    return row;
                }, tenantId, today, limit);
        for (Map<String, Object> milestone : dueMilestones) {
            LocalDate dueDate = (LocalDate) milestone.get("dueDate");
            String message = "合同 " + milestone.get("contractName") + "（"
                    + milestone.get("contractNo") + "）的履约里程碑「"
                    + milestone.get("milestoneName") + "」将于 " + dueDate + " 到期。";
            Reminder reminder = createReminder(tenantId, String.valueOf(milestone.get("contractId")),
                    String.valueOf(milestone.get("contractNo")),
                    String.valueOf(milestone.get("contractName")), "MILESTONE", dueDate, today,
                    message, null);
            if (reminder != null) {
                generated.add(reminder);
            }
        }

        audit(tenantId, "GRC_REMINDER_SCAN", "tenant:" + tenantId,
                "扫描 " + withinDays + " 天到期合同 " + dueContracts.size() + " 份，新生成提醒 "
                        + generated.size() + " 条");
        return new ReminderScanResult(withinDays, dueContracts.size(), generated.size(), generated);
    }

    /**
     * 处理相关数据，入参依次为reminderId 入参。
     *
     * @param reminderId reminderId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Reminder markRead(String reminderId) {
        String tenantId = GrcSupport.requireTenant();
        ReminderRow row = requireReminder(tenantId, reminderId);
        if ("READ".equals(row.status())) {
            return toReminder(row);
        }
        jdbc.update("""
                UPDATE grc_contract_reminder SET status = 'READ', updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, Timestamp.from(Instant.now()), tenantId, reminderId);
        audit(tenantId, "GRC_REMINDER_READ", reminderId, "标记续签提醒已读");
        return toReminder(requireReminder(tenantId, reminderId));
    }

    // ---------------------------------------------------------------- 内部

    private Reminder createReminder(String tenantId, String contractId, String contractNo,
                                    String contractName, String type, LocalDate dueDate,
                                    LocalDate remindAt, String message,
                                    Map<String, Object> contract) {
        String id = GrcSupport.id("rem");
        Timestamp now = Timestamp.from(Instant.now());
        int inserted = jdbc.update("""
                INSERT INTO grc_contract_reminder (id, tenant_id, contract_id, contract_no,
                    contract_name, reminder_type, due_date, remind_at, status, message, event_id,
                    created_at, updated_at)
                SELECT ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, NULL, ?, ?
                WHERE NOT EXISTS (SELECT 1 FROM grc_contract_reminder
                    WHERE tenant_id = ? AND contract_id = ? AND reminder_type = ? AND due_date = ?)
                """, id, tenantId, contractId, contractNo, contractName, type, dueDate, remindAt,
                message, now, now, tenantId, contractId, type, dueDate);
        if (inserted == 0) {
            return null;
        }
        String eventId = null;
        if ("RENEWAL".equals(type) && contract != null) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("contractId", contractId);
            payload.put("contractNo", contractNo);
            payload.put("contractName", contractName);
            payload.put("tenantId", tenantId);
            payload.put("counterpartyName", contract.get("counterpartyName"));
            payload.put("amount", contract.get("amount"));
            payload.put("currency", contract.get("currency"));
            payload.put("endDate", dueDate.toString());
            payload.put("daysRemaining", ChronoUnit.DAYS.between(LocalDate.now(), dueDate));
            payload.put("reminderId", id);
            payload.put("occurredAt", now.toInstant().toString());
            eventId = eventPublisher.publish(GrcTopics.RENEWAL_DUE, GrcTopics.RENEWAL_DUE, payload);
            jdbc.update("UPDATE grc_contract_reminder SET event_id = ?, updated_at = ?"
                    + " WHERE tenant_id = ? AND id = ?", eventId, now, tenantId, id);
        }
        return toReminder(requireReminder(tenantId, id));
    }

    private void refreshMilestoneOverdue(String tenantId) {
        jdbc.update("""
                UPDATE grc_contract_milestone SET status = 'OVERDUE', updated_at = ?
                WHERE tenant_id = ? AND status = 'PENDING' AND due_date < ?
                """, Timestamp.from(Instant.now()), tenantId, LocalDate.now());
    }

    private ReminderRow requireReminder(String tenantId, String reminderId) {
        return jdbc.query("""
                        SELECT r.id, r.contract_id, r.contract_no, r.contract_name, r.reminder_type,
                               r.due_date, r.remind_at, r.status, r.message, r.event_id, r.created_at,
                               k.counterparty_name, k.owner_name, k.amount
                        FROM grc_contract_reminder r
                        LEFT JOIN grc_contract k
                               ON k.tenant_id = r.tenant_id AND k.id = r.contract_id
                        WHERE r.tenant_id = ? AND r.id = ?
                        """, GrcRepository.REMINDER_MAPPER, tenantId, reminderId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("提醒不存在：" + reminderId));
    }

    private Reminder toReminder(ReminderRow row) {
        return new Reminder(row.id(), row.contractId(), row.contractNo(), row.contractName(),
                row.counterpartyName(), row.ownerName(), row.amount(), row.reminderType(),
                GrcSupport.reminderTypeLabel(row.reminderType()), GrcSupport.localDateText(row.dueDate()),
                GrcSupport.localDateText(row.remindAt()), row.status(),
                GrcSupport.reminderStatusLabel(row.status()), row.message(), row.eventId(),
                GrcSupport.iso(row.createdAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "grc_contract",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
