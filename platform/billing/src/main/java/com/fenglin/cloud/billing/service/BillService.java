package com.fenglin.cloud.billing.service;

import com.fenglin.cloud.billing.BillingProperties;
import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.BillRow;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.LineRow;
import com.fenglin.cloud.billing.repository.PlanRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;
import com.fenglin.cloud.billing.repository.UsageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 账单生成与状态机：按周期、按变更差价（整期计费）生成；同账期幂等，已出账不可改。
 * 用量计费本期留桩：写入 0 金额行并标注 usageIncomplete，不影响账单正确性。
 */
@Service
public class BillService {

    private static final DateTimeFormatter BILL_MONTH = DateTimeFormatter.ofPattern("yyyyMM")
            .withZone(ZoneOffset.UTC);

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
        Calculation calc = calculate(subscription);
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

    public BillingDtos.BillView get(String billId) {
        return view(documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId)));
    }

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

    public boolean hasOutstanding(String tenantId) {
        return documents.outstandingCount(tenantId, Instant.now(clock)) > 0;
    }

    public boolean hasBillForCurrentPeriod(SubscriptionRepository.SubscriptionRow subscription) {
        return documents.findBillByPeriod(subscription.tenantId(), subscription.subscriptionId(),
                subscription.currentPeriodStart(), subscription.currentPeriodEnd()).isPresent();
    }

    private void insertLines(String billId, List<LineRow> lines) {
        for (LineRow line : lines) {
            documents.insertLine(billId, line);
        }
    }

    private Calculation calculate(SubscriptionRepository.SubscriptionRow subscription) {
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

        boolean usageIncomplete = true;
        if (!properties.isUsageEnforcement()) {
            lines.add(line("USAGE", "USAGE", "用量计费本期未启用（按 0 计价）",
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, taxRate, order));
        }
        BigDecimal discount = BigDecimal.ZERO;
        BigDecimal taxable = subtotal.subtract(discount);
        BigDecimal tax = taxable.multiply(taxRate).setScale(4, RoundingMode.HALF_UP);
        BigDecimal total = taxable.add(tax).setScale(4, RoundingMode.HALF_UP);
        String remark = usageIncomplete ? "用量计费未启用，usageIncomplete=true" : null;
        return new Calculation(version.currency(), subtotal, discount, taxRate, tax, total,
                usageIncomplete, remark, lines);
    }

    private static LineRow line(String type, String code, String description, BigDecimal quantity,
                                BigDecimal unitPrice, BigDecimal amount, BigDecimal taxRate,
                                int order) {
        BigDecimal tax = amount.multiply(taxRate).setScale(4, RoundingMode.HALF_UP);
        return new LineRow("bl_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                type, code, description, quantity, unitPrice, amount, taxRate, tax, order);
    }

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
