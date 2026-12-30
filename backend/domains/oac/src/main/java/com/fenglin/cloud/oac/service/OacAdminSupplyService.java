package com.fenglin.cloud.oac.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dao.OacAdminRepository;
import com.fenglin.cloud.oac.dao.OacAdminRepository.SupplyIssueRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.SupplyItemRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.SupplyLineRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.SupplyRequestRow;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminPage;
import com.fenglin.cloud.oac.dto.OacAdminDtos.RejectRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyCreateRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyIssue;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyIssueRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyItem;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyItemRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyLine;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyLineRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyRequest;

/**
 * 行政办公用品：用品目录、领用申请审批与出库登记。
 * 只登记 SCM 侧库存与物料引用（scm_stock_ref / scm_material_code / warehouse_id），
 * 本域不写入 SCM 任何表；出库发布 fl.oac.admin.supply.issued.v1。
 */
@Service
public class OacAdminSupplyService {

    private static final String REQUEST_COLUMNS = """
            id, request_no, requester_id, requester_name, department_id, purpose, status,
            total_quantity, total_amount, approver_id, approver_name, approved_at,
            reject_reason, issued_at, warehouse_id, created_at, updated_at
            """;

    private static final String LINE_COLUMNS = """
            id, request_id, item_id, item_code, item_name, unit, quantity, issued_quantity,
            unit_price, amount, warehouse_id, scm_stock_ref
            """;

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final OacAudit audit;

    public OacAdminSupplyService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                 OacAudit audit) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- 用品目录

    /**
     * 处理相关数据，入参依次为状态、检索关键字。
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<SupplyItem> items(String status, String keyword) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_SUPPLY_ITEM_STATUSES, "status",
                    null));
        }
        OacAdminSupport.appendLike(where, args, keyword, "code", "name", "scm_material_code");
        return jdbc.query("SELECT id, code, name, category, unit, unit_price, scm_material_code,"
                        + " safety_stock, status, updated_at FROM oac_admin_supply_item" + where
                        + " ORDER BY code",
                OacAdminRepository.SUPPLY_ITEM_MAPPER, args.toArray()).stream()
                .map(this::toItem).toList();
    }

    /**
     * 创建项目，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 项目
     */
    @Transactional
    public SupplyItem createItem(SupplyItemRequest request) {
        String tenantId = OacSupport.requireTenant();
        String code = OacSupport.requireText(request.code(), "用品编码", 32).toUpperCase();
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_supply_item"
                + " WHERE tenant_id = ? AND code = ?", Integer.class, tenantId, code);
        if (exists != null && exists > 0) {
            throw OacSupport.conflict("用品编码已存在：" + code);
        }
        BigDecimal unitPrice = OacSupport.decimal(request.unitPrice(), "unitPrice", 0, 9999999);
        String name = OacSupport.requireText(request.name(), "用品名称", 128);
        Timestamp now = OacAdminSupport.now();
        String id = OacSupport.id("sup");
        jdbc.update("""
                INSERT INTO oac_admin_supply_item (id, tenant_id, code, name, category, unit,
                    unit_price, scm_material_code, safety_stock, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, code, name,
                OacSupport.optionalText(request.category(), 32, "用品分类"),
                OacSupport.requireText(request.unit(), "计量单位", 16), unitPrice,
                OacSupport.optionalText(request.scmMaterialCode(), 64, "scmMaterialCode"),
                OacSupport.intValue(request.safetyStock(), 0, "safetyStock", 0, 999999),
                OacSupport.enumValue(request.status(), OacSupport.ADMIN_SUPPLY_ITEM_STATUSES,
                        "status", "ACTIVE"), now, now);
        audit.record("OAC_ADMIN_SUPPLY_ITEM_CREATE", "oac_admin_supply_item", id,
                "新建用品：" + code + " " + name);
        return items(null, null).stream().filter(item -> item.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("用品创建失败，请重试"));
    }

    // ---------------------------------------------------------------- 领用申请

    public AdminPage<SupplyRequest> requests(String status, String requesterId, String keyword,
                                             String page, String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_SUPPLY_REQUEST_STATUSES,
                    "status", null));
        }
        if (OacSupport.trimToNull(requesterId) != null) {
            where.append(" AND requester_id = ?");
            args.add(requesterId.trim());
        }
        OacAdminSupport.appendLike(where, args, keyword, "request_no", "purpose");
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_supply_request"
                + where, Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<SupplyRequest> items = jdbc.query("SELECT " + REQUEST_COLUMNS
                        + " FROM oac_admin_supply_request" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                OacAdminRepository.SUPPLY_REQUEST_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toRequest(row, true)).toList();
        return new AdminPage<>(items, total == null ? 0 : total, currentPage, pageSize,
                OacAdminSupport.statusCounts(jdbc, "oac_admin_supply_request", tenantId));
    }

    /**
     * 处理请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    public SupplyRequest request(String requestId) {
        return toRequest(requireRequest(OacSupport.requireTenant(), requestId), true);
    }

    /**
     * 创建请求体，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @Transactional
    public SupplyRequest createRequest(SupplyCreateRequest request) {
        String tenantId = OacSupport.requireTenant();
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("领用明细不能为空");
        }
        if (request.lines().size() > 50) {
            throw ApiException.badRequest("领用明细不能超过 50 行");
        }
        String warehouseId = OacSupport.optionalText(request.warehouseId(), 64, "warehouseId");
        String id = OacSupport.id("sreq");
        String requestNo = OacSupport.docNo("SR");
        Timestamp now = OacAdminSupport.now();
        List<Object[]> lineArgs = new ArrayList<>();
        int totalQuantity = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (SupplyLineRequest line : request.lines()) {
            SupplyItemRow item = requireItem(tenantId,
                    OacSupport.requireText(line.itemId(), "itemId"));
            if (!"ACTIVE".equals(item.status())) {
                throw OacSupport.conflict("用品已停用：" + item.code());
            }
            int quantity = OacAdminSupport.requirePositive(line.quantity(), "quantity", 10000);
            BigDecimal amount = item.unitPrice().multiply(BigDecimal.valueOf(quantity))
                    .setScale(2, RoundingMode.HALF_UP);
            String lineWarehouse = OacSupport.optionalText(line.warehouseId(), 64, "warehouseId");
            totalQuantity += quantity;
            totalAmount = totalAmount.add(amount);
            lineArgs.add(new Object[]{OacSupport.id("srl"), tenantId, id, item.id(), item.code(),
                    item.name(), item.unit(), quantity, 0, item.unitPrice(), amount,
                    lineWarehouse == null ? warehouseId : lineWarehouse,
                    OacSupport.optionalText(line.scmStockRef(), 64, "scmStockRef")});
        }
        jdbc.update("""
                INSERT INTO oac_admin_supply_request (id, tenant_id, request_no, requester_id,
                    requester_name, department_id, purpose, status, total_quantity, total_amount,
                    warehouse_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?, ?)
                """, id, tenantId, requestNo, OacSupport.operatorId(),
                OacSupport.operatorName(),
                OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                OacSupport.optionalText(request.purpose(), 500, "领用事由"), totalQuantity,
                totalAmount, warehouseId, now, now);
        for (Object[] args : lineArgs) {
            jdbc.update("""
                    INSERT INTO oac_admin_supply_request_line (id, tenant_id, request_id, item_id,
                        item_code, item_name, unit, quantity, issued_quantity, unit_price, amount,
                        warehouse_id, scm_stock_ref)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, args);
        }
        audit.record("OAC_ADMIN_SUPPLY_REQUEST_CREATE", "oac_admin_supply_request", id,
                "提交领用申请：" + requestNo + "，共 " + totalQuantity + " 件");
        return request(id);
    }

    /**
     * 审批通过请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    @Transactional
    public SupplyRequest approveRequest(String requestId) {
        String tenantId = OacSupport.requireTenant();
        SupplyRequestRow current = requireRequest(tenantId, requestId);
        if (!"PENDING".equals(current.status())) {
            throw OacSupport.conflict("只有待审批领用申请可以审批，当前状态："
                    + OacSupport.adminSupplyRequestStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_supply_request
                   SET status = 'APPROVED', approver_id = ?, approver_name = ?, approved_at = ?,
                       updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, now, tenantId,
                requestId);
        OacAdminSupport.requireUpdated(rows, "领用申请已被处理，请刷新后重试");
        SupplyRequestRow approved = requireRequest(tenantId, requestId);
        OacAdminSupport.publishApproved(eventPublisher, "SUPPLY", approved.id(),
                approved.requestNo(), approved.purpose(), approved.requesterId(),
                approved.requesterName(), OacSupport.operatorId(), OacSupport.operatorName(),
                approved.totalAmount(), now, tenantId);
        audit.record("OAC_ADMIN_SUPPLY_REQUEST_APPROVE", "oac_admin_supply_request", requestId,
                "批准领用申请：" + approved.requestNo());
        return toRequest(approved, true);
    }

    /**
     * 驳回请求体，入参依次为请求体、请求体。
     *
     * @param requestId 请求体
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @Transactional
    public SupplyRequest rejectRequest(String requestId, RejectRequest request) {
        String tenantId = OacSupport.requireTenant();
        SupplyRequestRow current = requireRequest(tenantId, requestId);
        if (!"PENDING".equals(current.status())) {
            throw OacSupport.conflict("只有待审批领用申请可以驳回，当前状态："
                    + OacSupport.adminSupplyRequestStatusLabel(current.status()));
        }
        String reason = OacSupport.requireText(request == null ? null : request.reason(),
                "驳回原因", 500);
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_supply_request
                   SET status = 'REJECTED', approver_id = ?, approver_name = ?, approved_at = ?,
                       reject_reason = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, reason, now, tenantId,
                requestId);
        OacAdminSupport.requireUpdated(rows, "领用申请已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_SUPPLY_REQUEST_REJECT", "oac_admin_supply_request", requestId,
                "驳回领用申请：" + current.requestNo());
        return request(requestId);
    }

    /**
     * 处理请求体，入参依次为请求体、请求体。
     *
     * @param requestId 请求体
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @Transactional
    public SupplyRequest issueRequest(String requestId, SupplyIssueRequest request) {
        String tenantId = OacSupport.requireTenant();
        SupplyRequestRow current = requireRequest(tenantId, requestId);
        if (!"APPROVED".equals(current.status())) {
            throw OacSupport.conflict("只有已批准领用申请可以出库，当前状态："
                    + OacSupport.adminSupplyRequestStatusLabel(current.status()));
        }
        String warehouseId = OacSupport.optionalText(request == null ? null : request.warehouseId(),
                64, "warehouseId");
        String resolvedWarehouse = warehouseId == null ? current.warehouseId() : warehouseId;
        Timestamp now = OacAdminSupport.now();
        String issueId = OacSupport.id("siss");
        String issueNo = OacSupport.docNo("SI");
        int rows = jdbc.update("""
                UPDATE oac_admin_supply_request
                   SET status = 'ISSUED', issued_at = ?, warehouse_id = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'APPROVED'
                """, now, resolvedWarehouse, now, tenantId, requestId);
        OacAdminSupport.requireUpdated(rows, "领用申请已被处理，请刷新后重试");
        jdbc.update("""
                INSERT INTO oac_admin_supply_issue (id, tenant_id, issue_no, request_id, request_no,
                    warehouse_id, total_quantity, amount, status, issued_by, issued_by_name,
                    issued_at, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ISSUED', ?, ?, ?, ?, ?)
                """, issueId, tenantId, issueNo, current.id(), current.requestNo(),
                resolvedWarehouse, current.totalQuantity(), current.totalAmount(),
                OacSupport.operatorId(), OacSupport.operatorName(), now,
                OacSupport.optionalText(request == null ? null : request.remark(), 500, "备注"),
                now);
        jdbc.update("""
                UPDATE oac_admin_supply_request_line SET issued_quantity = quantity,
                       warehouse_id = COALESCE(?, warehouse_id)
                 WHERE tenant_id = ? AND request_id = ?
                """, resolvedWarehouse, tenantId, requestId);
        OacAdminSupport.publishSupplyIssued(eventPublisher, issueId, issueNo, current.id(),
                current.requestNo(), tenantId, current.requesterId(), current.requesterName(),
                current.totalQuantity(), current.totalAmount(), resolvedWarehouse, now);
        audit.record("OAC_ADMIN_SUPPLY_REQUEST_ISSUE", "oac_admin_supply_request", requestId,
                "领用出库：" + current.requestNo() + "，出库单 " + issueNo);
        return request(requestId);
    }

    /**
     * 取消请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    @Transactional
    public SupplyRequest cancelRequest(String requestId) {
        String tenantId = OacSupport.requireTenant();
        SupplyRequestRow current = requireRequest(tenantId, requestId);
        if (!"PENDING".equals(current.status()) && !"APPROVED".equals(current.status())) {
            throw OacSupport.conflict("当前状态不可取消领用申请："
                    + OacSupport.adminSupplyRequestStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_supply_request SET status = 'CANCELLED', updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status IN ('PENDING', 'APPROVED')
                """, now, tenantId, requestId);
        OacAdminSupport.requireUpdated(rows, "领用申请已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_SUPPLY_REQUEST_CANCEL", "oac_admin_supply_request", requestId,
                "取消领用申请：" + current.requestNo());
        return request(requestId);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 相关数据
     */
    public List<SupplyIssue> issues(String requestId) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(requestId) != null) {
            where.append(" AND request_id = ?");
            args.add(requestId.trim());
        }
        return jdbc.query("SELECT id, issue_no, request_id, request_no, warehouse_id,"
                        + " total_quantity, amount, status, issued_by, issued_by_name, issued_at,"
                        + " remark FROM oac_admin_supply_issue" + where
                        + " ORDER BY issued_at DESC",
                OacAdminRepository.SUPPLY_ISSUE_MAPPER, args.toArray()).stream()
                .map(this::toIssue).toList();
    }

    // ---------------------------------------------------------------- 内部方法

    private SupplyRequestRow requireRequest(String tenantId, String requestId) {
        String resolved = OacSupport.requireText(requestId, "requestId");
        return jdbc.query("SELECT " + REQUEST_COLUMNS + " FROM oac_admin_supply_request"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.SUPPLY_REQUEST_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("领用申请不存在：" + resolved));
    }

    private SupplyItemRow requireItem(String tenantId, String itemId) {
        return jdbc.query("SELECT id, code, name, category, unit, unit_price, scm_material_code,"
                                + " safety_stock, status, updated_at FROM oac_admin_supply_item"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.SUPPLY_ITEM_MAPPER, tenantId, itemId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("用品不存在：" + itemId));
    }

    private SupplyRequest toRequest(SupplyRequestRow row, boolean withDetail) {
        List<SupplyLine> lines = withDetail ? lines(row.id()) : List.of();
        SupplyIssue issue = withDetail ? issueOf(row.id()) : null;
        return new SupplyRequest(row.id(), row.requestNo(), row.requesterId(),
                row.requesterName(), row.departmentId(), row.purpose(), row.status(),
                OacSupport.adminSupplyRequestStatusLabel(row.status()), row.totalQuantity(),
                row.totalAmount(), row.approverId(), row.approverName(), row.approvedAt(),
                row.rejectReason(), row.issuedAt(), row.warehouseId(), row.createdAt(),
                row.updatedAt(), lines, issue);
    }

    private List<SupplyLine> lines(String requestId) {
        return jdbc.query("SELECT " + LINE_COLUMNS + " FROM oac_admin_supply_request_line"
                        + " WHERE tenant_id = ? AND request_id = ? ORDER BY item_code",
                OacAdminRepository.SUPPLY_LINE_MAPPER, OacSupport.requireTenant(), requestId)
                .stream().map(this::toLine).toList();
    }

    private SupplyIssue issueOf(String requestId) {
        return jdbc.query("SELECT id, issue_no, request_id, request_no, warehouse_id,"
                                + " total_quantity, amount, status, issued_by, issued_by_name,"
                                + " issued_at, remark FROM oac_admin_supply_issue"
                                + " WHERE tenant_id = ? AND request_id = ?",
                        OacAdminRepository.SUPPLY_ISSUE_MAPPER, OacSupport.requireTenant(),
                        requestId).stream().findFirst().map(this::toIssue).orElse(null);
    }

    private SupplyLine toLine(SupplyLineRow row) {
        return new SupplyLine(row.id(), row.itemId(), row.itemCode(), row.itemName(), row.unit(),
                row.quantity(), row.issuedQuantity(), row.unitPrice(), row.amount(),
                row.warehouseId(), row.scmStockRef());
    }

    private SupplyIssue toIssue(SupplyIssueRow row) {
        return new SupplyIssue(row.id(), row.issueNo(), row.requestId(), row.requestNo(),
                row.warehouseId(), row.totalQuantity(), row.amount(), row.status(), row.issuedBy(),
                row.issuedByName(), row.issuedAt(), row.remark());
    }

    private SupplyItem toItem(SupplyItemRow row) {
        return new SupplyItem(row.id(), row.code(), row.name(), row.category(), row.unit(),
                row.unitPrice(), row.scmMaterialCode(), row.safetyStock(), row.status(),
                row.updatedAt());
    }
}
