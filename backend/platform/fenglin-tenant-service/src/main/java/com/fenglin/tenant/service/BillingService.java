package com.fenglin.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.tenant.mapper.BillingMapper;
import com.fenglin.tenant.mapper.TenantMapper;
import com.fenglin.tenant.web.dto.BillingDtos.BillItemView;
import com.fenglin.tenant.web.dto.BillingDtos.BillPaymentView;
import com.fenglin.tenant.web.dto.BillingDtos.BillView;
import com.fenglin.tenant.web.dto.BillingDtos.GenerateBillRequest;
import com.fenglin.tenant.web.dto.BillingDtos.MeteringView;
import com.fenglin.tenant.web.dto.BillingDtos.PackageItemView;
import com.fenglin.tenant.web.dto.BillingDtos.PackageView;
import com.fenglin.tenant.web.dto.BillingDtos.RegisterPaymentRequest;
import com.fenglin.tenant.web.dto.BillingDtos.UpdateInvoiceStatusRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 计费域：套餐查询、计量查询、账期出账/重算、账单查询、缴费登记与导出。
 *
 * <p>账单口径：套餐月费（hub_package.price_month）作为固定项；套餐项超出配额部分按
 * hub_package_item.unit_price 计费。账期按 UTC 自然月切分，金额保留 2 位小数。</p>
 */
@Service
public class BillingService {

    private static final String BASE_ITEM_CODE = "PACKAGE_FEE";
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int MONEY_SCALE = 2;
    private static final int PRICE_SCALE = 4;

    private final BillingMapper billingMapper;
    private final TenantMapper tenantMapper;

    public BillingService(BillingMapper billingMapper, TenantMapper tenantMapper) {
        this.billingMapper = billingMapper;
        this.tenantMapper = tenantMapper;
    }

    @Transactional(readOnly = true)
    public List<PackageView> listPackages() {
        List<Map<String, Object>> packages = billingMapper.findPackages();
        Map<Long, List<PackageItemView>> itemsByPackage = new HashMap<>();
        for (Map<String, Object> row : billingMapper.findPackageItems()) {
            long packageId = number(row.get("package_id"));
            itemsByPackage.computeIfAbsent(packageId, key -> new ArrayList<>()).add(new PackageItemView(
                    number(row.get("id")),
                    string(row.get("item_code")),
                    string(row.get("item_name")),
                    number(row.get("quota")),
                    string(row.get("unit")),
                    decimal(row.get("unit_price"))));
        }
        List<PackageView> result = new ArrayList<>();
        for (Map<String, Object> row : packages) {
            long id = number(row.get("id"));
            result.add(new PackageView(
                    id,
                    string(row.get("code")),
                    string(row.get("name")),
                    string(row.get("description")),
                    string(row.get("status")),
                    decimal(row.get("price_month")),
                    decimal(row.get("price_year")),
                    string(row.get("currency")),
                    itemsByPackage.getOrDefault(id, List.of())));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public PageResult<MeteringView> listMetering(long tenantId, String metricCode,
                                                 Instant from, Instant to, int page, int size) {
        requireTenant(tenantId);
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 200);
        String normalizedMetric = normalize(metricCode);
        return withTenant(tenantId, () -> {
            List<MeteringView> records = billingMapper.findMetering(tenantId, normalizedMetric, from, to,
                            normalizedSize, (normalizedPage - 1) * normalizedSize)
                    .stream().map(row -> new MeteringView(
                            number(row.get("id")),
                            number(row.get("tenant_id")),
                            string(row.get("metric_code")),
                            decimal(row.get("quantity")),
                            string(row.get("source_type")),
                            string(row.get("source_id")),
                            instant(row.get("occurred_at"))))
                    .toList();
            long total = billingMapper.countMetering(tenantId, normalizedMetric, from, to);
            return PageResult.of(records, total, normalizedPage, normalizedSize);
        });
    }

    @Transactional(readOnly = true)
    public PageResult<BillView> listBills(long tenantId, String period, String status, int page, int size) {
        requireTenant(tenantId);
        LocalDate periodStart = period == null || period.isBlank() ? null : parsePeriod(period).atDay(1);
        String normalizedStatus = normalize(status);
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        return withTenant(tenantId, () -> {
            List<BillView> records = billingMapper.findBills(tenantId, periodStart, normalizedStatus,
                            normalizedSize, (normalizedPage - 1) * normalizedSize)
                    .stream().map(row -> toBillView(tenantId, row)).toList();
            long total = billingMapper.countBills(tenantId, periodStart, normalizedStatus);
            return PageResult.of(records, total, normalizedPage, normalizedSize);
        });
    }

    @Transactional(readOnly = true)
    public BillView getBill(long tenantId, long billId) {
        requireTenant(tenantId);
        return withTenant(tenantId, () -> {
            Map<String, Object> row = billingMapper.findBill(tenantId, billId);
            if (row == null) {
                throw new BizException(CommonErrorCode.NOT_FOUND, "账单不存在: " + billId);
            }
            return toBillView(tenantId, row);
        });
    }

    /**
     * 账期出账。已存在账期且 force=false 时返回 409；force=true 时重算金额与明细，
     * 但已有缴费记录或已支付账单不允许重算。
     */
    @Transactional
    public BillView generate(GenerateBillRequest request) {
        long tenantId = requireTenant(request.tenantId());
        YearMonth period = parsePeriod(request.period());
        LocalDate periodStart = period.atDay(1);
        LocalDate periodEnd = period.atEndOfMonth();
        Instant from = periodStart.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = periodStart.plusMonths(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        boolean force = Boolean.TRUE.equals(request.force());

        return withTenant(tenantId, () -> {
            Map<String, Object> subscription = billingMapper.findActiveSubscription(tenantId);
            if (subscription == null) {
                throw new BizException(CommonErrorCode.CONFLICT, "租户无生效订阅，无法出账");
            }
            Map<String, Object> existing = billingMapper.findBillByPeriod(tenantId, periodStart);
            if (existing != null && !force) {
                throw new BizException(CommonErrorCode.CONFLICT, "账期账单已存在，如需重算请传 force=true");
            }

            long packageId = number(subscription.get("package_id"));
            String currency = defaultCurrency(string(subscription.get("currency")));
            List<BillLine> lines = buildLines(tenantId, subscription, packageId, from, to);
            BigDecimal total = lines.stream().map(BillLine::amount).reduce(ZERO, BigDecimal::add)
                    .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            Instant dueAt = periodEnd.plusDays(15).atStartOfDay(ZoneOffset.UTC).toInstant();

            long billId;
            String billNo;
            if (existing != null) {
                billId = number(existing.get("id"));
                billNo = string(existing.get("bill_no"));
                if ("PAID".equals(string(existing.get("status")))) {
                    throw new BizException(CommonErrorCode.CONFLICT, "账单已支付，不能重算");
                }
                BigDecimal paid = billingMapper.sumBillPayments(tenantId, billId);
                if (paid.compareTo(ZERO) > 0) {
                    throw new BizException(CommonErrorCode.CONFLICT, "账单已有缴费记录，不能重算");
                }
                billingMapper.softDeleteBillItems(tenantId, billId);
                billingMapper.updateBillForRecompute(billId, tenantId, total, currency, dueAt);
            } else {
                billId = IdWorker.getId();
                billNo = "BILL" + period.toString().replace("-", "") + "-" + tenantId;
                billingMapper.insertBill(billId, tenantId, billNo, periodStart, periodEnd, "PENDING",
                        total, currency, dueAt);
            }
            for (BillLine line : lines) {
                billingMapper.insertBillItem(IdWorker.getId(), tenantId, billId, line.itemCode(),
                        line.itemName(), line.quantity(), line.unitPrice(), line.amount());
            }
            Map<String, Object> saved = billingMapper.findBill(tenantId, billId);
            return toBillView(tenantId, saved);
        });
    }

    @Transactional
    public BillView registerPayment(long billId, RegisterPaymentRequest request) {
        long tenantId = requireTenant(request.tenantId());
        return withTenant(tenantId, () -> {
            Map<String, Object> bill = requireBill(tenantId, billId);
            String status = string(bill.get("status"));
            if ("VOID".equals(status)) {
                throw new BizException(CommonErrorCode.CONFLICT, "账单已作废，不能登记缴费");
            }
            BigDecimal amount = request.amount().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            BigDecimal billAmount = decimal(bill.get("amount"));
            BigDecimal paid = billingMapper.sumBillPayments(tenantId, billId);
            if (paid.add(amount).compareTo(billAmount) > 0) {
                throw new BizException(CommonErrorCode.BAD_REQUEST,
                        "缴费金额超过未缴金额: " + billAmount.subtract(paid).toPlainString());
            }
            Instant paidAt = request.paidAt() == null ? Instant.now() : request.paidAt();
            String method = normalize(request.method());
            billingMapper.insertBillPayment(IdWorker.getId(), tenantId, billId,
                    "PAY" + IdWorker.getId(), amount,
                    method == null ? "BANK_TRANSFER" : method.toUpperCase(),
                    paidAt, normalize(request.remark()));
            BigDecimal newPaid = paid.add(amount);
            boolean settled = newPaid.compareTo(billAmount) >= 0;
            billingMapper.updateBillSettlement(billId, tenantId, settled ? "PAID" : "PARTIAL",
                    settled ? paidAt : null);
            return toBillView(tenantId, billingMapper.findBill(tenantId, billId));
        });
    }

    @Transactional
    public BillView updateInvoiceStatus(long billId, UpdateInvoiceStatusRequest request) {
        long tenantId = requireTenant(request.tenantId());
        return withTenant(tenantId, () -> {
            requireBill(tenantId, billId);
            billingMapper.updateInvoiceStatus(billId, tenantId, request.invoiceStatus());
            return toBillView(tenantId, billingMapper.findBill(tenantId, billId));
        });
    }

    @Transactional(readOnly = true)
    public CsvFile exportBills(long tenantId, String period, String status) {
        requireTenant(tenantId);
        LocalDate periodStart = period == null || period.isBlank() ? null : parsePeriod(period).atDay(1);
        String normalizedStatus = normalize(status);
        List<Map<String, Object>> rows = withTenant(tenantId,
                () -> billingMapper.findBills(tenantId, periodStart, normalizedStatus, 10000, 0));

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("账单号,账期,金额,已缴金额,未缴金额,状态,发票状态,出账时间,到期时间,缴费时间\n");
        for (Map<String, Object> row : rows) {
            long billId = number(row.get("id"));
            BigDecimal amount = decimal(row.get("amount"));
            BigDecimal paid = billingMapper.sumBillPayments(tenantId, billId);
            BigDecimal outstanding = amount.subtract(paid).max(ZERO);
            csv.append(csvText(string(row.get("bill_no")))).append(',')
                    .append(periodOf(row.get("period_start"))).append(',')
                    .append(amount.toPlainString()).append(',')
                    .append(paid.toPlainString()).append(',')
                    .append(outstanding.toPlainString()).append(',')
                    .append(csvText(string(row.get("status")))).append(',')
                    .append(csvText(string(row.get("invoice_status")))).append(',')
                    .append(instantText(row.get("created_at"))).append(',')
                    .append(instantText(row.get("due_at"))).append(',')
                    .append(instantText(row.get("paid_at"))).append('\n');
        }
        String suffix = periodStart == null ? "ALL" : YearMonth.from(periodStart).toString();
        return new CsvFile("billings-" + tenantId + "-" + suffix + ".csv",
                csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private List<BillLine> buildLines(long tenantId, Map<String, Object> subscription,
                                      long packageId, Instant from, Instant to) {
        Map<String, BigDecimal> usageByMetric = new HashMap<>();
        for (Map<String, Object> row : billingMapper.sumMeteringByMetric(tenantId, from, to)) {
            usageByMetric.put(string(row.get("metric_code")), decimal(row.get("quantity")));
        }
        List<BillLine> lines = new ArrayList<>();
        BigDecimal packageFee = decimal(subscription.get("price_month")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        lines.add(new BillLine(BASE_ITEM_CODE,
                string(subscription.get("package_name")) + " 月费",
                BigDecimal.ONE, packageFee, packageFee));

        for (Map<String, Object> item : billingMapper.findPackageItemsOf(packageId)) {
            String itemCode = string(item.get("item_code"));
            BigDecimal unitPrice = decimal(item.get("unit_price")).setScale(PRICE_SCALE, RoundingMode.HALF_UP);
            if (unitPrice.compareTo(ZERO) <= 0) {
                continue;
            }
            BigDecimal used = usageByMetric.getOrDefault(itemCode, ZERO);
            BigDecimal quota = new BigDecimal(number(item.get("quota")));
            BigDecimal overage = used.subtract(quota);
            if (overage.compareTo(ZERO) <= 0) {
                continue;
            }
            BigDecimal amount = overage.multiply(unitPrice).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            lines.add(new BillLine(itemCode, string(item.get("item_name")), overage, unitPrice, amount));
        }
        return lines;
    }

    private BillView toBillView(long tenantId, Map<String, Object> row) {
        long billId = number(row.get("id"));
        BigDecimal amount = decimal(row.get("amount"));
        BigDecimal paid = billingMapper.sumBillPayments(tenantId, billId);
        List<BillItemView> items = billingMapper.findBillItems(tenantId, billId).stream()
                .map(item -> new BillItemView(
                        number(item.get("id")),
                        string(item.get("item_code")),
                        string(item.get("item_name")),
                        decimal(item.get("quantity")),
                        decimal(item.get("unit_price")),
                        decimal(item.get("amount"))))
                .toList();
        List<BillPaymentView> payments = billingMapper.findBillPayments(tenantId, billId).stream()
                .map(payment -> new BillPaymentView(
                        number(payment.get("id")),
                        string(payment.get("payment_no")),
                        decimal(payment.get("amount")),
                        string(payment.get("method")),
                        instant(payment.get("paid_at")),
                        string(payment.get("remark")),
                        instant(payment.get("created_at"))))
                .toList();
        return new BillView(
                billId,
                number(row.get("tenant_id")),
                string(row.get("bill_no")),
                periodOf(row.get("period_start")),
                date(row.get("period_start")),
                date(row.get("period_end")),
                string(row.get("status")),
                amount,
                paid,
                amount.subtract(paid).max(ZERO),
                string(row.get("currency")),
                instant(row.get("due_at")),
                instant(row.get("paid_at")),
                string(row.get("invoice_status")),
                instant(row.get("created_at")),
                items,
                payments);
    }

    private Map<String, Object> requireBill(long tenantId, long billId) {
        Map<String, Object> bill = billingMapper.findBill(tenantId, billId);
        if (bill == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "账单不存在: " + billId);
        }
        return bill;
    }

    private long requireTenant(Long tenantId) {
        if (tenantId == null || tenantId <= 0) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "tenant_id 必须为正整数");
        }
        if (tenantMapper.findById(tenantId) == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "租户不存在: " + tenantId);
        }
        return tenantId;
    }

    private YearMonth parsePeriod(String period) {
        try {
            return YearMonth.parse(period);
        } catch (DateTimeParseException ex) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "账期格式应为 YYYY-MM: " + period);
        }
    }

    /**
     * 平台运维按目标租户出账/查询时，临时切换租户上下文以满足 RLS WITH CHECK；结束后恢复。
     */
    private <T> T withTenant(long tenantId, Supplier<T> action) {
        TenantContext.Snapshot previous = TenantContext.get();
        TenantContext.set(tenantId, null, "ADMIN", null, false);
        try {
            return action.get();
        } finally {
            if (previous != null) {
                TenantContext.set(previous.tenantId(), previous.userId(), previous.clientType(),
                        previous.requestId(), previous.crossTenant(), previous.platformOps());
            } else {
                TenantContext.clear();
            }
        }
    }

    private String periodOf(Object value) {
        LocalDate periodStart = date(value);
        return periodStart == null ? null : YearMonth.from(periodStart).toString();
    }

    private LocalDate date(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        if (value instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        return null;
    }

    private Instant instant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        return null;
    }

    private String instantText(Object value) {
        Instant instant = instant(value);
        return instant == null ? "" : instant.toString();
    }

    private long number(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }

    private BigDecimal decimal(Object value) {
        if (value == null) {
            return ZERO;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return new BigDecimal(value.toString());
    }

    private String string(Object value) {
        return value == null ? null : value.toString();
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String defaultCurrency(String currency) {
        return currency == null || currency.isBlank() ? "CNY" : currency;
    }

    private String csvText(String value) {
        if (value == null) {
            return "";
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    private record BillLine(String itemCode, String itemName, BigDecimal quantity,
                            BigDecimal unitPrice, BigDecimal amount) {
    }

    public record CsvFile(String filename, byte[] content) {
    }
}
