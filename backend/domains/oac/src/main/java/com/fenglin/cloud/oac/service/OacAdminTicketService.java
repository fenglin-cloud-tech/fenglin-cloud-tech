package com.fenglin.cloud.oac.service;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.oac.dao.OacAdminRepository;
import com.fenglin.cloud.oac.dao.OacAdminRepository.CatalogRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.TicketLogRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.TicketRow;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminPage;
import com.fenglin.cloud.oac.dto.OacAdminDtos.ServiceCatalog;
import com.fenglin.cloud.oac.dto.OacAdminDtos.ServiceCatalogRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.Ticket;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketAcceptRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketCompleteRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketCreateRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketDetail;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketLog;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketProcessRequest;

/**
 * 行政服务台：服务目录维护、行政工单提交、受理、处理与完成，全过程留痕。
 */
@Service
public class OacAdminTicketService {

    private static final String TICKET_COLUMNS = """
            id, ticket_no, catalog_id, catalog_name, title, description, priority, requester_id,
            requester_name, department_id, location, assignee_id, assignee_name, status,
            submitted_at, accepted_at, completed_at, closed_at, solution, rating, remark,
            created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final OacAudit audit;
    private final OacEamFacilityClient eamClient;
    private final boolean repairLinkageEnabled;
    private final String repairCatalogKeywords;

    public OacAdminTicketService(JdbcTemplate jdbc, OacAudit audit,
                                 OacEamFacilityClient eamClient,
                                 @Value(
                                         "${fl.oac.eam-repair-linkage-enabled:false}")
                                 boolean repairLinkageEnabled,
                                 @Value(
                                         "${fl.oac.eam-repair-catalogs:报修,维修}")
                                 String repairCatalogKeywords) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.eamClient = eamClient;
        this.repairLinkageEnabled = repairLinkageEnabled;
        this.repairCatalogKeywords = repairCatalogKeywords;
    }

    // ---------------------------------------------------------------- 服务目录

    /**
     * 处理相关数据，入参依次为分类、状态。
     *
     * @param category 分类
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<ServiceCatalog> catalogs(String category, String status) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(category) != null) {
            where.append(" AND category = ?");
            args.add(OacSupport.enumValue(category, OacSupport.ADMIN_CATALOG_CATEGORIES,
                    "category", null));
        }
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_CATALOG_STATUSES, "status",
                    null));
        }
        return jdbc.query("SELECT id, code, name, category, sla_hours, description, status,"
                        + " updated_at FROM oac_admin_service_catalog" + where + " ORDER BY code",
                OacAdminRepository.CATALOG_MAPPER, args.toArray()).stream()
                .map(this::toCatalog).toList();
    }

    /**
     * 创建目录，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 目录
     */
    @Transactional
    public ServiceCatalog createCatalog(ServiceCatalogRequest request) {
        String tenantId = OacSupport.requireTenant();
        String code = OacSupport.requireText(request.code(), "服务编码", 32).toUpperCase();
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_service_catalog"
                + " WHERE tenant_id = ? AND code = ?", Integer.class, tenantId, code);
        if (exists != null && exists > 0) {
            throw OacSupport.conflict("服务编码已存在：" + code);
        }
        String id = OacSupport.id("cat");
        String name = OacSupport.requireText(request.name(), "服务名称", 128);
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_service_catalog (id, tenant_id, code, name, category,
                    sla_hours, description, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, code, name,
                OacSupport.enumValue(request.category(), OacSupport.ADMIN_CATALOG_CATEGORIES,
                        "category", "OTHER"),
                OacSupport.intValue(request.slaHours(), 8, "slaHours", 1, 720),
                OacSupport.optionalText(request.description(), 500, "服务说明"),
                OacSupport.enumValue(request.status(), OacSupport.ADMIN_CATALOG_STATUSES, "status",
                        "ACTIVE"), now, now);
        audit.record("OAC_ADMIN_TICKET_CATALOG_CREATE", "oac_admin_service_catalog", id,
                "新建服务目录：" + code + " " + name);
        return catalogs(null, null).stream().filter(catalog -> catalog.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("服务目录创建失败，请重试"));
    }

    // ---------------------------------------------------------------- 工单

    public AdminPage<Ticket> tickets(String status, String priority, String assigneeId,
                                     String keyword, String page, String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_TICKET_STATUSES, "status", null));
        }
        if (OacSupport.trimToNull(priority) != null) {
            where.append(" AND priority = ?");
            args.add(OacSupport.enumValue(priority, OacSupport.ADMIN_TICKET_PRIORITIES, "priority",
                    null));
        }
        if (OacSupport.trimToNull(assigneeId) != null) {
            where.append(" AND assignee_id = ?");
            args.add(assigneeId.trim());
        }
        OacAdminSupport.appendLike(where, args, keyword, "ticket_no", "title", "catalog_name");
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_ticket" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Ticket> items = jdbc.query("SELECT " + TICKET_COLUMNS + " FROM oac_admin_ticket"
                        + where + " ORDER BY submitted_at DESC LIMIT ? OFFSET ?",
                OacAdminRepository.TICKET_MAPPER, pageArgs.toArray()).stream()
                .map(this::toTicket).toList();
        return new AdminPage<>(items, total == null ? 0 : total, currentPage, pageSize,
                OacAdminSupport.statusCounts(jdbc, "oac_admin_ticket", tenantId));
    }

    /**
     * 处理明细，入参依次为工单。
     *
     * @param ticketId 工单
     *
     * @return 明细
     */
    public TicketDetail detail(String ticketId) {
        TicketRow row = requireTicket(OacSupport.requireTenant(), ticketId);
        return new TicketDetail(toTicket(row), logs(ticketId));
    }

    /**
     * 处理相关数据，入参依次为工单。
     *
     * @param ticketId 工单
     *
     * @return 相关数据
     */
    public List<TicketLog> logs(String ticketId) {
        return jdbc.query("SELECT id, ticket_id, action, operator_id, operator_name, detail,"
                        + " occurred_at FROM oac_admin_ticket_log WHERE tenant_id = ?"
                        + " AND ticket_id = ? ORDER BY occurred_at, id",
                OacAdminRepository.TICKET_LOG_MAPPER, OacSupport.requireTenant(), ticketId).stream()
                .map(this::toLog).toList();
    }

    /**
     * 创建工单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 工单
     */
    @Transactional
    public Ticket createTicket(TicketCreateRequest request) {
        String tenantId = OacSupport.requireTenant();
        CatalogRow catalog = requireCatalog(tenantId,
                OacSupport.requireText(request.catalogId(), "catalogId"));
        if (!"ACTIVE".equals(catalog.status())) {
            throw OacSupport.conflict("服务目录已停用：" + catalog.name());
        }
        String id = OacSupport.id("tk");
        String ticketNo = OacSupport.docNo("AT");
        String title = OacSupport.requireText(request.title(), "工单标题", 200);
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_ticket (id, tenant_id, ticket_no, catalog_id, catalog_name,
                    title, description, priority, requester_id, requester_name, department_id,
                    location, status, submitted_at, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?, ?, ?, ?)
                """, id, tenantId, ticketNo, catalog.id(), catalog.name(), title,
                OacSupport.optionalText(request.description(), 2000, "工单描述"),
                OacSupport.enumValue(request.priority(), OacSupport.ADMIN_TICKET_PRIORITIES,
                        "priority", "MEDIUM"),
                OacSupport.operatorId(), OacSupport.operatorName(),
                OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                OacSupport.optionalText(request.location(), 200, "位置"), now,
                OacSupport.optionalText(request.remark(), 500, "备注"), now, now);
        log(id, "SUBMIT", "提交工单：" + request.title());
        if (repairLinkageEnabled && isRepairTicket(catalog.name(), title)) {
            createEamWorkOrder(tenantId, id, ticketNo, catalog.name(), title,
                    request.description(), request.location(), request.priority());
        }
        audit.record("OAC_ADMIN_TICKET_CREATE", "oac_admin_ticket", id,
                "提交行政工单：" + ticketNo + "，" + title);
        return detail(id).ticket();
    }

    /**
     * 处理相关数据，入参依次为工单、请求体。
     *
     * @param ticketId 工单
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ticket accept(String ticketId, TicketAcceptRequest request) {
        String tenantId = OacSupport.requireTenant();
        TicketRow current = requireTicket(tenantId, ticketId);
        if (!"SUBMITTED".equals(current.status())) {
            throw OacSupport.conflict("只有已提交工单可以受理，当前状态："
                    + OacSupport.adminTicketStatusLabel(current.status()));
        }
        String assigneeId = OacSupport.trimToNull(request == null ? null : request.assigneeId());
        String assigneeName = OacSupport.trimToNull(request == null ? null
                : request.assigneeName());
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_ticket
                   SET status = 'ACCEPTED', assignee_id = ?, assignee_name = ?, accepted_at = ?,
                       updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, assigneeId == null ? OacSupport.operatorId() : assigneeId,
                assigneeName == null ? OacSupport.operatorName() : assigneeName, now, now,
                tenantId, ticketId);
        OacAdminSupport.requireUpdated(rows, "工单已被处理，请刷新后重试");
        log(ticketId, "ACCEPT", OacSupport.optionalText(request == null ? null : request.remark(),
                500, "备注") == null ? "受理工单" : request.remark());
        audit.record("OAC_ADMIN_TICKET_ACCEPT", "oac_admin_ticket", ticketId,
                "受理工单：" + current.ticketNo());
        return detail(ticketId).ticket();
    }

    /**
     * 处理相关数据，入参依次为工单、请求体。
     *
     * @param ticketId 工单
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ticket process(String ticketId, TicketProcessRequest request) {
        String tenantId = OacSupport.requireTenant();
        TicketRow current = requireTicket(tenantId, ticketId);
        if (!"ACCEPTED".equals(current.status())) {
            throw OacSupport.conflict("只有已受理工单可以进入处理中，当前状态："
                    + OacSupport.adminTicketStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_ticket SET status = 'PROCESSING', updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'ACCEPTED'
                """, now, tenantId, ticketId);
        OacAdminSupport.requireUpdated(rows, "工单已被处理，请刷新后重试");
        log(ticketId, "PROCESS", OacSupport.optionalText(request == null ? null : request.remark(),
                500, "备注") == null ? "开始处理工单" : request.remark());
        audit.record("OAC_ADMIN_TICKET_PROCESS", "oac_admin_ticket", ticketId,
                "工单处理中：" + current.ticketNo());
        return detail(ticketId).ticket();
    }

    /**
     * 处理相关数据，入参依次为工单、请求体。
     *
     * @param ticketId 工单
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ticket complete(String ticketId, TicketCompleteRequest request) {
        String tenantId = OacSupport.requireTenant();
        TicketRow current = requireTicket(tenantId, ticketId);
        if (!"ACCEPTED".equals(current.status()) && !"PROCESSING".equals(current.status())) {
            throw OacSupport.conflict("只有已受理或处理中工单可以完成，当前状态："
                    + OacSupport.adminTicketStatusLabel(current.status()));
        }
        String solution = OacSupport.requireText(request == null ? null : request.solution(),
                "处理结果", 1000);
        Integer rating = request == null ? null : request.rating();
        if (rating != null && (rating < 1 || rating > 5)) {
            throw ApiException.badRequest("rating 取值范围为 1-5");
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_ticket
                   SET status = 'COMPLETED', completed_at = ?, solution = ?, rating = ?,
                       remark = COALESCE(?, remark), updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status IN ('ACCEPTED', 'PROCESSING')
                """, now, solution, rating,
                OacSupport.optionalText(request == null ? null : request.remark(), 500, "备注"),
                now, tenantId, ticketId);
        OacAdminSupport.requireUpdated(rows, "工单已被处理，请刷新后重试");
        log(ticketId, "COMPLETE", "完成工单：" + solution);
        closeEamWorkOrder(tenantId, ticketId);
        audit.record("OAC_ADMIN_TICKET_COMPLETE", "oac_admin_ticket", ticketId,
                "完成工单：" + current.ticketNo());
        return detail(ticketId).ticket();
    }

    /**
     * 取消相关数据，入参依次为工单、请求体。
     *
     * @param ticketId 工单
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ticket cancel(String ticketId, TicketProcessRequest request) {
        String tenantId = OacSupport.requireTenant();
        TicketRow current = requireTicket(tenantId, ticketId);
        if (!"SUBMITTED".equals(current.status()) && !"ACCEPTED".equals(current.status())) {
            throw OacSupport.conflict("当前状态不可取消工单："
                    + OacSupport.adminTicketStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_ticket SET status = 'CANCELLED', closed_at = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status IN ('SUBMITTED', 'ACCEPTED')
                """, now, now, tenantId, ticketId);
        OacAdminSupport.requireUpdated(rows, "工单已被处理，请刷新后重试");
        log(ticketId, "CANCEL", OacSupport.optionalText(request == null ? null : request.remark(),
                500, "备注") == null ? "取消工单" : request.remark());
        audit.record("OAC_ADMIN_TICKET_CANCEL", "oac_admin_ticket", ticketId,
                "取消工单：" + current.ticketNo());
        return detail(ticketId).ticket();
    }

    // ---------------------------------------------------------------- 内部方法

    private CatalogRow requireCatalog(String tenantId, String catalogId) {
        return jdbc.query("SELECT id, code, name, category, sla_hours, description, status,"
                                + " updated_at FROM oac_admin_service_catalog"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.CATALOG_MAPPER, tenantId, catalogId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("服务目录不存在：" + catalogId));
    }

    private boolean isRepairTicket(String catalogName, String title) {
        if (repairCatalogKeywords == null || repairCatalogKeywords.isBlank()) {
            return false;
        }
        String haystack = (catalogName == null ? "" : catalogName)
                + (title == null ? "" : title);
        for (String keyword : repairCatalogKeywords.split(",")) {
            if (!keyword.isBlank() && haystack.contains(keyword.trim())) {
                return true;
            }
        }
        return false;
    }

    private void createEamWorkOrder(String tenantId, String ticketId, String ticketNo,
                                    String catalogName, String title, String description,
                                    String location, String priority) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sourceType", "OAC_REPAIR");
        body.put("sourceRef", ticketId);
        body.put("orderType", "REPAIR");
        body.put("title", "[" + catalogName + "] " + title);
        body.put("description", description == null || description.isBlank()
                ? "OAC 行政报修工单 " + ticketNo : description);
        body.put("locationText", location);
        body.put("priority", "HIGH".equalsIgnoreCase(priority) ? "HIGH" : "NORMAL");
        body.put("reporterId", OacSupport.operatorId());
        body.put("reporterName", OacSupport.operatorName());
        body.put("remark", "来源 OAC 行政工单 " + ticketNo);
        JsonNode data = eamClient.createWorkOrder(tenantId, body);
        String workOrderId = data.path("id").asText(null);
        jdbc.update("""
                UPDATE oac_admin_ticket SET eam_work_order_id = ?, eam_work_order_no = ?,
                    eam_sync_status = 'CREATED', updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, workOrderId, data.path("orderNo").asText(null), OacAdminSupport.now(),
                tenantId, ticketId);
    }

    private void closeEamWorkOrder(String tenantId, String ticketId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT eam_work_order_id FROM oac_admin_ticket
                WHERE tenant_id = ? AND id = ?
                """, tenantId, ticketId);
        if (rows.isEmpty() || rows.get(0).get("eam_work_order_id") == null) {
            return;
        }
        String workOrderId = String.valueOf(rows.get(0).get("eam_work_order_id"));
        eamClient.closeWorkOrder(tenantId, workOrderId);
        jdbc.update("""
                UPDATE oac_admin_ticket SET eam_sync_status = 'CLOSED', updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, OacAdminSupport.now(), tenantId, ticketId);
    }

    private TicketRow requireTicket(String tenantId, String ticketId) {
        return jdbc.query("SELECT " + TICKET_COLUMNS + " FROM oac_admin_ticket"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.TICKET_MAPPER, tenantId, ticketId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("行政工单不存在：" + ticketId));
    }

    private void log(String ticketId, String action, String detail) {
        jdbc.update("""
                INSERT INTO oac_admin_ticket_log (id, tenant_id, ticket_id, action, operator_id,
                    operator_name, detail, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, OacSupport.id("tkl"), OacSupport.requireTenant(), ticketId, action,
                OacSupport.operatorId(), OacSupport.operatorName(),
                OacSupport.optionalText(detail, 500, "detail"), OacAdminSupport.now());
    }

    private ServiceCatalog toCatalog(CatalogRow row) {
        return new ServiceCatalog(row.id(), row.code(), row.name(), row.category(),
                OacSupport.adminCatalogCategoryLabel(row.category()), row.slaHours(),
                row.description(), row.status(), row.updatedAt());
    }

    private Ticket toTicket(TicketRow row) {
        return new Ticket(row.id(), row.ticketNo(), row.catalogId(), row.catalogName(), row.title(),
                row.description(), row.priority(), OacSupport.adminPriorityLabel(row.priority()),
                row.requesterId(), row.requesterName(), row.departmentId(), row.location(),
                row.assigneeId(), row.assigneeName(), row.status(),
                OacSupport.adminTicketStatusLabel(row.status()), row.submittedAt(), row.acceptedAt(),
                row.completedAt(), row.closedAt(), row.solution(), row.rating(), row.remark(),
                row.createdAt(), row.updatedAt());
    }

    private TicketLog toLog(TicketLogRow row) {
        return new TicketLog(row.id(), row.ticketId(), row.action(), actionLabel(row.action()),
                row.operatorId(), row.operatorName(), row.detail(), row.occurredAt());
    }

    private String actionLabel(String action) {
        return switch (action == null ? "" : action) {
            case "SUBMIT" -> "提交";
            case "ACCEPT" -> "受理";
            case "PROCESS" -> "处理";
            case "COMPLETE" -> "完成";
            case "CANCEL" -> "取消";
            default -> action;
        };
    }
}
