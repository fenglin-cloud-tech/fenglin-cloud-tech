package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBooking;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBookingCancel;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBookingChange;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBookingCreate;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBookingPage;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelExpensePending;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelExpensePendingPage;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelRequest;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelRequestCreate;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelRequestPage;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelRequestUpdate;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStandard;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStandardList;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStandardLookup;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStandardRequest;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStatement;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStatementGenerate;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStatementLine;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStatementPage;
import com.fenglin.cloud.fin.dto.TravelQuote;
import com.fenglin.cloud.fin.dto.TravelQuoteRequest;
import com.fenglin.cloud.fin.event.FinTopics;

/**
 * 商旅与差旅：差旅标准（职级/城市/淡旺季）、出差申请与审批、机票/酒店/用车协议价预订、
 * 改签取消、月度对账与回写待报销单。
 *
 * <p>审批通过发布 {@code fl.fin.travel.approved.v1}；月度对账确认后生成
 * {@code fin_travel_expense_pending} 待报销单供费用域拉取，不直接写费用域（EXP）表。</p>
 */
@Service
public class FinTravelService {

    private static final Set<String> REQUEST_STATUSES =
            Set.of("DRAFT", "SUBMITTED", "APPROVED", "REJECTED", "CANCELLED");
    private static final Set<String> BOOKING_TYPES = Set.of("FLIGHT", "HOTEL", "CAR");
    private static final Set<String> CITY_TIERS = Set.of("T1", "T2", "T3");
    private static final Set<String> SEASONS = Set.of("PEAK", "NORMAL", "OFF");
    private static final Set<String> BOOKING_STATUSES =
            Set.of("BOOKED", "CHANGED", "CONFIRMED", "CANCELLED");

    private static final String REQUEST_COLUMNS = """
            id, tenant_id, request_no, applicant_id, applicant_name, department, cost_center,
            destination_city, city_tier, start_date, end_date, days, purpose, grade, status,
            estimated_amount, currency, reject_reason, submitted_at, approved_by,
            approved_by_name, approved_at, cancelled_at, created_at, updated_at
            """;
    private static final String BOOKING_COLUMNS = """
            id, tenant_id, booking_no, request_id, request_no, booking_type, supplier_code,
            supplier_name, agreement_price, unit_price, quantity, amount, currency, status,
            external_ref, booked_at, changed_at, cancelled_at, cancel_reason, change_count,
            created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final TravelSupplierAdapter supplierAdapter;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public FinTravelService(JdbcTemplate jdbc, TravelSupplierAdapter supplierAdapter,
                            DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.supplierAdapter = supplierAdapter;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    record RequestRow(String id, String tenantId, String requestNo, String applicantId,
                      String applicantName, String department, String costCenter,
                      String destinationCity, String cityTier, LocalDate startDate,
                      LocalDate endDate, int days, String purpose, String grade, String status,
                      BigDecimal estimatedAmount, String currency, String rejectReason,
                      Timestamp submittedAt, String approvedBy, String approvedByName,
                      Timestamp approvedAt, Timestamp cancelledAt, Timestamp createdAt,
                      Timestamp updatedAt) {
    }

    record BookingRow(String id, String tenantId, String bookingNo, String requestId,
                      String requestNo, String bookingType, String supplierCode,
                      String supplierName, boolean agreementPrice, BigDecimal unitPrice,
                      BigDecimal quantity, BigDecimal amount, String currency, String status,
                      String externalRef, Timestamp bookedAt, Timestamp changedAt,
                      Timestamp cancelledAt, String cancelReason, int changeCount,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    // ---------------------------------------------------------------- 差旅标准

    /**
     * 处理相关数据，入参依次为grade 入参、cityTier 入参、season 入参。
     *
     * @param grade grade 入参
     *
     * @param cityTier cityTier 入参
     *
     * @param season season 入参
     *
     * @return 相关数据
     */
    public TravelStandardList standards(String grade, String cityTier, String season) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (grade != null && !grade.isBlank()) {
            where.append(" AND grade = ?");
            args.add(grade.trim().toUpperCase());
        }
        if (cityTier != null && !cityTier.isBlank()) {
            where.append(" AND city_tier = ?");
            args.add(cityTier.trim().toUpperCase());
        }
        if (season != null && !season.isBlank()) {
            where.append(" AND season = ?");
            args.add(season.trim().toUpperCase());
        }
        List<TravelStandard> items = jdbc.query("""
                        SELECT id, tenant_id, grade, city_tier, season, hotel_limit, meal_allowance,
                               transport_class, local_transport_limit, effective_from, status,
                               created_at, updated_at
                        FROM fin_travel_standard""" + where
                        + " ORDER BY grade, city_tier, season",
                FinTravelService::mapStandard, args.toArray()).stream()
                .map(this::toStandard).toList();
        return new TravelStandardList(items, items.size(), List.of("P5", "P6", "P7", "M3"),
                List.of("T1", "T2", "T3"), List.of("PEAK", "NORMAL", "OFF"));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TravelStandard createStandard(TravelStandardRequest request) {
        String tenantId = FinSupport.requireTenant();
        TravelStandardRequest normalized = request == null ? null : request;
        if (normalized == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String grade = requireText(normalized.grade(), "职级").toUpperCase();
        String cityTier = normalizeCityTier(normalized.cityTier());
        String season = normalizeSeason(normalized.season());
        BigDecimal hotelLimit = nonNegative(normalized.hotelLimit(), "住宿标准");
        BigDecimal mealAllowance = nonNegative(normalized.mealAllowance(), "餐补标准");
        BigDecimal localTransport = nonNegative(normalized.localTransportLimit(), "市内交通标准");
        String transportClass = normalized.transportClass() == null
                || normalized.transportClass().isBlank() ? "ECONOMY"
                : normalized.transportClass().trim().toUpperCase();
        String id = FinSupport.id("ts");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO fin_travel_standard (id, tenant_id, grade, city_tier, season,
                        hotel_limit, meal_allowance, transport_class, local_transport_limit,
                        effective_from, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, grade, cityTier, season, hotelLimit, mealAllowance,
                    transportClass, localTransport,
                    sqlDate(dateOrNull(normalized.effectiveFrom(), "生效日期")),
                    normalized.status() == null || normalized.status().isBlank() ? "ACTIVE"
                            : normalized.status().trim().toUpperCase(), now, now);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("差旅标准已存在：" + grade + "/" + cityTier + "/" + season);
        }
        audit(tenantId, "FIN_TRAVEL_STANDARD_CREATE", id,
                "新增差旅标准 " + grade + "/" + cityTier + "/" + season);
        return requireStandard(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为standardId 入参、请求体。
     *
     * @param standardId standardId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TravelStandard updateStandard(String standardId, TravelStandardRequest request) {
        String tenantId = FinSupport.requireTenant();
        requireStandard(tenantId, standardId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        jdbc.update("""
                UPDATE fin_travel_standard SET hotel_limit = ?, meal_allowance = ?,
                    transport_class = ?, local_transport_limit = ?, effective_from = ?,
                    status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                nonNegative(request.hotelLimit(), "住宿标准"),
                nonNegative(request.mealAllowance(), "餐补标准"),
                request.transportClass() == null || request.transportClass().isBlank() ? "ECONOMY"
                        : request.transportClass().trim().toUpperCase(),
                nonNegative(request.localTransportLimit(), "市内交通标准"),
                sqlDate(dateOrNull(request.effectiveFrom(), "生效日期")),
                request.status() == null || request.status().isBlank() ? "ACTIVE"
                        : request.status().trim().toUpperCase(),
                Timestamp.from(Instant.now()), tenantId, standardId);
        audit(tenantId, "FIN_TRAVEL_STANDARD_UPDATE", standardId, "修改差旅标准");
        return requireStandard(tenantId, standardId);
    }

    /**
     * 差旅标准查询：按职级/城市档位/淡旺季取标准，并按天数测算住宿、餐补与市内交通限额。
     */
    public TravelStandardLookup lookupStandard(String grade, String cityTier, String season,
                                               String days, String travelDate) {
        String tenantId = FinSupport.requireTenant();
        String normalizedGrade = requireText(grade, "职级").toUpperCase();
        String normalizedTier = normalizeCityTier(cityTier);
        String normalizedSeason = season == null || season.isBlank()
                ? seasonOf(dateOrNull(travelDate, "出差日期")) : normalizeSeason(season);
        int dayCount = FinSupport.intValue(days, 1, "days");
        if (dayCount < 1) {
            throw ApiException.badRequest("出差天数必须大于等于 1");
        }
        TravelStandard standard = jdbc.query("""
                        SELECT id, tenant_id, grade, city_tier, season, hotel_limit, meal_allowance,
                               transport_class, local_transport_limit, effective_from, status,
                               created_at, updated_at
                        FROM fin_travel_standard
                        WHERE tenant_id = ? AND grade = ? AND city_tier = ? AND season = ?
                          AND status = 'ACTIVE'
                        """, FinTravelService::mapStandard, tenantId, normalizedGrade,
                        normalizedTier, normalizedSeason).stream().findFirst()
                .map(this::toStandard).orElse(null);
        if (standard == null) {
            return new TravelStandardLookup(null, dayCount, FinSupport.ZERO, FinSupport.ZERO,
                    FinSupport.ZERO, FinSupport.ZERO,
                    "未配置该职级/城市/淡旺季差旅标准，请先维护差旅标准");
        }
        int nights = Math.max(dayCount - 1, 1);
        BigDecimal hotel = FinSupport.money(standard.hotelLimit()
                .multiply(BigDecimal.valueOf(nights)));
        BigDecimal meal = FinSupport.money(standard.mealAllowance()
                .multiply(BigDecimal.valueOf(dayCount)));
        BigDecimal local = FinSupport.money(standard.localTransportLimit()
                .multiply(BigDecimal.valueOf(dayCount)));
        BigDecimal total = FinSupport.sum(FinSupport.sum(hotel, meal), local);
        return new TravelStandardLookup(standard, dayCount, hotel, meal, local, total,
                "按 " + normalizedGrade + "/" + normalizedTier + "/" + normalizedSeason
                        + " 标准测算，住宿 " + nights + " 晚");
    }

    // ---------------------------------------------------------------- 出差申请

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
    public TravelRequestPage requests(String status, String keyword, String page, String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(normalizeRequestStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(request_no) LIKE ? OR LOWER(destination_city) LIKE ?"
                    + " OR LOWER(applicant_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_travel_request" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<TravelRequest> items = jdbc.query("SELECT " + REQUEST_COLUMNS
                        + " FROM fin_travel_request" + where
                        + " ORDER BY start_date DESC, request_no DESC LIMIT ? OFFSET ?",
                FinTravelService::mapRequest, pageArgs.toArray()).stream()
                .map(row -> toRequest(row, false)).toList();
        return new TravelRequestPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    public TravelRequest request(String requestId) {
        String tenantId = FinSupport.requireTenant();
        return toRequest(requireRequest(tenantId, requestId), true);
    }

    /**
     * 创建请求体，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @Transactional
    public TravelRequest createRequest(TravelRequestCreate request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String destination = requireText(request.destinationCity(), "出差城市");
        String cityTier = normalizeCityTier(request.cityTier());
        String grade = requireText(request.grade(), "职级").toUpperCase();
        LocalDate start = requireDate(request.startDate(), "开始日期");
        LocalDate end = requireDate(request.endDate(), "结束日期");
        if (end.isBefore(start)) {
            throw ApiException.badRequest("结束日期不能早于开始日期");
        }
        int days = (int) ChronoUnit.DAYS.between(start, end) + 1;
        if (days > 120) {
            throw ApiException.badRequest("单次出差天数不能超过 120 天");
        }
        String currency = currency(request.currency());
        BigDecimal estimated = request.estimatedAmount() == null
                ? estimate(tenantId, grade, cityTier, seasonOf(start), days)
                : FinSupport.money(request.estimatedAmount());
        if (estimated.signum() < 0) {
            throw ApiException.badRequest("预估金额不能为负数");
        }
        String requestNo = nextRequestNo(tenantId, start);
        String id = FinSupport.id("tr");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_travel_request (id, tenant_id, request_no, applicant_id,
                    applicant_name, department, cost_center, destination_city, city_tier,
                    start_date, end_date, days, purpose, grade, status, estimated_amount, currency,
                    reject_reason, submitted_at, approved_by, approved_by_name, approved_at,
                    cancelled_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, NULL, NULL,
                        NULL, NULL, NULL, NULL, ?, ?)
                """, id, tenantId, requestNo,
                blankToDefault(request.applicantId(), FinSupport.operatorId()),
                blankToDefault(request.applicantName(), FinSupport.operatorName()),
                dimensionOrNull(tenantId, "DEPARTMENT", request.department(), "部门"),
                dimensionOrNull(tenantId, "COST_CENTER", request.costCenter(), "成本中心"),
                destination, cityTier, Timestamp.valueOf(start.atStartOfDay()),
                Timestamp.valueOf(end.atStartOfDay()), days,
                FinSupport.clip(text(request.purpose()), 500), grade, estimated, currency, now,
                now);
        audit(tenantId, "FIN_TRAVEL_REQUEST_CREATE", id, "新建出差申请 " + requestNo + "，"
                + destination + "，" + days + " 天");
        return request(id);
    }

    /**
     * 更新请求体，入参依次为请求体、请求体。
     *
     * @param requestId 请求体
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @Transactional
    public TravelRequest updateRequest(String requestId, TravelRequestUpdate request) {
        String tenantId = FinSupport.requireTenant();
        RequestRow row = requireRequest(tenantId, requestId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿出差申请可以修改，当前状态：" + row.status());
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String destination = request.destinationCity() == null || request.destinationCity().isBlank()
                ? row.destinationCity() : request.destinationCity().trim();
        String cityTier = request.cityTier() == null || request.cityTier().isBlank()
                ? row.cityTier() : normalizeCityTier(request.cityTier());
        String grade = request.grade() == null || request.grade().isBlank() ? row.grade()
                : request.grade().trim().toUpperCase();
        LocalDate start = request.startDate() == null || request.startDate().isBlank()
                ? row.startDate() : requireDate(request.startDate(), "开始日期");
        LocalDate end = request.endDate() == null || request.endDate().isBlank()
                ? row.endDate() : requireDate(request.endDate(), "结束日期");
        if (end.isBefore(start)) {
            throw ApiException.badRequest("结束日期不能早于开始日期");
        }
        int days = (int) ChronoUnit.DAYS.between(start, end) + 1;
        String currency = request.currency() == null || request.currency().isBlank()
                ? row.currency() : currency(request.currency());
        BigDecimal estimated = request.estimatedAmount() == null
                ? estimate(tenantId, grade, cityTier, seasonOf(start), days)
                : FinSupport.money(request.estimatedAmount());
        jdbc.update("""
                UPDATE fin_travel_request SET department = ?, cost_center = ?,
                    destination_city = ?, city_tier = ?, start_date = ?, end_date = ?, days = ?,
                    purpose = ?, grade = ?, estimated_amount = ?, currency = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """,
                request.department() == null ? row.department()
                        : dimensionOrNull(tenantId, "DEPARTMENT", request.department(), "部门"),
                request.costCenter() == null ? row.costCenter()
                        : dimensionOrNull(tenantId, "COST_CENTER", request.costCenter(), "成本中心"),
                destination, cityTier, Timestamp.valueOf(start.atStartOfDay()),
                Timestamp.valueOf(end.atStartOfDay()), days,
                request.purpose() == null ? row.purpose()
                        : FinSupport.clip(text(request.purpose()), 500),
                grade, estimated, currency, Timestamp.from(Instant.now()), tenantId, requestId);
        audit(tenantId, "FIN_TRAVEL_REQUEST_UPDATE", requestId, "修改出差申请 " + row.requestNo());
        return request(requestId);
    }

    /**
     * 提交相关数据，入参依次为请求体、action 入参。
     *
     * @param requestId 请求体
     *
     * @param action action 入参
     *
     * @return 相关数据
     */
    @Transactional
    public TravelRequest submit(String requestId, ActionRequest action) {
        String tenantId = FinSupport.requireTenant();
        RequestRow row = requireRequest(tenantId, requestId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿出差申请可以提交，当前状态：" + row.status());
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_travel_request SET status = 'SUBMITTED', submitted_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, now, tenantId, requestId);
        if (updated == 0) {
            throw ApiException.conflict("出差申请状态已变化，请刷新后重试");
        }
        audit(tenantId, "FIN_TRAVEL_REQUEST_SUBMIT", requestId, "提交出差申请 " + row.requestNo()
                + (action == null || action.comment() == null ? "" : "，说明：" + action.comment()));
        return request(requestId);
    }

    /**
     * 审批通过：SUBMITTED → APPROVED，发布 {@code fl.fin.travel.approved.v1}；
     * 重复审批返回 409，不会重复投递事件。
     */
    @Transactional
    public TravelRequest approve(String requestId, ActionRequest action) {
        String tenantId = FinSupport.requireTenant();
        RequestRow row = requireRequest(tenantId, requestId);
        if (!"SUBMITTED".equals(row.status())) {
            throw ApiException.conflict("只有已提交出差申请可以审批，当前状态：" + row.status());
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_travel_request SET status = 'APPROVED', approved_by = ?,
                    approved_by_name = ?, approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, FinSupport.operatorId(), FinSupport.operatorName(), now, now, tenantId,
                requestId);
        if (updated == 0) {
            throw ApiException.conflict("出差申请状态已变化，请刷新后重试");
        }
        RequestRow approved = requireRequest(tenantId, requestId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestId", approved.id());
        payload.put("requestNo", approved.requestNo());
        payload.put("tenantId", tenantId);
        payload.put("applicantId", approved.applicantId());
        payload.put("applicantName", approved.applicantName());
        payload.put("department", approved.department());
        payload.put("destinationCity", approved.destinationCity());
        payload.put("cityTier", approved.cityTier());
        payload.put("startDate", approved.startDate().toString());
        payload.put("endDate", approved.endDate().toString());
        payload.put("days", approved.days());
        payload.put("grade", approved.grade());
        payload.put("estimatedAmount", approved.estimatedAmount());
        payload.put("currency", approved.currency());
        payload.put("approvedBy", approved.approvedBy());
        payload.put("approvedAt", FinSupport.iso(approved.approvedAt()));
        eventPublisher.publish(FinTopics.TRAVEL_APPROVED, FinTopics.TRAVEL_APPROVED, payload);
        audit(tenantId, "FIN_TRAVEL_REQUEST_APPROVE", requestId, "审批通过出差申请 "
                + approved.requestNo() + "，" + approved.destinationCity());
        return request(requestId);
    }

    /**
     * 驳回相关数据，入参依次为请求体、action 入参。
     *
     * @param requestId 请求体
     *
     * @param action action 入参
     *
     * @return 相关数据
     */
    @Transactional
    public TravelRequest reject(String requestId, ActionRequest action) {
        String tenantId = FinSupport.requireTenant();
        RequestRow row = requireRequest(tenantId, requestId);
        if (!"SUBMITTED".equals(row.status())) {
            throw ApiException.conflict("只有已提交出差申请可以驳回，当前状态：" + row.status());
        }
        String reason = action == null ? null : FinSupport.clip(text(action.comment()), 500);
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_travel_request SET status = 'REJECTED', reject_reason = ?,
                    approved_by = ?, approved_by_name = ?, approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, reason, FinSupport.operatorId(), FinSupport.operatorName(), now, now,
                tenantId, requestId);
        if (updated == 0) {
            throw ApiException.conflict("出差申请状态已变化，请刷新后重试");
        }
        audit(tenantId, "FIN_TRAVEL_REQUEST_REJECT", requestId, "驳回到差旅申请 "
                + row.requestNo() + (reason == null ? "" : "，原因：" + reason));
        return request(requestId);
    }

    /**
     * 取消请求体，入参依次为请求体、action 入参。
     *
     * @param requestId 请求体
     *
     * @param action action 入参
     *
     * @return 请求体
     */
    @Transactional
    public TravelRequest cancelRequest(String requestId, ActionRequest action) {
        String tenantId = FinSupport.requireTenant();
        RequestRow row = requireRequest(tenantId, requestId);
        if ("CANCELLED".equals(row.status())) {
            return request(requestId);
        }
        if ("REJECTED".equals(row.status())) {
            throw ApiException.conflict("已驳回的出差申请不能取消");
        }
        Integer active = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_travel_booking
                WHERE tenant_id = ? AND request_id = ? AND status IN ('BOOKED', 'CHANGED',
                    'CONFIRMED')
                """, Integer.class, tenantId, requestId);
        if (active != null && active > 0) {
            throw ApiException.conflict("出差申请存在未取消的预订，请先取消预订");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE fin_travel_request SET status = 'CANCELLED', cancelled_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, requestId);
        audit(tenantId, "FIN_TRAVEL_REQUEST_CANCEL", requestId, "取消出差申请 " + row.requestNo()
                + (action == null || action.comment() == null ? "" : "，原因：" + action.comment()));
        return request(requestId);
    }

    // ---------------------------------------------------------------- 预订

    public TravelBookingPage bookings(String requestId, String periodNo, String status,
                                      String bookingType, String page, String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (requestId != null && !requestId.isBlank()) {
            where.append(" AND request_id = ?");
            args.add(requestId.trim());
        }
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND booked_at >= ? AND booked_at < ?");
            YearMonth month = parsePeriod(periodNo);
            args.add(Timestamp.valueOf(month.atDay(1).atStartOfDay()));
            args.add(Timestamp.valueOf(month.plusMonths(1).atDay(1).atStartOfDay()));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(normalizeBookingStatus(status));
        }
        if (bookingType != null && !bookingType.isBlank()) {
            where.append(" AND booking_type = ?");
            args.add(normalizeBookingType(bookingType));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_travel_booking" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<TravelBooking> items = jdbc.query("SELECT " + BOOKING_COLUMNS
                        + " FROM fin_travel_booking" + where
                        + " ORDER BY booked_at DESC, booking_no DESC LIMIT ? OFFSET ?",
                FinTravelService::mapBooking, pageArgs.toArray()).stream()
                .map(this::toBooking).toList();
        return new TravelBookingPage(items, total == null ? 0 : total, currentPage, pageSize,
                bookingStatusCounts(tenantId));
    }

    /**
     * 新建预订：仅已批准出差申请可预订；优先取租户协议价库（fin_travel_agreement），
     * 未配置时回落到供应商适配器的 mock 协议价。
     */
    @Transactional
    public TravelBooking createBooking(TravelBookingCreate request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        RequestRow travel = requireRequest(tenantId, requireText(request.requestId(), "出差申请"));
        if (!"APPROVED".equals(travel.status())) {
            throw ApiException.conflict("只有已批准的出差申请可以预订，当前状态：" + travel.status());
        }
        String bookingType = normalizeBookingType(request.bookingType());
        String city = request.city() == null || request.city().isBlank()
                ? travel.destinationCity() : request.city().trim();
        String grade = request.grade() == null || request.grade().isBlank() ? travel.grade()
                : request.grade().trim().toUpperCase();
        BigDecimal quantity = request.quantity() == null ? BigDecimal.ONE
                : request.quantity();
        if (quantity.signum() <= 0) {
            throw ApiException.badRequest("预订数量必须大于 0");
        }
        String supplierCode = text(request.supplierCode());
        TravelQuote quote = quote(tenantId, bookingType, supplierCode, city, grade);
        BigDecimal amount = FinSupport.money(quote.unitPrice().multiply(quantity));
        String bookingNo = nextBookingNo(tenantId, travel.startDate());
        String externalRef = supplierAdapter.submit(bookingNo, quote, quantity, city);
        String id = FinSupport.id("tb");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_travel_booking (id, tenant_id, booking_no, request_id, request_no,
                    booking_type, supplier_code, supplier_name, agreement_price, unit_price,
                    quantity, amount, currency, status, external_ref, booked_at, changed_at,
                    cancelled_at, cancel_reason, change_count, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'BOOKED', ?, ?, NULL, NULL, NULL,
                        0, ?, ?)
                """, id, tenantId, bookingNo, travel.id(), travel.requestNo(), bookingType,
                quote.supplierCode(), quote.supplierName(), quote.agreementPrice(),
                quote.unitPrice(), quantity, amount, quote.currency(), externalRef, now, now,
                now);
        audit(tenantId, "FIN_TRAVEL_BOOKING_CREATE", id, "预订 " + bookingNo + "（"
                + bookingType + "），供应商 " + quote.supplierName() + "，金额 " + amount);
        return toBooking(requireBooking(tenantId, id));
    }

    /**
     * 改签：重新按协议价报价并更新数量与金额，累加改签次数。
     */
    @Transactional
    public TravelBooking changeBooking(String bookingId, TravelBookingChange request) {
        String tenantId = FinSupport.requireTenant();
        BookingRow row = requireBooking(tenantId, bookingId);
        if (!"BOOKED".equals(row.status()) && !"CHANGED".equals(row.status())) {
            throw ApiException.conflict("只有已预订或已改签的预订可以改签，当前状态：" + row.status());
        }
        if (request == null || request.quantity() == null) {
            throw ApiException.badRequest("改签必须提供新的数量");
        }
        if (request.quantity().signum() <= 0) {
            throw ApiException.badRequest("改签数量必须大于 0");
        }
        TravelQuote quote = quote(tenantId, row.bookingType(), row.supplierCode(),
                cityOf(row), gradeOf(tenantId, row.requestId()));
        BigDecimal amount = FinSupport.money(quote.unitPrice().multiply(request.quantity()));
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE fin_travel_booking SET unit_price = ?, quantity = ?, amount = ?,
                    status = 'CHANGED', changed_at = ?, change_count = change_count + 1,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, quote.unitPrice(), request.quantity(), amount, now, now, tenantId, bookingId);
        audit(tenantId, "FIN_TRAVEL_BOOKING_CHANGE", bookingId, "改签 " + row.bookingNo()
                + "，新数量 " + request.quantity() + "，金额 " + amount
                + (request.reason() == null ? "" : "，原因：" + request.reason()));
        return toBooking(requireBooking(tenantId, bookingId));
    }

    /**
     * 取消相关数据，入参依次为bookingId 入参、请求体。
     *
     * @param bookingId bookingId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TravelBooking cancelBooking(String bookingId, TravelBookingCancel request) {
        String tenantId = FinSupport.requireTenant();
        BookingRow row = requireBooking(tenantId, bookingId);
        if ("CANCELLED".equals(row.status())) {
            return toBooking(row);
        }
        if ("CONFIRMED".equals(row.status())) {
            throw ApiException.conflict("已对账确认的预订不能取消");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE fin_travel_booking SET status = 'CANCELLED', cancelled_at = ?,
                    cancel_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, request == null ? null : FinSupport.clip(text(request.reason()), 500),
                now, tenantId, bookingId);
        audit(tenantId, "FIN_TRAVEL_BOOKING_CANCEL", bookingId, "取消预订 " + row.bookingNo()
                + (request == null || request.reason() == null ? "" : "，原因：" + request.reason()));
        return toBooking(requireBooking(tenantId, bookingId));
    }

    // ---------------------------------------------------------------- 月度对账与回写

    /**
     * 生成月度对账单：按预订月份汇总，供应商维度拆分；已确认的对账单不可重生成。
     */
    @Transactional
    public TravelStatement generateStatement(TravelStatementGenerate request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null || request.periodNo() == null || request.periodNo().isBlank()) {
            throw ApiException.badRequest("对账期间不能为空");
        }
        YearMonth month = parsePeriod(request.periodNo());
        String periodNo = month.toString();
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, status FROM fin_travel_statement WHERE tenant_id = ? AND period_no = ?
                """, tenantId, periodNo);
        if (!existing.isEmpty() && !"DRAFT".equals(existing.get(0).get("status"))) {
            throw ApiException.conflict(periodNo + " 对账单已确认，不能重新生成");
        }
        String statementId = existing.isEmpty() ? FinSupport.id("trs")
                : String.valueOf(existing.get(0).get("id"));
        Timestamp start = Timestamp.valueOf(month.atDay(1).atStartOfDay());
        Timestamp end = Timestamp.valueOf(month.plusMonths(1).atDay(1).atStartOfDay());
        List<Map<String, Object>> groups = jdbc.queryForList("""
                SELECT supplier_code, supplier_name, COUNT(*) AS booking_count, SUM(amount) AS amount
                FROM fin_travel_booking
                WHERE tenant_id = ? AND booked_at >= ? AND booked_at < ?
                  AND status IN ('BOOKED', 'CHANGED')
                GROUP BY supplier_code, supplier_name ORDER BY supplier_code
                """, tenantId, start, end);
        int bookingCount = 0;
        BigDecimal total = FinSupport.ZERO;
        for (Map<String, Object> group : groups) {
            bookingCount += ((Number) group.get("booking_count")).intValue();
            total = FinSupport.sum(total, FinSupport.money((BigDecimal) group.get("amount")));
        }
        Timestamp now = Timestamp.from(Instant.now());
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO fin_travel_statement (id, tenant_id, statement_no, period_no,
                        status, booking_count, total_amount, reconciled_amount, currency,
                        generated_at, confirmed_at, confirmed_by, confirmed_by_name, remark,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'DRAFT', ?, ?, 0.0000, ?, ?, NULL, NULL, NULL, ?, ?, ?)
                    """, statementId, tenantId, "TRS-" + periodNo.replace("-", ""), periodNo,
                    bookingCount, total, FinSupport.DEFAULT_CURRENCY, now,
                    request.remark() == null ? null : FinSupport.clip(request.remark(), 500),
                    now, now);
        } else {
            jdbc.update("""
                    UPDATE fin_travel_statement SET booking_count = ?, total_amount = ?,
                        reconciled_amount = 0.0000, generated_at = ?, remark = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, bookingCount, total, now,
                    request.remark() == null ? null : FinSupport.clip(request.remark(), 500), now,
                    tenantId, statementId);
            jdbc.update("DELETE FROM fin_travel_statement_line WHERE tenant_id = ?"
                    + " AND statement_id = ?", tenantId, statementId);
        }
        int lineNo = 1;
        for (Map<String, Object> group : groups) {
            BigDecimal amount = FinSupport.money((BigDecimal) group.get("amount"));
            jdbc.update("""
                    INSERT INTO fin_travel_statement_line (id, tenant_id, statement_id, line_no,
                        supplier_code, supplier_name, booking_count, amount, reconciled_amount,
                        status, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'MATCHED', ?)
                    """, FinSupport.id("tsl"), tenantId, statementId, lineNo++,
                    group.get("supplier_code"), group.get("supplier_name"),
                    ((Number) group.get("booking_count")).intValue(), amount, amount, now);
        }
        audit(tenantId, "FIN_TRAVEL_STATEMENT_GENERATE", statementId,
                "生成 " + periodNo + " 差旅对账单，预订 " + bookingCount + " 笔，合计 " + total);
        return statement(statementId);
    }

    /**
     * 确认对账：DRAFT → CONFIRMED，按预订生成待报销单（幂等，已生成的预订不重复生成）。
     */
    @Transactional
    public TravelStatement confirmStatement(String statementId, ActionRequest action) {
        String tenantId = FinSupport.requireTenant();
        Map<String, Object> row = requireStatement(tenantId, statementId);
        if ("CONFIRMED".equals(row.get("status"))) {
            return statement(statementId);
        }
        String periodNo = String.valueOf(row.get("period_no"));
        YearMonth month = parsePeriod(periodNo);
        Timestamp start = Timestamp.valueOf(month.atDay(1).atStartOfDay());
        Timestamp end = Timestamp.valueOf(month.plusMonths(1).atDay(1).atStartOfDay());
        List<Map<String, Object>> bookings = jdbc.queryForList("""
                SELECT b.id, b.booking_type, b.amount, b.currency, b.request_id, b.request_no,
                       r.applicant_id, r.applicant_name, r.department, r.cost_center
                FROM fin_travel_booking b
                JOIN fin_travel_request r ON r.tenant_id = b.tenant_id AND r.id = b.request_id
                WHERE b.tenant_id = ? AND b.booked_at >= ? AND b.booked_at < ?
                  AND b.status IN ('BOOKED', 'CHANGED')
                ORDER BY b.booking_no
                """, tenantId, start, end);
        Timestamp now = Timestamp.from(Instant.now());
        int generated = 0;
        for (Map<String, Object> booking : bookings) {
            Integer exists = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM fin_travel_expense_pending
                    WHERE tenant_id = ? AND booking_id = ?
                    """, Integer.class, tenantId, booking.get("id"));
            if (exists != null && exists > 0) {
                continue;
            }
            jdbc.update("""
                    INSERT INTO fin_travel_expense_pending (id, tenant_id, statement_id, booking_id,
                        request_id, applicant_id, applicant_name, department, cost_center, category,
                        amount, currency, status, expense_ref, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', NULL, ?)
                    """, FinSupport.id("tep"), tenantId, statementId, booking.get("id"),
                    booking.get("request_id"), booking.get("applicant_id"),
                    booking.get("applicant_name"), booking.get("department"),
                    booking.get("cost_center"),
                    "TRAVEL_" + String.valueOf(booking.get("booking_type")),
                    FinSupport.money((BigDecimal) booking.get("amount")),
                    booking.get("currency") == null ? FinSupport.DEFAULT_CURRENCY
                            : booking.get("currency"), now);
            generated++;
        }
        jdbc.update("""
                UPDATE fin_travel_booking SET status = 'CONFIRMED', updated_at = ?
                WHERE tenant_id = ? AND booked_at >= ? AND booked_at < ?
                  AND status IN ('BOOKED', 'CHANGED')
                """, now, tenantId, start, end);
        jdbc.update("""
                UPDATE fin_travel_statement SET status = 'CONFIRMED', reconciled_amount =
                    total_amount, confirmed_at = ?, confirmed_by = ?, confirmed_by_name = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, FinSupport.operatorId(), FinSupport.operatorName(), now, tenantId,
                statementId);
        audit(tenantId, "FIN_TRAVEL_STATEMENT_CONFIRM", statementId,
                "确认 " + periodNo + " 差旅对账单，生成待报销单 " + generated + " 笔"
                        + (action == null || action.comment() == null ? ""
                        : "，说明：" + action.comment()));
        return statement(statementId);
    }

    /**
     * 处理相关数据，入参依次为periodNo 入参。
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    public TravelStatementPage statements(String periodNo) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(parsePeriod(periodNo).toString());
        }
        List<TravelStatement> items = jdbc.query("""
                        SELECT id, tenant_id, statement_no, period_no, status, booking_count,
                               total_amount, reconciled_amount, currency, generated_at,
                               confirmed_at, confirmed_by, confirmed_by_name, remark, created_at,
                               updated_at
                        FROM fin_travel_statement""" + where
                        + " ORDER BY period_no DESC", FinTravelService::mapStatement,
                args.toArray()).stream().map(this::toStatement).toList();
        return new TravelStatementPage(items, items.size());
    }

    /**
     * 处理相关数据，入参依次为statementId 入参。
     *
     * @param statementId statementId 入参
     *
     * @return 相关数据
     */
    public TravelStatement statement(String statementId) {
        String tenantId = FinSupport.requireTenant();
        return toStatement(requireStatement(tenantId, statementId));
    }

    /**
     * 处理报销，入参依次为statementId 入参、状态。
     *
     * @param statementId statementId 入参
     *
     * @param status 状态
     *
     * @return 报销
     */
    public TravelExpensePendingPage expensePending(String statementId, String status) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (statementId != null && !statementId.isBlank()) {
            where.append(" AND statement_id = ?");
            args.add(statementId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        List<TravelExpensePending> items = jdbc.query("""
                        SELECT id, tenant_id, statement_id, booking_id, request_id, applicant_id,
                               applicant_name, department, cost_center, category, amount, currency,
                               status, expense_ref, created_at
                        FROM fin_travel_expense_pending""" + where + " ORDER BY created_at, id",
                FinTravelService::mapPending, args.toArray()).stream().map(this::toPending)
                .toList();
        BigDecimal total = items.stream().map(TravelExpensePending::amount)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        return new TravelExpensePendingPage(items, items.size(), total);
    }

    // ---------------------------------------------------------------- 内部

    private TravelQuote quote(String tenantId, String bookingType, String supplierCode,
                              String city, String grade) {
        StringBuilder sql = new StringBuilder("""
                SELECT supplier_code, supplier_name, agreement_price, unit_price, currency
                FROM (
                    SELECT a.supplier_code, a.supplier_name, TRUE AS agreement_price,
                           a.agreement_price AS unit_price, a.currency,
                           CASE WHEN a.supplier_code = ? THEN 0 ELSE 1 END AS priority
                    FROM fin_travel_agreement a
                    WHERE a.tenant_id = ? AND a.product_type = ? AND a.status = 'ACTIVE'
                      AND (a.city IS NULL OR a.city = ?)
                      AND (a.grade IS NULL OR a.grade = ?)
                ) t ORDER BY priority LIMIT 1
                """);
        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), supplierCode,
                tenantId, bookingType, city, grade);
        if (!rows.isEmpty()) {
            Map<String, Object> row = rows.get(0);
            return new TravelQuote(String.valueOf(row.get("supplier_code")),
                    String.valueOf(row.get("supplier_name")), true,
                    FinSupport.money((BigDecimal) row.get("unit_price")),
                    row.get("currency") == null ? FinSupport.DEFAULT_CURRENCY
                            : String.valueOf(row.get("currency")));
        }
        return supplierAdapter.quote(new TravelQuoteRequest(bookingType, supplierCode, city,
                grade, BigDecimal.ONE));
    }

    private BigDecimal estimate(String tenantId, String grade, String cityTier, String season,
                                int days) {
        List<TravelStandard> standards = jdbc.query("""
                        SELECT id, tenant_id, grade, city_tier, season, hotel_limit, meal_allowance,
                               transport_class, local_transport_limit, effective_from, status,
                               created_at, updated_at
                        FROM fin_travel_standard
                        WHERE tenant_id = ? AND grade = ? AND city_tier = ? AND season = ?
                          AND status = 'ACTIVE'
                        """, FinTravelService::mapStandard, tenantId, grade, cityTier, season)
                .stream().map(this::toStandard).toList();
        if (standards.isEmpty()) {
            return FinSupport.ZERO;
        }
        TravelStandard standard = standards.get(0);
        int nights = Math.max(days - 1, 1);
        return FinSupport.sum(FinSupport.sum(
                        FinSupport.money(standard.hotelLimit().multiply(BigDecimal.valueOf(nights))),
                        FinSupport.money(standard.mealAllowance()
                                .multiply(BigDecimal.valueOf(days)))),
                FinSupport.money(standard.localTransportLimit()
                        .multiply(BigDecimal.valueOf(days))));
    }

    private RequestRow requireRequest(String tenantId, String requestId) {
        return jdbc.query("SELECT " + REQUEST_COLUMNS + " FROM fin_travel_request"
                                + " WHERE tenant_id = ? AND id = ?", FinTravelService::mapRequest,
                        tenantId, requestId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("出差申请不存在：" + requestId));
    }

    private BookingRow requireBooking(String tenantId, String bookingId) {
        return jdbc.query("SELECT " + BOOKING_COLUMNS + " FROM fin_travel_booking"
                                + " WHERE tenant_id = ? AND id = ?", FinTravelService::mapBooking,
                        tenantId, bookingId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("预订不存在：" + bookingId));
    }

    private Map<String, Object> requireStatement(String tenantId, String statementId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, tenant_id, statement_no, period_no, status, booking_count,
                       total_amount, reconciled_amount, currency, generated_at, confirmed_at,
                       confirmed_by, confirmed_by_name, remark, created_at, updated_at
                FROM fin_travel_statement WHERE tenant_id = ? AND id = ?
                """, tenantId, statementId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("差旅对账单不存在：" + statementId);
        }
        return rows.get(0);
    }

    private TravelStandard requireStandard(String tenantId, String standardId) {
        return jdbc.query("""
                        SELECT id, tenant_id, grade, city_tier, season, hotel_limit, meal_allowance,
                               transport_class, local_transport_limit, effective_from, status,
                               created_at, updated_at
                        FROM fin_travel_standard WHERE tenant_id = ? AND id = ?
                        """, FinTravelService::mapStandard, tenantId, standardId).stream()
                .findFirst().map(this::toStandard)
                .orElseThrow(() -> ApiException.notFound("差旅标准不存在：" + standardId));
    }

    private TravelRequest toRequest(RequestRow row, boolean includeBookings) {
        List<TravelBooking> bookings = includeBookings
                ? jdbc.query("SELECT " + BOOKING_COLUMNS + " FROM fin_travel_booking"
                        + " WHERE tenant_id = ? AND request_id = ? ORDER BY booked_at",
                FinTravelService::mapBooking, row.tenantId(), row.id()).stream()
                .map(this::toBooking).toList() : List.of();
        List<BookingRow> all = jdbc.query("SELECT " + BOOKING_COLUMNS + " FROM fin_travel_booking"
                + " WHERE tenant_id = ? AND request_id = ? AND status <> 'CANCELLED'",
                FinTravelService::mapBooking, row.tenantId(), row.id());
        BigDecimal booked = all.stream().map(BookingRow::amount).reduce(FinSupport.ZERO,
                FinSupport::sum);
        return new TravelRequest(row.id(), row.requestNo(), row.applicantId(),
                row.applicantName(), row.department(), row.costCenter(), row.destinationCity(),
                row.cityTier(), row.startDate().toString(), row.endDate().toString(), row.days(),
                row.purpose(), row.grade(), row.status(), row.estimatedAmount(), row.currency(),
                row.rejectReason(), FinSupport.iso(row.submittedAt()), row.approvedBy(),
                row.approvedByName(), FinSupport.iso(row.approvedAt()),
                FinSupport.iso(row.cancelledAt()), booked, all.size(), bookings,
                FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private TravelBooking toBooking(BookingRow row) {
        return new TravelBooking(row.id(), row.bookingNo(), row.requestId(), row.requestNo(),
                row.bookingType(), row.supplierCode(), row.supplierName(), row.agreementPrice(),
                row.unitPrice(), row.quantity(), row.amount(), row.currency(), row.status(),
                row.externalRef(), FinSupport.iso(row.bookedAt()), FinSupport.iso(row.changedAt()),
                FinSupport.iso(row.cancelledAt()), row.cancelReason(), row.changeCount(),
                FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private TravelStandard toStandard(TravelStandard row) {
        return row;
    }

    private TravelStatement toStatement(Map<String, Object> row) {
        String tenantId = String.valueOf(row.get("tenant_id"));
        String statementId = String.valueOf(row.get("id"));
        List<TravelStatementLine> lines = jdbc.query("""
                        SELECT id, line_no, supplier_code, supplier_name, booking_count, amount,
                               reconciled_amount, status
                        FROM fin_travel_statement_line
                        WHERE tenant_id = ? AND statement_id = ? ORDER BY line_no
                        """, (rs, index) -> new TravelStatementLine(rs.getString("id"),
                        rs.getInt("line_no"), rs.getString("supplier_code"),
                        rs.getString("supplier_name"), rs.getInt("booking_count"),
                        rs.getBigDecimal("amount"), rs.getBigDecimal("reconciled_amount"),
                        rs.getString("status")), tenantId, statementId);
        Integer pending = jdbc.queryForObject("SELECT COUNT(*) FROM fin_travel_expense_pending"
                + " WHERE tenant_id = ? AND statement_id = ?", Integer.class, tenantId,
                statementId);
        return new TravelStatement(statementId, String.valueOf(row.get("statement_no")),
                String.valueOf(row.get("period_no")), String.valueOf(row.get("status")),
                ((Number) row.get("booking_count")).intValue(),
                FinSupport.money((BigDecimal) row.get("total_amount")),
                FinSupport.money((BigDecimal) row.get("reconciled_amount")),
                String.valueOf(row.get("currency")),
                FinSupport.iso((Timestamp) row.get("generated_at")),
                FinSupport.iso((Timestamp) row.get("confirmed_at")),
                (String) row.get("confirmed_by"), (String) row.get("confirmed_by_name"),
                (String) row.get("remark"), lines, pending == null ? 0 : pending,
                FinSupport.iso((Timestamp) row.get("created_at")),
                FinSupport.iso((Timestamp) row.get("updated_at")));
    }

    private TravelExpensePending toPending(TravelExpensePending row) {
        return row;
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "SUBMITTED", "APPROVED", "REJECTED", "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_travel_request WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private Map<String, Integer> bookingStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("BOOKED", "CHANGED", "CONFIRMED", "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_travel_booking WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private String nextRequestNo(String tenantId, LocalDate start) {
        String prefix = "TR-" + YearMonth.from(start).toString().replace("-", "") + "-";
        Integer count = jdbc.queryForObject("SELECT COUNT(DISTINCT request_no) FROM"
                + " fin_travel_request WHERE tenant_id = ? AND request_no LIKE ?", Integer.class,
                tenantId, prefix + "%");
        return prefix + String.format("%04d", (count == null ? 0 : count) + 1);
    }

    private String nextBookingNo(String tenantId, LocalDate start) {
        String prefix = "TRB-" + YearMonth.from(start).toString().replace("-", "") + "-";
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_travel_booking"
                + " WHERE tenant_id = ? AND booking_no LIKE ?", Integer.class, tenantId,
                prefix + "%");
        return prefix + String.format("%04d", (count == null ? 0 : count) + 1);
    }

    private static String normalizeRequestStatus(String value) {
        String normalized = value.trim().toUpperCase();
        if (!REQUEST_STATUSES.contains(normalized)) {
            throw ApiException.badRequest("出差申请状态取值非法：" + value);
        }
        return normalized;
    }

    private static String normalizeBookingStatus(String value) {
        String normalized = value.trim().toUpperCase();
        if (!BOOKING_STATUSES.contains(normalized)) {
            throw ApiException.badRequest("预订状态取值非法：" + value);
        }
        return normalized;
    }

    private static String normalizeBookingType(String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("预订类型不能为空");
        }
        String normalized = value.trim().toUpperCase();
        if (!BOOKING_TYPES.contains(normalized)) {
            throw ApiException.badRequest("预订类型仅支持 FLIGHT/HOTEL/CAR：" + value);
        }
        return normalized;
    }

    private static String normalizeCityTier(String value) {
        if (value == null || value.isBlank()) {
            return "T1";
        }
        String normalized = value.trim().toUpperCase();
        if (!CITY_TIERS.contains(normalized)) {
            throw ApiException.badRequest("城市档位仅支持 T1/T2/T3：" + value);
        }
        return normalized;
    }

    private static String normalizeSeason(String value) {
        if (value == null || value.isBlank()) {
            return "NORMAL";
        }
        String normalized = value.trim().toUpperCase();
        if (!SEASONS.contains(normalized)) {
            throw ApiException.badRequest("淡旺季仅支持 PEAK/NORMAL/OFF：" + value);
        }
        return normalized;
    }

    private static String seasonOf(LocalDate date) {
        int month = date.getMonthValue();
        return month == 1 || month == 2 || month == 7 || month == 8 ? "PEAK" : "NORMAL";
    }

    private static BigDecimal nonNegative(BigDecimal value, String field) {
        BigDecimal amount = FinSupport.money(value);
        if (amount.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return amount;
    }

    private static YearMonth parsePeriod(String value) {
        try {
            return YearMonth.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest("期间必须为 yyyy-MM 格式：" + value);
        }
    }

    private static LocalDate requireDate(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return FinSupport.date(value, field);
    }

    private static LocalDate dateOrNull(String value, String field) {
        return value == null || value.isBlank() ? null : FinSupport.date(value, field);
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

    private String dimensionOrNull(String tenantId, String dimType, String code, String label) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim();
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_dimension
                WHERE tenant_id = ? AND dim_type = ? AND code = ? AND status = 'ACTIVE'
                """, Integer.class, tenantId, dimType, normalized);
        if (count == null || count == 0) {
            throw ApiException.unprocessable(label + "维度不存在：" + normalized);
        }
        return normalized;
    }

    private String cityOf(BookingRow row) {
        RequestRow request = requireRequest(row.tenantId(), row.requestId());
        return request.destinationCity();
    }

    private String gradeOf(String tenantId, String requestId) {
        return requireRequest(tenantId, requestId).grade();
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

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "fin_travel",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static TravelStandard mapStandard(ResultSet rs, int index) throws SQLException {
        return new TravelStandard(rs.getString("id"), rs.getString("grade"),
                rs.getString("city_tier"), rs.getString("season"), rs.getBigDecimal("hotel_limit"),
                rs.getBigDecimal("meal_allowance"), rs.getString("transport_class"),
                rs.getBigDecimal("local_transport_limit"),
                dateIso(rs, "effective_from"), rs.getString("status"),
                FinSupport.iso(rs.getTimestamp("created_at")),
                FinSupport.iso(rs.getTimestamp("updated_at")));
    }

    private static RequestRow mapRequest(ResultSet rs, int index) throws SQLException {
        return new RequestRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("request_no"), rs.getString("applicant_id"),
                rs.getString("applicant_name"), rs.getString("department"),
                rs.getString("cost_center"), rs.getString("destination_city"),
                rs.getString("city_tier"), toLocalDate(rs.getTimestamp("start_date")),
                toLocalDate(rs.getTimestamp("end_date")), rs.getInt("days"),
                rs.getString("purpose"), rs.getString("grade"), rs.getString("status"),
                rs.getBigDecimal("estimated_amount"), rs.getString("currency"),
                rs.getString("reject_reason"), rs.getTimestamp("submitted_at"),
                rs.getString("approved_by"), rs.getString("approved_by_name"),
                rs.getTimestamp("approved_at"), rs.getTimestamp("cancelled_at"),
                rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));
    }

    private static BookingRow mapBooking(ResultSet rs, int index) throws SQLException {
        return new BookingRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("booking_no"), rs.getString("request_id"),
                rs.getString("request_no"), rs.getString("booking_type"),
                rs.getString("supplier_code"), rs.getString("supplier_name"),
                rs.getBoolean("agreement_price"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("amount"), rs.getString("currency"),
                rs.getString("status"), rs.getString("external_ref"), rs.getTimestamp("booked_at"),
                rs.getTimestamp("changed_at"), rs.getTimestamp("cancelled_at"),
                rs.getString("cancel_reason"), rs.getInt("change_count"),
                rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));
    }

    private static Map<String, Object> mapStatement(ResultSet rs, int index) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getString("id"));
        row.put("tenant_id", rs.getString("tenant_id"));
        row.put("statement_no", rs.getString("statement_no"));
        row.put("period_no", rs.getString("period_no"));
        row.put("status", rs.getString("status"));
        row.put("booking_count", rs.getInt("booking_count"));
        row.put("total_amount", rs.getBigDecimal("total_amount"));
        row.put("reconciled_amount", rs.getBigDecimal("reconciled_amount"));
        row.put("currency", rs.getString("currency"));
        row.put("generated_at", rs.getTimestamp("generated_at"));
        row.put("confirmed_at", rs.getTimestamp("confirmed_at"));
        row.put("confirmed_by", rs.getString("confirmed_by"));
        row.put("confirmed_by_name", rs.getString("confirmed_by_name"));
        row.put("remark", rs.getString("remark"));
        row.put("created_at", rs.getTimestamp("created_at"));
        row.put("updated_at", rs.getTimestamp("updated_at"));
        return row;
    }

    private static TravelExpensePending mapPending(ResultSet rs, int index) throws SQLException {
        return new TravelExpensePending(rs.getString("id"), rs.getString("statement_id"),
                rs.getString("booking_id"), rs.getString("request_id"),
                rs.getString("applicant_id"), rs.getString("applicant_name"),
                rs.getString("department"), rs.getString("cost_center"), rs.getString("category"),
                rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("status"),
                rs.getString("expense_ref"), FinSupport.iso(rs.getTimestamp("created_at")));
    }

    private static LocalDate toLocalDate(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime().toLocalDate();
    }

    private static Date sqlDate(LocalDate date) {
        return date == null ? null : Date.valueOf(date);
    }

    private static String dateIso(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate().toString();
    }
}
