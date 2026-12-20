package com.fenglin.cloud.scm;

import com.fenglin.cloud.scm.ScmLogisticsDtos.Carrier;
import com.fenglin.cloud.scm.ScmMasterDataDtos.ScmProduct;
import com.fenglin.cloud.scm.ScmMasterDataDtos.ScmProductPage;
import com.fenglin.cloud.scm.ScmMasterDataDtos.TmsCustomer;
import com.fenglin.cloud.scm.ScmMasterDataDtos.TmsDriver;
import com.fenglin.cloud.scm.ScmMasterDataDtos.TmsMeta;
import com.fenglin.cloud.scm.ScmMasterDataDtos.TmsSite;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.util.ArrayList;
import java.util.List;

/**
 * SCM 主数据查询：TMS 司机/承运商与商品（含最新有效售价，供 POS 定价）。
 *
 * <p>全部查询强制 {@code tenant_id = ?}；车站/网点范围沿用 TMS 的 {@code X-FL-Site-Scope}，
 * 越界网点不返回而不是报错，避免列表接口泄露网点是否存在。</p>
 */
@Service
public class ScmMasterDataService {

    static final int MAX_PRODUCT_PAGE_SIZE = 200;
    static final int DRIVER_LIST_LIMIT = 500;

    private final JdbcTemplate jdbc;
    private final ScmLogisticsService logisticsService;
    private final ScmTmsDispatchService dispatchService;

    public ScmMasterDataService(JdbcTemplate jdbc, ScmLogisticsService logisticsService,
                                ScmTmsDispatchService dispatchService) {
        this.jdbc = jdbc;
        this.logisticsService = logisticsService;
        this.dispatchService = dispatchService;
    }

    // ---------------------------------------------------------------- 司机

    public List<TmsDriver> drivers(String keyword, String siteId, String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT * FROM scm_tms_driver WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            sql.append(" AND (LOWER(name) LIKE ? OR LOWER(driver_no) LIKE ?"
                    + " OR LOWER(COALESCE(phone,'')) LIKE ?)");
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (siteId != null && !siteId.isBlank()) {
            sql.append(" AND site_id = ?");
            args.add(siteId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY driver_no LIMIT ").append(DRIVER_LIST_LIMIT);
        return jdbc.query(sql.toString(), (rs, index) -> new TmsDriver(
                rs.getString("id"), rs.getString("driver_no"), rs.getString("name"),
                rs.getString("phone"), rs.getString("driver_license_no"),
                rs.getString("driver_license_type"), dateText(rs.getDate("qualification_valid_to")),
                rs.getString("site_id"), rs.getString("carrier_id"), rs.getString("status"),
                rs.getString("remark"), ScmSupport.iso(rs.getTimestamp("created_at")),
                ScmSupport.iso(rs.getTimestamp("updated_at"))), args.toArray()).stream()
                .filter(item -> ScmTmsSupport.siteAllowed(item.siteId()))
                .toList();
    }

    // ---------------------------------------------------------------- 承运商

    public List<Carrier> carriers(String keyword, String status) {
        return logisticsService.carriers(keyword, status);
    }

    // ---------------------------------------------------------------- TMS 聚合主数据

    /**
     * TMS 主数据聚合：网点/客户/承运商/车辆/司机/线路/班次一次返回。
     *
     * <p>网点取 {@code scm_warehouse}（TMS 网点与仓网同源），客户按运单快照去重聚合；
     * 车辆/司机/班次/线路沿用 TMS 既有的网点范围裁剪，越界网点不返回。</p>
     */
    public TmsMeta meta() {
        String tenantId = ScmSupport.requireTenant();
        List<TmsSite> sites = jdbc.query(
                "SELECT id, code, name, address FROM scm_warehouse WHERE tenant_id = ?"
                        + " AND status = 'ACTIVE' ORDER BY code", (rs, index) -> new TmsSite(
                        rs.getString("id"), rs.getString("code"), rs.getString("name"), null,
                        rs.getString("address")), tenantId).stream()
                .filter(item -> ScmTmsSupport.siteAllowed(item.id())).toList();
        List<TmsCustomer> customers = jdbc.query("""
                SELECT customer_id, MAX(customer_name) AS customer_name,
                       MAX(customer_contact_name) AS contact_name,
                       MAX(customer_contact_phone) AS contact_phone
                  FROM scm_tms_order
                 WHERE tenant_id = ? AND deleted_at IS NULL
                 GROUP BY customer_id
                 ORDER BY customer_id
                 LIMIT 500
                """, (rs, index) -> new TmsCustomer(
                        rs.getString("customer_id"), rs.getString("customer_id"),
                        rs.getString("customer_name"), rs.getString("contact_name"),
                        rs.getString("contact_phone"), null), tenantId);
        return new TmsMeta(sites, customers, carriers(null, null),
                logisticsService.allLanes(), dispatchService.vehicles(null, null, null),
                drivers(null, null, null), dispatchService.shifts(null, null));
    }

    // ---------------------------------------------------------------- 商品

    /**
     * 商品主数据：物料档案 + 最新一条有效价格库记录（按生效日倒序）。
     * POS 传入 {@code size=200} 拉取整店目录，因此本接口放宽到 200，与其它 SCM 列表（100）不同。
     */
    public ScmProductPage products(String keyword, String category, String status, String page,
                                   String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = productSize(size);
        StringBuilder where = new StringBuilder(" WHERE m.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(m.sku) LIKE ? OR LOWER(m.name) LIKE ?"
                    + " OR LOWER(COALESCE(m.spec,'')) LIKE ?)");
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (category != null && !category.isBlank()) {
            where.append(" AND m.category = ?");
            args.add(category.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND m.status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_material m" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ScmProduct> items = jdbc.query("""
                SELECT m.id, m.sku, m.name, m.spec, m.unit, m.category, m.status, m.updated_at,
                       p.price AS sale_price, p.currency AS currency, p.source AS price_source,
                       p.effective_from AS effective_from
                  FROM scm_material m
                  LEFT JOIN scm_price_library p
                    ON p.tenant_id = m.tenant_id AND p.material_code = m.sku
                   AND p.effective_from = (
                       SELECT MAX(p2.effective_from) FROM scm_price_library p2
                        WHERE p2.tenant_id = m.tenant_id AND p2.material_code = m.sku
                          AND p2.effective_from <= CURRENT_DATE
                          AND (p2.effective_to IS NULL OR p2.effective_to >= CURRENT_DATE))
                """ + where + " ORDER BY m.sku LIMIT ? OFFSET ?", (rs, index) -> {
            String sku = rs.getString("sku");
            BigDecimal price = rs.getBigDecimal("sale_price");
            String currency = rs.getString("currency");
            return new ScmProduct(rs.getString("id"), sku, sku, rs.getString("name"),
                    rs.getString("name"), rs.getString("spec"), rs.getString("unit"),
                    rs.getString("category"), sku, price, price,
                    currency == null ? "CNY" : currency, rs.getString("status"),
                    rs.getString("price_source"), dateText(rs.getDate("effective_from")),
                    ScmSupport.iso(rs.getTimestamp("updated_at")));
        }, pageArgs.toArray());
        int totalValue = total == null ? 0 : total;
        return new ScmProductPage(items, totalValue, currentPage, pageSize,
                (totalValue + pageSize - 1) / pageSize);
    }

    private static int productSize(String value) {
        if (value == null || value.isBlank()) {
            return 20;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FIELD_INVALID,
                    "size 必须为整数：" + value);
        }
        if (parsed < 1 || parsed > MAX_PRODUCT_PAGE_SIZE) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FIELD_INVALID,
                    "size 取值范围为 1-" + MAX_PRODUCT_PAGE_SIZE);
        }
        return parsed;
    }

    private static String dateText(Date value) {
        return value == null ? null : value.toLocalDate().toString();
    }
}
