package com.fenglin.tenant.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Mapper
public interface BillingMapper {

    // ---------- 套餐 ----------

    @Select("""
            SELECT id, code, name, description, status, price_month, price_year, currency
              FROM hub_package
             WHERE deleted = 0
             ORDER BY id
            """)
    List<Map<String, Object>> findPackages();

    @Select("""
            SELECT id, package_id, item_code, item_name, quota, unit, unit_price
              FROM hub_package_item
             WHERE deleted = 0
             ORDER BY package_id, item_code
            """)
    List<Map<String, Object>> findPackageItems();

    @Select("""
            SELECT id, package_id, item_code, item_name, quota, unit, unit_price
              FROM hub_package_item
             WHERE deleted = 0 AND package_id = #{packageId}
             ORDER BY item_code
            """)
    List<Map<String, Object>> findPackageItemsOf(@Param("packageId") long packageId);

    // ---------- 订阅 ----------

    @Select("""
            SELECT s.id, s.package_id, s.status, s.trial, s.start_at, s.end_at,
                   p.code AS package_code, p.name AS package_name,
                   p.price_month, p.price_year, p.currency
              FROM hub_subscription s
              JOIN hub_package p ON p.id = s.package_id AND p.deleted = 0
             WHERE s.tenant_id = #{tenantId}
               AND s.status = 'ACTIVE'
               AND s.deleted = 0
             ORDER BY s.start_at DESC
             LIMIT 1
            """)
    Map<String, Object> findActiveSubscription(@Param("tenantId") long tenantId);

    // ---------- 计量 ----------

    @Select("""
            <script>
            SELECT id, tenant_id, metric_code, quantity, source_type, source_id, occurred_at
              FROM hub_metering
             WHERE tenant_id = #{tenantId}
             <if test="metricCode != null and metricCode != ''">AND metric_code = #{metricCode}</if>
             <if test="from != null">AND occurred_at &gt;= #{from}</if>
             <if test="to != null">AND occurred_at &lt; #{to}</if>
             ORDER BY occurred_at DESC, id DESC
             LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Map<String, Object>> findMetering(@Param("tenantId") long tenantId,
                                          @Param("metricCode") String metricCode,
                                          @Param("from") Instant from,
                                          @Param("to") Instant to,
                                          @Param("limit") int limit,
                                          @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(*) FROM hub_metering
             WHERE tenant_id = #{tenantId}
             <if test="metricCode != null and metricCode != ''">AND metric_code = #{metricCode}</if>
             <if test="from != null">AND occurred_at &gt;= #{from}</if>
             <if test="to != null">AND occurred_at &lt; #{to}</if>
            </script>
            """)
    long countMetering(@Param("tenantId") long tenantId,
                       @Param("metricCode") String metricCode,
                       @Param("from") Instant from,
                       @Param("to") Instant to);

    @Select("""
            SELECT metric_code, SUM(quantity) AS quantity
              FROM hub_metering
             WHERE tenant_id = #{tenantId}
               AND occurred_at >= #{from}
               AND occurred_at < #{to}
             GROUP BY metric_code
            """)
    List<Map<String, Object>> sumMeteringByMetric(@Param("tenantId") long tenantId,
                                                   @Param("from") Instant from,
                                                   @Param("to") Instant to);

    // ---------- 账单 ----------

    @Select("""
            <script>
            SELECT id, tenant_id, bill_no, period_start, period_end, status, amount, currency,
                   due_at, paid_at, invoice_status, created_at
              FROM hub_bill
             WHERE tenant_id = #{tenantId} AND deleted = 0
             <if test="periodStart != null">AND period_start = #{periodStart}</if>
             <if test="status != null and status != ''">AND status = #{status}</if>
             ORDER BY period_start DESC, id DESC
             LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Map<String, Object>> findBills(@Param("tenantId") long tenantId,
                                        @Param("periodStart") LocalDate periodStart,
                                        @Param("status") String status,
                                        @Param("limit") int limit,
                                        @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(*) FROM hub_bill
             WHERE tenant_id = #{tenantId} AND deleted = 0
             <if test="periodStart != null">AND period_start = #{periodStart}</if>
             <if test="status != null and status != ''">AND status = #{status}</if>
            </script>
            """)
    long countBills(@Param("tenantId") long tenantId,
                    @Param("periodStart") LocalDate periodStart,
                    @Param("status") String status);

    @Select("""
            SELECT id, tenant_id, bill_no, period_start, period_end, status, amount, currency,
                   due_at, paid_at, invoice_status, created_at
              FROM hub_bill
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    Map<String, Object> findBill(@Param("tenantId") long tenantId, @Param("id") long id);

    @Select("""
            SELECT id, tenant_id, bill_no, period_start, period_end, status, amount, currency,
                   due_at, paid_at, invoice_status, created_at
              FROM hub_bill
             WHERE tenant_id = #{tenantId} AND period_start = #{periodStart} AND deleted = 0
             LIMIT 1
            """)
    Map<String, Object> findBillByPeriod(@Param("tenantId") long tenantId,
                                         @Param("periodStart") LocalDate periodStart);

    @Select("""
            SELECT id, bill_id, item_code, item_name, quantity, unit_price, amount
              FROM hub_bill_item
             WHERE tenant_id = #{tenantId} AND bill_id = #{billId} AND deleted = 0
             ORDER BY id
            """)
    List<Map<String, Object>> findBillItems(@Param("tenantId") long tenantId,
                                            @Param("billId") long billId);

    @Insert("""
            INSERT INTO hub_bill (id, tenant_id, bill_no, period_start, period_end, status, amount,
                                  currency, due_at, created_at, updated_at, deleted, invoice_status)
            VALUES (#{id}, #{tenantId}, #{billNo}, #{periodStart}, #{periodEnd}, #{status}, #{amount},
                    #{currency}, #{dueAt,jdbcType=TIMESTAMP}, now(), now(), 0, 'NOT_ISSUED')
            """)
    int insertBill(@Param("id") long id,
                   @Param("tenantId") long tenantId,
                   @Param("billNo") String billNo,
                   @Param("periodStart") LocalDate periodStart,
                   @Param("periodEnd") LocalDate periodEnd,
                   @Param("status") String status,
                   @Param("amount") BigDecimal amount,
                   @Param("currency") String currency,
                   @Param("dueAt") Instant dueAt);

    @Update("""
            UPDATE hub_bill
               SET amount = #{amount}, currency = #{currency}, due_at = #{dueAt,jdbcType=TIMESTAMP},
                   status = 'PENDING', paid_at = NULL, updated_at = now(), version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int updateBillForRecompute(@Param("id") long id,
                               @Param("tenantId") long tenantId,
                               @Param("amount") BigDecimal amount,
                               @Param("currency") String currency,
                               @Param("dueAt") Instant dueAt);

    @Update("""
            UPDATE hub_bill_item SET deleted = 1, updated_at = now()
             WHERE tenant_id = #{tenantId} AND bill_id = #{billId} AND deleted = 0
            """)
    int softDeleteBillItems(@Param("tenantId") long tenantId, @Param("billId") long billId);

    @Insert("""
            INSERT INTO hub_bill_item (id, tenant_id, bill_id, item_code, item_name, quantity,
                                       unit_price, amount, created_at, updated_at, deleted)
            VALUES (#{id}, #{tenantId}, #{billId}, #{itemCode}, #{itemName}, #{quantity},
                    #{unitPrice}, #{amount}, now(), now(), 0)
            """)
    int insertBillItem(@Param("id") long id,
                       @Param("tenantId") long tenantId,
                       @Param("billId") long billId,
                       @Param("itemCode") String itemCode,
                       @Param("itemName") String itemName,
                       @Param("quantity") BigDecimal quantity,
                       @Param("unitPrice") BigDecimal unitPrice,
                       @Param("amount") BigDecimal amount);

    @Update("""
            UPDATE hub_bill
               SET status = #{status}, paid_at = #{paidAt,jdbcType=TIMESTAMP},
                   updated_at = now(), version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int updateBillSettlement(@Param("id") long id,
                             @Param("tenantId") long tenantId,
                             @Param("status") String status,
                             @Param("paidAt") Instant paidAt);

    @Update("""
            UPDATE hub_bill
               SET invoice_status = #{invoiceStatus}, updated_at = now(), version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int updateInvoiceStatus(@Param("id") long id,
                            @Param("tenantId") long tenantId,
                            @Param("invoiceStatus") String invoiceStatus);

    // ---------- 缴费 ----------

    @Select("""
            SELECT id, payment_no, amount, method, paid_at, remark, created_at
              FROM hub_bill_payment
             WHERE tenant_id = #{tenantId} AND bill_id = #{billId} AND deleted = 0
             ORDER BY paid_at, id
            """)
    List<Map<String, Object>> findBillPayments(@Param("tenantId") long tenantId,
                                               @Param("billId") long billId);

    @Select("""
            SELECT COALESCE(SUM(amount), 0)
              FROM hub_bill_payment
             WHERE tenant_id = #{tenantId} AND bill_id = #{billId} AND deleted = 0
            """)
    BigDecimal sumBillPayments(@Param("tenantId") long tenantId, @Param("billId") long billId);

    @Insert("""
            INSERT INTO hub_bill_payment (id, tenant_id, bill_id, payment_no, amount, method,
                                          paid_at, remark, created_at, updated_at, deleted)
            VALUES (#{id}, #{tenantId}, #{billId}, #{paymentNo}, #{amount}, #{method},
                    #{paidAt,jdbcType=TIMESTAMP}, #{remark}, now(), now(), 0)
            """)
    int insertBillPayment(@Param("id") long id,
                          @Param("tenantId") long tenantId,
                          @Param("billId") long billId,
                          @Param("paymentNo") String paymentNo,
                          @Param("amount") BigDecimal amount,
                          @Param("method") String method,
                          @Param("paidAt") Instant paidAt,
                          @Param("remark") String remark);
}
