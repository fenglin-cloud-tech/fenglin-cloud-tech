package com.fenglin.cloud.pay.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.pay.dao.PayRepository;
import com.fenglin.cloud.pay.dao.PayRepository.SalaryItemRow;
import com.fenglin.cloud.pay.dao.PayRepository.SocialConfigRow;
import com.fenglin.cloud.pay.dao.PayRepository.SpecialDeductionRow;
import com.fenglin.cloud.pay.dto.PayDtos.MetaOptions;
import com.fenglin.cloud.pay.dto.PayDtos.Option;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryItem;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryItemRequest;
import com.fenglin.cloud.pay.dto.PayDtos.SocialConfig;
import com.fenglin.cloud.pay.dto.PayDtos.SocialConfigRequest;
import com.fenglin.cloud.pay.dto.PayDtos.SpecialDeduction;
import com.fenglin.cloud.pay.dto.PayDtos.SpecialDeductionRequest;

/**
 * 薪酬主数据：薪资项目、社保公积金配置（城市/基数/比例）、专项附加扣除与元数据字典。
 */
@Service
public class PayMasterDataService {

    private static final String SALARY_ITEM_COLUMNS = """
            id, code, name, item_type, category, taxable, affects_social_base, default_amount,
            status, sort_order, created_at, updated_at
            """;

    private static final String SOCIAL_CONFIG_COLUMNS = """
            id, city, city_name, social_base_min, social_base_max, pension_employee_rate,
            pension_employer_rate, medical_employee_rate, medical_employer_rate,
            unemployment_employee_rate, unemployment_employer_rate, injury_employer_rate,
            maternity_employer_rate, housing_fund_base_min, housing_fund_base_max,
            housing_fund_employee_rate, housing_fund_employer_rate, effective_date, status,
            remark, created_at, updated_at
            """;

    private static final String SPECIAL_DEDUCTION_COLUMNS = """
            id, employee_id, employee_name, deduction_type, monthly_amount, start_month, end_month,
            status, remark, created_at, updated_at
            """;

    private static final List<Option> BANK_CODES = List.of(
            new Option("ICBC", "中国工商银行"), new Option("CCB", "中国建设银行"),
            new Option("ABC", "中国农业银行"), new Option("BOC", "中国银行"),
            new Option("CMB", "招商银行"), new Option("SPDB", "浦发银行"),
            new Option("CIB", "兴业银行"));

    private final JdbcTemplate jdbc;
    private final PayAudit audit;

    public PayMasterDataService(JdbcTemplate jdbc, PayAudit audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    public MetaOptions metaOptions() {
        String tenantId = PaySupport.requireTenant();
        List<SocialConfigRow> configs = jdbc.query("SELECT " + SOCIAL_CONFIG_COLUMNS
                + " FROM pay_social_config WHERE tenant_id = ? AND status = 'ACTIVE'"
                + " ORDER BY city", PayRepository.SOCIAL_CONFIG_MAPPER, tenantId);
        List<Option> cities = new ArrayList<>();
        for (SocialConfigRow config : configs) {
            cities.add(new Option(config.city(), config.cityName()));
        }
        String defaultCity = null;
        for (SocialConfigRow config : configs) {
            if ("SHANGHAI".equals(config.city())) {
                defaultCity = config.city();
                break;
            }
        }
        if (defaultCity == null && !configs.isEmpty()) {
            defaultCity = configs.get(0).city();
        }
        return new MetaOptions(
                List.of(new Option("EARNING", "收入项"), new Option("DEDUCTION", "扣减项")),
                List.of(new Option("BASIC", "基本工资"), new Option("ALLOWANCE", "津贴"),
                        new Option("BONUS", "奖金"), new Option("OVERTIME", "加班费"),
                        new Option("ATTENDANCE", "考勤扣减"), new Option("OTHER", "其他")),
                deductionTypes(),
                List.of(new Option("DRAFT", "草稿"), new Option("PENDING_APPROVAL", "待审批"),
                        new Option("APPROVED", "审批通过"), new Option("LOCKED", "已锁定")),
                cities, BANK_CODES, defaultCity, List.of(
                        "不超过 36,000 元：3%，速算扣除数 0",
                        "36,000-144,000 元：10%，速算扣除数 2,520",
                        "144,000-300,000 元：20%，速算扣除数 16,920",
                        "300,000-420,000 元：25%，速算扣除数 31,920",
                        "420,000-660,000 元：30%，速算扣除数 52,920",
                        "660,000-960,000 元：35%，速算扣除数 85,920",
                        "超过 960,000 元：45%，速算扣除数 181,920"));
    }

    /**
     * 处理扣款。
     *
     * @return 扣款
     */
    public static List<Option> deductionTypes() {
        return List.of(new Option("CHILDREN_EDUCATION", "子女教育"),
                new Option("CONTINUING_EDUCATION", "继续教育"),
                new Option("HOUSING_LOAN", "住房贷款利息"),
                new Option("HOUSING_RENT", "住房租金"),
                new Option("ELDERLY_CARE", "赡养老人"),
                new Option("INFANT_CARE", "婴幼儿照护"));
    }

    // ---------------------------------------------------------------- 薪资项目

    /**
     * 处理薪资，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 薪资
     */
    public List<SalaryItem> salaryItems(String keyword, String status) {
        String tenantId = PaySupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (PaySupport.trimToNull(keyword) != null) {
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (PaySupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        return jdbc.query("SELECT " + SALARY_ITEM_COLUMNS + " FROM pay_salary_item" + where
                                + " ORDER BY sort_order, code",
                        PayRepository.SALARY_ITEM_MAPPER, args.toArray()).stream()
                .map(this::toSalaryItem)
                .toList();
    }

    /**
     * 创建薪资项目，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 薪资项目
     */
    @Transactional
    public SalaryItem createSalaryItem(SalaryItemRequest request) {
        String tenantId = PaySupport.requireTenant();
        String code = PaySupport.requireText(request.code(), "薪资项目编码").toUpperCase();
        String name = PaySupport.requireText(request.name(), "薪资项目名称");
        String itemType = PaySupport.enumValue(request.itemType(), PaySupport.ITEM_TYPES,
                "薪资项目类型", "EARNING");
        String category = PaySupport.enumValue(request.category(), PaySupport.ITEM_CATEGORIES,
                "薪资项目分类", "OTHER");
        String id = PaySupport.id("psi");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pay_salary_item (id, tenant_id, code, name, item_type, category,
                        taxable, affects_social_base, default_amount, status, sort_order,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, code, name, itemType, category,
                    Boolean.TRUE.equals(request.taxable()),
                    Boolean.TRUE.equals(request.affectsSocialBase()),
                    PaySupport.money(request.defaultAmount()),
                    PaySupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"),
                            "薪资项目状态", "ACTIVE"),
                    PaySupport.intValue(request.sortOrder(), 100, "sortOrder", 0, 9999),
                    now, now);
        } catch (DuplicateKeyException ex) {
            throw PaySupport.conflict("薪资项目编码已存在：" + code);
        }
        audit.record("PAY_SALARY_ITEM_CREATE", "pay_salary_item", id,
                "新增薪资项目：" + code + "/" + name + "，类型=" + itemType);
        return salaryItem(tenantId, id);
    }

    /**
     * 更新薪资项目，入参依次为项目、请求体。
     *
     * @param itemId 项目
     *
     * @param request 请求体
     *
     * @return 薪资项目
     */
    @Transactional
    public SalaryItem updateSalaryItem(String itemId, SalaryItemRequest request) {
        String tenantId = PaySupport.requireTenant();
        SalaryItemRow row = requireSalaryItem(tenantId, itemId);
        jdbc.update("""
                UPDATE pay_salary_item SET name = ?, item_type = ?, category = ?, taxable = ?,
                    affects_social_base = ?, default_amount = ?, status = ?, sort_order = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.itemType() == null ? row.itemType()
                        : PaySupport.enumValue(request.itemType(), PaySupport.ITEM_TYPES,
                        "薪资项目类型", null),
                request.category() == null ? row.category()
                        : PaySupport.enumValue(request.category(), PaySupport.ITEM_CATEGORIES,
                        "薪资项目分类", null),
                request.taxable() == null ? row.taxable() : request.taxable(),
                request.affectsSocialBase() == null ? row.affectsSocialBase()
                        : request.affectsSocialBase(),
                request.defaultAmount() == null ? row.defaultAmount()
                        : PaySupport.money(request.defaultAmount()),
                request.status() == null ? row.status()
                        : PaySupport.enumValue(request.status(),
                        Set.of("ACTIVE", "DISABLED"), "薪资项目状态", null),
                request.sortOrder() == null ? row.sortOrder()
                        : PaySupport.intValue(request.sortOrder(), row.sortOrder(), "sortOrder",
                        0, 9999),
                Timestamp.from(Instant.now()), tenantId, itemId);
        audit.record("PAY_SALARY_ITEM_UPDATE", "pay_salary_item", itemId,
                "修改薪资项目：" + row.code());
        return salaryItem(tenantId, itemId);
    }

    private SalaryItem salaryItem(String tenantId, String itemId) {
        return jdbc.query("SELECT " + SALARY_ITEM_COLUMNS
                                + " FROM pay_salary_item WHERE tenant_id = ? AND id = ?",
                        PayRepository.SALARY_ITEM_MAPPER, tenantId, itemId).stream().findFirst()
                .map(this::toSalaryItem)
                .orElseThrow(() -> ApiException.notFound("薪资项目不存在：" + itemId));
    }

    private SalaryItemRow requireSalaryItem(String tenantId, String itemId) {
        return jdbc.query("SELECT " + SALARY_ITEM_COLUMNS
                                + " FROM pay_salary_item WHERE tenant_id = ? AND id = ?",
                        PayRepository.SALARY_ITEM_MAPPER, tenantId, itemId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("薪资项目不存在：" + itemId));
    }

    private SalaryItem toSalaryItem(SalaryItemRow row) {
        return new SalaryItem(row.id(), row.code(), row.name(), row.itemType(),
                PaySupport.itemTypeLabel(row.itemType()), row.category(),
                PaySupport.itemCategoryLabel(row.category()), row.taxable(),
                row.affectsSocialBase(), PaySupport.money(row.defaultAmount()), row.status(),
                row.sortOrder(), PaySupport.iso(row.createdAt()), PaySupport.iso(row.updatedAt()));
    }

    // ---------------------------------------------------------------- 社保公积金配置

    /**
     * 处理相关数据，入参依次为city 入参、状态。
     *
     * @param city city 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<SocialConfig> socialConfigs(String city, String status) {
        String tenantId = PaySupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (PaySupport.trimToNull(city) != null) {
            where.append(" AND city = ?");
            args.add(city.trim().toUpperCase());
        }
        if (PaySupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        return jdbc.query("SELECT " + SOCIAL_CONFIG_COLUMNS + " FROM pay_social_config" + where
                                + " ORDER BY city",
                        PayRepository.SOCIAL_CONFIG_MAPPER, args.toArray()).stream()
                .map(this::toSocialConfig)
                .toList();
    }

    /**
     * 创建配置，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 配置
     */
    @Transactional
    public SocialConfig createSocialConfig(SocialConfigRequest request) {
        String tenantId = PaySupport.requireTenant();
        String city = PaySupport.requireText(request.city(), "城市编码").toUpperCase();
        String id = PaySupport.id("psc");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pay_social_config (id, tenant_id, city, city_name, social_base_min,
                        social_base_max, pension_employee_rate, pension_employer_rate,
                        medical_employee_rate, medical_employer_rate, unemployment_employee_rate,
                        unemployment_employer_rate, injury_employer_rate, maternity_employer_rate,
                        housing_fund_base_min, housing_fund_base_max, housing_fund_employee_rate,
                        housing_fund_employer_rate, effective_date, status, remark, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, city, PaySupport.requireText(request.cityName(), "城市名称"),
                    PaySupport.money(request.socialBaseMin()),
                    PaySupport.money(request.socialBaseMax()),
                    PaySupport.rateValue(request.pensionEmployeeRate(), "养老个人比例", null),
                    PaySupport.rateValue(request.pensionEmployerRate(), "养老单位比例", null),
                    PaySupport.rateValue(request.medicalEmployeeRate(), "医疗个人比例", null),
                    PaySupport.rateValue(request.medicalEmployerRate(), "医疗单位比例", null),
                    PaySupport.rateValue(request.unemploymentEmployeeRate(), "失业个人比例", null),
                    PaySupport.rateValue(request.unemploymentEmployerRate(), "失业单位比例", null),
                    PaySupport.rateValue(request.injuryEmployerRate(), "工伤单位比例", null),
                    PaySupport.rateValue(request.maternityEmployerRate(), "生育单位比例", null),
                    PaySupport.money(request.housingFundBaseMin()),
                    PaySupport.money(request.housingFundBaseMax()),
                    PaySupport.rateValue(request.housingFundEmployeeRate(), "公积金个人比例", null),
                    PaySupport.rateValue(request.housingFundEmployerRate(), "公积金单位比例", null),
                    PaySupport.date(request.effectiveDate(), "生效日期", LocalDate.now()),
                    PaySupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"),
                            "配置状态", "ACTIVE"),
                    PaySupport.trimToNull(request.remark()), now, now);
        } catch (DuplicateKeyException ex) {
            throw PaySupport.conflict("该城市社保配置已存在：" + city);
        }
        audit.record("PAY_SOCIAL_CONFIG_CREATE", "pay_social_config", id,
                "新增社保公积金配置：" + city);
        return requireSocialConfig(tenantId, id);
    }

    /**
     * 更新配置，入参依次为配置、请求体。
     *
     * @param configId 配置
     *
     * @param request 请求体
     *
     * @return 配置
     */
    @Transactional
    public SocialConfig updateSocialConfig(String configId, SocialConfigRequest request) {
        String tenantId = PaySupport.requireTenant();
        SocialConfigRow row = requireSocialConfigRow(tenantId, configId);
        jdbc.update("""
                UPDATE pay_social_config SET city_name = ?, social_base_min = ?, social_base_max = ?,
                    pension_employee_rate = ?, pension_employer_rate = ?, medical_employee_rate = ?,
                    medical_employer_rate = ?, unemployment_employee_rate = ?,
                    unemployment_employer_rate = ?, injury_employer_rate = ?,
                    maternity_employer_rate = ?, housing_fund_base_min = ?,
                    housing_fund_base_max = ?, housing_fund_employee_rate = ?,
                    housing_fund_employer_rate = ?, effective_date = ?, status = ?, remark = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """,
                request.cityName() == null || request.cityName().isBlank() ? row.cityName()
                        : request.cityName().trim(),
                value(request.socialBaseMin(), row.socialBaseMin()),
                value(request.socialBaseMax(), row.socialBaseMax()),
                rateValue(request.pensionEmployeeRate(), row.pensionEmployeeRate()),
                rateValue(request.pensionEmployerRate(), row.pensionEmployerRate()),
                rateValue(request.medicalEmployeeRate(), row.medicalEmployeeRate()),
                rateValue(request.medicalEmployerRate(), row.medicalEmployerRate()),
                rateValue(request.unemploymentEmployeeRate(), row.unemploymentEmployeeRate()),
                rateValue(request.unemploymentEmployerRate(), row.unemploymentEmployerRate()),
                rateValue(request.injuryEmployerRate(), row.injuryEmployerRate()),
                rateValue(request.maternityEmployerRate(), row.maternityEmployerRate()),
                value(request.housingFundBaseMin(), row.housingFundBaseMin()),
                value(request.housingFundBaseMax(), row.housingFundBaseMax()),
                rateValue(request.housingFundEmployeeRate(), row.housingFundEmployeeRate()),
                rateValue(request.housingFundEmployerRate(), row.housingFundEmployerRate()),
                request.effectiveDate() == null ? row.effectiveDate()
                        : PaySupport.requireDate(request.effectiveDate(), "生效日期"),
                request.status() == null ? row.status()
                        : PaySupport.enumValue(request.status(),
                        Set.of("ACTIVE", "DISABLED"), "配置状态", null),
                request.remark() == null ? row.remark() : PaySupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, configId);
        audit.record("PAY_SOCIAL_CONFIG_UPDATE", "pay_social_config", configId,
                "修改社保公积金配置：" + row.city());
        return requireSocialConfig(tenantId, configId);
    }

    private BigDecimal value(BigDecimal value, BigDecimal fallback) {
        return value == null ? fallback : PaySupport.money(value);
    }

    private BigDecimal rateValue(BigDecimal value, BigDecimal fallback) {
        return value == null ? fallback : PaySupport.rate(value);
    }

    private SocialConfig requireSocialConfig(String tenantId, String configId) {
        return toSocialConfig(requireSocialConfigRow(tenantId, configId));
    }

    private SocialConfigRow requireSocialConfigRow(String tenantId, String configId) {
        return jdbc.query("SELECT " + SOCIAL_CONFIG_COLUMNS
                                + " FROM pay_social_config WHERE tenant_id = ? AND id = ?",
                        PayRepository.SOCIAL_CONFIG_MAPPER, tenantId, configId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("社保公积金配置不存在：" + configId));
    }

    /**
     * 按城市取生效配置；城市未配置时回退到该租户第一条启用配置。
     */
    SocialConfigRow requireConfig(String tenantId, String city) {
        List<SocialConfigRow> rows = jdbc.query("SELECT " + SOCIAL_CONFIG_COLUMNS
                        + " FROM pay_social_config WHERE tenant_id = ? AND status = 'ACTIVE'"
                        + " ORDER BY CASE WHEN city = ? THEN 0 ELSE 1 END, city",
                PayRepository.SOCIAL_CONFIG_MAPPER, tenantId,
                city == null ? "" : city.trim().toUpperCase());
        if (rows.isEmpty()) {
            throw ApiException.unprocessable("尚未配置社保公积金比例，请先在薪酬设置中维护城市配置");
        }
        return rows.get(0);
    }

    private SocialConfig toSocialConfig(SocialConfigRow row) {
        return new SocialConfig(row.id(), row.city(), row.cityName(),
                PaySupport.money(row.socialBaseMin()), PaySupport.money(row.socialBaseMax()),
                PaySupport.rate(row.pensionEmployeeRate()),
                PaySupport.rate(row.pensionEmployerRate()),
                PaySupport.rate(row.medicalEmployeeRate()),
                PaySupport.rate(row.medicalEmployerRate()),
                PaySupport.rate(row.unemploymentEmployeeRate()),
                PaySupport.rate(row.unemploymentEmployerRate()),
                PaySupport.rate(row.injuryEmployerRate()),
                PaySupport.rate(row.maternityEmployerRate()),
                PaySupport.money(row.housingFundBaseMin()),
                PaySupport.money(row.housingFundBaseMax()),
                PaySupport.rate(row.housingFundEmployeeRate()),
                PaySupport.rate(row.housingFundEmployerRate()),
                PaySupport.localDateText(row.effectiveDate()), row.status(), row.remark(),
                PaySupport.iso(row.createdAt()), PaySupport.iso(row.updatedAt()));
    }

    // ---------------------------------------------------------------- 专项附加扣除

    /**
     * 处理相关数据，入参依次为员工标识、periodNo 入参。
     *
     * @param employeeId 员工标识
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    public List<SpecialDeduction> specialDeductions(String employeeId, String periodNo) {
        String tenantId = PaySupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (PaySupport.trimToNull(employeeId) != null) {
            where.append(" AND employee_id = ?");
            args.add(employeeId.trim());
        }
        if (PaySupport.trimToNull(periodNo) != null) {
            where.append(" AND start_month <= ? AND (end_month IS NULL OR end_month >= ?)");
            args.add(periodNo.trim());
            args.add(periodNo.trim());
        }
        return jdbc.query("SELECT " + SPECIAL_DEDUCTION_COLUMNS
                                + " FROM pay_special_deduction" + where
                                + " ORDER BY employee_id, deduction_type",
                        PayRepository.SPECIAL_DEDUCTION_MAPPER, args.toArray()).stream()
                .map(this::toSpecialDeduction)
                .toList();
    }

    /**
     * 创建扣款，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 扣款
     */
    @Transactional
    public SpecialDeduction createSpecialDeduction(SpecialDeductionRequest request) {
        String tenantId = PaySupport.requireTenant();
        String employeeId = PaySupport.requireText(request.employeeId(), "员工 ID");
        String employeeName = PaySupport.requireText(request.employeeName(), "员工姓名");
        String deductionType = PaySupport.enumValue(request.deductionType(),
                PaySupport.DEDUCTION_TYPES, "专项附加扣除类型", null);
        String startMonth = PaySupport.month(request.startMonth(), "开始月份").toString();
        String endMonth = PaySupport.monthOrNull(request.endMonth(), "结束月份") == null
                ? null : PaySupport.month(request.endMonth(), "结束月份").toString();
        if (endMonth != null && endMonth.compareTo(startMonth) < 0) {
            throw ApiException.badRequest("结束月份不能早于开始月份");
        }
        String id = PaySupport.id("psd");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pay_special_deduction (id, tenant_id, employee_id, employee_name,
                    deduction_type, monthly_amount, start_month, end_month, status, remark,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, employeeId, employeeName, deductionType,
                PaySupport.amount(request.monthlyAmount(), "每月扣除金额", false), startMonth,
                endMonth, PaySupport.enumValue(request.status(),
                        Set.of("ACTIVE", "DISABLED"), "状态", "ACTIVE"),
                PaySupport.trimToNull(request.remark()), now, now);
        audit.record("PAY_SPECIAL_DEDUCTION_CREATE", "pay_special_deduction", id,
                "新增专项附加扣除：employeeId=" + employeeId + "，类型=" + deductionType);
        return specialDeduction(tenantId, id);
    }

    @Transactional
    public SpecialDeduction updateSpecialDeduction(String deductionId,
                                                   SpecialDeductionRequest request) {
        String tenantId = PaySupport.requireTenant();
        SpecialDeductionRow row = requireSpecialDeduction(tenantId, deductionId);
        jdbc.update("""
                UPDATE pay_special_deduction SET employee_name = ?, deduction_type = ?,
                    monthly_amount = ?, start_month = ?, end_month = ?, status = ?, remark = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """,
                request.employeeName() == null || request.employeeName().isBlank()
                        ? row.employeeName() : request.employeeName().trim(),
                request.deductionType() == null ? row.deductionType()
                        : PaySupport.enumValue(request.deductionType(),
                        PaySupport.DEDUCTION_TYPES, "专项附加扣除类型", null),
                request.monthlyAmount() == null ? row.monthlyAmount()
                        : PaySupport.amount(request.monthlyAmount(), "每月扣除金额", false),
                request.startMonth() == null ? row.startMonth()
                        : PaySupport.month(request.startMonth(), "开始月份").toString(),
                request.endMonth() == null ? row.endMonth()
                        : (PaySupport.trimToNull(request.endMonth()) == null ? null
                        : PaySupport.month(request.endMonth(), "结束月份").toString()),
                request.status() == null ? row.status()
                        : PaySupport.enumValue(request.status(),
                        Set.of("ACTIVE", "DISABLED"), "状态", null),
                request.remark() == null ? row.remark() : PaySupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, deductionId);
        audit.record("PAY_SPECIAL_DEDUCTION_UPDATE", "pay_special_deduction", deductionId,
                "修改专项附加扣除：employeeId=" + row.employeeId());
        return specialDeduction(tenantId, deductionId);
    }

    /**
     * 某员工在指定期间的专项附加扣除合计（仅启用且在有效期内的记录）。
     */
    BigDecimal specialDeductionTotal(String tenantId, String employeeId, String periodNo) {
        BigDecimal total = jdbc.queryForObject("""
                SELECT COALESCE(SUM(monthly_amount), 0) FROM pay_special_deduction
                WHERE tenant_id = ? AND employee_id = ? AND status = 'ACTIVE'
                  AND start_month <= ? AND (end_month IS NULL OR end_month >= ?)
                """, BigDecimal.class, tenantId, employeeId, periodNo, periodNo);
        return PaySupport.money(total);
    }

    private SpecialDeduction specialDeduction(String tenantId, String deductionId) {
        return jdbc.query("SELECT " + SPECIAL_DEDUCTION_COLUMNS
                                + " FROM pay_special_deduction WHERE tenant_id = ? AND id = ?",
                        PayRepository.SPECIAL_DEDUCTION_MAPPER, tenantId, deductionId).stream()
                .findFirst().map(this::toSpecialDeduction)
                .orElseThrow(() -> ApiException.notFound("专项附加扣除不存在：" + deductionId));
    }

    private SpecialDeductionRow requireSpecialDeduction(String tenantId, String deductionId) {
        return jdbc.query("SELECT " + SPECIAL_DEDUCTION_COLUMNS
                                + " FROM pay_special_deduction WHERE tenant_id = ? AND id = ?",
                        PayRepository.SPECIAL_DEDUCTION_MAPPER, tenantId, deductionId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("专项附加扣除不存在：" + deductionId));
    }

    private SpecialDeduction toSpecialDeduction(SpecialDeductionRow row) {
        return new SpecialDeduction(row.id(), row.employeeId(), row.employeeName(),
                row.deductionType(), PaySupport.deductionTypeLabel(row.deductionType()),
                PaySupport.money(row.monthlyAmount()), row.startMonth(), row.endMonth(),
                row.status(), row.remark(), PaySupport.iso(row.createdAt()),
                PaySupport.iso(row.updatedAt()));
    }
}
