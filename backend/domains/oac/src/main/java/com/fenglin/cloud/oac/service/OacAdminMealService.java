package com.fenglin.cloud.oac.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.oac.dao.OacAdminRepository;
import com.fenglin.cloud.oac.dao.OacAdminRepository.MealMenuRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.MealOrderRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.SubsidyRow;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminPage;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealMenu;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealMenuRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealOrder;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealOrderRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealSubsidy;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SubsidyGenerateRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SubsidyGenerateResult;

/**
 * 行政食堂：菜单发布、员工订餐与取消、月度餐补归集与发放。
 * 餐补按餐次固定标准（早餐 10 元、午晚餐 20 元）与实际餐费取小。
 */
@Service
public class OacAdminMealService {

    private static final String MENU_COLUMNS = """
            id, menu_date, meal_type, items, price, cutoff_time, status, updated_at
            """;

    private static final String ORDER_COLUMNS = """
            id, order_no, menu_id, menu_date, meal_type, user_id, user_name, department_id,
            quantity, unit_price, amount, subsidy_amount, status, remark, created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final OacAudit audit;

    public OacAdminMealService(JdbcTemplate jdbc, OacAudit audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- 菜单

    /**
     * 处理相关数据，入参依次为业务日期、mealType 入参。
     *
     * @param date 业务日期
     *
     * @param mealType mealType 入参
     *
     * @return 相关数据
     */
    public List<MealMenu> menus(String date, String mealType) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(date) != null) {
            where.append(" AND menu_date = ?");
            args.add(Date.valueOf(OacSupport.dateOrNull(date, "date")));
        }
        if (OacSupport.trimToNull(mealType) != null) {
            where.append(" AND meal_type = ?");
            args.add(OacSupport.enumValue(mealType, OacSupport.ADMIN_MEAL_TYPES, "mealType", null));
        }
        return jdbc.query("SELECT " + MENU_COLUMNS + " FROM oac_admin_meal_menu" + where
                        + " ORDER BY menu_date DESC, meal_type",
                OacAdminRepository.MEAL_MENU_MAPPER, args.toArray()).stream()
                .map(this::toMenu).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public MealMenu createMenu(MealMenuRequest request) {
        String tenantId = OacSupport.requireTenant();
        LocalDate menuDate = OacSupport.dateOrNull(request.menuDate(), "menuDate");
        if (menuDate == null) {
            throw ApiException.badRequest("menuDate 不能为空");
        }
        String mealType = OacSupport.enumValue(request.mealType(), OacSupport.ADMIN_MEAL_TYPES,
                "mealType", null);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_meal_menu"
                        + " WHERE tenant_id = ? AND menu_date = ? AND meal_type = ?",
                Integer.class, tenantId, Date.valueOf(menuDate), mealType);
        if (exists != null && exists > 0) {
            throw OacSupport.conflict("该日期餐次菜单已存在：" + menuDate + " " + mealType);
        }
        String id = OacSupport.id("menu");
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_meal_menu (id, tenant_id, menu_date, meal_type, items, price,
                    cutoff_time, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, Date.valueOf(menuDate), mealType,
                OacSupport.requireText(request.items(), "菜单内容", 500),
                OacSupport.decimal(request.price(), "price", 0, 9999),
                OacSupport.requireText(request.cutoffTime(), "截单时间", 5),
                OacSupport.enumValue(request.status(), OacSupport.ADMIN_MEAL_MENU_STATUSES,
                        "status", "OPEN"), now, now);
        audit.record("OAC_ADMIN_MEAL_MENU_CREATE", "oac_admin_meal_menu", id,
                "新建食堂菜单：" + menuDate + " " + OacSupport.adminMealTypeLabel(mealType));
        return menus(menuDate.toString(), mealType).stream()
                .filter(menu -> menu.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("菜单创建失败，请重试"));
    }

    // ---------------------------------------------------------------- 订餐

    public AdminPage<MealOrder> orders(String date, String mealType, String userId, String page,
                                       String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(date) != null) {
            where.append(" AND menu_date = ?");
            args.add(Date.valueOf(OacSupport.dateOrNull(date, "date")));
        }
        if (OacSupport.trimToNull(mealType) != null) {
            where.append(" AND meal_type = ?");
            args.add(OacSupport.enumValue(mealType, OacSupport.ADMIN_MEAL_TYPES, "mealType", null));
        }
        if (OacSupport.trimToNull(userId) != null) {
            where.append(" AND user_id = ?");
            args.add(userId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_meal_order" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<MealOrder> items = jdbc.query("SELECT " + ORDER_COLUMNS
                        + " FROM oac_admin_meal_order" + where
                        + " ORDER BY menu_date DESC, meal_type LIMIT ? OFFSET ?",
                OacAdminRepository.MEAL_ORDER_MAPPER, pageArgs.toArray()).stream()
                .map(this::toOrder).toList();
        return new AdminPage<>(items, total == null ? 0 : total, currentPage, pageSize,
                OacAdminSupport.statusCounts(jdbc, "oac_admin_meal_order", tenantId));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    public MealOrder order(String orderId) {
        return toOrder(requireOrder(OacSupport.requireTenant(), orderId));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @Transactional
    public MealOrder createOrder(MealOrderRequest request) {
        String tenantId = OacSupport.requireTenant();
        MealMenuRow menu = requireMenu(tenantId, OacSupport.requireText(request.menuId(), "menuId"));
        if (!"OPEN".equals(menu.status())) {
            throw OacSupport.conflict("菜单已截单，无法订餐：" + menu.menuDate() + " "
                    + OacSupport.adminMealTypeLabel(menu.mealType()));
        }
        int quantity = OacAdminSupport.requirePositive(request.quantity(), "quantity", 20);
        Integer active = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_meal_order"
                        + " WHERE tenant_id = ? AND menu_id = ? AND user_id = ?"
                        + " AND status = 'ORDERED'", Integer.class, tenantId, menu.id(),
                OacSupport.operatorId());
        if (active != null && active > 0) {
            throw OacSupport.conflict("该餐次已订餐，请先取消原订餐");
        }
        BigDecimal amount = menu.price().multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal subsidy = subsidyStandard(menu.mealType()).multiply(BigDecimal.valueOf(quantity))
                .min(amount).setScale(2, RoundingMode.HALF_UP);
        String id = OacSupport.id("mo");
        String orderNo = OacSupport.docNo("MO");
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_meal_order (id, tenant_id, order_no, menu_id, menu_date,
                    meal_type, user_id, user_name, department_id, quantity, unit_price, amount,
                    subsidy_amount, status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ORDERED', ?, ?, ?)
                """, id, tenantId, orderNo, menu.id(),
                Date.valueOf(menu.menuDate()), menu.mealType(), OacSupport.operatorId(),
                OacSupport.operatorName(), null, quantity, menu.price(), amount, subsidy,
                OacSupport.optionalText(request.remark(), 500, "备注"), now, now);
        audit.record("OAC_ADMIN_MEAL_ORDER_CREATE", "oac_admin_meal_order", id,
                "食堂订餐：" + orderNo + "，"
                        + OacSupport.adminMealTypeLabel(menu.mealType()) + " " + quantity + " 份");
        return order(id);
    }

    /**
     * 取消订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @Transactional
    public MealOrder cancelOrder(String orderId) {
        String tenantId = OacSupport.requireTenant();
        MealOrderRow current = requireOrder(tenantId, orderId);
        if (!"ORDERED".equals(current.status())) {
            throw OacSupport.conflict("只有已订餐记录可以取消，当前状态："
                    + OacSupport.adminMealOrderStatusLabel(current.status()));
        }
        int rows = jdbc.update("""
                UPDATE oac_admin_meal_order SET status = 'CANCELLED', updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'ORDERED'
                """, OacAdminSupport.now(), tenantId, orderId);
        OacAdminSupport.requireUpdated(rows, "订餐记录已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_MEAL_ORDER_CANCEL", "oac_admin_meal_order", orderId,
                "取消订餐：" + current.orderNo());
        return order(orderId);
    }

    // ---------------------------------------------------------------- 餐补

    /**
     * 处理相关数据，入参依次为期间、用户标识。
     *
     * @param period 期间
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public List<MealSubsidy> subsidies(String period, String userId) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(period) != null) {
            where.append(" AND period = ?");
            args.add(period.trim());
        }
        if (OacSupport.trimToNull(userId) != null) {
            where.append(" AND user_id = ?");
            args.add(userId.trim());
        }
        return jdbc.query("SELECT id, period, user_id, user_name, department_id, order_count,"
                        + " meal_count, amount, status, generated_at, issued_at"
                        + " FROM oac_admin_meal_subsidy" + where + " ORDER BY period DESC, user_id",
                OacAdminRepository.SUBSIDY_MAPPER, args.toArray()).stream()
                .map(this::toSubsidy).toList();
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public SubsidyGenerateResult generateSubsidies(SubsidyGenerateRequest request) {
        String tenantId = OacSupport.requireTenant();
        String period = OacSupport.requireText(request == null ? null : request.period(), "period", 7);
        if (!period.matches("\\d{4}-\\d{2}")) {
            throw ApiException.badRequest("period 必须为 yyyy-MM 格式：" + period);
        }
        LocalDate monthStart = LocalDate.parse(period + "-01");
        LocalDate monthEnd = monthStart.plusMonths(1);
        List<Map<String, Object>> aggregates = jdbc.queryForList("""
                SELECT user_id, MAX(user_name) AS user_name, MAX(department_id) AS department_id,
                       COUNT(*) AS order_count, COALESCE(SUM(quantity), 0) AS meal_count,
                       COALESCE(SUM(subsidy_amount), 0) AS amount
                  FROM oac_admin_meal_order
                 WHERE tenant_id = ? AND menu_date >= ? AND menu_date < ?
                   AND status IN ('ORDERED', 'CONSUMED')
                 GROUP BY user_id
                 ORDER BY user_id
                """, tenantId, Date.valueOf(monthStart),
                Date.valueOf(monthEnd));
        Timestamp now = OacAdminSupport.now();
        BigDecimal totalAmount = BigDecimal.ZERO;
        int generated = 0;
        for (Map<String, Object> row : aggregates) {
            String userId = String.valueOf(row.get("user_id"));
            Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_meal_subsidy"
                            + " WHERE tenant_id = ? AND period = ? AND user_id = ?",
                    Integer.class, tenantId, period, userId);
            if (exists != null && exists > 0) {
                continue;
            }
            BigDecimal amount = toDecimal(row.get("amount"));
            jdbc.update("""
                    INSERT INTO oac_admin_meal_subsidy (id, tenant_id, period, user_id, user_name,
                        department_id, order_count, meal_count, amount, status, generated_at,
                        created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)
                    """, OacSupport.id("msub"), tenantId, period, userId,
                    row.get("user_name"), row.get("department_id"),
                    toInt(row.get("order_count")), toInt(row.get("meal_count")), amount, now, now);
            totalAmount = totalAmount.add(amount);
            generated++;
        }
        audit.record("OAC_ADMIN_MEAL_SUBSIDY_GENERATE", "oac_admin_meal_subsidy", period,
                "生成餐补：" + period + "，共 " + generated + " 条，合计 " + totalAmount + " 元");
        return new SubsidyGenerateResult(period, generated, totalAmount, subsidies(period, null));
    }

    /**
     * 处理相关数据，入参依次为subsidyId 入参。
     *
     * @param subsidyId subsidyId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public MealSubsidy issueSubsidy(String subsidyId) {
        String tenantId = OacSupport.requireTenant();
        SubsidyRow current = jdbc.query("SELECT id, period, user_id, user_name, department_id,"
                                + " order_count, meal_count, amount, status, generated_at, issued_at"
                                + " FROM oac_admin_meal_subsidy WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.SUBSIDY_MAPPER, tenantId, subsidyId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("餐补记录不存在：" + subsidyId));
        if (!"PENDING".equals(current.status())) {
            throw OacSupport.conflict("只有待发放餐补可以发放，当前状态："
                    + OacSupport.adminSubsidyStatusLabel(current.status()));
        }
        int rows = jdbc.update("""
                UPDATE oac_admin_meal_subsidy SET status = 'ISSUED', issued_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacAdminSupport.now(), tenantId, subsidyId);
        OacAdminSupport.requireUpdated(rows, "餐补记录已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_MEAL_SUBSIDY_ISSUE", "oac_admin_meal_subsidy", subsidyId,
                "发放餐补：" + current.period() + "，金额 " + current.amount() + " 元");
        return subsidies(current.period(), current.userId()).stream()
                .filter(item -> item.id().equals(subsidyId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("餐补记录不存在：" + subsidyId));
    }

    // ---------------------------------------------------------------- 内部方法

    private BigDecimal subsidyStandard(String mealType) {
        return switch (mealType == null ? "" : mealType) {
            case "BREAKFAST" -> OacSupport.ADMIN_MEAL_SUBSIDY_BREAKFAST;
            case "DINNER" -> OacSupport.ADMIN_MEAL_SUBSIDY_DINNER;
            default -> OacSupport.ADMIN_MEAL_SUBSIDY_LUNCH;
        };
    }

    private MealMenuRow requireMenu(String tenantId, String menuId) {
        return jdbc.query("SELECT " + MENU_COLUMNS + " FROM oac_admin_meal_menu"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.MEAL_MENU_MAPPER, tenantId, menuId).stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("菜单不存在：" + menuId));
    }

    private MealOrderRow requireOrder(String tenantId, String orderId) {
        return jdbc.query("SELECT " + ORDER_COLUMNS + " FROM oac_admin_meal_order"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.MEAL_ORDER_MAPPER, tenantId, orderId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("订餐记录不存在：" + orderId));
    }

    private MealMenu toMenu(MealMenuRow row) {
        return new MealMenu(row.id(), row.menuDate(), row.mealType(),
                OacSupport.adminMealTypeLabel(row.mealType()), row.items(), row.price(),
                row.cutoffTime(), row.status(), row.updatedAt());
    }

    private MealOrder toOrder(MealOrderRow row) {
        return new MealOrder(row.id(), row.orderNo(), row.menuId(), row.menuDate(), row.mealType(),
                OacSupport.adminMealTypeLabel(row.mealType()), row.userId(), row.userName(),
                row.departmentId(), row.quantity(), row.unitPrice(), row.amount(),
                row.subsidyAmount(), row.status(), OacSupport.adminMealOrderStatusLabel(row.status()),
                row.remark(), row.createdAt(), row.updatedAt());
    }

    private MealSubsidy toSubsidy(SubsidyRow row) {
        return new MealSubsidy(row.id(), row.period(), row.userId(), row.userName(),
                row.departmentId(), row.orderCount(), row.mealCount(), row.amount(), row.status(),
                OacSupport.adminSubsidyStatusLabel(row.status()), row.generatedAt(),
                row.issuedAt());
    }

    private static BigDecimal toDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal
                : new BigDecimal(value.toString());
    }

    private static int toInt(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }
}
