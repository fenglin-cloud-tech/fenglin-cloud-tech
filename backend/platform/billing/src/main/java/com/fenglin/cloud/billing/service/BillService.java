package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.config.BillingProperties;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.BillRow;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.LineRow;
import com.fenglin.cloud.billing.repository.PlanRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;
import com.fenglin.cloud.billing.repository.UsageRepository;

/**
 * 账单生成与状态机：按周期、按变更差价（整期计费）生成；同账期幂等，已出账不可改。
 * 用量计费本期留桩：写入 0 金额行并标注 usageIncomplete，不影响账单正确性。
 */
@Service
public class BillService {

    private static final DateTimeFormatter BILL_MONTH = DateTimeFormatter.ofPattern("yyyyMM")
            .withZone(ZoneOffset.UTC);
    /** 账期内按量计价的计量项（席位/单元已由订阅项计价，不重复计费）。 */
    private static final List<String> USAGE_METERS = List.of("api_calls", "storage_gb",
            "event_pushes", "workflow_instances", "export_rows");

    private final BillingDocumentRepository documents;
    private final SubscriptionRepository subscriptions;
    private final PlanCatalogService plans;
    private final UsageRepository usage;
    private final BillingProperties properties;
    private final BillingEventPublisher events;
    private final BillingJson json;
    private final Clock clock;

    public BillService(BillingDocumentRepository documents, SubscriptionRepository subscriptions,
                       PlanCatalogService plans, UsageRepository usage, BillingProperties properties,
                       BillingEventPublisher events, BillingJson json, Clock clock) {
        this.documents = documents;
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.usage = usage;
        this.properties = properties;
        this.events = events;
        this.json = json;
        this.clock = clock;
    }

    @Transactional
    public Optional<BillingDtos.BillView> generate(SubscriptionRepository.SubscriptionRow subscription,
                                                   Instant periodStart, Instant periodEnd,
                                                   String operatorId) {
        if (properties.isPrivateMode() || "INTERNAL".equals(subscription.planCode())) {
            return Optional.empty();
        }
        BillRow existing = documents.findBillByPeriod(subscription.tenantId(),
                subscription.subscriptionId(), periodStart, periodEnd).orElse(null);
        if (existing != null && !"DRAFT".equals(existing.status())) {
            throw BillingErrors.billIssued("账单已出具，金额不可修改：" + existing.billNo());
        }
        Calculation calc = calculate(subscription, periodStart, periodEnd);
        Instant now = Instant.now(clock);
        if (existing == null) {
            String billId = "bill_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
            String tenantCode = tenantCode(subscription.tenantId());
            long seq = documents.nextSequence("bill_no");
            String billNo = "BILL-" + BILL_MONTH.format(now) + "-" + tenantCode + "-"
                    + String.format("%04d", seq % 10000);
            BillRow row = new BillRow(billId, subscription.tenantId(), subscription.subscriptionId(),
                    billNo, periodStart, periodEnd, calc.currency, calc.subtotal, calc.discount,
                    calc.taxRate, calc.taxAmount, calc.total, BigDecimal.ZERO, "DRAFT", null,
                    null, null, calc.usageIncomplete, calc.remark, operatorId);
            documents.insertBill(row);
            insertLines(billId, calc.lines);
            return Optional.of(view(row));
        }
        documents.deleteLines(existing.billId());
        documents.updateBillAmounts(existing.billId(), calc.subtotal, calc.discount, calc.taxAmount,
                calc.total, calc.usageIncomplete, now);
        insertLines(existing.billId(), calc.lines);
        return Optional.of(view(documents.findBill(existing.billId()).orElseThrow()));
    }

    @Transactional
    public BillingDtos.BillView generateForPeriod(String subscriptionId, Instant periodStart,
                                                  Instant periodEnd, String operatorId) {
        SubscriptionRepository.SubscriptionRow subscription = subscriptions.findById(subscriptionId)
                .orElseThrow(() -> BillingErrors.notFound("订阅不存在：" + subscriptionId));
        return generate(subscription, periodStart, periodEnd, operatorId)
                .orElseThrow(() -> BillingErrors.subscriptionState("内部/私有化订阅不生成对外账单"));
    }

    /**
     * 由调整单生成调整账单（正数净额才生成）：沿用账单号段、收款与开票能力，
     * 账期取变更生效时刻至当期结束，避免与整期账单冲突。
     */
    @Transactional
    public BillingDtos.BillView createAdjustmentBill(
            SubscriptionRepository.SubscriptionRow subscription, String adjustmentNo,
            Instant periodStart, Instant periodEnd, List<LineRow> lines, BigDecimal subtotal,
            BigDecimal taxAmount, BigDecimal totalAmount, String remark, String operatorId) {
        if (documents.findBillByPeriod(subscription.tenantId(), subscription.subscriptionId(),
                periodStart, periodEnd).isPresent()) {
            throw BillingErrors.billIssued("调整时段已存在账单，请核对后重试：" + adjustmentNo);
        }
        Instant now = Instant.now(clock);
        String billId = "bill_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        long seq = documents.nextSequence("bill_no");
        String billNo = "ADJ-" + BILL_MONTH.format(now) + "-" + tenantCode(subscription.tenantId())
                + "-" + String.format("%04d", seq % 10000);
        BillRow row = new BillRow(billId, subscription.tenantId(), subscription.subscriptionId(),
                billNo, periodStart, periodEnd, properties.getCurrency(), subtotal, BigDecimal.ZERO,
                properties.getTaxRate(), taxAmount, totalAmount, BigDecimal.ZERO, "DRAFT", null,
                null, null, false, remark == null ? ("调整账单 " + adjustmentNo) : remark, operatorId);
        documents.insertBill(row);
        insertLines(billId, lines);
        return view(row);
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.BillView issue(String billId) {
        BillRow bill = documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
        if ("ISSUED".equals(bill.status()) || "PARTIALLY_PAID".equals(bill.status())
                || "PAID".equals(bill.status())) {
            throw BillingErrors.billIssued("账单已出具：" + bill.billNo());
        }
        if ("VOID".equals(bill.status())) {
            throw BillingErrors.billIssued("账单已作废，不能出具");
        }
        Instant now = Instant.now(clock);
        Instant dueDate = now.plusSeconds(30 * 86400L);
        documents.updateBillStatus(billId, "ISSUED", dueDate, now, null, bill.paidAmount(), now);
        closeUsage(bill, now);
        BillRow updated = documents.findBill(billId).orElseThrow();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("billId", updated.billId());
        payload.put("billNo", updated.billNo());
        payload.put("subscriptionId", updated.subscriptionId());
        payload.put("totalAmount", BillingDtos.money(updated.totalAmount()));
        payload.put("currency", updated.currency());
        payload.put("periodStart", BillingDtos.iso(updated.periodStart()));
        payload.put("periodEnd", BillingDtos.iso(updated.periodEnd()));
        events.publish(BillingEventPublisher.TOPIC_BILL_ISSUED, updated.tenantId(), payload);
        return view(updated);
    }

    /**
     * 处理相关数据，入参依次为billId 入参、变更原因。
     *
     * @param billId billId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.BillView voidBill(String billId, String reason) {
        BillRow bill = documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
        if ("VOID".equals(bill.status())) {
            return view(bill);
        }
        if (bill.paidAmount().signum() > 0) {
            throw BillingErrors.billIssued("账单已有收款，不能作废");
        }
        documents.updateBillStatus(billId, "VOID", bill.dueDate(), bill.issuedAt(), null,
                bill.paidAmount(), Instant.now(clock));
        return view(documents.findBill(billId).orElseThrow());
    }

    /**
     * 获取相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    public BillingDtos.BillView get(String billId) {
        return view(documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId)));
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、页码、每页条数。
     *
     * @param tenantId 租户标识
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public BillingDtos.PageResult<BillingDtos.BillView> list(String tenantId, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        List<BillingDtos.BillView> items = documents
                .listBills(tenantId, (safePage - 1) * safeSize, safeSize).stream()
                .map(this::view).toList();
        long total = documents.countBills(tenantId);
        return new BillingDtos.PageResult<>(items, total, safePage, safeSize,
                (int) Math.ceil(total / (double) safeSize));
    }

    /**
     * 判断相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public boolean hasOutstanding(String tenantId) {
        return documents.outstandingCount(tenantId, Instant.now(clock)) > 0;
    }

    /**
     * 判断相关数据，入参依次为订阅。
     *
     * @param subscription 订阅
     *
     * @return 相关数据
     */
    public boolean hasBillForCurrentPeriod(SubscriptionRepository.SubscriptionRow subscription) {
        return documents.findBillByPeriod(subscription.tenantId(), subscription.subscriptionId(),
                subscription.currentPeriodStart(), subscription.currentPeriodEnd()).isPresent();
    }

    private void insertLines(String billId, List<LineRow> lines) {
        for (LineRow line : lines) {
            documents.insertLine(billId, line);
        }
    }

    private Calculation calculate(SubscriptionRepository.SubscriptionRow subscription,
                                  Instant periodStart, Instant periodEnd) {
        PlanRepository.VersionRow version = plans.requirePublishedVersion(subscription.planCode(),
                subscription.planVersion());
        int includedSeats = plans.includedSeats(version);
        BigDecimal seatPrice = plans.seatPrice(version);
        BigDecimal taxRate = properties.getTaxRate();
        List<LineRow> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        int order = 10;

        BigDecimal base = version.basePrice();
        lines.add(line("PLAN", subscription.planCode(),
                "套餐基础价 · " + subscription.planCode() + " v" + subscription.planVersion(),
                BigDecimal.ONE, base, base, taxRate, order));
        subtotal = subtotal.add(base);
        order += 10;

        int extraSeats = Math.max(0, subscription.seats() - includedSeats);
        if (extraSeats > 0) {
            BigDecimal amount = seatPrice.multiply(BigDecimal.valueOf(extraSeats))
                    .setScale(4, RoundingMode.HALF_UP);
            lines.add(line("SEAT", "SEAT", "超出席位 " + extraSeats + " × " + seatPrice.toPlainString(),
                    BigDecimal.valueOf(extraSeats), seatPrice, amount, taxRate, order));
            subtotal = subtotal.add(amount);
            order += 10;
        }

        for (SubscriptionRepository.ItemRow item : subscriptions.items(subscription.subscriptionId())) {
            if (!"ACTIVE".equals(item.status()) || !"UNIT".equals(item.itemType())) {
                continue;
            }
            BigDecimal amount = item.quantity().multiply(item.unitPrice())
                    .setScale(4, RoundingMode.HALF_UP);
            lines.add(line("UNIT", item.itemCode(), "加购单元 " + item.itemCode(),
                    item.quantity(), item.unitPrice(), amount, taxRate, order));
            subtotal = subtotal.add(amount);
            order += 10;
        }

        boolean usageIncomplete;
        if (!properties.isUsageEnforcement()) {
            lines.add(line("USAGE", "USAGE", "用量计费本期未启用（按 0 计价）",
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, taxRate, order));
            usageIncomplete = true;
        } else {
            usageIncomplete = false;
            // 月度计量聚合从账期所在月开始（账期中途开通也要计入当月采集）
            Instant usageFrom = monthFloor(periodStart);
            long months = Math.max(1, Math.round(
                    Duration.between(usageFrom, periodEnd).toSeconds() / 2_592_000.0));
            for (PlanRepository.MeterRow meter : plans.meters(subscription.planCode(),
                    subscription.planVersion())) {
                if (!USAGE_METERS.contains(meter.meterCode())) {
                    continue;
                }
                List<UsageRepository.RollupRow> rows = usage.rollupsBetween(subscription.tenantId(),
                        meter.meterCode(), usageFrom, periodEnd);
                if (rows.isEmpty()) {
                    if (!"NONE".equalsIgnoreCase(meter.enforcement())) {
                        usageIncomplete = true;
                    }
                    continue;
                }
                BigDecimal quantity = aggregate(rows, meter.aggregation());
                BigDecimal included = meter.includedQty() == null ? BigDecimal.ZERO
                        : "MONTH".equalsIgnoreCase(meter.resetPeriod())
                        ? meter.includedQty().multiply(BigDecimal.valueOf(months))
                        : meter.includedQty();
                UsagePricing.Result priced = UsagePricing.price(quantity, included,
                        meter.overagePrice(), plans.usageTiers(meter));
                if (priced.amount().signum() <= 0) {
                    continue;
                }
                BigDecimal effectivePrice = priced.overageQty().signum() == 0 ? BigDecimal.ZERO
                        : priced.amount().divide(priced.overageQty(), 4, RoundingMode.HALF_UP);
                lines.add(line("USAGE", meter.meterCode(),
                        "按量计费 " + meter.meterCode() + " 超额 "
                                + BillingDtos.qty(priced.overageQty())
                                + (plans.usageTiers(meter).isEmpty() ? "（单价 "
                                + BillingDtos.money(meter.overagePrice()) + "）" : "（阶梯价）"),
                        priced.overageQty(), effectivePrice, priced.amount(), taxRate, order));
                subtotal = subtotal.add(priced.amount());
                order += 10;
            }
        }
        BigDecimal discount = BigDecimal.ZERO;
        BigDecimal taxable = subtotal.subtract(discount);
        BigDecimal tax = taxable.multiply(taxRate).setScale(4, RoundingMode.HALF_UP);
        BigDecimal total = taxable.add(tax).setScale(4, RoundingMode.HALF_UP);
        String remark = usageIncomplete ? "用量计费未启用，usageIncomplete=true" : null;
        return new Calculation(version.currency(), subtotal, discount, taxRate, tax, total,
                usageIncomplete, remark, lines);
    }

    private static BigDecimal aggregate(List<UsageRepository.RollupRow> rows, String aggregation) {
        BigDecimal total = BigDecimal.ZERO;
        for (UsageRepository.RollupRow row : rows) {
            BigDecimal value = row.quantity() == null ? BigDecimal.ZERO : row.quantity();
            total = "MAX".equalsIgnoreCase(aggregation) ? total.max(value) : total.add(value);
        }
        return total;
    }

    /** 账单出具后关闭账期内用量聚合，后续采集不再影响已计费金额。 */
    private void closeUsage(BillRow bill, Instant now) {
        subscriptions.findById(bill.subscriptionId()).ifPresent(subscription -> {
            Instant usageFrom = monthFloor(bill.periodStart());
            for (PlanRepository.MeterRow meter : plans.meters(subscription.planCode(),
                    subscription.planVersion())) {
                if (!USAGE_METERS.contains(meter.meterCode())) {
                    continue;
                }
                usage.rollupsBetween(bill.tenantId(), meter.meterCode(), usageFrom,
                                bill.periodEnd())
                        .forEach(row -> usage.close(bill.tenantId(), meter.meterCode(),
                                row.periodStart(), now));
            }
        });
    }

    private static Instant monthFloor(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).withDayOfMonth(1).truncatedTo(
                ChronoUnit.DAYS).toInstant();
    }

    private static LineRow line(String type, String code, String description, BigDecimal quantity,
                                BigDecimal unitPrice, BigDecimal amount, BigDecimal taxRate,
                                int order) {
        BigDecimal tax = amount.multiply(taxRate).setScale(4, RoundingMode.HALF_UP);
        return new LineRow("bl_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                type, code, description, quantity, unitPrice, amount, taxRate, tax, order);
    }

    /**
     * 处理视图，入参依次为bill 入参。
     *
     * @param bill bill 入参
     *
     * @return 视图
     */
    public BillingDtos.BillView view(BillRow bill) {
        List<BillingDtos.BillLineView> lines = documents.lines(bill.billId()).stream()
                .map(line -> new BillingDtos.BillLineView(line.lineId(), line.lineType(),
                        line.itemCode(), line.description(), BillingDtos.qty(line.quantity()),
                        BillingDtos.money(line.unitPrice()), BillingDtos.money(line.amount()),
                        line.taxRate().toPlainString(), BillingDtos.money(line.taxAmount()),
                        line.sortOrder()))
                .toList();
        return new BillingDtos.BillView(bill.billId(), bill.tenantId(), bill.subscriptionId(),
                bill.billNo(), BillingDtos.iso(bill.periodStart()), BillingDtos.iso(bill.periodEnd()),
                bill.currency(), BillingDtos.money(bill.subtotal()), BillingDtos.money(bill.discount()),
                bill.taxRate().toPlainString(), BillingDtos.money(bill.taxAmount()),
                BillingDtos.money(bill.totalAmount()), BillingDtos.money(bill.paidAmount()),
                bill.status(), BillingDtos.iso(bill.dueDate()), BillingDtos.iso(bill.issuedAt()),
                BillingDtos.iso(bill.paidAt()), bill.usageIncomplete(), bill.remark(), lines);
    }

    static String tenantCode(String tenantId) {
        String code = tenantId == null ? "TENANT" : tenantId.toUpperCase()
                .replace("TNT_", "")
                .replaceAll("[^A-Z0-9]", "");
        if (code.isBlank()) {
            code = "TENANT";
        }
        return code.length() > 12 ? code.substring(0, 12) : code;
    }

    private record Calculation(String currency, BigDecimal subtotal, BigDecimal discount,
                               BigDecimal taxRate, BigDecimal taxAmount, BigDecimal total,
                               boolean usageIncomplete, String remark, List<LineRow> lines) {
    }
}
