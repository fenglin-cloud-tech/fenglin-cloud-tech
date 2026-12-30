package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eam.dao.EamRepository;
import com.fenglin.cloud.eam.dao.EamRepository.AccessoryRow;
import com.fenglin.cloud.eam.dao.EamRepository.AssetRow;
import com.fenglin.cloud.eam.dao.EamRepository.CategoryRow;
import com.fenglin.cloud.eam.dao.EamRepository.EventRow;
import com.fenglin.cloud.eam.dao.EamRepository.LocationRow;
import com.fenglin.cloud.eam.dao.EamRepository.SourceRow;
import com.fenglin.cloud.eam.dto.EamDtos.Accessory;
import com.fenglin.cloud.eam.dto.EamDtos.AccessoryRequest;
import com.fenglin.cloud.eam.dto.EamDtos.Asset;
import com.fenglin.cloud.eam.dto.EamDtos.AssetDetail;
import com.fenglin.cloud.eam.dto.EamDtos.AssetPage;
import com.fenglin.cloud.eam.dto.EamDtos.AssetSource;
import com.fenglin.cloud.eam.dto.EamDtos.BorrowRequest;
import com.fenglin.cloud.eam.dto.EamDtos.Category;
import com.fenglin.cloud.eam.dto.EamDtos.CategoryRequest;
import com.fenglin.cloud.eam.dto.EamDtos.CreateAssetRequest;
import com.fenglin.cloud.eam.dto.EamDtos.DisposeRequest;
import com.fenglin.cloud.eam.dto.EamDtos.GiveBackRequest;
import com.fenglin.cloud.eam.dto.EamDtos.IssueRequest;
import com.fenglin.cloud.eam.dto.EamDtos.Location;
import com.fenglin.cloud.eam.dto.EamDtos.LocationRequest;
import com.fenglin.cloud.eam.dto.EamDtos.MetaOptions;
import com.fenglin.cloud.eam.dto.EamDtos.NamedRef;
import com.fenglin.cloud.eam.dto.EamDtos.Option;
import com.fenglin.cloud.eam.dto.EamDtos.RepairRequest;
import com.fenglin.cloud.eam.dto.EamDtos.ReturnRequest;
import com.fenglin.cloud.eam.dto.EamDtos.TimelineEvent;
import com.fenglin.cloud.eam.dto.EamDtos.TransferRequest;
import com.fenglin.cloud.eam.dto.EamDtos.UpdateAssetRequest;

/**
 * 固定资产主数据与生命周期：资产分类、地点、来源、资产卡片、附属设备与变更时间线。
 *
 * <p>生命周期按「购置入账 → 领用/退库 → 调拨 → 借用/归还 → 维修 → 报废/处置」流转，
 * 每次流转同时写入 {@code eam_asset_event} 作为资产变更时间线，状态机不允许非法跳转。</p>
 */
@Service
public class EamAssetService {

    private static final String ASSET_COLUMNS = """
            id, asset_no, name, category_id, category_code, category_name, spec, purchase_date,
            original_cost, residual_rate, useful_life_months, depreciation_method, department_id,
            department_name, custodian_id, custodian_name, location_id, location_name, source_id,
            source_name, status, accumulated_depreciation, net_value, depreciated_months,
            last_depreciation_period, disposed_at, dispose_type, remark, created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public EamAssetService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 分类

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Category> categories(String keyword, String status) {
        String tenantId = EamSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT c.id, c.code, c.name, c.parent_id, c.depreciation_method,
                       c.useful_life_months, c.residual_rate, c.expense_account_code,
                       c.accumulated_account_code, c.status, c.sort_order,
                       (SELECT COUNT(*) FROM eam_asset a
                         WHERE a.tenant_id = c.tenant_id AND a.category_id = c.id) AS asset_count
                FROM eam_asset_category c WHERE c.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(c.code) LIKE ? OR LOWER(c.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND c.status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY c.sort_order, c.code");
        return jdbc.query(sql.toString(), EamRepository.CATEGORY_MAPPER, args.toArray()).stream()
                .map(this::toCategory)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Category createCategory(CategoryRequest request) {
        String tenantId = EamSupport.requireTenant();
        String code = EamSupport.requireText(request.code(), "分类编码");
        String name = EamSupport.requireText(request.name(), "分类名称");
        String method = EamSupport.enumValue(request.depreciationMethod(), EamSupport.METHODS,
                "折旧方法", EamSupport.METHOD_STRAIGHT_LINE);
        int usefulLife = EamSupport.intValue(request.usefulLifeMonths(), 60, "使用年限（月）", 1, 600);
        BigDecimal residualRate = residualRate(request.residualRate(), new BigDecimal("0.05"));
        Timestamp now = Timestamp.from(Instant.now());
        String id = EamSupport.id("cat");
        try {
            jdbc.update("""
                    INSERT INTO eam_asset_category (id, tenant_id, code, name, parent_id,
                        depreciation_method, useful_life_months, residual_rate, expense_account_code,
                        accumulated_account_code, status, sort_order, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id, tenantId, code, name, EamSupport.trimToNull(request.parentId()), method,
                    usefulLife, residualRate, EamSupport.trimToNull(request.expenseAccountCode()),
                    EamSupport.trimToNull(request.accumulatedAccountCode()),
                    EamSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"),
                            "状态", "ACTIVE"),
                    EamSupport.intValue(request.sortOrder(), 100, "排序", 0, 9999), now, now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("分类编码已存在：" + code);
        }
        audit(tenantId, "EAM_CATEGORY_CREATE", id, "新增资产分类 " + code + " " + name);
        return requireCategoryView(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为categoryId 入参、请求体。
     *
     * @param categoryId categoryId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Category updateCategory(String categoryId, CategoryRequest request) {
        String tenantId = EamSupport.requireTenant();
        CategoryRow row = requireCategory(tenantId, categoryId);
        String code = request.code() == null || request.code().isBlank()
                ? row.code() : request.code().trim();
        String name = request.name() == null || request.name().isBlank()
                ? row.name() : request.name().trim();
        String method = request.depreciationMethod() == null || request.depreciationMethod().isBlank()
                ? row.method() : EamSupport.enumValue(request.depreciationMethod(), EamSupport.METHODS,
                "折旧方法", row.method());
        int usefulLife = request.usefulLifeMonths() == null ? row.usefulLifeMonths()
                : EamSupport.intValue(request.usefulLifeMonths(), row.usefulLifeMonths(),
                "使用年限（月）", 1, 600);
        BigDecimal residualRate = request.residualRate() == null
                ? row.residualRate() : residualRate(request.residualRate(), row.residualRate());
        String status = request.status() == null || request.status().isBlank() ? row.status()
                : EamSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"),
                "状态", row.status());
        try {
            jdbc.update("""
                    UPDATE eam_asset_category SET code = ?, name = ?, parent_id = ?,
                        depreciation_method = ?, useful_life_months = ?, residual_rate = ?,
                        expense_account_code = ?, accumulated_account_code = ?, status = ?,
                        sort_order = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """,
                    code, name,
                    request.parentId() == null ? row.parentId()
                            : EamSupport.trimToNull(request.parentId()),
                    method, usefulLife, residualRate,
                    request.expenseAccountCode() == null ? row.expenseAccountCode()
                            : EamSupport.trimToNull(request.expenseAccountCode()),
                    request.accumulatedAccountCode() == null ? row.accumulatedAccountCode()
                            : EamSupport.trimToNull(request.accumulatedAccountCode()),
                    status, request.sortOrder() == null ? row.sortOrder()
                            : EamSupport.intValue(request.sortOrder(), row.sortOrder(), "排序", 0, 9999),
                    Timestamp.from(Instant.now()), tenantId, categoryId);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("分类编码已存在：" + code);
        }
        audit(tenantId, "EAM_CATEGORY_UPDATE", categoryId, "修改资产分类 " + code);
        return requireCategoryView(tenantId, categoryId);
    }

    // ---------------------------------------------------------------- 地点与来源

    /**
     * 处理相关数据，入参依次为检索关键字。
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Location> locations(String keyword) {
        String tenantId = EamSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT l.id, l.code, l.name, l.address, l.manager, l.status,
                       (SELECT COUNT(*) FROM eam_asset a
                         WHERE a.tenant_id = l.tenant_id AND a.location_id = l.id) AS asset_count
                FROM eam_location l WHERE l.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(l.code) LIKE ? OR LOWER(l.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY l.code");
        return jdbc.query(sql.toString(), EamRepository.LOCATION_MAPPER, args.toArray()).stream()
                .map(row -> new Location(row.id(), row.code(), row.name(), row.address(),
                        row.manager(), row.status(), row.assetCount()))
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Location createLocation(LocationRequest request) {
        String tenantId = EamSupport.requireTenant();
        String code = EamSupport.requireText(request.code(), "地点编码");
        String name = EamSupport.requireText(request.name(), "地点名称");
        String id = EamSupport.id("loc");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO eam_location (id, tenant_id, code, name, address, manager, status,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id, tenantId, code, name, EamSupport.trimToNull(request.address()),
                    EamSupport.trimToNull(request.manager()),
                    EamSupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"),
                            "状态", "ACTIVE"), now, now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("地点编码已存在：" + code);
        }
        audit(tenantId, "EAM_LOCATION_CREATE", id, "新增存放地点 " + code + " " + name);
        return requireLocationView(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为locationId 入参、请求体。
     *
     * @param locationId locationId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Location updateLocation(String locationId, LocationRequest request) {
        String tenantId = EamSupport.requireTenant();
        LocationRow row = requireLocation(tenantId, locationId);
        String code = request.code() == null || request.code().isBlank()
                ? row.code() : request.code().trim();
        String name = request.name() == null || request.name().isBlank()
                ? row.name() : request.name().trim();
        try {
            jdbc.update("""
                    UPDATE eam_location SET code = ?, name = ?, address = ?, manager = ?,
                        status = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """,
                    code, name,
                    request.address() == null ? row.address() : EamSupport.trimToNull(request.address()),
                    request.manager() == null ? row.manager() : EamSupport.trimToNull(request.manager()),
                    request.status() == null || request.status().isBlank() ? row.status()
                            : EamSupport.enumValue(request.status(),
                            Set.of("ACTIVE", "DISABLED"), "状态", row.status()),
                    Timestamp.from(Instant.now()), tenantId, locationId);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("地点编码已存在：" + code);
        }
        audit(tenantId, "EAM_LOCATION_UPDATE", locationId, "修改存放地点 " + code);
        return requireLocationView(tenantId, locationId);
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<AssetSource> sources() {
        String tenantId = EamSupport.requireTenant();
        return jdbc.query("""
                SELECT id, code, name, source_type, status FROM eam_asset_source
                WHERE tenant_id = ? ORDER BY code
                """, EamRepository.SOURCE_MAPPER, tenantId).stream()
                .map(row -> new AssetSource(row.id(), row.code(), row.name(), row.sourceType(),
                        row.status()))
                .toList();
    }

    // ---------------------------------------------------------------- 资产查询

    public AssetPage assets(String keyword, String categoryId, String status, String departmentId,
                            String locationId, String page, String size) {
        String tenantId = EamSupport.requireTenant();
        int currentPage = EamSupport.page(page);
        int pageSize = EamSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(asset_no) LIKE ? OR LOWER(name) LIKE ? OR LOWER(spec) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (categoryId != null && !categoryId.isBlank()) {
            where.append(" AND category_id = ?");
            args.add(categoryId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND department_id = ?");
            args.add(departmentId.trim());
        }
        if (locationId != null && !locationId.isBlank()) {
            where.append(" AND location_id = ?");
            args.add(locationId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_asset" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Asset> items = jdbc.query("SELECT " + ASSET_COLUMNS + " FROM eam_asset" + where
                                + " ORDER BY asset_no LIMIT ? OFFSET ?",
                        EamRepository.ASSET_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toAsset(row, false))
                .toList();
        return new AssetPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为assetId 入参。
     *
     * @param assetId assetId 入参
     *
     * @return 明细
     */
    public AssetDetail detail(String assetId) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        return new AssetDetail(toAsset(row, true), timeline(assetId));
    }

    /**
     * 处理相关数据，入参依次为assetId 入参。
     *
     * @param assetId assetId 入参
     *
     * @return 相关数据
     */
    public List<TimelineEvent> timeline(String assetId) {
        String tenantId = EamSupport.requireTenant();
        requireAsset(tenantId, assetId);
        return jdbc.query("""
                        SELECT id, event_type, event_date, from_status, to_status, department_name,
                               custodian_name, location_name, counterpart, amount, operator,
                               remark, created_at
                        FROM eam_asset_event WHERE tenant_id = ? AND asset_id = ?
                        ORDER BY event_date, created_at, id
                        """, EamRepository.EVENT_MAPPER, tenantId, assetId).stream()
                .map(this::toEvent)
                .toList();
    }

    // ---------------------------------------------------------------- 购置入账

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Asset create(CreateAssetRequest request) {
        return createAsset(request, "PURCHASE", "购置入账，形成固定资产卡片");
    }

    /**
     * 盘点盘盈入账：以账外资产信息新建卡片，时间线记为盘盈而非购置。
     */
    @Transactional
    Asset createGain(String name, String spec, String categoryId, BigDecimal cost,
                     String locationId, String departmentId, String departmentName, String remark) {
        return createAsset(new CreateAssetRequest(null, name, categoryId, spec,
                LocalDate.now().toString(), cost, null, null, null, departmentId, departmentName,
                null, null, locationId, null, remark, null),
                "INVENTORY_GAIN", "盘点盘盈入账，形成固定资产卡片");
    }

    /**
     * 盘点盘亏核销：资产转入「盘亏待处置」，等待报废或追责处置。
     */
    @Transactional
    void confirmInventoryLoss(String assetId, String remark) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        if ("DISPOSED".equals(row.status())) {
            throw EamSupport.conflict("资产已处置，不能重复核销盘亏");
        }
        if ("LOST".equals(row.status())) {
            throw EamSupport.conflict("资产已核销盘亏，请勿重复处理");
        }
        jdbc.update("UPDATE eam_asset SET status = 'LOST', updated_at = ? WHERE tenant_id = ? AND id = ?",
                Timestamp.from(Instant.now()), tenantId, assetId);
        recordEvent(tenantId, assetId, "INVENTORY_LOSS", LocalDate.now(), row.status(), "LOST",
                row.departmentId(), row.departmentName(), row.custodianId(), row.custodianName(),
                row.locationId(), row.locationName(), null, row.netValue(),
                EamSupport.trimToNull(remark) == null ? "盘点盘亏核销，账实不符"
                        : remark.trim());
        audit(tenantId, "EAM_ASSET_INVENTORY_LOSS", assetId,
                "盘点盘亏核销 " + row.assetNo() + "，净值=" + row.netValue());
    }

    private Asset createAsset(CreateAssetRequest request, String eventType, String eventRemark) {
        String tenantId = EamSupport.requireTenant();
        CategoryRow category = requireCategory(tenantId, request.categoryId());
        String name = EamSupport.requireText(request.name(), "资产名称");
        LocalDate purchaseDate = EamSupport.date(request.purchaseDate(), "购置日期", null);
        if (purchaseDate == null) {
            throw ApiException.badRequest("购置日期不能为空");
        }
        BigDecimal originalCost = EamSupport.money(request.originalCost());
        if (originalCost.signum() <= 0) {
            throw ApiException.badRequest("资产原值必须大于 0");
        }
        String method = request.depreciationMethod() == null || request.depreciationMethod().isBlank()
                ? category.method()
                : EamSupport.enumValue(request.depreciationMethod(), EamSupport.METHODS, "折旧方法",
                category.method());
        int usefulLife = request.usefulLifeMonths() == null ? category.usefulLifeMonths()
                : EamSupport.intValue(request.usefulLifeMonths(), category.usefulLifeMonths(),
                "使用年限（月）", 1, 600);
        BigDecimal residualRate = request.residualRate() == null
                ? category.residualRate() : residualRate(request.residualRate(),
                category.residualRate());
        LocationRow location = request.locationId() == null || request.locationId().isBlank()
                ? null : requireLocation(tenantId, request.locationId());
        Optional<SourceRow> source = request.sourceId() == null || request.sourceId().isBlank()
                ? Optional.empty() : Optional.of(requireSource(tenantId, request.sourceId()));
        String id = EamSupport.id("ast");
        Timestamp now = Timestamp.from(Instant.now());
        String requestedNo = EamSupport.trimToNull(request.assetNo());
        String assetNo = requestedNo == null ? nextAssetNo(tenantId, purchaseDate.getYear()) : requestedNo;
        if (existsAssetNo(tenantId, assetNo)) {
            if (requestedNo != null) {
                throw EamSupport.conflict("资产编码已存在：" + requestedNo);
            }
            assetNo = nextAssetNo(tenantId, purchaseDate.getYear());
        }
        String departmentName = resolveDepartmentName(request.departmentId(),
                request.departmentName());
        try {
            jdbc.update("""
                    INSERT INTO eam_asset (id, tenant_id, asset_no, name, category_id, category_code,
                        category_name, spec, purchase_date, original_cost, residual_rate,
                        useful_life_months, depreciation_method, department_id, department_name,
                        custodian_id, custodian_name, location_id, location_name, source_id,
                        source_name, status, accumulated_depreciation, net_value,
                        depreciated_months, last_depreciation_period, disposed_at, dispose_type,
                        remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id, tenantId, assetNo, name, category.id(), category.code(), category.name(),
                    EamSupport.trimToNull(request.spec()), purchaseDate, originalCost, residualRate,
                    usefulLife, method, EamSupport.trimToNull(request.departmentId()), departmentName,
                    EamSupport.trimToNull(request.custodianId()),
                    EamSupport.trimToNull(request.custodianName()),
                    location == null ? null : location.id(),
                    location == null ? null : location.name(),
                    source.map(SourceRow::id).orElse(null),
                    source.map(SourceRow::name).orElse(null), "IDLE", EamSupport.ZERO,
                    originalCost, 0, null, null, null,
                    EamSupport.trimToNull(request.remark()), now, now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("资产编码已存在：" + assetNo);
        }
        if (request.accessories() != null) {
            for (AccessoryRequest accessory : request.accessories()) {
                insertAccessory(tenantId, id, accessory);
            }
        }
        recordEvent(tenantId, id, eventType, purchaseDate, null, "IDLE",
                EamSupport.trimToNull(request.departmentId()), departmentName, null, null,
                location == null ? null : location.id(), location == null ? null : location.name(),
                source.map(SourceRow::name).orElse(null), originalCost, eventRemark);
        audit(tenantId, "EAM_ASSET_CREATE", id,
                "购置入账 " + assetNo + " " + name + "，原值=" + originalCost);
        return toAsset(requireAsset(tenantId, id), true);
    }

    /**
     * 更新相关数据，入参依次为assetId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Asset update(String assetId, UpdateAssetRequest request) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        if ("DISPOSED".equals(row.status())) {
            throw EamSupport.conflict("已处置资产不允许修改");
        }
        CategoryRow category = request.categoryId() == null || request.categoryId().isBlank()
                ? null : requireCategory(tenantId, request.categoryId());
        String method = request.depreciationMethod() == null || request.depreciationMethod().isBlank()
                ? row.method()
                : EamSupport.enumValue(request.depreciationMethod(), EamSupport.METHODS, "折旧方法",
                row.method());
        int usefulLife = request.usefulLifeMonths() == null ? row.usefulLifeMonths()
                : EamSupport.intValue(request.usefulLifeMonths(), row.usefulLifeMonths(),
                "使用年限（月）", 1, 600);
        BigDecimal residualRate = request.residualRate() == null ? row.residualRate()
                : residualRate(request.residualRate(), row.residualRate());
        BigDecimal originalCost = request.originalCost() == null ? row.originalCost()
                : EamSupport.money(request.originalCost());
        if (originalCost.signum() <= 0) {
            throw ApiException.badRequest("资产原值必须大于 0");
        }
        if (originalCost.compareTo(row.accumulatedDepreciation()) < 0) {
            throw ApiException.unprocessable("原值不能小于已计提折旧 " + row.accumulatedDepreciation());
        }
        LocationRow location = request.locationId() == null ? null
                : EamSupport.trimToNull(request.locationId()) == null ? null
                : requireLocation(tenantId, request.locationId());
        Optional<SourceRow> source = request.sourceId() == null
                ? Optional.empty()
                : EamSupport.trimToNull(request.sourceId()) == null ? Optional.empty()
                : Optional.of(requireSource(tenantId, request.sourceId()));
        LocalDate purchaseDate = EamSupport.date(request.purchaseDate(), "购置日期", row.purchaseDate());
        String departmentId = request.departmentId() == null ? row.departmentId()
                : EamSupport.trimToNull(request.departmentId());
        String departmentName = request.departmentName() == null
                ? (request.departmentId() == null ? row.departmentName()
                : resolveDepartmentName(departmentId, null))
                : resolveDepartmentName(departmentId, request.departmentName());
        jdbc.update("""
                        UPDATE eam_asset SET name = ?, category_id = ?, category_code = ?,
                            category_name = ?, spec = ?, purchase_date = ?, original_cost = ?,
                            residual_rate = ?, useful_life_months = ?, depreciation_method = ?,
                            department_id = ?, department_name = ?, custodian_id = ?,
                            custodian_name = ?, location_id = ?, location_name = ?, source_id = ?,
                            source_name = ?, net_value = ?, remark = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                category == null ? row.categoryId() : category.id(),
                category == null ? row.categoryCode() : category.code(),
                category == null ? row.categoryName() : category.name(),
                request.spec() == null ? row.spec() : EamSupport.trimToNull(request.spec()),
                purchaseDate, originalCost, residualRate, usefulLife, method,
                departmentId, departmentName,
                request.custodianId() == null ? row.custodianId()
                        : EamSupport.trimToNull(request.custodianId()),
                request.custodianName() == null ? row.custodianName()
                        : EamSupport.trimToNull(request.custodianName()),
                location == null ? row.locationId() : location.id(),
                location == null ? row.locationName() : location.name(),
                source.isPresent() ? source.get().id() : row.sourceId(),
                source.isPresent() ? source.get().name() : row.sourceName(),
                originalCost.subtract(row.accumulatedDepreciation()),
                request.remark() == null ? row.remark() : EamSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, assetId);
        audit(tenantId, "EAM_ASSET_UPDATE", assetId, "修改资产卡片 " + row.assetNo());
        return toAsset(requireAsset(tenantId, assetId), true);
    }

    // ---------------------------------------------------------------- 生命周期

    /**
     * 处理相关数据，入参依次为assetId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Asset issue(String assetId, IssueRequest request) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        requireStatus(row, "IDLE", "领用");
        String departmentId = request.departmentId() == null || request.departmentId().isBlank()
                ? row.departmentId() : request.departmentId().trim();
        String departmentName = resolveDepartmentName(departmentId, request.departmentName());
        if (departmentName == null) {
            throw ApiException.badRequest("领用部门不能为空");
        }
        String custodianId = EamSupport.trimToNull(request.custodianId());
        String custodianName = EamSupport.trimToNull(request.custodianName());
        if (custodianName == null) {
            custodianName = EamSupport.operatorName();
        }
        LocationRow location = request.locationId() == null || request.locationId().isBlank()
                ? null : requireLocation(tenantId, request.locationId());
        jdbc.update("""
                        UPDATE eam_asset SET status = 'IN_USE', department_id = ?, department_name = ?,
                            custodian_id = ?, custodian_name = ?,
                            location_id = CASE WHEN CAST(? AS VARCHAR) IS NULL
                                THEN location_id ELSE CAST(? AS VARCHAR) END,
                            location_name = CASE WHEN CAST(? AS VARCHAR) IS NULL
                                THEN location_name ELSE CAST(? AS VARCHAR) END,
                            updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                departmentId, departmentName, custodianId, custodianName,
                location == null ? null : location.id(), location == null ? null : location.id(),
                location == null ? null : location.name(), location == null ? null : location.name(),
                Timestamp.from(Instant.now()), tenantId, assetId);
        recordEvent(tenantId, assetId, "ISSUE",
                EamSupport.date(request.date(), "领用日期", LocalDate.now()),
                row.status(), "IN_USE", departmentId, departmentName, custodianId, custodianName,
                location == null ? row.locationId() : location.id(),
                location == null ? row.locationName() : location.name(), null, null,
                EamSupport.trimToNull(request.remark()) == null ? "领用交付使用"
                        : request.remark().trim());
        audit(tenantId, "EAM_ASSET_ISSUE", assetId, "领用资产 " + row.assetNo() + "，部门=" + departmentName);
        return toAsset(requireAsset(tenantId, assetId), true);
    }

    /**
     * 处理相关数据，入参依次为assetId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Asset returnAsset(String assetId, ReturnRequest request) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        requireStatus(row, "IN_USE", "退库");
        LocationRow location = request.locationId() == null || request.locationId().isBlank()
                ? null : requireLocation(tenantId, request.locationId());
        jdbc.update("""
                        UPDATE eam_asset SET status = 'IDLE', custodian_id = NULL,
                            custodian_name = NULL,
                            location_id = CASE WHEN CAST(? AS VARCHAR) IS NULL
                                THEN location_id ELSE CAST(? AS VARCHAR) END,
                            location_name = CASE WHEN CAST(? AS VARCHAR) IS NULL
                                THEN location_name ELSE CAST(? AS VARCHAR) END,
                            updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                location == null ? null : location.id(), location == null ? null : location.id(),
                location == null ? null : location.name(), location == null ? null : location.name(),
                Timestamp.from(Instant.now()), tenantId, assetId);
        recordEvent(tenantId, assetId, "RETURN",
                EamSupport.date(request.date(), "退库日期", LocalDate.now()),
                row.status(), "IDLE", row.departmentId(), row.departmentName(), null, null,
                location == null ? row.locationId() : location.id(),
                location == null ? row.locationName() : location.name(), null, null,
                EamSupport.trimToNull(request.remark()) == null ? "退库入账"
                        : request.remark().trim());
        audit(tenantId, "EAM_ASSET_RETURN", assetId, "退库资产 " + row.assetNo());
        return toAsset(requireAsset(tenantId, assetId), true);
    }

    /**
     * 处理相关数据，入参依次为assetId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Asset transfer(String assetId, TransferRequest request) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        if (!"IN_USE".equals(row.status()) && !"IDLE".equals(row.status())) {
            throw EamSupport.conflict("只有在用或在库资产可以调拨，当前状态："
                    + EamSupport.statusLabel(row.status()));
        }
        String departmentId = EamSupport.trimToNull(request.departmentId());
        String departmentName = resolveDepartmentName(departmentId, request.departmentName());
        if (departmentName == null) {
            throw ApiException.badRequest("调入部门不能为空");
        }
        String custodianId = request.custodianId() == null ? row.custodianId()
                : EamSupport.trimToNull(request.custodianId());
        String custodianName = request.custodianName() == null ? row.custodianName()
                : EamSupport.trimToNull(request.custodianName());
        LocationRow location = request.locationId() == null || request.locationId().isBlank()
                ? null : requireLocation(tenantId, request.locationId());
        jdbc.update("""
                        UPDATE eam_asset SET department_id = ?, department_name = ?, custodian_id = ?,
                            custodian_name = ?,
                            location_id = CASE WHEN CAST(? AS VARCHAR) IS NULL
                                THEN location_id ELSE CAST(? AS VARCHAR) END,
                            location_name = CASE WHEN CAST(? AS VARCHAR) IS NULL
                                THEN location_name ELSE CAST(? AS VARCHAR) END,
                            updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                departmentId, departmentName, custodianId, custodianName,
                location == null ? null : location.id(), location == null ? null : location.id(),
                location == null ? null : location.name(), location == null ? null : location.name(),
                Timestamp.from(Instant.now()), tenantId, assetId);
        String counterpart = (row.departmentName() == null ? "" : row.departmentName() + " → ")
                + departmentName;
        recordEvent(tenantId, assetId, "TRANSFER",
                EamSupport.date(request.date(), "调拨日期", LocalDate.now()),
                row.status(), row.status(), departmentId, departmentName, custodianId, custodianName,
                location == null ? row.locationId() : location.id(),
                location == null ? row.locationName() : location.name(), counterpart, null,
                EamSupport.trimToNull(request.reason()) == null ? "跨部门调拨"
                        : request.reason().trim());
        audit(tenantId, "EAM_ASSET_TRANSFER", assetId,
                "调拨资产 " + row.assetNo() + "，" + counterpart);
        return toAsset(requireAsset(tenantId, assetId), true);
    }

    /**
     * 处理相关数据，入参依次为assetId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Asset borrow(String assetId, BorrowRequest request) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        if (!"IDLE".equals(row.status()) && !"IN_USE".equals(row.status())) {
            throw EamSupport.conflict("只有在用或在库资产可以借用，当前状态："
                    + EamSupport.statusLabel(row.status()));
        }
        String borrower = EamSupport.requireText(request.borrower(), "借用方");
        String borrowerDepartment = EamSupport.trimToNull(request.borrowerDepartment());
        jdbc.update("UPDATE eam_asset SET status = 'BORROWED', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", Timestamp.from(Instant.now()), tenantId, assetId);
        recordEvent(tenantId, assetId, "BORROW",
                EamSupport.date(request.date(), "借用日期", LocalDate.now()),
                row.status(), "BORROWED", row.departmentId(), row.departmentName(),
                row.custodianId(), row.custodianName(), row.locationId(), row.locationName(),
                borrowerDepartment == null ? borrower : borrower + "（" + borrowerDepartment + "）",
                null, EamSupport.trimToNull(request.remark()) == null ? "资产借出"
                        : request.remark().trim());
        audit(tenantId, "EAM_ASSET_BORROW", assetId, "借出资产 " + row.assetNo() + "，借用方=" + borrower);
        return toAsset(requireAsset(tenantId, assetId), true);
    }

    /**
     * 处理相关数据，入参依次为assetId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Asset giveBack(String assetId, GiveBackRequest request) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        requireStatus(row, "BORROWED", "归还");
        String nextStatus = row.custodianName() == null || row.custodianName().isBlank()
                ? "IDLE" : "IN_USE";
        jdbc.update("UPDATE eam_asset SET status = ?, updated_at = ? WHERE tenant_id = ? AND id = ?",
                nextStatus, Timestamp.from(Instant.now()), tenantId, assetId);
        recordEvent(tenantId, assetId, "GIVE_BACK",
                EamSupport.date(request.date(), "归还日期", LocalDate.now()),
                row.status(), nextStatus, row.departmentId(), row.departmentName(),
                row.custodianId(), row.custodianName(), row.locationId(), row.locationName(), null,
                null, EamSupport.trimToNull(request.remark()) == null ? "借用归还"
                        : request.remark().trim());
        audit(tenantId, "EAM_ASSET_GIVE_BACK", assetId, "归还资产 " + row.assetNo());
        return toAsset(requireAsset(tenantId, assetId), true);
    }

    /**
     * 处理相关数据，入参依次为assetId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Asset repair(String assetId, RepairRequest request) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        String action = EamSupport.enumValue(request.action(), Set.of("START", "FINISH"),
                "维修动作", "START");
        LocalDate eventDate = EamSupport.date(request.date(), "维修日期", LocalDate.now());
        String vendor = EamSupport.trimToNull(request.vendor());
        BigDecimal cost = EamSupport.money(request.cost());
        if ("START".equals(action)) {
            if (!"IN_USE".equals(row.status()) && !"IDLE".equals(row.status())) {
                throw EamSupport.conflict("只有在用或在库资产可以送修，当前状态："
                        + EamSupport.statusLabel(row.status()));
            }
            jdbc.update("UPDATE eam_asset SET status = 'REPAIRING', updated_at = ?"
                    + " WHERE tenant_id = ? AND id = ?", Timestamp.from(Instant.now()), tenantId, assetId);
            recordEvent(tenantId, assetId, "REPAIR_START", eventDate, row.status(), "REPAIRING",
                    row.departmentId(), row.departmentName(), row.custodianId(), row.custodianName(),
                    row.locationId(), row.locationName(), vendor, cost,
                    EamSupport.trimToNull(request.remark()) == null ? "送外维修"
                            : request.remark().trim());
            audit(tenantId, "EAM_ASSET_REPAIR_START", assetId, "送修资产 " + row.assetNo());
        } else {
            requireStatus(row, "REPAIRING", "维修完成");
            String nextStatus = row.custodianName() == null || row.custodianName().isBlank()
                    ? "IDLE" : "IN_USE";
            jdbc.update("UPDATE eam_asset SET status = ?, updated_at = ? WHERE tenant_id = ? AND id = ?",
                    nextStatus, Timestamp.from(Instant.now()), tenantId, assetId);
            recordEvent(tenantId, assetId, "REPAIR_FINISH", eventDate, row.status(), nextStatus,
                    row.departmentId(), row.departmentName(), row.custodianId(), row.custodianName(),
                    row.locationId(), row.locationName(), vendor, cost,
                    EamSupport.trimToNull(request.remark()) == null ? "维修完成验收"
                            : request.remark().trim());
            audit(tenantId, "EAM_ASSET_REPAIR_FINISH", assetId, "维修完成 " + row.assetNo());
        }
        return toAsset(requireAsset(tenantId, assetId), true);
    }

    /**
     * 处理相关数据，入参依次为assetId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Asset dispose(String assetId, DisposeRequest request) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        if ("DISPOSED".equals(row.status())) {
            throw EamSupport.conflict("资产已处置，不能重复处置");
        }
        String disposeType = EamSupport.enumValue(request.disposeType(), EamSupport.DISPOSE_TYPES,
                "处置方式", null);
        LocalDate disposeDate = EamSupport.date(request.disposeDate(), "处置日期", LocalDate.now());
        if (disposeDate.isBefore(row.purchaseDate())) {
            throw ApiException.badRequest("处置日期不能早于购置日期");
        }
        BigDecimal income = EamSupport.money(request.income());
        jdbc.update("""
                        UPDATE eam_asset SET status = 'DISPOSED', disposed_at = ?, dispose_type = ?,
                            updated_at = ? WHERE tenant_id = ? AND id = ?
                        """,
                disposeDate, disposeType, Timestamp.from(Instant.now()), tenantId, assetId);
        String reason = EamSupport.trimToNull(request.reason());
        recordEvent(tenantId, assetId, "DISPOSE", disposeDate, row.status(), "DISPOSED",
                row.departmentId(), row.departmentName(), row.custodianId(), row.custodianName(),
                row.locationId(), row.locationName(), disposeType, income,
                (reason == null ? "报废处置" : reason)
                        + "，处置收入=" + income + "，净值=" + row.netValue());
        audit(tenantId, "EAM_ASSET_DISPOSE", assetId,
                "处置资产 " + row.assetNo() + "，方式=" + disposeType + "，收入=" + income);
        return toAsset(requireAsset(tenantId, assetId), true);
    }

    // ---------------------------------------------------------------- 附属设备

    /**
     * 处理相关数据，入参依次为assetId 入参。
     *
     * @param assetId assetId 入参
     *
     * @return 相关数据
     */
    public List<Accessory> accessories(String assetId) {
        String tenantId = EamSupport.requireTenant();
        requireAsset(tenantId, assetId);
        return jdbc.query("""
                        SELECT id, name, spec, quantity, unit, amount, remark
                        FROM eam_asset_accessory WHERE tenant_id = ? AND asset_id = ? ORDER BY id
                        """, EamRepository.ACCESSORY_MAPPER, tenantId, assetId).stream()
                .map(row -> new Accessory(row.id(), row.name(), row.spec(), row.quantity(),
                        row.unit(), EamSupport.money(row.amount()), row.remark()))
                .toList();
    }

    /**
     * 新增相关数据，入参依次为assetId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Accessory addAccessory(String assetId, AccessoryRequest request) {
        String tenantId = EamSupport.requireTenant();
        AssetRow row = requireAsset(tenantId, assetId);
        if ("DISPOSED".equals(row.status())) {
            throw EamSupport.conflict("已处置资产不允许维护附属设备");
        }
        String id = insertAccessory(tenantId, assetId, request);
        audit(tenantId, "EAM_ACCESSORY_CREATE", assetId, "新增附属设备 " + request.name());
        return requireAccessoryView(tenantId, assetId, id);
    }

    /**
     * 更新相关数据，入参依次为assetId 入参、accessoryId 入参、请求体。
     *
     * @param assetId assetId 入参
     *
     * @param accessoryId accessoryId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Accessory updateAccessory(String assetId, String accessoryId, AccessoryRequest request) {
        String tenantId = EamSupport.requireTenant();
        requireAsset(tenantId, assetId);
        AccessoryRow row = requireAccessory(tenantId, assetId, accessoryId);
        jdbc.update("""
                        UPDATE eam_asset_accessory SET name = ?, spec = ?, quantity = ?, unit = ?,
                            amount = ?, remark = ?, updated_at = ?
                        WHERE tenant_id = ? AND asset_id = ? AND id = ?
                        """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.spec() == null ? row.spec() : EamSupport.trimToNull(request.spec()),
                request.quantity() == null ? row.quantity()
                        : EamSupport.intValue(request.quantity(), row.quantity(), "数量", 1, 9999),
                request.unit() == null ? row.unit() : EamSupport.trimToNull(request.unit()),
                request.amount() == null ? row.amount() : EamSupport.money(request.amount()),
                request.remark() == null ? row.remark() : EamSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, assetId, accessoryId);
        audit(tenantId, "EAM_ACCESSORY_UPDATE", assetId, "修改附属设备 " + accessoryId);
        return requireAccessoryView(tenantId, assetId, accessoryId);
    }

    /**
     * 删除相关数据，入参依次为assetId 入参、accessoryId 入参。
     *
     * @param assetId assetId 入参
     *
     * @param accessoryId accessoryId 入参
     */
    @Transactional
    public void deleteAccessory(String assetId, String accessoryId) {
        String tenantId = EamSupport.requireTenant();
        requireAsset(tenantId, assetId);
        requireAccessory(tenantId, assetId, accessoryId);
        jdbc.update("DELETE FROM eam_asset_accessory WHERE tenant_id = ? AND asset_id = ? AND id = ?",
                tenantId, assetId, accessoryId);
        audit(tenantId, "EAM_ACCESSORY_DELETE", assetId, "删除附属设备 " + accessoryId);
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    public MetaOptions metaOptions() {
        String tenantId = EamSupport.requireTenant();
        List<NamedRef> categories = jdbc.query("""
                        SELECT id, code, name FROM eam_asset_category
                        WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY sort_order, code
                        """, (rs, index) -> new NamedRef(rs.getString("id"), rs.getString("code"),
                        rs.getString("name")), tenantId);
        List<NamedRef> locations = jdbc.query("""
                        SELECT id, code, name FROM eam_location
                        WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY code
                        """, (rs, index) -> new NamedRef(rs.getString("id"), rs.getString("code"),
                        rs.getString("name")), tenantId);
        List<NamedRef> sources = jdbc.query("""
                        SELECT id, code, name FROM eam_asset_source
                        WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY code
                        """, (rs, index) -> new NamedRef(rs.getString("id"), rs.getString("code"),
                        rs.getString("name")), tenantId);
        List<NamedRef> departments = jdbc.query("""
                        SELECT DISTINCT department_id, department_name FROM eam_asset
                        WHERE tenant_id = ? AND department_id IS NOT NULL ORDER BY department_name
                        """, (rs, index) -> new NamedRef(rs.getString("department_id"),
                        rs.getString("department_id"), rs.getString("department_name")), tenantId);
        return new MetaOptions(categories, locations, sources, departments,
                List.of(new Option(EamSupport.METHOD_STRAIGHT_LINE, "直线法"),
                        new Option(EamSupport.METHOD_DOUBLE_DECLINING, "双倍余额递减法")),
                List.of(new Option("IDLE", "在库"), new Option("IN_USE", "在用"),
                        new Option("BORROWED", "借出"), new Option("REPAIRING", "维修中"),
                        new Option("LOST", "盘亏待处置"), new Option("DISPOSED", "已处置")),
                List.of(new Option("SCRAP", "报废清理"), new Option("SALE", "出售转让"),
                        new Option("TRANSFER_OUT", "无偿调出")),
                List.of(new Option("PURCHASE", "购置入账"), new Option("ISSUE", "领用"),
                        new Option("RETURN", "退库"), new Option("TRANSFER", "调拨"),
                        new Option("BORROW", "借用"), new Option("GIVE_BACK", "归还"),
                        new Option("REPAIR_START", "送修"), new Option("REPAIR_FINISH", "维修完成"),
                        new Option("DISPOSE", "报废处置"), new Option("INVENTORY_GAIN", "盘盈入账"),
                        new Option("INVENTORY_LOSS", "盘亏核销")),
                List.of(new Option("PENDING", "待盘点"), new Option("FOUND", "账实相符"),
                        new Option("MISSING", "盘亏"), new Option("SURPLUS", "盘盈")));
    }

    // ---------------------------------------------------------------- 内部

    AssetRow requireAssetRow(String tenantId, String assetId) {
        return requireAsset(tenantId, assetId);
    }

    private AssetRow requireAsset(String tenantId, String assetId) {
        return jdbc.query("SELECT " + ASSET_COLUMNS + " FROM eam_asset WHERE tenant_id = ? AND id = ?",
                        EamRepository.ASSET_MAPPER, tenantId, assetId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("资产不存在：" + assetId));
    }

    private CategoryRow requireCategory(String tenantId, String categoryId) {
        return jdbc.query("""
                        SELECT id, code, name, parent_id, depreciation_method, useful_life_months,
                               residual_rate, expense_account_code, accumulated_account_code,
                               status, sort_order, 0 AS asset_count
                        FROM eam_asset_category WHERE tenant_id = ? AND id = ?
                        """, EamRepository.CATEGORY_MAPPER, tenantId, categoryId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("资产分类不存在：" + categoryId));
    }

    private Category requireCategoryView(String tenantId, String categoryId) {
        return jdbc.query("""
                        SELECT c.id, c.code, c.name, c.parent_id, c.depreciation_method,
                               c.useful_life_months, c.residual_rate, c.expense_account_code,
                               c.accumulated_account_code, c.status, c.sort_order,
                               (SELECT COUNT(*) FROM eam_asset a
                                 WHERE a.tenant_id = c.tenant_id AND a.category_id = c.id) AS asset_count
                        FROM eam_asset_category c WHERE c.tenant_id = ? AND c.id = ?
                        """, EamRepository.CATEGORY_MAPPER, tenantId, categoryId).stream()
                .findFirst().map(this::toCategory)
                .orElseThrow(() -> ApiException.notFound("资产分类不存在：" + categoryId));
    }

    private LocationRow requireLocation(String tenantId, String locationId) {
        return jdbc.query("""
                        SELECT l.id, l.code, l.name, l.address, l.manager, l.status,
                               (SELECT COUNT(*) FROM eam_asset a
                                 WHERE a.tenant_id = l.tenant_id AND a.location_id = l.id) AS asset_count
                        FROM eam_location l WHERE l.tenant_id = ? AND l.id = ?
                        """, EamRepository.LOCATION_MAPPER, tenantId, locationId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("存放地点不存在：" + locationId));
    }

    private Location requireLocationView(String tenantId, String locationId) {
        LocationRow row = requireLocation(tenantId, locationId);
        return new Location(row.id(), row.code(), row.name(), row.address(), row.manager(),
                row.status(), row.assetCount());
    }

    private SourceRow requireSource(String tenantId, String sourceId) {
        return jdbc.query("""
                        SELECT id, code, name, source_type, status FROM eam_asset_source
                        WHERE tenant_id = ? AND id = ?
                        """, EamRepository.SOURCE_MAPPER, tenantId, sourceId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("资产来源不存在：" + sourceId));
    }

    private AccessoryRow requireAccessory(String tenantId, String assetId, String accessoryId) {
        return jdbc.query("""
                        SELECT id, name, spec, quantity, unit, amount, remark
                        FROM eam_asset_accessory WHERE tenant_id = ? AND asset_id = ? AND id = ?
                        """, EamRepository.ACCESSORY_MAPPER, tenantId, assetId, accessoryId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("附属设备不存在：" + accessoryId));
    }

    private Accessory requireAccessoryView(String tenantId, String assetId, String accessoryId) {
        AccessoryRow row = requireAccessory(tenantId, assetId, accessoryId);
        return new Accessory(row.id(), row.name(), row.spec(), row.quantity(), row.unit(),
                EamSupport.money(row.amount()), row.remark());
    }

    private String insertAccessory(String tenantId, String assetId, AccessoryRequest request) {
        String name = EamSupport.requireText(request.name(), "附属设备名称");
        String id = EamSupport.id("acc");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO eam_asset_accessory (id, tenant_id, asset_id, name, spec, quantity,
                            unit, amount, remark, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, assetId, name, EamSupport.trimToNull(request.spec()),
                EamSupport.intValue(request.quantity(), 1, "数量", 1, 9999),
                EamSupport.trimToNull(request.unit()), EamSupport.money(request.amount()),
                EamSupport.trimToNull(request.remark()), now, now);
        return id;
    }

    private void recordEvent(String tenantId, String assetId, String eventType, LocalDate eventDate,
                             String fromStatus, String toStatus, String departmentId,
                             String departmentName, String custodianId, String custodianName,
                             String locationId, String locationName, String counterpart,
                             BigDecimal amount, String remark) {
        jdbc.update("""
                        INSERT INTO eam_asset_event (id, tenant_id, asset_id, event_type, event_date,
                            from_status, to_status, department_id, department_name, custodian_id,
                            custodian_name, location_id, location_name, counterpart, amount, operator,
                            remark, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                EamSupport.id("ase"), tenantId, assetId, eventType, eventDate, fromStatus, toStatus,
                departmentId, departmentName, custodianId, custodianName, locationId, locationName,
                counterpart, amount, EamSupport.operatorName(), EamSupport.trimToNull(remark),
                Timestamp.from(Instant.now()));
    }

    private void requireStatus(AssetRow row, String expected, String action) {
        if (!expected.equals(row.status())) {
            throw EamSupport.conflict("只有状态为" + EamSupport.statusLabel(expected) + "的资产可以"
                    + action + "，当前状态：" + EamSupport.statusLabel(row.status()));
        }
    }

    private String resolveDepartmentName(String departmentId, String departmentName) {
        String name = EamSupport.trimToNull(departmentName);
        if (name != null) {
            return name;
        }
        String id = EamSupport.trimToNull(departmentId);
        if (id == null) {
            return null;
        }
        return jdbc.query("SELECT department_name FROM eam_asset"
                        + " WHERE tenant_id = ? AND department_id = ? AND department_name IS NOT NULL"
                        + " LIMIT 1",
                (rs, index) -> rs.getString("department_name"),
                EamSupport.requireTenant(), id).stream().findFirst().orElse(id);
    }

    private String nextAssetNo(String tenantId, int year) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_asset WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        String candidate = "FL-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsAssetNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "FL-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsAssetNo(String tenantId, String assetNo) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM eam_asset WHERE tenant_id = ? AND asset_no = ?",
                Integer.class, tenantId, assetNo);
        return count != null && count > 0;
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("IDLE", "IN_USE", "BORROWED", "REPAIRING", "LOST", "DISPOSED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM eam_asset WHERE tenant_id = ? GROUP BY status",
                rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private BigDecimal residualRate(BigDecimal value, BigDecimal fallback) {
        BigDecimal resolved = value == null ? fallback : value;
        if (resolved.compareTo(BigDecimal.ZERO) < 0
                || resolved.compareTo(BigDecimal.ONE) >= 0) {
            throw ApiException.badRequest("残值率取值范围为 0（含）到 1（不含）");
        }
        return resolved.setScale(4, RoundingMode.HALF_UP);
    }

    private Category toCategory(CategoryRow row) {
        return new Category(row.id(), row.code(), row.name(), row.parentId(), row.method(),
                EamSupport.methodLabel(row.method()), row.usefulLifeMonths(),
                row.residualRate().setScale(4, RoundingMode.HALF_UP),
                row.expenseAccountCode(), row.accumulatedAccountCode(), row.status(),
                row.sortOrder(), row.assetCount());
    }

    private Asset toAsset(AssetRow row, boolean withAccessories) {
        List<Accessory> accessories = withAccessories ? accessories(row.id()) : null;
        return new Asset(row.id(), row.assetNo(), row.name(), row.categoryId(), row.categoryCode(),
                row.categoryName(), row.spec(), EamRepository.localDateText(row.purchaseDate()),
                EamSupport.money(row.originalCost()),
                row.residualRate().setScale(4, RoundingMode.HALF_UP),
                row.usefulLifeMonths(), row.method(), EamSupport.methodLabel(row.method()),
                row.departmentId(), row.departmentName(), row.custodianId(), row.custodianName(),
                row.locationId(), row.locationName(), row.sourceId(), row.sourceName(),
                row.status(), EamSupport.statusLabel(row.status()),
                EamSupport.money(row.accumulatedDepreciation()), EamSupport.money(row.netValue()),
                row.depreciatedMonths(), row.lastDepreciationPeriod(),
                EamRepository.localDateText(row.disposedAt()), row.disposeType(), row.remark(),
                accessories, EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    private TimelineEvent toEvent(EventRow row) {
        return new TimelineEvent(row.id(), row.eventType(), EamSupport.eventLabel(row.eventType()),
                EamRepository.localDateText(row.eventDate()), row.fromStatus(), row.toStatus(),
                row.departmentName(), row.custodianName(), row.locationName(), row.counterpart(),
                row.amount() == null ? null : EamSupport.money(row.amount()), row.operator(),
                row.remark(), EamSupport.iso(row.createdAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "eam_asset", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
