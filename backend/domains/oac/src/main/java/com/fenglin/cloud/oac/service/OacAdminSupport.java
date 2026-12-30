package com.fenglin.cloud.oac.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.springframework.jdbc.core.JdbcTemplate;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dto.OacDtos.Option;
import com.fenglin.cloud.oac.event.OacTopics;

/**
 * 行政服务通用工具：元数据选项、状态分布统计、时间与更新行数校验。
 */
final class OacAdminSupport {

    private OacAdminSupport() {
    }

    static List<Option> options(Set<String> codes, Function<String, String> labeler) {
        return codes.stream().sorted().map(code -> new Option(code, labeler.apply(code))).toList();
    }

    static Timestamp now() {
        return Timestamp.from(Instant.now());
    }

    static Map<String, Integer> statusCounts(JdbcTemplate jdbc, String table, String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        jdbc.query("SELECT status, COUNT(*) AS total FROM " + table
                        + " WHERE tenant_id = ? GROUP BY status ORDER BY status",
                rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    static void requireUpdated(int rows, String message) {
        if (rows == 0) {
            throw OacSupport.conflict(message);
        }
    }

    static void appendLike(StringBuilder where, List<Object> args, String keyword,
                           String... columns) {
        String trimmed = OacSupport.trimToNull(keyword);
        if (trimmed == null || columns.length == 0) {
            return;
        }
        where.append(" AND (");
        for (int i = 0; i < columns.length; i++) {
            if (i > 0) {
                where.append(" OR ");
            }
            where.append("LOWER(").append(columns[i]).append(") LIKE ?");
        }
        where.append(")");
        String like = "%" + trimmed.toLowerCase() + "%";
        for (int i = 0; i < columns.length; i++) {
            args.add(like);
        }
    }

    static LocalDateTime startOfDay(String value, String field) {
        return OacSupport.dateTime(value, field);
    }

    static int requirePositive(Integer value, String field, int max) {
        if (value == null || value < 1 || value > max) {
            throw ApiException.badRequest(field + " 取值范围为 1-" + max);
        }
        return value;
    }

    static void publishApproved(DomainEventPublisher publisher,
                                String requestType, String requestId, String requestNo,
                                String title, String applicantId, String applicantName,
                                String approverId, String approverName,
                                BigDecimal amount, Timestamp approvedAt,
                                String tenantId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestId", requestId);
        payload.put("requestNo", requestNo);
        payload.put("requestType", requestType);
        payload.put("tenantId", tenantId);
        payload.put("title", title);
        payload.put("applicantId", applicantId);
        payload.put("applicantName", applicantName);
        payload.put("approverId", approverId);
        payload.put("approverName", approverName);
        if (amount != null) {
            payload.put("amount", amount);
        }
        payload.put("approvedAt", approvedAt.toInstant().toString());
        payload.put("occurredAt", Instant.now().toString());
        publisher.publish(OacTopics.ADMIN_REQUEST_APPROVED, OacTopics.ADMIN_REQUEST_APPROVED,
                payload);
    }

    static void publishSupplyIssued(DomainEventPublisher publisher,
                                    String issueId, String issueNo, String requestId,
                                    String requestNo, String tenantId, String requesterId,
                                    String requesterName, int totalQuantity,
                                    BigDecimal amount, String warehouseId,
                                    Timestamp issuedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("issueId", issueId);
        payload.put("issueNo", issueNo);
        payload.put("requestId", requestId);
        payload.put("requestNo", requestNo);
        payload.put("tenantId", tenantId);
        payload.put("requesterId", requesterId);
        payload.put("requesterName", requesterName);
        payload.put("totalQuantity", totalQuantity);
        payload.put("amount", amount);
        if (warehouseId != null) {
            payload.put("warehouseId", warehouseId);
        }
        payload.put("issuedAt", issuedAt.toInstant().toString());
        payload.put("occurredAt", Instant.now().toString());
        publisher.publish(OacTopics.ADMIN_SUPPLY_ISSUED, OacTopics.ADMIN_SUPPLY_ISSUED, payload);
    }
}
