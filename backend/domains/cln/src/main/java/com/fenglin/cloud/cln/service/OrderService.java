package com.fenglin.cloud.cln.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.cln.dao.ClnRows;
import com.fenglin.cloud.cln.dao.ClnRows.OrderRow;
import com.fenglin.cloud.cln.dao.ClnRows.VisitRow;
import com.fenglin.cloud.cln.dto.ClnDtos;
import com.fenglin.cloud.cln.dto.ClnDtos.DispenseItem;
import com.fenglin.cloud.cln.dto.ClnDtos.DispenseRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.DispenseResult;
import com.fenglin.cloud.cln.dto.ClnDtos.DispenseShortage;
import com.fenglin.cloud.cln.dto.ClnDtos.HisPatientRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.LisResultAck;
import com.fenglin.cloud.cln.dto.ClnDtos.LisResultItem;
import com.fenglin.cloud.cln.dto.ClnDtos.LisResultPage;
import com.fenglin.cloud.cln.dto.ClnDtos.LisResultRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.LisResultView;
import com.fenglin.cloud.cln.dto.ClnDtos.LisSpecimenRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderBatchRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderBatchResult;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderExecuteRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderLineRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderPage;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderView;
import com.fenglin.cloud.cln.dto.ClnDtos.PacsReportPage;
import com.fenglin.cloud.cln.dto.ClnDtos.PacsReportRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PacsReportView;
import com.fenglin.cloud.cln.dto.ClnDtos.PacsStudyRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PrescriptionItemView;
import com.fenglin.cloud.cln.dto.ClnDtos.PrescriptionView;
import com.fenglin.cloud.cln.dto.ClnDtos.RejectedLine;
import com.fenglin.cloud.cln.event.ClnTopics;
import com.fenglin.cloud.cln.service.ChargeService.ItemRow;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 医嘱、处方与 LIS/PACS 申请结果索引（CLN-V03）。
 *
 * <p>医嘱金额取收费项目当前价快照，提交后由医疗收费生成待收费明细（一条医嘱只计费一次）；
 * 处方随病历签名生效；LIS/PACS 只做申请与结果索引，第三方系统为 SoR。</p>
 */
@Service
public class OrderService {

    private static final ObjectMapper JSON =
            new ObjectMapper();

    private final JdbcTemplate jdbc;
    private final VisitService visitService;
    private final PatientService patientService;
    private final ChargeService chargeService;
    private final ClnSequence sequence;
    private final DomainEventPublisher eventPublisher;
    private final ClnCrypto crypto;
    private final int maxBatchLines;

    OrderService(JdbcTemplate jdbc, VisitService visitService, PatientService patientService,
                 ChargeService chargeService, ClnSequence sequence,
                 DomainEventPublisher eventPublisher, ClnCrypto crypto,
                 @Value("${fl.cln.order.max-batch-lines:50}") int maxBatchLines) {
        this.jdbc = jdbc;
        this.visitService = visitService;
        this.patientService = patientService;
        this.chargeService = chargeService;
        this.sequence = sequence;
        this.eventPublisher = eventPublisher;
        this.crypto = crypto;
        this.maxBatchLines = maxBatchLines;
    }

    // ---------------------------------------------------------------- 开医嘱

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public OrderBatchResult create(OrderBatchRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String visitId = ClnSupport.requireText(request == null ? null : request.visitId(), "就诊");
        VisitRow visit = visitService.requireVisit(tenantId, visitId);
        ClnSupport.assertCampus(visit.campusId(), "FL210431");
        if (!"IN_PROGRESS".equals(visit.status())) {
            throw ClnErrors.visitNotInProgress();
        }
        List<OrderLineRequest> lines = request.orders() == null ? List.of() : request.orders();
        if (lines.isEmpty()) {
            throw ClnErrors.orderParamInvalid("医嘱行不能为空");
        }
        if (lines.size() > maxBatchLines) {
            throw ClnErrors.orderParamInvalid("单次最多提交 " + maxBatchLines + " 行医嘱");
        }
        List<OrderView> created = new ArrayList<>();
        List<RejectedLine> rejected = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            OrderLineRequest line = lines.get(index);
            try {
                created.add(createLine(tenantId, visit, line));
            } catch (RejectedOrderException ex) {
                rejected.add(new RejectedLine(index, ex.code, ex.getMessage()));
            }
        }
        return new OrderBatchResult(visitId, created, rejected);
    }

    private OrderView createLine(String tenantId, VisitRow visit, OrderLineRequest line) {
        String orderType = ClnSupport.enumValue(line.orderType(), ClnSupport.ORDER_TYPES,
                "医嘱类型", null);
        String chargeItemId = ClnSupport.requireText(line.chargeItemId(), "收费项目");
        ItemRow item;
        try {
            item = chargeService.requireItem(tenantId, chargeItemId);
        } catch (RuntimeException ex) {
            throw new RejectedOrderException("FL210232", "收费项目不存在或已停用");
        }
        if (!"ACTIVE".equals(item.status())) {
            throw new RejectedOrderException("FL210232", "收费项目已停用：" + item.name());
        }
        BigDecimal quantity = ClnSupport.quantity(line.quantity(), "数量");
        BigDecimal amount = item.price().multiply(quantity).setScale(4, RoundingMode.HALF_UP);
        if ("PRESCRIPTION".equals(orderType)
                && (line.dosage() == null || ClnSupport.trimToNull(line.frequency()) == null)) {
            throw new RejectedOrderException("FL210131", "处方医嘱必须填写剂量与频次");
        }
        String priority = ClnSupport.enumValue(line.priority(), ClnSupport.PRIORITIES,
                "优先级", "ROUTINE");
        String orderId = ClnSupport.id("ord");
        String orderNo = sequence.next("order", "ORD");
        Timestamp now = ClnSupport.now();
        String itemName = ClnSupport.defaultIfBlank(ClnSupport.trimToNull(line.itemName()),
                item.name());
        jdbc.update("""
                INSERT INTO cln_order (id, tenant_id, order_no, visit_id, patient_id, doctor_id,
                    order_type, priority, charge_item_id, item_name, spec, unit, quantity, dosage,
                    dosage_unit, frequency, route, days, amount, status, clinical_note,
                    executed_at, executed_by, stop_reason, cancel_reason, revision, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, NULL,
                    NULL, NULL, NULL, 0, ?, ?)
                """, orderId, tenantId, orderNo, visit.id(), visit.patientId(), visit.doctorId(),
                orderType, priority, chargeItemId, itemName,
                ClnSupport.trimToNull(line.spec()), ClnSupport.trimToNull(line.unit()), quantity,
                line.dosage(), ClnSupport.trimToNull(line.dosageUnit()),
                ClnSupport.trimToNull(line.frequency()), ClnSupport.trimToNull(line.route()),
                line.days(), amount, ClnSupport.trimToNull(line.clinicalNote()), now, now);
        if ("PRESCRIPTION".equals(orderType)) {
            createPrescription(tenantId, visit, orderId, item, itemName, line, amount);
        }
        return toView(requireOrder(tenantId, orderId));
    }

    public OrderPage list(String visitId, String patientId, String status, String from, String to,
                          String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        String resolvedStatus = resolveOrderStatus(status);
        StringBuilder where = new StringBuilder(" WHERE o.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (visitId != null && !visitId.isBlank()) {
            where.append(" AND o.visit_id = ?");
            args.add(visitId.trim());
        }
        if (patientId != null && !patientId.isBlank()) {
            where.append(" AND o.patient_id = ?");
            args.add(patientId.trim());
        }
        if (resolvedStatus != null) {
            where.append(" AND o.status = ?");
            args.add(resolvedStatus);
        }
        if (ClnSupport.trimToNull(from) != null) {
            where.append(" AND o.created_at >= ?");
            args.add(Timestamp.from(ClnSupport.instant(from, "from", Instant.now())));
        }
        if (ClnSupport.trimToNull(to) != null) {
            where.append(" AND o.created_at <= ?");
            args.add(Timestamp.from(ClnSupport.instant(to, "to", Instant.now())));
        }
        // 院区数据范围：医嘱本身不带院区，按所属就诊的院区过滤（与开医嘱时的 assertCampus 口径一致）。
        where.append(ClnSupport.campusScope("v.campus_id", args, "FL210431"));
        String fromWhere = " FROM cln_order o JOIN cln_visit v"
                + " ON v.id = o.visit_id AND v.tenant_id = o.tenant_id" + where;
        Integer total = jdbc.queryForObject("SELECT COUNT(*)" + fromWhere,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<OrderView> items = jdbc.query("SELECT o.*" + fromWhere
                        + " ORDER BY o.created_at DESC, o.id DESC LIMIT ? OFFSET ?",
                ClnRows::order, pageArgs.toArray()).stream().map(this::toView).toList();
        int totalValue = total == null ? 0 : total;
        return new OrderPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /** 就诊维度医嘱（就诊详情/病历页读取历史医嘱，按创建时间升序还原开立顺序）。 */
    public List<OrderView> listByVisit(String visitId, String status) {
        String tenantId = ClnSupport.requireTenant();
        String resolvedVisitId = ClnSupport.requireText(visitId, "就诊");
        VisitRow visit = visitService.requireVisit(tenantId, resolvedVisitId);
        ClnSupport.assertCampus(visit.campusId(), "FL210431");
        String resolvedStatus = resolveOrderStatus(status);
        StringBuilder sql = new StringBuilder("""
                SELECT o.* FROM cln_order o
                WHERE o.tenant_id = ? AND o.visit_id = ?
                """);
        List<Object> args = new ArrayList<>(List.of(tenantId, resolvedVisitId));
        if (resolvedStatus != null) {
            sql.append(" AND o.status = ?");
            args.add(resolvedStatus);
        }
        sql.append(" ORDER BY o.created_at, o.id");
        return jdbc.query(sql.toString(), ClnRows::order, args.toArray()).stream()
                .map(this::toView).toList();
    }

    /**
     * 提交相关数据，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    @Transactional
    public OrderView submit(String orderId) {
        String tenantId = ClnSupport.requireTenant();
        OrderRow order = requireOrder(tenantId, orderId);
        VisitRow visit = visitService.requireVisit(tenantId, order.visitId());
        ClnSupport.assertCampus(visit.campusId(), "FL210431");
        if (!"IN_PROGRESS".equals(visit.status())) {
            throw ClnErrors.visitNotInProgress();
        }
        if (!"DRAFT".equals(order.status())) {
            if ("SUBMITTED".equals(order.status()) || "EXECUTED".equals(order.status())) {
                return toView(order);
            }
            throw ClnErrors.orderNotCancellable("医嘱状态 " + order.status() + " 不允许提交");
        }
        jdbc.update("""
                UPDATE cln_order SET status = 'SUBMITTED', revision = revision + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, ClnSupport.now(), tenantId, orderId);
        chargeService.addDraftLines(order.visitId(), List.of(orderId), visit.campusId());
        publish(ClnTopics.ORDER_CREATED, Map.of(
                "orderId", orderId, "orderNo", order.orderNo(), "visitId", order.visitId(),
                "patientId", order.patientId(), "orderType", order.orderType(),
                "chargeItemId", order.chargeItemId(), "amount", order.amount().toPlainString(),
                "revision", order.revision() + 1, "effectiveAt", Instant.now().toString()));
        return toView(requireOrder(tenantId, orderId));
    }

    /**
     * 执行相关数据，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public OrderView execute(String orderId, OrderExecuteRequest request) {
        String tenantId = ClnSupport.requireTenant();
        OrderRow order = requireOrder(tenantId, orderId);
        VisitRow visit = visitService.requireVisit(tenantId, order.visitId());
        ClnSupport.assertCampus(visit.campusId(), "FL210431");
        if ("EXECUTED".equals(order.status())) {
            return toView(order);
        }
        if (!List.of("SUBMITTED", "EXECUTING").contains(order.status())) {
            throw ClnErrors.orderNotCancellable("医嘱状态 " + order.status() + " 不允许执行");
        }
        Timestamp executedAt = request != null && request.executedAt() != null
                ? Timestamp.from(ClnSupport.instant(request.executedAt(), "执行时间",
                Instant.now())) : ClnSupport.now();
        jdbc.update("""
                UPDATE cln_order SET status = 'EXECUTED', executed_at = ?, executed_by = ?,
                    revision = revision + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, executedAt, ClnSupport.operatorId(), ClnSupport.now(), tenantId, orderId);
        jdbc.update("""
                INSERT INTO cln_order_execution (id, tenant_id, order_id, executed_by, executed_at,
                    execution_note, result_ref, result_status, attachment, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, 'RECEIVED', NULL, ?)
                """, ClnSupport.id("oex"), tenantId, orderId, ClnSupport.operatorId(), executedAt,
                request == null ? null : ClnSupport.trimToNull(request.executionNote()),
                ClnSupport.now());
        publish(ClnTopics.ORDER_EXECUTED, Map.of(
                "orderId", orderId, "visitId", order.visitId(),
                "executedAt", executedAt.toInstant().toString(), "resultStatus", "RECEIVED",
                "revision", order.revision() + 1));
        return toView(requireOrder(tenantId, orderId));
    }

    /**
     * 停止相关数据，入参依次为订单标识、变更原因。
     *
     * @param orderId 订单标识
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public OrderView stop(String orderId, String reason) {
        String tenantId = ClnSupport.requireTenant();
        OrderRow order = requireOrder(tenantId, orderId);
        String resolved = ClnSupport.requireText(reason, "停嘱原因");
        if (!List.of("DRAFT", "SUBMITTED").contains(order.status())) {
            throw ClnErrors.orderNotCancellable("医嘱状态 " + order.status() + " 不允许停嘱");
        }
        jdbc.update("""
                UPDATE cln_order SET status = 'STOPPED', stop_reason = ?, revision = revision + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, resolved, ClnSupport.now(), tenantId, orderId);
        publish(ClnTopics.ORDER_STOPPED, Map.of("orderId", orderId, "reason", resolved,
                "revision", order.revision() + 1));
        return toView(requireOrder(tenantId, orderId));
    }

    /**
     * 取消相关数据，入参依次为订单标识、变更原因。
     *
     * @param orderId 订单标识
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public OrderView cancel(String orderId, String reason) {
        String tenantId = ClnSupport.requireTenant();
        OrderRow order = requireOrder(tenantId, orderId);
        String resolved = ClnSupport.requireText(reason, "作废原因");
        if ("EXECUTED".equals(order.status())) {
            throw ClnErrors.orderNotCancellable("已执行医嘱不可作废，请走退费/退药");
        }
        if (!List.of("DRAFT", "SUBMITTED").contains(order.status())) {
            throw ClnErrors.orderNotCancellable("医嘱状态 " + order.status() + " 不允许作废");
        }
        jdbc.update("""
                UPDATE cln_order SET status = 'CANCELLED', cancel_reason = ?, revision = revision + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, resolved, ClnSupport.now(), tenantId, orderId);
        jdbc.update("""
                UPDATE cln_prescription SET status = 'CANCELLED', revision = revision + 1,
                    updated_at = ? WHERE tenant_id = ? AND order_id = ?
                  AND status IN ('PENDING_SIGN','ISSUED')
                """, ClnSupport.now(), tenantId, orderId);
        return toView(requireOrder(tenantId, orderId));
    }

    // ---------------------------------------------------------------- 处方

    /**
     * 处理相关数据，入参依次为prescriptionId 入参。
     *
     * @param prescriptionId prescriptionId 入参
     *
     * @return 相关数据
     */
    public PrescriptionView prescription(String prescriptionId) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> row = requirePrescription(tenantId, prescriptionId);
        return prescriptionView(tenantId, row);
    }

    /**
     * 核验相关数据，入参依次为prescriptionId 入参。
     *
     * @param prescriptionId prescriptionId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public PrescriptionView verify(String prescriptionId) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> row = requirePrescription(tenantId, prescriptionId);
        String status = String.valueOf(row.get("status"));
        if ("VERIFIED".equals(status) || "DISPENSED".equals(status)) {
            return prescriptionView(tenantId, row);
        }
        if (!"ISSUED".equals(status)) {
            throw ClnErrors.prescriptionNotIssued();
        }
        jdbc.update("""
                UPDATE cln_prescription SET status = 'VERIFIED', verified_by = ?, verified_at = ?,
                    revision = revision + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, ClnSupport.operatorId(), ClnSupport.now(), ClnSupport.now(), tenantId,
                prescriptionId);
        return prescriptionView(tenantId, requirePrescription(tenantId, prescriptionId));
    }

    /**
     * 驳回相关数据，入参依次为prescriptionId 入参、变更原因。
     *
     * @param prescriptionId prescriptionId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public PrescriptionView reject(String prescriptionId, String reason) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> row = requirePrescription(tenantId, prescriptionId);
        String status = String.valueOf(row.get("status"));
        if ("REJECTED".equals(status)) {
            return prescriptionView(tenantId, row);
        }
        if (!List.of("ISSUED", "VERIFIED").contains(status)) {
            throw ClnErrors.prescriptionTransition("处方状态 " + status + " 不允许驳回");
        }
        String resolved = ClnSupport.requireText(reason, "驳回原因");
        jdbc.update("""
                UPDATE cln_prescription SET status = 'REJECTED', reject_reason = ?,
                    revision = revision + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, resolved, ClnSupport.now(), tenantId, prescriptionId);
        return prescriptionView(tenantId, requirePrescription(tenantId, prescriptionId));
    }

    /**
     * 处理相关数据，入参依次为prescriptionId 入参、请求体。
     *
     * @param prescriptionId prescriptionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DispenseResult dispense(String prescriptionId, DispenseRequest request) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> row = requirePrescription(tenantId, prescriptionId);
        String status = String.valueOf(row.get("status"));
        if ("DISPENSED".equals(status)) {
            return new DispenseResult(prescriptionId, status, null, List.of());
        }
        if (!"VERIFIED".equals(status)) {
            throw ClnErrors.prescriptionNotIssued();
        }
        if (request == null || ClnSupport.trimToNull(request.warehouseId()) == null) {
            throw ClnErrors.orderParamInvalid("发药仓库不能为空");
        }
        List<PrescriptionItemView> items = prescriptionItems(tenantId, prescriptionId);
        List<DispenseShortage> shortages = new ArrayList<>();
        for (DispenseItem requested : request.items() == null ? List.<DispenseItem>of()
                : request.items()) {
            PrescriptionItemView item = items.stream()
                    .filter(i -> i.itemId().equals(requested.itemId())).findFirst().orElse(null);
            BigDecimal available = item == null ? BigDecimal.ZERO : item.quantity();
            BigDecimal required = requested.quantity() == null ? BigDecimal.ZERO : requested.quantity();
            if (item == null || required.compareTo(available) > 0) {
                shortages.add(new DispenseShortage(requested.itemId(),
                        item == null ? null : item.drugName(), required, available));
            }
        }
        if (!shortages.isEmpty()) {
            throw ClnErrors.stockShortage("库存不足，缺药明细：" + shortages.stream()
                    .map(s -> s.drugName() + " 需 " + s.required() + " 可用 " + s.available())
                    .reduce((a, b) -> a + "；" + b).orElse(""));
        }
        String stockMovementId = "stm_" + prescriptionId.substring(Math.max(0,
                prescriptionId.length() - 12));
        jdbc.update("""
                UPDATE cln_prescription SET status = 'DISPENSED', dispensed_by = ?,
                    dispensed_at = ?, revision = revision + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, ClnSupport.operatorId(), ClnSupport.now(), ClnSupport.now(), tenantId,
                prescriptionId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("prescriptionId", prescriptionId);
        payload.put("dispensedAt", ClnSupport.now().toInstant().toString());
        payload.put("stockMovementId", stockMovementId);
        payload.put("warehouseId", request.warehouseId());
        payload.put("revision", ((Number) row.get("revision")).intValue() + 1);
        publish(ClnTopics.PRESCRIPTION_DISPENSED, payload);
        return new DispenseResult(prescriptionId, "DISPENSED", stockMovementId, List.of());
    }

    // ---------------------------------------------------------------- LIS / PACS 回调

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LisResultAck receiveLisResult(LisResultRequest request) {
        String tenantId = ClnSupport.requireTenant();
        if (request == null || ClnSupport.trimToNull(request.specimenNo()) == null
                || ClnSupport.trimToNull(request.resultNo()) == null
                || ClnSupport.trimToNull(request.patientId()) == null
                || request.items() == null || request.items().isEmpty()) {
            throw ClnErrors.connectorBadRequest("specimenNo/resultNo/patientId/items 不能为空");
        }
        patientService.require(tenantId, request.patientId());
        List<LisResultItem> normalizedItems = request.items().stream()
                .map(item -> new LisResultItem(ClnSupport.defaultIfBlank(item.code(), ""),
                        ClnSupport.defaultIfBlank(item.name(), ""),
                        ClnSupport.defaultIfBlank(item.value(), ""),
                        ClnSupport.defaultIfBlank(item.unit(), ""),
                        ClnSupport.defaultIfBlank(item.refRange(), ""),
                        ClnSupport.defaultIfBlank(item.abnormalFlag(), "N"))).toList();
        String itemsJson = toJson(normalizedItems.stream().map(item -> Map.of(
                "code", item.code(),
                "name", item.name(),
                "value", item.value(),
                "unit", item.unit(),
                "refRange", item.refRange(),
                "abnormalFlag", item.abnormalFlag())).toList());
        int abnormalCount = (int) normalizedItems.stream()
                .filter(item -> !"N".equals(item.abnormalFlag())).count();
        Timestamp reportedAt = Timestamp.from(ClnSupport.instant(request.reportedAt(),
                "报告时间", Instant.now()));
        List<String> existing = jdbc.queryForList("""
                SELECT id FROM cln_lis_result
                WHERE tenant_id = ? AND specimen_no = ? AND result_no = ?
                """, String.class, tenantId, request.specimenNo(), request.resultNo());
        if (!existing.isEmpty()) {
            return new LisResultAck(true, existing.get(0), null, true);
        }
        String resultId = ClnSupport.id("lrs");
        jdbc.update("""
                INSERT INTO cln_lis_result (id, tenant_id, order_id, visit_id, patient_id,
                    specimen_no, result_no, reported_at, critical_flag, abnormal_count, items_json,
                    created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, resultId, tenantId, ClnSupport.trimToNull(request.orderId()),
                ClnSupport.trimToNull(request.visitId()), request.patientId(),
                request.specimenNo(), request.resultNo(), reportedAt,
                Boolean.TRUE.equals(request.criticalFlag()), abnormalCount, itemsJson,
                ClnSupport.now());
        String orderStatus = null;
        if (request.orderId() != null) {
            OrderRow order = jdbc.query("SELECT id, tenant_id, order_no, visit_id, patient_id, doctor_id, "
                    + "order_type, priority, charge_item_id, item_name, spec, unit, quantity, dosage, dosage_unit, "
                    + "frequency, route, days, amount, status, clinical_note, executed_at, executed_by, stop_reason, "
                    + "cancel_reason, revision, created_at, updated_at FROM cln_order WHERE tenant_id = ? AND id = ?",
                    ClnRows::order, tenantId, request.orderId()).stream().findFirst().orElse(null);
            if (order == null) {
                throw ClnErrors.connectorReferenceNotFound();
            }
            if (List.of("SUBMITTED", "EXECUTING").contains(order.status())) {
                jdbc.update("""
                        UPDATE cln_order SET status = 'EXECUTED', executed_at = ?,
                            revision = revision + 1, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, reportedAt, ClnSupport.now(), tenantId, order.id());
                jdbc.update("""
                        INSERT INTO cln_order_execution (id, tenant_id, order_id, executed_by,
                            executed_at, execution_note, result_ref, result_status, attachment,
                            created_at)
                        VALUES (?, ?, ?, 'CONNECTOR', ?, NULL, ?, 'RECEIVED', NULL, ?)
                        """, ClnSupport.id("oex"), tenantId, order.id(), reportedAt,
                        request.resultNo(), ClnSupport.now());
            }
            orderStatus = "EXECUTED";
        }
        publish(ClnTopics.LIS_RESULT_READY, Map.of(
                "resultId", resultId, "orderId", ClnSupport.defaultIfBlank(request.orderId(), ""),
                "visitId", ClnSupport.defaultIfBlank(request.visitId(), ""),
                "patientId", request.patientId(), "resultNo", request.resultNo(),
                "criticalFlag", Boolean.TRUE.equals(request.criticalFlag()), "revision", 1));
        if (Boolean.TRUE.equals(request.criticalFlag())) {
            List<Map<String, Object>> criticalItems = request.items().stream()
                    .filter(item -> item.abnormalFlag() != null && !"N".equals(item.abnormalFlag()))
                    .map(item -> Map.<String, Object>of("code",
                            ClnSupport.defaultIfBlank(item.code(), ""), "name",
                            ClnSupport.defaultIfBlank(item.name(), ""), "value",
                            ClnSupport.defaultIfBlank(item.value(), ""))).toList();
            publish(ClnTopics.LIS_CRITICAL_RAISED, Map.of(
                    "resultId", resultId, "visitId", ClnSupport.defaultIfBlank(request.visitId(), ""),
                    "patientId", request.patientId(), "criticalItems", criticalItems,
                    "reportedAt", reportedAt.toInstant().toString(), "revision", 1));
        }
        return new LisResultAck(true, resultId, orderStatus, false);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LisResultAck receiveLisSpecimen(LisSpecimenRequest request) {
        String tenantId = ClnSupport.requireTenant();
        if (request == null || ClnSupport.trimToNull(request.specimenNo()) == null
                || ClnSupport.trimToNull(request.status()) == null) {
            throw ClnErrors.connectorBadRequest("specimenNo 与 status 不能为空");
        }
        String status = ClnSupport.enumValue(request.status(),
                Set.of("COLLECTED", "RECEIVED", "REJECTED"), "标本状态", null);
        int updated = 0;
        if (request.orderId() != null) {
            updated = jdbc.update("""
                    UPDATE cln_lis_request SET specimen_no = ?, status = ?, updated_at = ?
                    WHERE tenant_id = ? AND order_id = ?
                    """, request.specimenNo(), status, ClnSupport.now(), tenantId, request.orderId());
        }
        if (updated == 0) {
            jdbc.update("""
                    UPDATE cln_lis_request SET status = ?, updated_at = ?
                    WHERE tenant_id = ? AND specimen_no = ?
                    """, status, ClnSupport.now(), tenantId, request.specimenNo());
        }
        return new LisResultAck(true, null, status, false);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LisResultAck receivePacsStudy(PacsStudyRequest request) {
        String tenantId = ClnSupport.requireTenant();
        if (request == null || ClnSupport.trimToNull(request.studyInstanceUid()) == null
                || ClnSupport.trimToNull(request.visitId()) == null) {
            throw ClnErrors.connectorBadRequest("studyInstanceUid 与 visitId 不能为空");
        }
        timestamp();
        visitService.requireVisit(tenantId, request.visitId());
        List<String> existing = jdbc.queryForList("""
                SELECT id FROM cln_pacs_study WHERE tenant_id = ? AND study_instance_uid = ?
                """, String.class, tenantId, request.studyInstanceUid());
        if (!existing.isEmpty()) {
            return new LisResultAck(true, existing.get(0), "INDEXED", true);
        }
        String studyId = ClnSupport.id("pst");
        jdbc.update("""
                INSERT INTO cln_pacs_study (id, tenant_id, study_instance_uid, visit_id, order_id,
                    modality, study_at, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'INDEXED', ?)
                """, studyId, tenantId, request.studyInstanceUid(), request.visitId(),
                ClnSupport.trimToNull(request.orderId()), ClnSupport.trimToNull(request.modality()),
                Timestamp.from(ClnSupport.instant(request.studyAt(), "检查时间",
                        Instant.now())), ClnSupport.now());
        publish(ClnTopics.PACS_STUDY_INDEXED, Map.of(
                "studyId", studyId, "studyInstanceUid", request.studyInstanceUid(),
                "visitId", request.visitId(),
                "modality", ClnSupport.defaultIfBlank(request.modality(), ""), "revision", 1));
        return new LisResultAck(true, studyId, "INDEXED", false);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LisResultAck receivePacsReport(PacsReportRequest request) {
        String tenantId = ClnSupport.requireTenant();
        if (request == null || ClnSupport.trimToNull(request.studyInstanceUid()) == null
                || request.reportVersion() == null) {
            throw ClnErrors.connectorBadRequest("studyInstanceUid 与 reportVersion 不能为空");
        }
        List<Map<String, Object>> studies = jdbc.queryForList("""
                SELECT id, visit_id FROM cln_pacs_study
                WHERE tenant_id = ? AND study_instance_uid = ?
                """, tenantId, request.studyInstanceUid());
        String studyId;
        String visitId;
        if (studies.isEmpty()) {
            if (ClnSupport.trimToNull(request.visitId()) == null) {
                throw ClnErrors.connectorReferenceNotFound();
            }
            studyId = ClnSupport.id("pst");
            visitId = request.visitId();
            jdbc.update("""
                    INSERT INTO cln_pacs_study (id, tenant_id, study_instance_uid, visit_id, order_id,
                        modality, study_at, status, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, NULL, 'INDEXED', ?)
                    """, studyId, tenantId, request.studyInstanceUid(), visitId,
                    ClnSupport.trimToNull(request.orderId()),
                    ClnSupport.trimToNull(request.modality()), ClnSupport.now());
        } else {
            studyId = String.valueOf(studies.get(0).get("id"));
            visitId = String.valueOf(studies.get(0).get("visit_id"));
        }
        List<String> existing = jdbc.queryForList("""
                SELECT id FROM cln_pacs_report
                WHERE tenant_id = ? AND study_id = ? AND report_version = ?
                """, String.class, tenantId, studyId, request.reportVersion());
        if (!existing.isEmpty()) {
            return new LisResultAck(true, existing.get(0), "RELEASED", true);
        }
        String reportId = ClnSupport.id("prt");
        jdbc.update("""
                INSERT INTO cln_pacs_report (id, tenant_id, study_id, visit_id, report_version,
                    conclusion, report_url, released_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, reportId, tenantId, studyId, visitId, request.reportVersion(),
                ClnSupport.trimToNull(request.conclusion()), ClnSupport.trimToNull(request.reportUrl()),
                ClnSupport.ts(ClnSupport.instant(request.releasedAt(), "发布时间",
                        Instant.now())), ClnSupport.now());
        publish(ClnTopics.PACS_REPORT_RELEASED, Map.of(
                "reportId", reportId, "studyId", studyId, "visitId", visitId,
                "reportVersion", request.reportVersion(), "revision", request.reportVersion()));
        return new LisResultAck(true, reportId, "RELEASED", false);
    }

    // ---------------------------------------------------------------- LIS / PACS 结果读取

    /** 检验结果读取：按患者/就诊检索，异常值标记来自回调入库时的 items_json 与 abnormal_count。 */
    public LisResultPage lisResults(String patientId, String visitId, String abnormalOnly,
                                    String from, String to, String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        String resolvedPatient = ClnSupport.trimToNull(patientId);
        String resolvedVisit = ClnSupport.trimToNull(visitId);
        if (resolvedPatient == null && resolvedVisit == null) {
            throw ClnErrors.orderParamInvalid("patientId 与 visitId 至少提供一个");
        }
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE r.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (resolvedPatient != null) {
            where.append(" AND r.patient_id = ?");
            args.add(resolvedPatient);
        }
        if (resolvedVisit != null) {
            where.append(" AND r.visit_id = ?");
            args.add(resolvedVisit);
        }
        Timestamp fromAt = ClnSupport.ts(ClnSupport.instant(from, "from", null));
        if (fromAt != null) {
            where.append(" AND r.reported_at >= ?");
            args.add(fromAt);
        }
        Timestamp toAt = ClnSupport.ts(ClnSupport.instant(to, "to", null));
        if (toAt != null) {
            where.append(" AND r.reported_at <= ?");
            args.add(toAt);
        }
        if (Boolean.parseBoolean(ClnSupport.trimToNull(abnormalOnly))) {
            where.append(" AND r.abnormal_count > 0");
        }
        where.append(ClnSupport.campusScope("v.campus_id", args, "FL210431"));
        String fromWhere = " FROM cln_lis_result r LEFT JOIN cln_visit v"
                + " ON v.id = r.visit_id AND v.tenant_id = r.tenant_id" + where;
        Integer total = jdbc.queryForObject("SELECT COUNT(*)" + fromWhere, Integer.class,
                args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<LisResultView> items = jdbc.query("SELECT r.*" + fromWhere
                        + " ORDER BY r.reported_at DESC, r.id DESC LIMIT ? OFFSET ?",
                this::mapLisResult, pageArgs.toArray());
        int totalValue = total == null ? 0 : total;
        return new LisResultPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 处理相关数据，入参依次为resultId 入参。
     *
     * @param resultId resultId 入参
     *
     * @return 相关数据
     */
    public LisResultView lisResult(String resultId) {
        String tenantId = ClnSupport.requireTenant();
        LisResultView view = jdbc.query("SELECT id, tenant_id, order_id, visit_id, patient_id, specimen_no, "
                + "result_no, reported_at, critical_flag, items_json, created_at, "
                + "abnormal_count FROM cln_lis_result WHERE tenant_id = ? AND id = ?",
                this::mapLisResult, tenantId, resultId).stream().findFirst()
                .orElseThrow(ClnErrors::lisResultNotFound);
        assertResultCampus(view.visitId(), "FL210431");
        return view;
    }

    /** PACS 报告索引读取：不返回影像文件，仅返回报告元数据与检查索引字段。 */
    public PacsReportPage pacsReports(String patientId, String visitId, String from, String to,
                                      String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        String resolvedPatient = ClnSupport.trimToNull(patientId);
        String resolvedVisit = ClnSupport.trimToNull(visitId);
        if (resolvedPatient == null && resolvedVisit == null) {
            throw ClnErrors.orderParamInvalid("patientId 与 visitId 至少提供一个");
        }
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE p.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (resolvedPatient != null) {
            where.append(" AND v.patient_id = ?");
            args.add(resolvedPatient);
        }
        if (resolvedVisit != null) {
            where.append(" AND p.visit_id = ?");
            args.add(resolvedVisit);
        }
        Timestamp fromAt = ClnSupport.ts(ClnSupport.instant(from, "from", null));
        if (fromAt != null) {
            where.append(" AND COALESCE(p.released_at, p.created_at) >= ?");
            args.add(fromAt);
        }
        Timestamp toAt = ClnSupport.ts(ClnSupport.instant(to, "to", null));
        if (toAt != null) {
            where.append(" AND COALESCE(p.released_at, p.created_at) <= ?");
            args.add(toAt);
        }
        where.append(ClnSupport.campusScope("v.campus_id", args, "FL210431"));
        String fromWhere = " FROM cln_pacs_report p JOIN cln_pacs_study s"
                + " ON s.id = p.study_id AND s.tenant_id = p.tenant_id"
                + " LEFT JOIN cln_visit v ON v.id = p.visit_id AND v.tenant_id = p.tenant_id"
                + where;
        Integer total = jdbc.queryForObject("SELECT COUNT(*)" + fromWhere, Integer.class,
                args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<PacsReportView> items = jdbc.query("SELECT p.*, s.study_instance_uid, s.modality,"
                        + " s.study_at, s.order_id, v.patient_id" + fromWhere
                        + " ORDER BY COALESCE(p.released_at, p.created_at) DESC, p.id DESC"
                        + " LIMIT ? OFFSET ?", this::mapPacsReport, pageArgs.toArray());
        int totalValue = total == null ? 0 : total;
        return new PacsReportPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 处理相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    public PacsReportView pacsReport(String reportId) {
        String tenantId = ClnSupport.requireTenant();
        PacsReportView view = jdbc.query("""
                SELECT p.*, s.study_instance_uid, s.modality, s.study_at, s.order_id, v.patient_id
                FROM cln_pacs_report p
                JOIN cln_pacs_study s ON s.id = p.study_id AND s.tenant_id = p.tenant_id
                LEFT JOIN cln_visit v ON v.id = p.visit_id AND v.tenant_id = p.tenant_id
                WHERE p.tenant_id = ? AND p.id = ?
                """, this::mapPacsReport, tenantId, reportId).stream().findFirst()
                .orElseThrow(ClnErrors::pacsReportNotFound);
        assertResultCampus(view.visitId(), "FL210431");
        return view;
    }

    private void assertResultCampus(String visitId, String forbiddenCode) {
        if (visitId == null || visitId.isBlank()) {
            if (!ClnSupport.allCampus()) {
                throw new ApiException(forbiddenCode,
                        "无权访问该院区数据", HttpStatus.FORBIDDEN);
            }
            return;
        }
        VisitRow visit = visitService.requireVisit(ClnSupport.requireTenant(), visitId);
        ClnSupport.assertCampus(visit.campusId(), forbiddenCode);
    }

    private LisResultView mapLisResult(ResultSet rs, int index)
            throws SQLException {
        return new LisResultView(rs.getString("id"), rs.getString("specimen_no"),
                rs.getString("result_no"), rs.getString("order_id"), rs.getString("visit_id"),
                rs.getString("patient_id"), ClnSupport.iso(rs.getTimestamp("reported_at")),
                rs.getBoolean("critical_flag"), rs.getInt("abnormal_count"),
                lisItems(rs.getString("items_json")));
    }

    private List<LisResultItem> lisItems(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return JSON.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private PacsReportView mapPacsReport(ResultSet rs, int index)
            throws SQLException {
        return new PacsReportView(rs.getString("id"), rs.getString("study_id"),
                rs.getString("study_instance_uid"), rs.getString("visit_id"),
                rs.getString("patient_id"), rs.getString("order_id"), rs.getString("modality"),
                ClnSupport.iso(rs.getTimestamp("study_at")), rs.getInt("report_version"),
                rs.getString("conclusion"), rs.getString("report_url"),
                ClnSupport.iso(rs.getTimestamp("released_at")));
    }

    /** HIS 患者同步（BOUNDARY 模式）：以 HIS 患者号作为非主标识，本地建档或复用。 */
    @Transactional
    public ClnDtos.PatientView syncHisPatient(HisPatientRequest request) {
        String tenantId = ClnSupport.requireTenant();
        if (request == null || ClnSupport.trimToNull(request.hisPatientNo()) == null) {
            throw ClnErrors.connectorBadRequest("hisPatientNo 不能为空");
        }
        List<String> existing = jdbc.queryForList("""
                SELECT p.id FROM cln_patient_identifier i
                JOIN cln_patient p ON p.id = i.patient_id AND p.tenant_id = i.tenant_id
                WHERE i.tenant_id = ? AND i.id_type = 'OTHER' AND i.id_no_hash = ?
                """, String.class, tenantId, crypto.blindIndex("OTHER:" + request.hisPatientNo()));
        if (!existing.isEmpty()) {
            return patientService.view(tenantId, existing.get(0));
        }
        ClnDtos.PatientCreateRequest create = new ClnDtos.PatientCreateRequest(
                request.name(), request.gender(), request.birthDate(), "OTHER",
                request.hisPatientNo(), request.phone(), "SELF_PAY", null, null, null, null, null,
                true, null);
        return patientService.create(create);
    }

    // ---------------------------------------------------------------- 公共

    OrderRow requireOrder(String tenantId, String orderId) {
        return jdbc.query("SELECT id, tenant_id, order_no, visit_id, patient_id, doctor_id, order_type, priority, "
                + "charge_item_id, item_name, spec, unit, quantity, dosage, dosage_unit, frequency, route, days, "
                + "amount, status, clinical_note, executed_at, executed_by, stop_reason, cancel_reason, revision, "
                + "created_at, updated_at FROM cln_order WHERE tenant_id = ? AND id = ?",
                        ClnRows::order, tenantId, orderId).stream().findFirst()
                .orElseThrow(ClnErrors::orderNotFound);
    }

    OrderView toView(OrderRow order) {
        return new OrderView(order.id(), order.orderNo(), order.visitId(), order.orderType(),
                order.chargeItemId(), order.itemName(), order.spec(), order.unit(),
                order.quantity(), order.dosage(), order.dosageUnit(), order.frequency(),
                order.route(), order.days(), order.amount(), order.status(),
                order.clinicalNote(), ClnSupport.iso(order.executedAt()), order.revision());
    }

    // ---------------------------------------------------------------- 私有

    private void createPrescription(String tenantId, VisitRow visit, String orderId, ItemRow item,
                                    String itemName, OrderLineRequest line, BigDecimal amount) {
        String prescriptionId = ClnSupport.id("rx");
        String rxNo = sequence.next("prescription", "RX");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO cln_prescription (id, tenant_id, rx_no, visit_id, patient_id, doctor_id,
                    order_id, status, total_amount, revision, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING_SIGN', ?, 0, ?, ?)
                """, prescriptionId, tenantId, rxNo, visit.id(), visit.patientId(),
                visit.doctorId(), orderId, amount, now, now);
        jdbc.update("""
                INSERT INTO cln_prescription_item (id, tenant_id, prescription_id, order_id, drug_id,
                    drug_name, spec, dosage, frequency, route, days, quantity, unit, unit_price,
                    amount)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ClnSupport.id("rxi"), tenantId, prescriptionId, orderId, item.id(), itemName,
                ClnSupport.trimToNull(line.spec()), line.dosage(),
                ClnSupport.trimToNull(line.frequency()), ClnSupport.trimToNull(line.route()),
                line.days(), line.quantity(), ClnSupport.trimToNull(line.unit()) == null
                        ? item.unit() : line.unit(), item.price(), amount);
    }

    private Map<String, Object> requirePrescription(String tenantId, String prescriptionId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, tenant_id, rx_no, visit_id, patient_id, doctor_id, order_id, status, total_amount,
                       verified_by, verified_at, dispensed_by, dispensed_at, reject_reason, revision, created_at,
                       updated_at FROM cln_prescription WHERE tenant_id = ? AND id = ?
                """, tenantId, prescriptionId);
        if (rows.isEmpty()) {
            throw ClnErrors.orderNotFound();
        }
        return rows.get(0);
    }

    private PrescriptionView prescriptionView(String tenantId, Map<String, Object> row) {
        String prescriptionId = String.valueOf(row.get("id"));
        return new PrescriptionView(prescriptionId, String.valueOf(row.get("rx_no")),
                String.valueOf(row.get("visit_id")),
                row.get("order_id") == null ? null : String.valueOf(row.get("order_id")),
                String.valueOf(row.get("status")), (BigDecimal) row.get("total_amount"),
                row.get("reject_reason") == null ? null : String.valueOf(row.get("reject_reason")),
                row.get("verified_by") == null ? null : String.valueOf(row.get("verified_by")),
                ClnSupport.iso((Timestamp) row.get("dispensed_at")),
                ((Number) row.get("revision")).intValue(),
                prescriptionItems(tenantId, prescriptionId));
    }

    private List<PrescriptionItemView> prescriptionItems(String tenantId, String prescriptionId) {
        return jdbc.query("""
                SELECT id, tenant_id, prescription_id, order_id, drug_id, drug_name, spec, dosage, frequency, route,
                       days, quantity, unit, unit_price,
                       amount FROM cln_prescription_item WHERE tenant_id = ? AND prescription_id = ?
                ORDER BY id
                """, (rs, i) -> new PrescriptionItemView(rs.getString("drug_id"),
                rs.getString("order_id"), rs.getString("drug_name"), rs.getString("spec"),
                rs.getBigDecimal("dosage"), rs.getString("frequency"), rs.getString("route"),
                rs.getObject("days") == null ? null : rs.getInt("days"),
                rs.getBigDecimal("quantity"), rs.getString("unit"),
                rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount")),
                tenantId, prescriptionId);
    }

    /** 医嘱状态入参校验：非法枚举直接 400（FL210131），不再静默过滤成空页。 */
    private String resolveOrderStatus(String status) {
        String trimmed = ClnSupport.trimToNull(status);
        if (trimmed == null) {
            return null;
        }
        String normalized = trimmed.toUpperCase();
        if (!ClnSupport.ORDER_STATUSES.contains(normalized)) {
            throw ClnErrors.orderParamInvalid("医嘱状态不合法：" + status);
        }
        return normalized;
    }

    private String toJson(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    private void publish(String topic, Map<String, Object> payload) {
        eventPublisher.publish(topic, topic, payload);
    }

    private void timestamp() {
        // 校验块占位：保持事务方法结构清晰
    }

    private static final class RejectedOrderException extends RuntimeException {
        private final String code;

        private RejectedOrderException(String code, String message) {
            super(message);
            this.code = code;
        }
    }
}
