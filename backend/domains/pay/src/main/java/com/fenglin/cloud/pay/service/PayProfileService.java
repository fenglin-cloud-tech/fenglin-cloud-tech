package com.fenglin.cloud.pay.service;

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
import com.fenglin.cloud.pay.dao.PayRepository.ProfileRow;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryProfile;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryProfilePage;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryProfileRequest;

/**
 * 员工薪资档案：基本工资、津贴、奖金、其他扣款、社保城市与缴费基数、银行代发账户。
 * 每名员工在同一租户内只保留一份生效档案，算薪按档案在职状态拉取。
 */
@Service
public class PayProfileService {

    private static final String PROFILE_COLUMNS = """
            id, employee_id, employee_no, employee_name, department_id, department_name,
            legal_entity_id, base_salary, allowance_amount, bonus_amount, other_deduction,
            social_city, social_base, housing_fund_base, bank_name, bank_account_name,
            bank_account_no, effective_date, status, remark, created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final PayAudit audit;

    public PayProfileService(JdbcTemplate jdbc, PayAudit audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public SalaryProfilePage profiles(String keyword, String departmentId, String status,
                                      String page, String size) {
        String tenantId = PaySupport.requireTenant();
        int currentPage = PaySupport.page(page);
        int pageSize = PaySupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (PaySupport.trimToNull(keyword) != null) {
            where.append(" AND (LOWER(employee_no) LIKE ? OR LOWER(employee_name) LIKE ?"
                    + " OR LOWER(employee_id) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (PaySupport.trimToNull(departmentId) != null) {
            where.append(" AND department_id = ?");
            args.add(departmentId.trim());
        }
        if (PaySupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM pay_salary_profile" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<SalaryProfile> items = jdbc.query("SELECT " + PROFILE_COLUMNS
                                + " FROM pay_salary_profile" + where
                                + " ORDER BY employee_no LIMIT ? OFFSET ?",
                        PayRepository.PROFILE_MAPPER, pageArgs.toArray()).stream()
                .map(this::toProfile)
                .toList();
        return new SalaryProfilePage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理档案，入参依次为档案。
     *
     * @param profileId 档案
     *
     * @return 档案
     */
    public SalaryProfile profile(String profileId) {
        String tenantId = PaySupport.requireTenant();
        return toProfile(requireProfile(tenantId, profileId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public SalaryProfile create(SalaryProfileRequest request) {
        String tenantId = PaySupport.requireTenant();
        String employeeId = PaySupport.requireText(request.employeeId(), "员工 ID");
        String city = PaySupport.requireText(request.socialCity(), "社保缴纳城市").toUpperCase();
        String id = PaySupport.id("psp");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pay_salary_profile (id, tenant_id, employee_id, employee_no,
                        employee_name, department_id, department_name, legal_entity_id, base_salary,
                        allowance_amount, bonus_amount, other_deduction, social_city, social_base,
                        housing_fund_base, bank_name, bank_account_name, bank_account_no,
                        effective_date, status, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, employeeId,
                    PaySupport.requireText(request.employeeNo(), "员工工号"),
                    PaySupport.requireText(request.employeeName(), "员工姓名"),
                    PaySupport.trimToNull(request.departmentId()),
                    PaySupport.trimToNull(request.departmentName()),
                    PaySupport.trimToNull(request.legalEntityId()),
                    PaySupport.amount(request.baseSalary(), "基本工资", false),
                    PaySupport.money(request.allowanceAmount()),
                    PaySupport.money(request.bonusAmount()),
                    PaySupport.money(request.otherDeduction()), city,
                    request.socialBase() == null ? null
                            : PaySupport.amount(request.socialBase(), "社保基数", true),
                    request.housingFundBase() == null ? null
                            : PaySupport.amount(request.housingFundBase(), "公积金基数", true),
                    PaySupport.trimToNull(request.bankName()),
                    PaySupport.trimToNull(request.bankAccountName()),
                    PaySupport.trimToNull(request.bankAccountNo()),
                    PaySupport.date(request.effectiveDate(), "生效日期", LocalDate.now()),
                    PaySupport.enumValue(request.status(), Set.of("ACTIVE", "DISABLED"),
                            "档案状态", "ACTIVE"),
                    PaySupport.trimToNull(request.remark()), now, now);
        } catch (DuplicateKeyException ex) {
            throw PaySupport.conflict("该员工薪资档案已存在：" + employeeId);
        }
        audit.record("PAY_SALARY_PROFILE_CREATE", "pay_salary_profile", id,
                "新增薪资档案：employeeId=" + employeeId + "，城市=" + city
                        + "，基本工资=" + request.baseSalary());
        return toProfile(requireProfile(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为档案、请求体。
     *
     * @param profileId 档案
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public SalaryProfile update(String profileId, SalaryProfileRequest request) {
        String tenantId = PaySupport.requireTenant();
        ProfileRow row = requireProfile(tenantId, profileId);
        jdbc.update("""
                UPDATE pay_salary_profile SET employee_no = ?, employee_name = ?, department_id = ?,
                    department_name = ?, legal_entity_id = ?, base_salary = ?, allowance_amount = ?,
                    bonus_amount = ?, other_deduction = ?, social_city = ?, social_base = ?,
                    housing_fund_base = ?, bank_name = ?, bank_account_name = ?, bank_account_no = ?,
                    effective_date = ?, status = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                request.employeeNo() == null || request.employeeNo().isBlank() ? row.employeeNo()
                        : request.employeeNo().trim(),
                request.employeeName() == null || request.employeeName().isBlank()
                        ? row.employeeName() : request.employeeName().trim(),
                request.departmentId() == null ? row.departmentId()
                        : PaySupport.trimToNull(request.departmentId()),
                request.departmentName() == null ? row.departmentName()
                        : PaySupport.trimToNull(request.departmentName()),
                request.legalEntityId() == null ? row.legalEntityId()
                        : PaySupport.trimToNull(request.legalEntityId()),
                request.baseSalary() == null ? row.baseSalary()
                        : PaySupport.amount(request.baseSalary(), "基本工资", false),
                request.allowanceAmount() == null ? row.allowanceAmount()
                        : PaySupport.money(request.allowanceAmount()),
                request.bonusAmount() == null ? row.bonusAmount()
                        : PaySupport.money(request.bonusAmount()),
                request.otherDeduction() == null ? row.otherDeduction()
                        : PaySupport.money(request.otherDeduction()),
                request.socialCity() == null || request.socialCity().isBlank() ? row.socialCity()
                        : request.socialCity().trim().toUpperCase(),
                request.socialBase() == null ? row.socialBase()
                        : PaySupport.amount(request.socialBase(), "社保基数", true),
                request.housingFundBase() == null ? row.housingFundBase()
                        : PaySupport.amount(request.housingFundBase(), "公积金基数", true),
                request.bankName() == null ? row.bankName()
                        : PaySupport.trimToNull(request.bankName()),
                request.bankAccountName() == null ? row.bankAccountName()
                        : PaySupport.trimToNull(request.bankAccountName()),
                request.bankAccountNo() == null ? row.bankAccountNo()
                        : PaySupport.trimToNull(request.bankAccountNo()),
                request.effectiveDate() == null ? row.effectiveDate()
                        : PaySupport.requireDate(request.effectiveDate(), "生效日期"),
                request.status() == null ? row.status()
                        : PaySupport.enumValue(request.status(),
                        Set.of("ACTIVE", "DISABLED"), "档案状态", null),
                request.remark() == null ? row.remark() : PaySupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, profileId);
        audit.record("PAY_SALARY_PROFILE_UPDATE", "pay_salary_profile", profileId,
                "修改薪资档案：employeeId=" + row.employeeId());
        return toProfile(requireProfile(tenantId, profileId));
    }

    ProfileRow requireProfile(String tenantId, String profileId) {
        return jdbc.query("SELECT " + PROFILE_COLUMNS
                                + " FROM pay_salary_profile WHERE tenant_id = ? AND id = ?",
                        PayRepository.PROFILE_MAPPER, tenantId, profileId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("员工薪资档案不存在：" + profileId));
    }

    /**
     * 算薪范围：租户内全部启用档案（对应在职且有薪资档案的员工）。
     */
    List<ProfileRow> activeProfiles(String tenantId) {
        return jdbc.query("SELECT " + PROFILE_COLUMNS
                        + " FROM pay_salary_profile WHERE tenant_id = ? AND status = 'ACTIVE'"
                        + " ORDER BY employee_no", PayRepository.PROFILE_MAPPER, tenantId);
    }

    private SalaryProfile toProfile(ProfileRow row) {
        return new SalaryProfile(row.id(), row.employeeId(), row.employeeNo(), row.employeeName(),
                row.departmentId(), row.departmentName(), row.legalEntityId(),
                PaySupport.money(row.baseSalary()), PaySupport.money(row.allowanceAmount()),
                PaySupport.money(row.bonusAmount()), PaySupport.money(row.otherDeduction()),
                row.socialCity(), cityName(row.socialCity()),
                row.socialBase() == null ? null : PaySupport.money(row.socialBase()),
                row.housingFundBase() == null ? null : PaySupport.money(row.housingFundBase()),
                row.bankName(), row.bankAccountName(), row.bankAccountNo(),
                PaySupport.localDateText(row.effectiveDate()), row.status(), row.remark(),
                PaySupport.iso(row.createdAt()), PaySupport.iso(row.updatedAt()));
    }

    private String cityName(String city) {
        return switch (city == null ? "" : city) {
            case "SHANGHAI" -> "上海";
            case "BEIJING" -> "北京";
            case "SHENZHEN" -> "深圳";
            default -> city;
        };
    }
}
