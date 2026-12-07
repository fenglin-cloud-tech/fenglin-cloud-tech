package com.fenglin.talent.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 薪酬：薪资项 / 周期 / 核算明细 / 发放单访问。
 * 周期与发放单状态流转均带前置状态条件，避免并发下越权流转。
 */
@Mapper
public interface PayrollMapper {

    // ---------- 薪资项 ----------

    @Select("""
            SELECT id AS "id", item_code AS "itemCode", item_name AS "itemName", item_type AS "itemType",
                   calc_type AS "calcType", amount AS "amount", taxable AS "taxable", sort_no AS "sortNo",
                   item_status AS "itemStatus", version AS "version"
            FROM fenglin_talent.talent_pay_item
            WHERE tenant_id = #{tenantId} AND deleted = 0
            ORDER BY sort_no, id
            """)
    List<Map<String, Object>> listItems(@Param("tenantId") long tenantId);

    @Select("""
            SELECT id AS "id", item_code AS "itemCode", item_name AS "itemName", item_type AS "itemType",
                   calc_type AS "calcType", amount AS "amount", taxable AS "taxable", sort_no AS "sortNo",
                   item_status AS "itemStatus", version AS "version"
            FROM fenglin_talent.talent_pay_item
            WHERE tenant_id = #{tenantId} AND item_code = #{code} AND deleted = 0
            """)
    Map<String, Object> findItemByCode(@Param("tenantId") long tenantId, @Param("code") String code);

    @Insert("""
            INSERT INTO fenglin_talent.talent_pay_item
                (id, tenant_id, item_code, item_name, item_type, calc_type, amount, taxable, sort_no,
                 item_status, remark, created_by)
            VALUES (#{id}, #{tenantId}, #{itemCode}, #{itemName}, #{itemType}, #{calcType}, #{amount},
                    #{taxable}, #{sortNo}, #{itemStatus}, #{remark}, #{userId})
            """)
    void insertItem(@Param("id") long id, @Param("tenantId") long tenantId, @Param("itemCode") String itemCode,
                    @Param("itemName") String itemName, @Param("itemType") String itemType,
                    @Param("calcType") String calcType, @Param("amount") BigDecimal amount,
                    @Param("taxable") int taxable, @Param("sortNo") int sortNo,
                    @Param("itemStatus") String itemStatus, @Param("remark") String remark,
                    @Param("userId") long userId);

    // ---------- 薪资周期 ----------

    @Select("""
            SELECT id AS "id", period_code AS "periodCode",
                   to_char(start_date, 'YYYY-MM-DD') AS "startDate",
                   to_char(end_date, 'YYYY-MM-DD') AS "endDate",
                   to_char(pay_date, 'YYYY-MM-DD') AS "payDate",
                   period_status AS "periodStatus", employee_count AS "employeeCount",
                   gross_total AS "grossTotal", net_total AS "netTotal", version AS "version"
            FROM fenglin_talent.talent_pay_period
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    Map<String, Object> findPeriod(@Param("tenantId") long tenantId, @Param("id") long id);

    @Select("""
            SELECT id AS "id" FROM fenglin_talent.talent_pay_period
            WHERE tenant_id = #{tenantId} AND period_code = #{code} AND deleted = 0
            """)
    Map<String, Object> findPeriodByCode(@Param("tenantId") long tenantId, @Param("code") String code);

    @Insert("""
            INSERT INTO fenglin_talent.talent_pay_period
                (id, tenant_id, period_code, start_date, end_date, pay_date, period_status, created_by)
            VALUES (#{id}, #{tenantId}, #{periodCode}, #{startDate}, #{endDate}, #{payDate}, 'DRAFT', #{userId})
            """)
    void insertPeriod(@Param("id") long id, @Param("tenantId") long tenantId,
                      @Param("periodCode") String periodCode, @Param("startDate") LocalDate startDate,
                      @Param("endDate") LocalDate endDate, @Param("payDate") LocalDate payDate,
                      @Param("userId") long userId);

    @Update("""
            UPDATE fenglin_talent.talent_pay_period
            SET period_status = 'CALCULATED', employee_count = #{employeeCount}, gross_total = #{grossTotal},
                net_total = #{netTotal}, updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND period_status = #{expected} AND deleted = 0
            """)
    int updateCalculated(@Param("tenantId") long tenantId, @Param("id") long id,
                         @Param("expected") String expectedStatus, @Param("employeeCount") int employeeCount,
                         @Param("grossTotal") BigDecimal grossTotal, @Param("netTotal") BigDecimal netTotal,
                         @Param("userId") long userId);

    @Update("""
            UPDATE fenglin_talent.talent_pay_period
            SET period_status = #{status}, updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND period_status = #{expected} AND deleted = 0
            """)
    int updatePeriodStatus(@Param("tenantId") long tenantId, @Param("id") long id,
                           @Param("expected") String expectedStatus, @Param("status") String status,
                           @Param("userId") long userId);

    @Select("""
            <script>
            SELECT id AS "id", period_code AS "periodCode",
                   to_char(start_date, 'YYYY-MM-DD') AS "startDate",
                   to_char(end_date, 'YYYY-MM-DD') AS "endDate",
                   to_char(pay_date, 'YYYY-MM-DD') AS "payDate",
                   period_status AS "periodStatus", employee_count AS "employeeCount",
                   gross_total AS "grossTotal", net_total AS "netTotal", version AS "version"
            FROM fenglin_talent.talent_pay_period
            WHERE tenant_id = #{tenantId} AND deleted = 0
            ORDER BY period_code DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Map<String, Object>> listPeriods(@Param("tenantId") long tenantId,
                                          @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(1) FROM fenglin_talent.talent_pay_period
            WHERE tenant_id = #{tenantId} AND deleted = 0
            """)
    long countPeriods(@Param("tenantId") long tenantId);

    // ---------- 核算 ----------

    @Select("""
            <script>
            SELECT id AS "id", name AS "name", coalesce(base_salary, 0) AS "baseSalary",
                   hire_date AS "hireDate"
            FROM fenglin_talent.talent_employee
            WHERE tenant_id = #{tenantId} AND deleted = 0
              AND emp_status IN ('ACTIVE', 'PROBATION')
              AND hire_date &lt;= #{endDate}
              AND (leave_date IS NULL OR leave_date &gt;= #{startDate})
            ORDER BY id
            </script>
            """)
    List<Map<String, Object>> employeesForPeriod(@Param("tenantId") long tenantId,
                                                 @Param("startDate") LocalDate startDate,
                                                 @Param("endDate") LocalDate endDate);

    /** 同一纳税年度、本期之前已核算的累计应税收入与累计已预扣税额。 */
    @Select("""
            SELECT coalesce(sum(r.taxable_income), 0) AS "priorTaxable",
                   coalesce(sum(r.tax_amount), 0) AS "priorTax"
              FROM fenglin_talent.talent_payroll_record r
              JOIN fenglin_talent.talent_pay_period p
                ON p.id = r.period_id AND p.tenant_id = r.tenant_id AND p.deleted = 0
             WHERE r.tenant_id = #{tenantId} AND r.employee_id = #{employeeId} AND r.deleted = 0
               AND r.period_id <> #{periodId}
               AND extract(year FROM p.start_date) = #{taxYear}
               AND p.start_date < #{periodStart}
            """)
    Map<String, Object> priorCumulative(@Param("tenantId") long tenantId,
                                        @Param("employeeId") long employeeId,
                                        @Param("periodId") long periodId,
                                        @Param("taxYear") int taxYear,
                                        @Param("periodStart") LocalDate periodStart);

    @Update("""
            UPDATE fenglin_talent.talent_payroll_record
            SET deleted = 1, updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND period_id = #{periodId} AND deleted = 0
            """)
    int deleteRecords(@Param("tenantId") long tenantId, @Param("periodId") long periodId,
                      @Param("userId") long userId);

    @Insert("""
            INSERT INTO fenglin_talent.talent_payroll_record
                (id, tenant_id, period_id, employee_id, base_salary, earning_total, deduction_total,
                 gross_pay, net_pay, taxable_income, tax_amount, calc_detail, rec_status, created_by)
            VALUES (#{id}, #{tenantId}, #{periodId}, #{employeeId}, #{baseSalary}, #{earningTotal},
                    #{deductionTotal}, #{grossPay}, #{netPay}, #{taxableIncome}, #{taxAmount},
                    CAST(#{calcDetail} AS jsonb), 'CALCULATED', #{userId})
            """)
    void insertRecord(@Param("id") long id, @Param("tenantId") long tenantId, @Param("periodId") long periodId,
                      @Param("employeeId") long employeeId, @Param("baseSalary") BigDecimal baseSalary,
                      @Param("earningTotal") BigDecimal earningTotal,
                      @Param("deductionTotal") BigDecimal deductionTotal,
                      @Param("grossPay") BigDecimal grossPay, @Param("netPay") BigDecimal netPay,
                      @Param("taxableIncome") BigDecimal taxableIncome, @Param("taxAmount") BigDecimal taxAmount,
                      @Param("calcDetail") String calcDetail, @Param("userId") long userId);

    @Select("""
            SELECT r.id AS "id", r.period_id AS "periodId", r.employee_id AS "employeeId",
                   e.name AS "employeeName", r.base_salary AS "baseSalary", r.earning_total AS "earningTotal",
                   r.deduction_total AS "deductionTotal", r.gross_pay AS "grossPay", r.net_pay AS "netPay",
                   r.taxable_income AS "taxableIncome", r.tax_amount AS "taxAmount",
                   r.rec_status AS "recStatus"
            FROM fenglin_talent.talent_payroll_record r
            LEFT JOIN fenglin_talent.talent_employee e ON e.id = r.employee_id AND e.tenant_id = r.tenant_id
                AND e.deleted = 0
            WHERE r.tenant_id = #{tenantId} AND r.period_id = #{periodId} AND r.deleted = 0
            ORDER BY r.employee_id
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<Map<String, Object>> listRecords(@Param("tenantId") long tenantId, @Param("periodId") long periodId,
                                          @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(1) FROM fenglin_talent.talent_payroll_record
            WHERE tenant_id = #{tenantId} AND period_id = #{periodId} AND deleted = 0
            """)
    long countRecords(@Param("tenantId") long tenantId, @Param("periodId") long periodId);

    /** 员工自助：只按 tenantId + employeeId（来自令牌）查询，不接受调用方指定他人。 */
    @Select("""
            <script>
            SELECT r.id AS "id", r.period_id AS "periodId", p.period_code AS "periodCode",
                   p.pay_date AS "payDate", r.employee_id AS "employeeId", e.name AS "employeeName",
                   r.base_salary AS "baseSalary", r.earning_total AS "earningTotal",
                   r.deduction_total AS "deductionTotal", r.gross_pay AS "grossPay", r.net_pay AS "netPay",
                   r.taxable_income AS "taxableIncome", r.tax_amount AS "taxAmount",
                   r.rec_status AS "recStatus"
              FROM fenglin_talent.talent_payroll_record r
              JOIN fenglin_talent.talent_pay_period p
                ON p.id = r.period_id AND p.tenant_id = r.tenant_id AND p.deleted = 0
              LEFT JOIN fenglin_talent.talent_employee e
                ON e.id = r.employee_id AND e.tenant_id = r.tenant_id AND e.deleted = 0
             WHERE r.tenant_id = #{tenantId} AND r.employee_id = #{employeeId} AND r.deleted = 0
            <if test="periodId != null"> AND r.period_id = #{periodId} </if>
             ORDER BY p.start_date DESC, r.id DESC
             LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Map<String, Object>> listMySlipRecords(@Param("tenantId") long tenantId,
                                                @Param("employeeId") long employeeId,
                                                @Param("periodId") Long periodId,
                                                @Param("limit") int limit,
                                                @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(1)
              FROM fenglin_talent.talent_payroll_record r
             WHERE r.tenant_id = #{tenantId} AND r.employee_id = #{employeeId} AND r.deleted = 0
            <if test="periodId != null"> AND r.period_id = #{periodId} </if>
            </script>
            """)
    long countMySlipRecords(@Param("tenantId") long tenantId, @Param("employeeId") long employeeId,
                            @Param("periodId") Long periodId);

    /** 员工自助单条工资条：tenantId + employeeId 双重约束，确保只能下载本人工资条。 */
    @Select("""
            SELECT r.id AS "id", r.period_id AS "periodId", p.period_code AS "periodCode",
                   p.start_date AS "startDate", p.end_date AS "endDate", p.pay_date AS "payDate",
                   r.employee_id AS "employeeId", e.name AS "employeeName",
                   r.base_salary AS "baseSalary", r.earning_total AS "earningTotal",
                   r.deduction_total AS "deductionTotal", r.gross_pay AS "grossPay", r.net_pay AS "netPay",
                   r.taxable_income AS "taxableIncome", r.tax_amount AS "taxAmount",
                   r.rec_status AS "recStatus"
              FROM fenglin_talent.talent_payroll_record r
              JOIN fenglin_talent.talent_pay_period p
                ON p.id = r.period_id AND p.tenant_id = r.tenant_id AND p.deleted = 0
              LEFT JOIN fenglin_talent.talent_employee e
                ON e.id = r.employee_id AND e.tenant_id = r.tenant_id AND e.deleted = 0
             WHERE r.tenant_id = #{tenantId} AND r.employee_id = #{employeeId}
               AND r.id = #{id} AND r.deleted = 0
            """)
    Map<String, Object> findMySlipRecord(@Param("tenantId") long tenantId,
                                         @Param("employeeId") long employeeId,
                                         @Param("id") long id);

    /** 管理端工资条 PDF：按租户与记录 ID 查询，金额由调用方按权限脱敏。 */
    @Select("""
            SELECT r.id AS "id", r.period_id AS "periodId", p.period_code AS "periodCode",
                   p.start_date AS "startDate", p.end_date AS "endDate", p.pay_date AS "payDate",
                   r.employee_id AS "employeeId", e.name AS "employeeName",
                   r.base_salary AS "baseSalary", r.earning_total AS "earningTotal",
                   r.deduction_total AS "deductionTotal", r.gross_pay AS "grossPay", r.net_pay AS "netPay",
                   r.taxable_income AS "taxableIncome", r.tax_amount AS "taxAmount",
                   r.rec_status AS "recStatus"
              FROM fenglin_talent.talent_payroll_record r
              JOIN fenglin_talent.talent_pay_period p
                ON p.id = r.period_id AND p.tenant_id = r.tenant_id AND p.deleted = 0
              LEFT JOIN fenglin_talent.talent_employee e
                ON e.id = r.employee_id AND e.tenant_id = r.tenant_id AND e.deleted = 0
             WHERE r.tenant_id = #{tenantId} AND r.id = #{id} AND r.deleted = 0
            """)
    Map<String, Object> findRecord(@Param("tenantId") long tenantId, @Param("id") long id);

    @Select("""
            SELECT p.id AS "id", p.period_code AS "periodCode", p.start_date AS "startDate",
                   p.end_date AS "endDate", p.pay_date AS "payDate"
              FROM fenglin_talent.talent_payroll_record r
              JOIN fenglin_talent.talent_pay_period p
                ON p.id = r.period_id AND p.tenant_id = r.tenant_id AND p.deleted = 0
             WHERE r.tenant_id = #{tenantId} AND r.employee_id = #{employeeId} AND r.deleted = 0
             GROUP BY p.id, p.period_code, p.start_date, p.end_date, p.pay_date
             ORDER BY p.start_date DESC
            """)
    List<Map<String, Object>> listMySlipPeriods(@Param("tenantId") long tenantId,
                                                @Param("employeeId") long employeeId);

    // ---------- 发放单 ----------

    @Select("""
            SELECT 'PS' || to_char(now(), 'YYYYMM')
                   || lpad(nextval('fenglin_talent.talent_payslip_no_seq')::text, 6, '0')
            """)
    String nextSlipNo();

    @Select("""
            SELECT s.id AS "id", s.slip_no AS "slipNo", s.period_id AS "periodId", p.period_code AS "periodCode",
                   s.employee_count AS "employeeCount", s.gross_total AS "grossTotal", s.net_total AS "netTotal",
                   s.slip_status AS "slipStatus", s.process_instance_id AS "processInstanceId",
                   s.approve_opinion AS "approveOpinion",
                   extract(epoch FROM s.created_at) * 1000 AS "createdAt"
            FROM fenglin_talent.talent_payslip s
            JOIN fenglin_talent.talent_pay_period p ON p.id = s.period_id AND p.tenant_id = s.tenant_id
            WHERE s.tenant_id = #{tenantId} AND s.id = #{id} AND s.deleted = 0
            """)
    Map<String, Object> findSlip(@Param("tenantId") long tenantId, @Param("id") long id);

    @Select("""
            SELECT id AS "id" FROM fenglin_talent.talent_payslip
            WHERE tenant_id = #{tenantId} AND period_id = #{periodId} AND deleted = 0
            """)
    Map<String, Object> findSlipByPeriod(@Param("tenantId") long tenantId, @Param("periodId") long periodId);

    @Insert("""
            INSERT INTO fenglin_talent.talent_payslip
                (id, tenant_id, period_id, slip_no, employee_count, gross_total, net_total, slip_status,
                 process_instance_id, created_by)
            VALUES (#{id}, #{tenantId}, #{periodId}, #{slipNo}, #{employeeCount}, #{grossTotal}, #{netTotal},
                    'APPROVING', #{processInstanceId}, #{userId})
            """)
    void insertSlip(@Param("id") long id, @Param("tenantId") long tenantId, @Param("periodId") long periodId,
                    @Param("slipNo") String slipNo, @Param("employeeCount") int employeeCount,
                    @Param("grossTotal") BigDecimal grossTotal, @Param("netTotal") BigDecimal netTotal,
                    @Param("processInstanceId") String processInstanceId, @Param("userId") long userId);

    @Update("""
            UPDATE fenglin_talent.talent_payslip
            SET slip_status = #{status}, approved_by = #{userId}, approved_at = now(),
                approve_opinion = #{opinion}, updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND slip_status = 'APPROVING' AND deleted = 0
            """)
    int updateSlipApproval(@Param("tenantId") long tenantId, @Param("id") long id,
                           @Param("status") String status, @Param("opinion") String opinion,
                           @Param("userId") long userId);

    @Update("""
            UPDATE fenglin_talent.talent_payslip
            SET slip_status = 'PAID', paid_at = now(), updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND slip_status = 'APPROVED' AND deleted = 0
            """)
    int markPaid(@Param("tenantId") long tenantId, @Param("id") long id, @Param("userId") long userId);

    @Select("""
            <script>
            SELECT s.id AS "id", s.slip_no AS "slipNo", s.period_id AS "periodId", p.period_code AS "periodCode",
                   s.employee_count AS "employeeCount", s.gross_total AS "grossTotal", s.net_total AS "netTotal",
                   s.slip_status AS "slipStatus", s.process_instance_id AS "processInstanceId",
                   s.approve_opinion AS "approveOpinion",
                   extract(epoch FROM s.created_at) * 1000 AS "createdAt"
            FROM fenglin_talent.talent_payslip s
            JOIN fenglin_talent.talent_pay_period p ON p.id = s.period_id AND p.tenant_id = s.tenant_id
            WHERE s.tenant_id = #{tenantId} AND s.deleted = 0
            ORDER BY s.created_at DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Map<String, Object>> listSlips(@Param("tenantId") long tenantId,
                                        @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(1) FROM fenglin_talent.talent_payslip
            WHERE tenant_id = #{tenantId} AND deleted = 0
            """)
    long countSlips(@Param("tenantId") long tenantId);

    // ---------- 员工银行账户 ----------

    @Select("""
            SELECT id AS "id", employee_id AS "employeeId", account_name AS "accountName",
                   bank_name AS "bankName", account_no_enc AS "accountNoEnc",
                   account_no_masked AS "accountNoMasked", status AS "status"
              FROM fenglin_talent.talent_employee_bank_account
             WHERE tenant_id = #{tenantId} AND employee_id = #{employeeId}
               AND status = 'ACTIVE' AND deleted = 0
             LIMIT 1
            """)
    Map<String, Object> findActiveBankAccount(@Param("tenantId") long tenantId,
                                              @Param("employeeId") long employeeId);

    @Select("""
            <script>
            SELECT a.id AS "id", a.employee_id AS "employeeId", e.name AS "employeeName",
                   a.account_name AS "accountName", a.bank_name AS "bankName",
                   a.account_no_masked AS "accountNoMasked", a.status AS "status"
              FROM fenglin_talent.talent_employee_bank_account a
              LEFT JOIN fenglin_talent.talent_employee e
                ON e.id = a.employee_id AND e.tenant_id = a.tenant_id AND e.deleted = 0
             WHERE a.tenant_id = #{tenantId} AND a.deleted = 0
            <if test="employeeId != null"> AND a.employee_id = #{employeeId} </if>
             ORDER BY a.employee_id, a.id
            </script>
            """)
    List<Map<String, Object>> listBankAccounts(@Param("tenantId") long tenantId,
                                               @Param("employeeId") Long employeeId);

    @Select("""
            SELECT id AS "id", emp_no AS "empNo", name AS "name", emp_status AS "empStatus"
              FROM fenglin_talent.talent_employee
             WHERE tenant_id = #{tenantId} AND id = #{employeeId} AND deleted = 0
            """)
    Map<String, Object> findEmployeeBasic(@Param("tenantId") long tenantId,
                                          @Param("employeeId") long employeeId);

    @Insert("""
            INSERT INTO fenglin_talent.talent_employee_bank_account
                (id, tenant_id, employee_id, account_name, bank_name, account_no_enc, account_no_hash,
                 account_no_masked, status, created_by)
            VALUES (#{id}, #{tenantId}, #{employeeId}, #{accountName}, #{bankName}, #{accountNoEnc},
                    #{accountNoHash}, #{accountNoMasked}, 'ACTIVE', #{userId})
            """)
    void insertBankAccount(@Param("id") long id, @Param("tenantId") long tenantId,
                           @Param("employeeId") long employeeId, @Param("accountName") String accountName,
                           @Param("bankName") String bankName, @Param("accountNoEnc") String accountNoEnc,
                           @Param("accountNoHash") String accountNoHash,
                           @Param("accountNoMasked") String accountNoMasked, @Param("userId") long userId);

    @Update("""
            UPDATE fenglin_talent.talent_employee_bank_account
               SET account_name = #{accountName}, bank_name = #{bankName}, account_no_enc = #{accountNoEnc},
                   account_no_hash = #{accountNoHash}, account_no_masked = #{accountNoMasked},
                   updated_by = #{userId}, version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND status = 'ACTIVE' AND deleted = 0
            """)
    int updateBankAccount(@Param("tenantId") long tenantId, @Param("id") long id,
                          @Param("accountName") String accountName, @Param("bankName") String bankName,
                          @Param("accountNoEnc") String accountNoEnc, @Param("accountNoHash") String accountNoHash,
                          @Param("accountNoMasked") String accountNoMasked, @Param("userId") long userId);

    // ---------- 发放批次 ----------

    @Select("""
            SELECT 'PB' || to_char(now(), 'YYYYMM')
                   || lpad(nextval('fenglin_talent.talent_pay_batch_no_seq')::text, 6, '0')
            """)
    String nextBatchNo();

    @Select("""
            SELECT r.employee_id AS "employeeId", e.name AS "employeeName", e.emp_no AS "empNo",
                   r.gross_pay AS "grossPay", r.tax_amount AS "taxAmount",
                   r.deduction_total AS "deductionTotal", r.net_pay AS "netPay",
                   r.taxable_income AS "taxableIncome"
              FROM fenglin_talent.talent_payroll_record r
              LEFT JOIN fenglin_talent.talent_employee e
                ON e.id = r.employee_id AND e.tenant_id = r.tenant_id AND e.deleted = 0
             WHERE r.tenant_id = #{tenantId} AND r.period_id = #{periodId} AND r.deleted = 0
             ORDER BY r.employee_id
            """)
    List<Map<String, Object>> listRecordsForBatch(@Param("tenantId") long tenantId,
                                                  @Param("periodId") long periodId);

    @Insert("""
            INSERT INTO fenglin_talent.talent_pay_batch
                (id, tenant_id, batch_no, slip_id, period_id, batch_status, employee_count, gross_total,
                 tax_total, other_deduction_total, net_total, bank_code, remark, created_by)
            VALUES (#{id}, #{tenantId}, #{batchNo}, #{slipId}, #{periodId}, 'CREATED', #{employeeCount},
                    #{grossTotal}, #{taxTotal}, #{otherDeductionTotal}, #{netTotal}, #{bankCode},
                    #{remark}, #{userId})
            """)
    void insertBatch(@Param("id") long id, @Param("tenantId") long tenantId,
                     @Param("batchNo") String batchNo, @Param("slipId") long slipId,
                     @Param("periodId") long periodId, @Param("employeeCount") int employeeCount,
                     @Param("grossTotal") BigDecimal grossTotal, @Param("taxTotal") BigDecimal taxTotal,
                     @Param("otherDeductionTotal") BigDecimal otherDeductionTotal,
                     @Param("netTotal") BigDecimal netTotal, @Param("bankCode") String bankCode,
                     @Param("remark") String remark, @Param("userId") long userId);

    @Insert("""
            INSERT INTO fenglin_talent.talent_pay_batch_item
                (id, tenant_id, batch_id, employee_id, employee_name, bank_name, account_name,
                 account_no_enc, account_no_masked, gross_pay, tax_amount, other_deduction, net_pay,
                 item_status, created_by)
            VALUES (#{id}, #{tenantId}, #{batchId}, #{employeeId}, #{employeeName}, #{bankName},
                    #{accountName}, #{accountNoEnc}, #{accountNoMasked}, #{grossPay}, #{taxAmount},
                    #{otherDeduction}, #{netPay}, 'PENDING', #{userId})
            """)
    void insertBatchItem(@Param("id") long id, @Param("tenantId") long tenantId,
                         @Param("batchId") long batchId, @Param("employeeId") long employeeId,
                         @Param("employeeName") String employeeName, @Param("bankName") String bankName,
                         @Param("accountName") String accountName, @Param("accountNoEnc") String accountNoEnc,
                         @Param("accountNoMasked") String accountNoMasked, @Param("grossPay") BigDecimal grossPay,
                         @Param("taxAmount") BigDecimal taxAmount,
                         @Param("otherDeduction") BigDecimal otherDeduction,
                         @Param("netPay") BigDecimal netPay, @Param("userId") long userId);

    @Select("""
            SELECT b.id AS "id", b.batch_no AS "batchNo", b.slip_id AS "slipId", b.period_id AS "periodId",
                   p.period_code AS "periodCode", b.batch_status AS "batchStatus",
                   b.employee_count AS "employeeCount", b.gross_total AS "grossTotal",
                   b.tax_total AS "taxTotal", b.other_deduction_total AS "otherDeductionTotal",
                   b.net_total AS "netTotal", b.bank_code AS "bankCode", b.file_name AS "fileName",
                   b.file_sha256 AS "fileSha256", b.voucher_id AS "voucherId",
                   b.voucher_status AS "voucherStatus", b.receipt_ref AS "receiptRef",
                   to_char(b.receipt_date, 'YYYY-MM-DD') AS "receiptDate", b.remark AS "remark",
                   extract(epoch FROM b.created_at) * 1000 AS "createdAt"
              FROM fenglin_talent.talent_pay_batch b
              JOIN fenglin_talent.talent_pay_period p
                ON p.id = b.period_id AND p.tenant_id = b.tenant_id AND p.deleted = 0
             WHERE b.tenant_id = #{tenantId} AND b.id = #{id} AND b.deleted = 0
            """)
    Map<String, Object> findBatch(@Param("tenantId") long tenantId, @Param("id") long id);

    @Select("""
            SELECT id AS "id" FROM fenglin_talent.talent_pay_batch
             WHERE tenant_id = #{tenantId} AND slip_id = #{slipId} AND deleted = 0
            """)
    Map<String, Object> findBatchBySlip(@Param("tenantId") long tenantId, @Param("slipId") long slipId);

    @Select("""
            <script>
            SELECT b.id AS "id", b.batch_no AS "batchNo", b.slip_id AS "slipId", b.period_id AS "periodId",
                   p.period_code AS "periodCode", b.batch_status AS "batchStatus",
                   b.employee_count AS "employeeCount", b.gross_total AS "grossTotal",
                   b.tax_total AS "taxTotal", b.other_deduction_total AS "otherDeductionTotal",
                   b.net_total AS "netTotal", b.bank_code AS "bankCode", b.file_name AS "fileName",
                   b.voucher_id AS "voucherId", b.voucher_status AS "voucherStatus",
                   b.receipt_ref AS "receiptRef", b.remark AS "remark",
                   extract(epoch FROM b.created_at) * 1000 AS "createdAt"
              FROM fenglin_talent.talent_pay_batch b
              JOIN fenglin_talent.talent_pay_period p
                ON p.id = b.period_id AND p.tenant_id = b.tenant_id AND p.deleted = 0
             WHERE b.tenant_id = #{tenantId} AND b.deleted = 0
             ORDER BY b.created_at DESC
             LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Map<String, Object>> listBatches(@Param("tenantId") long tenantId,
                                          @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(1) FROM fenglin_talent.talent_pay_batch
             WHERE tenant_id = #{tenantId} AND deleted = 0
            """)
    long countBatches(@Param("tenantId") long tenantId);

    @Select("""
            SELECT id AS "id", employee_id AS "employeeId", employee_name AS "employeeName",
                   bank_name AS "bankName", account_name AS "accountName",
                   account_no_enc AS "accountNoEnc", account_no_masked AS "accountNoMasked",
                   gross_pay AS "grossPay", tax_amount AS "taxAmount",
                   other_deduction AS "otherDeduction", net_pay AS "netPay",
                   item_status AS "itemStatus", failure_reason AS "failureReason"
              FROM fenglin_talent.talent_pay_batch_item
             WHERE tenant_id = #{tenantId} AND batch_id = #{batchId} AND deleted = 0
             ORDER BY employee_id
            """)
    List<Map<String, Object>> listBatchItems(@Param("tenantId") long tenantId,
                                             @Param("batchId") long batchId);

    @Update("""
            UPDATE fenglin_talent.talent_pay_batch
               SET batch_status = 'EXPORTED', file_name = #{fileName}, file_sha256 = #{fileSha256},
                   exported_at = now(), exported_by = #{userId}, updated_by = #{userId}, version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
               AND batch_status IN ('CREATED', 'EXPORTED')
            """)
    int markBatchExported(@Param("tenantId") long tenantId, @Param("id") long id,
                          @Param("fileName") String fileName, @Param("fileSha256") String fileSha256,
                          @Param("userId") long userId);

    @Update("""
            UPDATE fenglin_talent.talent_pay_batch
               SET voucher_id = #{voucherId}, voucher_status = #{voucherStatus},
                   updated_by = #{userId}, version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0 AND voucher_id IS NULL
            """)
    int markBatchVoucher(@Param("tenantId") long tenantId, @Param("id") long id,
                         @Param("voucherId") long voucherId, @Param("voucherStatus") String voucherStatus,
                         @Param("userId") long userId);

    @Update("""
            UPDATE fenglin_talent.talent_pay_batch
               SET batch_status = #{status}, receipt_ref = #{receiptRef}, receipt_date = #{receiptDate},
                   receipt_at = now(), receipt_by = #{userId}, updated_by = #{userId}, version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
               AND batch_status IN ('EXPORTED', 'RECEIPT_PARTIAL')
            """)
    int markBatchReceipt(@Param("tenantId") long tenantId, @Param("id") long id,
                         @Param("status") String status, @Param("receiptRef") String receiptRef,
                         @Param("receiptDate") LocalDate receiptDate, @Param("userId") long userId);

    @Update("""
            UPDATE fenglin_talent.talent_pay_batch_item
               SET item_status = #{status}, failure_reason = #{failureReason},
                   updated_by = #{userId}, version = version + 1
             WHERE tenant_id = #{tenantId} AND batch_id = #{batchId} AND employee_id = #{employeeId}
               AND deleted = 0
            """)
    int updateBatchItemStatus(@Param("tenantId") long tenantId, @Param("batchId") long batchId,
                              @Param("employeeId") long employeeId, @Param("status") String status,
                              @Param("failureReason") String failureReason, @Param("userId") long userId);

    @Update("""
            UPDATE fenglin_talent.talent_pay_batch_item
               SET item_status = 'PENDING', failure_reason = NULL, updated_by = #{userId},
                   version = version + 1
             WHERE tenant_id = #{tenantId} AND batch_id = #{batchId} AND deleted = 0
            """)
    int resetBatchItems(@Param("tenantId") long tenantId, @Param("batchId") long batchId,
                        @Param("userId") long userId);

    @Select("""
            SELECT count(1) FROM fenglin_talent.talent_pay_batch_item
             WHERE tenant_id = #{tenantId} AND batch_id = #{batchId} AND deleted = 0
               AND item_status = #{status}
            """)
    long countBatchItemsByStatus(@Param("tenantId") long tenantId, @Param("batchId") long batchId,
                                 @Param("status") String status);
}
