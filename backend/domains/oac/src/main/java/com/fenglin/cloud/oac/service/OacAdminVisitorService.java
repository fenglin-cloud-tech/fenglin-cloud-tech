package com.fenglin.cloud.oac.service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dao.OacAdminRepository;
import com.fenglin.cloud.oac.dao.OacAdminRepository.PassRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.VisitorRow;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AccessPass;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AccessPassRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminPage;
import com.fenglin.cloud.oac.dto.OacAdminDtos.RejectRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.Visitor;
import com.fenglin.cloud.oac.dto.OacAdminDtos.VisitorCheckInRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.VisitorRequest;

/**
 * 行政访客与门禁：访客申请审批、入访/离访登记、门禁通行证签发与撤销。
 * 访客与门禁授权只登记 EAM-02 侧 id 引用（eam_visit_id / eam_access_id），不复制设施台账。
 */
@Service
public class OacAdminVisitorService {

    private static final String VISITOR_COLUMNS = """
            id, visit_no, visitor_name, company, phone, host_id, host_name, purpose, visit_start,
            visit_end, status, eam_visit_id, approver_id, approver_name, approved_at,
            reject_reason, checked_in_at, checked_out_at, remark, created_at, updated_at
            """;

    private static final String PASS_COLUMNS = """
            p.id, p.visitor_id, v.visitor_name, p.pass_no, p.gate_id, p.area, p.valid_from,
            p.valid_to, p.status, p.eam_access_id, p.issued_by, p.issued_by_name, p.issued_at,
            p.revoked_by, p.revoked_at, p.remark
            """;

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final OacEamFacilityClient eamClient;
    private final OacAudit audit;

    public OacAdminVisitorService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                  OacEamFacilityClient eamClient, OacAudit audit) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.eamClient = eamClient;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- 访客

    /**
     * 处理相关数据，入参依次为状态、检索关键字、页码、每页条数。
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public AdminPage<Visitor> visitors(String status, String keyword, String page, String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_VISITOR_STATUSES, "status",
                    null));
        }
        OacAdminSupport.appendLike(where, args, keyword, "visit_no", "visitor_name", "company");
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_visitor" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Visitor> items = jdbc.query("SELECT " + VISITOR_COLUMNS + " FROM oac_admin_visitor"
                        + where + " ORDER BY visit_start DESC LIMIT ? OFFSET ?",
                OacAdminRepository.VISITOR_MAPPER, pageArgs.toArray()).stream()
                .map(this::toVisitor).toList();
        return new AdminPage<>(items, total == null ? 0 : total, currentPage, pageSize,
                OacAdminSupport.statusCounts(jdbc, "oac_admin_visitor", tenantId));
    }

    /**
     * 处理相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    public Visitor visitor(String visitorId) {
        return toVisitor(requireVisitor(OacSupport.requireTenant(), visitorId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor createVisitor(VisitorRequest request) {
        String tenantId = OacSupport.requireTenant();
        LocalDateTime start = OacSupport.dateTime(request.visitStart(), "visitStart");
        LocalDateTime end = OacSupport.dateTime(request.visitEnd(), "visitEnd");
        if (!end.isAfter(start)) {
            throw ApiException.badRequest("离访时间必须晚于入访时间");
        }
        String eamVisitId = OacSupport.optionalText(request.eamVisitId(), 64, "eamVisitId");
        if (eamVisitId != null) {
            eamClient.verifyVisit(tenantId, eamVisitId);
        }
        String id = OacSupport.id("vis");
        String visitNo = OacSupport.docNo("VS");
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_visitor (id, tenant_id, visit_no, visitor_name, company,
                    phone, host_id, host_name, purpose, visit_start, visit_end, status,
                    eam_visit_id, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?)
                """, id, tenantId, visitNo,
                OacSupport.requireText(request.visitorName(), "访客姓名", 64),
                OacSupport.optionalText(request.company(), 128, "来访单位"),
                OacSupport.optionalText(request.phone(), 32, "联系电话"),
                OacSupport.requireText(request.hostId(), "接待人", 32),
                OacSupport.optionalText(request.hostName(), 64, "接待人姓名"),
                OacSupport.optionalText(request.purpose(), 500, "来访事由"),
                Timestamp.valueOf(start), Timestamp.valueOf(end), eamVisitId,
                OacSupport.optionalText(request.remark(), 500, "备注"), now, now);
        audit.record("OAC_ADMIN_VISITOR_CREATE", "oac_admin_visitor", id, "登记访客：" + visitNo);
        return visitor(id);
    }

    /**
     * 审批通过相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor approveVisitor(String visitorId) {
        String tenantId = OacSupport.requireTenant();
        VisitorRow current = requireVisitor(tenantId, visitorId);
        if (!"PENDING".equals(current.status())) {
            throw OacSupport.conflict("只有待审批访客可以审批，当前状态："
                    + OacSupport.adminVisitorStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_visitor
                   SET status = 'APPROVED', approver_id = ?, approver_name = ?, approved_at = ?,
                       updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, now, tenantId,
                visitorId);
        OacAdminSupport.requireUpdated(rows, "访客申请已被处理，请刷新后重试");
        VisitorRow approved = requireVisitor(tenantId, visitorId);
        OacAdminSupport.publishApproved(eventPublisher, "VISITOR", approved.id(),
                approved.visitNo(), approved.visitorName() + " 来访 " + approved.hostName(),
                approved.hostId(), approved.hostName(), OacSupport.operatorId(),
                OacSupport.operatorName(), null, now, tenantId);
        audit.record("OAC_ADMIN_VISITOR_APPROVE", "oac_admin_visitor", visitorId,
                "批准访客申请：" + approved.visitNo());
        return toVisitor(approved);
    }

    /**
     * 驳回相关数据，入参依次为visitorId 入参、请求体。
     *
     * @param visitorId visitorId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor rejectVisitor(String visitorId, RejectRequest request) {
        String tenantId = OacSupport.requireTenant();
        VisitorRow current = requireVisitor(tenantId, visitorId);
        if (!"PENDING".equals(current.status())) {
            throw OacSupport.conflict("只有待审批访客可以驳回，当前状态："
                    + OacSupport.adminVisitorStatusLabel(current.status()));
        }
        String reason = OacSupport.requireText(request == null ? null : request.reason(),
                "驳回原因", 500);
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_visitor
                   SET status = 'REJECTED', approver_id = ?, approver_name = ?, approved_at = ?,
                       reject_reason = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, reason, now, tenantId,
                visitorId);
        OacAdminSupport.requireUpdated(rows, "访客申请已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_VISITOR_REJECT", "oac_admin_visitor", visitorId,
                "驳回访客申请：" + current.visitNo());
        return visitor(visitorId);
    }

    /**
     * 校验相关数据，入参依次为visitorId 入参、请求体。
     *
     * @param visitorId visitorId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor checkIn(String visitorId, VisitorCheckInRequest request) {
        String tenantId = OacSupport.requireTenant();
        VisitorRow current = requireVisitor(tenantId, visitorId);
        if (!"APPROVED".equals(current.status())) {
            throw OacSupport.conflict("只有已批准访客可以入访登记，当前状态："
                    + OacSupport.adminVisitorStatusLabel(current.status()));
        }
        String eamAccessId = OacSupport.optionalText(request == null ? null : request.eamAccessId(),
                64, "eamAccessId");
        if (eamAccessId != null) {
            eamClient.verifyAccess(tenantId, eamAccessId);
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_visitor
                   SET status = 'CHECKED_IN', checked_in_at = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'APPROVED'
                """, now, now, tenantId, visitorId);
        OacAdminSupport.requireUpdated(rows, "访客申请已被处理，请刷新后重试");
        if (eamAccessId != null) {
            jdbc.update("""
                    UPDATE oac_admin_access_pass SET eam_access_id = ?, updated_at = ?
                     WHERE tenant_id = ? AND visitor_id = ? AND status = 'ISSUED'
                    """, eamAccessId, now, tenantId, visitorId);
        }
        audit.record("OAC_ADMIN_VISITOR_CHECKIN", "oac_admin_visitor", visitorId,
                "访客入访登记：" + current.visitNo());
        return visitor(visitorId);
    }

    /**
     * 校验相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor checkOut(String visitorId) {
        String tenantId = OacSupport.requireTenant();
        VisitorRow current = requireVisitor(tenantId, visitorId);
        if (!"CHECKED_IN".equals(current.status())) {
            throw OacSupport.conflict("只有在访访客可以离访登记，当前状态："
                    + OacSupport.adminVisitorStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_visitor
                   SET status = 'CHECKED_OUT', checked_out_at = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'CHECKED_IN'
                """, now, now, tenantId, visitorId);
        OacAdminSupport.requireUpdated(rows, "访客申请已被处理，请刷新后重试");
        jdbc.update("""
                UPDATE oac_admin_access_pass SET status = 'REVOKED', revoked_by = ?,
                       revoked_at = ?, updated_at = ?
                 WHERE tenant_id = ? AND visitor_id = ? AND status = 'ISSUED'
                """, OacSupport.operatorId(), now, now, tenantId, visitorId);
        audit.record("OAC_ADMIN_VISITOR_CHECKOUT", "oac_admin_visitor", visitorId,
                "访客离访登记：" + current.visitNo());
        return visitor(visitorId);
    }

    /**
     * 取消相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor cancelVisitor(String visitorId) {
        String tenantId = OacSupport.requireTenant();
        VisitorRow current = requireVisitor(tenantId, visitorId);
        if (!"PENDING".equals(current.status()) && !"APPROVED".equals(current.status())) {
            throw OacSupport.conflict("当前状态不可取消访客申请："
                    + OacSupport.adminVisitorStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_visitor SET status = 'CANCELLED', updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status IN ('PENDING', 'APPROVED')
                """, now, tenantId, visitorId);
        OacAdminSupport.requireUpdated(rows, "访客申请已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_VISITOR_CANCEL", "oac_admin_visitor", visitorId,
                "取消访客申请：" + current.visitNo());
        return visitor(visitorId);
    }

    // ---------------------------------------------------------------- 门禁通行证

    /**
     * 处理相关数据，入参依次为状态、visitorId 入参。
     *
     * @param status 状态
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    public List<AccessPass> passes(String status, String visitorId) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE p.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND p.status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_ACCESS_PASS_STATUSES,
                    "status", null));
        }
        if (OacSupport.trimToNull(visitorId) != null) {
            where.append(" AND p.visitor_id = ?");
            args.add(visitorId.trim());
        }
        return jdbc.query("SELECT " + PASS_COLUMNS + " FROM oac_admin_access_pass p"
                        + " LEFT JOIN oac_admin_visitor v ON v.tenant_id = p.tenant_id"
                        + " AND v.id = p.visitor_id" + where + " ORDER BY p.issued_at DESC",
                OacAdminRepository.PASS_MAPPER, args.toArray()).stream()
                .map(this::toPass).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AccessPass createPass(AccessPassRequest request) {
        String tenantId = OacSupport.requireTenant();
        VisitorRow visitor = requireVisitor(tenantId,
                OacSupport.requireText(request.visitorId(), "visitorId"));
        if (!"APPROVED".equals(visitor.status()) && !"CHECKED_IN".equals(visitor.status())) {
            throw OacSupport.conflict("只有已批准或已入访的访客可以签发门禁通行证");
        }
        LocalDateTime from = OacSupport.dateTime(request.validFrom(), "validFrom");
        LocalDateTime to = OacSupport.dateTime(request.validTo(), "validTo");
        if (!to.isAfter(from)) {
            throw ApiException.badRequest("门禁有效期结束时间必须晚于开始时间");
        }
        String eamAccessId = OacSupport.optionalText(request.eamAccessId(), 64, "eamAccessId");
        if (eamAccessId != null) {
            eamClient.verifyAccess(tenantId, eamAccessId);
        }
        String id = OacSupport.id("pass");
        String passNo = OacSupport.docNo("AP");
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_access_pass (id, tenant_id, visitor_id, pass_no, gate_id,
                    area, valid_from, valid_to, status, eam_access_id, issued_by, issued_by_name,
                    issued_at, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ISSUED', ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, visitor.id(), passNo,
                OacSupport.requireText(request.gateId(), "gateId", 64),
                OacSupport.optionalText(request.area(), 128, "通行区域"),
                Timestamp.valueOf(from), Timestamp.valueOf(to), eamAccessId,
                OacSupport.operatorId(), OacSupport.operatorName(), now,
                OacSupport.optionalText(request.remark(), 500, "备注"), now, now);
        audit.record("OAC_ADMIN_PASS_CREATE", "oac_admin_access_pass", id,
                "签发门禁通行证：" + passNo);
        return passes(null, null).stream().filter(pass -> pass.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("门禁通行证签发失败，请重试"));
    }

    /**
     * 撤销相关数据，入参依次为passId 入参。
     *
     * @param passId passId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public AccessPass revokePass(String passId) {
        String tenantId = OacSupport.requireTenant();
        PassRow current = requirePass(tenantId, passId);
        if (!"ISSUED".equals(current.status())) {
            throw OacSupport.conflict("只有已签发通行证可以撤销，当前状态："
                    + OacSupport.adminAccessPassStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_access_pass
                   SET status = 'REVOKED', revoked_by = ?, revoked_at = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'ISSUED'
                """, OacSupport.operatorId(), now, now, tenantId, passId);
        OacAdminSupport.requireUpdated(rows, "门禁通行证已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_PASS_REVOKE", "oac_admin_access_pass", passId,
                "撤销门禁通行证：" + current.passNo());
        return passes(null, null).stream().filter(pass -> pass.id().equals(passId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("门禁通行证不存在：" + passId));
    }

    // ---------------------------------------------------------------- 内部方法

    private VisitorRow requireVisitor(String tenantId, String visitorId) {
        String resolved = OacSupport.requireText(visitorId, "visitorId");
        return jdbc.query("SELECT " + VISITOR_COLUMNS + " FROM oac_admin_visitor"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.VISITOR_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("访客申请不存在：" + resolved));
    }

    private PassRow requirePass(String tenantId, String passId) {
        return jdbc.query("SELECT " + PASS_COLUMNS + " FROM oac_admin_access_pass p"
                                + " LEFT JOIN oac_admin_visitor v ON v.tenant_id = p.tenant_id"
                                + " AND v.id = p.visitor_id"
                                + " WHERE p.tenant_id = ? AND p.id = ?",
                        OacAdminRepository.PASS_MAPPER, tenantId, passId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("门禁通行证不存在：" + passId));
    }

    private Visitor toVisitor(VisitorRow row) {
        return new Visitor(row.id(), row.visitNo(), row.visitorName(), row.company(), row.phone(),
                row.hostId(), row.hostName(), row.purpose(), row.visitStart(), row.visitEnd(),
                row.status(), OacSupport.adminVisitorStatusLabel(row.status()), row.eamVisitId(),
                row.approverId(), row.approverName(), row.approvedAt(), row.rejectReason(),
                row.checkedInAt(), row.checkedOutAt(), row.remark(), row.createdAt(),
                row.updatedAt());
    }

    private AccessPass toPass(PassRow row) {
        return new AccessPass(row.id(), row.visitorId(), row.visitorName(), row.passNo(),
                row.gateId(), row.area(), row.validFrom(), row.validTo(), row.status(),
                OacSupport.adminAccessPassStatusLabel(row.status()), row.eamAccessId(),
                row.issuedBy(), row.issuedByName(), row.issuedAt(), row.revokedBy(),
                row.revokedAt(), row.remark());
    }
}
