package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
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
import com.fenglin.cloud.billing.repository.AdjustmentRepository;
import com.fenglin.cloud.billing.repository.AdjustmentRepository.AdjustmentLineRow;
import com.fenglin.cloud.billing.repository.AdjustmentRepository.AdjustmentRow;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository;
import com.fenglin.cloud.billing.repository.PlanRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository.ItemRow;
import com.fenglin.cloud.billing.repository.SubscriptionRepository.SubscriptionRow;

/**
 * 比例折算：按「剩余天数 / 账期天数」折算未使用金额（贷记）与新配置金额（借记），
 * 生成调整账单；净额为负时自动生成退款单，为正时生成调整账单并入账单收款流程。
 *
 * <p>幂等：同一订阅 + 幂等键唯一；自动折算的幂等键由「变更类型 + 目标配置 + 生效秒」构成，
 * 重复调用返回同一调整单。金额 DECIMAL(20,4)、HALF_UP，比例的中间计算保留 8 位。</p>
 */
@Service
public class ProrationService {

    private static final DateTimeFormatter NO_DAY = DateTimeFormatter.ofPattern("yyyyMMdd")
            .withZone(ZoneOffset.UTC);

    private final SubscriptionRepository subscriptions;
    private final PlanCatalogService plans;
    private final BillService bills;
    private final AdjustmentRepository adjustments;
    private final RefundService refunds;
    private final BillingDocumentRepository documents;
    private final BillingProperties properties;
    private final BillingEventPublisher events;
    private final Clock clock;

    public ProrationService(SubscriptionRepository subscriptions, PlanCatalogService plans,
                            BillService bills, AdjustmentRepository adjustments,
                            RefundService refunds, BillingDocumentRepository documents,
                            BillingProperties properties, BillingEventPublisher events, Clock clock) {
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.bills = bills;
        this.adjustments = adjustments;
        this.refunds = refunds;
        this.documents = documents;
        this.properties = properties;
        this.events = events;
        this.clock = clock;
    }

    public BillingDtos.ProrationPreview preview(String subscriptionId,
                                                BillingDtos.AdjustmentRequest request) {
        SubscriptionRow subscription = require(subscriptionId);
        Calculation calculation = calculate(subscription, request);
        return new BillingDtos.ProrationPreview(subscriptionId, calculation.currency,
                calculation.effectiveAt.toString(), calculation.periodStart.toString(),
                calculation.periodEnd.toString(), calculation.totalDays, calculation.remainingDays,
                BillingDtos.money(calculation.currentRecurring),
                BillingDtos.money(calculation.targetRecurring),
                BillingDtos.money(calculation.credit), BillingDtos.money(calculation.charge),
                BillingDtos.money(calculation.tax), BillingDtos.money(calculation.net));
    }

    /** 管理端手工折算入口：类型 PLAN_CHANGE / SEAT_CHANGE / CANCELLATION。 */
    @Transactional
    public BillingDtos.AdjustmentView create(String subscriptionId,
                                             BillingDtos.AdjustmentRequest request,
                                             String idempotencyKey) {
        SubscriptionRow subscription = require(subscriptionId);
        String key = idempotencyKey == null || idempotencyKey.isBlank()
                ? manualKey(subscription, request) : idempotencyKey.trim();
        Optional<AdjustmentRow> existing = adjustments.findByIdem(subscriptionId, key);
        if (existing.isPresent()) {
            return view(existing.get());
        }
        Calculation calculation = calculate(subscription, request);
        return view(createInternal(subscription, calculation, key, "manual"));
    }

    /** 即时换套餐：升级/平级按天折算差价并生成调整单（降级仍走下期生效）。 */
    @Transactional
    public Optional<BillingDtos.AdjustmentView> recordPlanChange(SubscriptionRow subscription,
                                                                 PlanRepository.VersionRow target,
                                                                 int seats, Instant effectiveAt) {
        if (!properties.isProrationEnabled()) {
            return Optional.empty();
        }
        Calculation calculation = calculate(subscription,
                new BillingDtos.AdjustmentRequest("PLAN_CHANGE", target.planCode(),
                        target.version(), seats, "即时换套餐按天折算", effectiveAt.toString(), null));
        if (calculation.net.signum() == 0) {
            return Optional.empty();
        }
        String key = "auto:plan:" + target.planCode() + "@" + target.version() + ":" + seats + ":"
                + effectiveAt.getEpochSecond();
        return adjustments.findByIdem(subscription.subscriptionId(), key)
                .map(this::view)
                .or(() -> Optional.of(view(createInternal(subscription, calculation, key, "system"))));
    }

    /** 即时扩容席位：仅对新增席位按天补收差价。 */
    @Transactional
    public Optional<BillingDtos.AdjustmentView> recordSeatChange(SubscriptionRow subscription,
                                                                 int seats, Instant effectiveAt) {
        if (!properties.isProrationEnabled() || seats <= subscription.seats()) {
            return Optional.empty();
        }
        Calculation calculation = calculate(subscription,
                new BillingDtos.AdjustmentRequest("SEAT_CHANGE", null, null, seats,
                        "即时扩容按天折算", effectiveAt.toString(), null));
        if (calculation.net.signum() <= 0) {
            return Optional.empty();
        }
        String key = "auto:seat:" + subscription.seats() + "->" + seats + ":"
                + effectiveAt.getEpochSecond();
        return adjustments.findByIdem(subscription.subscriptionId(), key)
                .map(this::view)
                .or(() -> Optional.of(view(createInternal(subscription, calculation, key, "system"))));
    }

    /** 取消订阅：按剩余天数折算未使用金额并生成退款单。 */
    @Transactional
    public Optional<BillingDtos.AdjustmentView> recordCancellation(SubscriptionRow subscription,
                                                                   Instant effectiveAt) {
        if (!properties.isProrationEnabled()) {
            return Optional.empty();
        }
        Calculation calculation = calculate(subscription,
                new BillingDtos.AdjustmentRequest("CANCELLATION", null, null, null,
                        "取消订阅按天折算退款", effectiveAt.toString(), null));
        if (calculation.credit.signum() <= 0) {
            return Optional.empty();
        }
        String key = "auto:cancel:" + effectiveAt.getEpochSecond();
        return adjustments.findByIdem(subscription.subscriptionId(), key)
                .map(this::view)
                .or(() -> Optional.of(view(createInternal(subscription, calculation, key, "system"))));
    }

    /**
     * 处理相关数据，入参依次为adjustmentId 入参。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.AdjustmentView issue(String adjustmentId) {
        AdjustmentRow adjustment = requireAdjustment(adjustmentId);
        if ("SETTLED".equals(adjustment.status()) || "VOID".equals(adjustment.status())) {
            throw BillingErrors.subscriptionState("调整单已结算或作废：" + adjustment.status());
        }
        if ("ISSUED".equals(adjustment.status())) {
            return view(adjustment);
        }
        if (adjustment.billId() != null) {
            bills.issue(adjustment.billId());
        }
        Instant now = Instant.now(clock);
        adjustments.updateStatus(adjustmentId, "ISSUED", adjustment.billId(), now);
        AdjustmentRow updated = requireAdjustment(adjustmentId);
        publish(updated, "ADJUSTMENT_ISSUED");
        return view(updated);
    }

    /**
     * 处理相关数据，入参依次为adjustmentId 入参。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.AdjustmentView settle(String adjustmentId) {
        AdjustmentRow adjustment = requireAdjustment(adjustmentId);
        if ("SETTLED".equals(adjustment.status())) {
            return view(adjustment);
        }
        if (!"ISSUED".equals(adjustment.status())) {
            throw BillingErrors.subscriptionState("仅已出具的调整单可结算：" + adjustment.status());
        }
        adjustments.updateStatus(adjustmentId, "SETTLED", adjustment.billId(), Instant.now(clock));
        AdjustmentRow updated = requireAdjustment(adjustmentId);
        publish(updated, "ADJUSTMENT_SETTLED");
        return view(updated);
    }

    /**
     * 处理相关数据，入参依次为adjustmentId 入参、变更原因。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.AdjustmentView voidAdjustment(String adjustmentId, String reason) {
        AdjustmentRow adjustment = requireAdjustment(adjustmentId);
        if ("SETTLED".equals(adjustment.status())) {
            throw BillingErrors.subscriptionState("已结算调整单不能作废");
        }
        if ("VOID".equals(adjustment.status())) {
            return view(adjustment);
        }
        adjustments.updateStatus(adjustmentId, "VOID", null, Instant.now(clock));
        return view(requireAdjustment(adjustmentId));
    }

    /**
     * 获取相关数据，入参依次为adjustmentId 入参。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @return 相关数据
     */
    public BillingDtos.AdjustmentView get(String adjustmentId) {
        return view(requireAdjustment(adjustmentId));
    }

    public BillingDtos.PageResult<BillingDtos.AdjustmentView> list(String tenantId, int page,
                                                                   int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        List<BillingDtos.AdjustmentView> items = adjustments
                .list(tenantId, (safePage - 1) * safeSize, safeSize).stream()
                .map(this::view).toList();
        long total = adjustments.count(tenantId);
        return new BillingDtos.PageResult<>(items, total, safePage, safeSize,
                (int) Math.ceil(total / (double) safeSize));
    }

    // ---------------------------------------------------------------- 计算

    private Calculation calculate(SubscriptionRow subscription, BillingDtos.AdjustmentRequest request) {
        if (request == null || request.adjustmentType() == null) {
            throw BillingErrors.invalid("adjustmentType 必填（PLAN_CHANGE/SEAT_CHANGE/CANCELLATION）");
        }
        String type = request.adjustmentType();
        if (!List.of("PLAN_CHANGE", "SEAT_CHANGE", "CANCELLATION").contains(type)) {
            throw BillingErrors.invalid("不支持的调整类型：" + type);
        }
        PlanRepository.VersionRow current = plans.requirePublishedVersion(subscription.planCode(),
                subscription.planVersion());
        Instant periodStart = subscription.currentPeriodStart();
        Instant periodEnd = subscription.currentPeriodEnd();
        Instant effectiveAt = request.effectiveAt() == null || request.effectiveAt().isBlank()
                ? Instant.now(clock) : Instant.parse(request.effectiveAt());
        if (!effectiveAt.isAfter(periodStart)) {
            effectiveAt = periodStart;
        }
        if (!effectiveAt.isBefore(periodEnd)) {
            effectiveAt = periodEnd.minusSeconds(1);
        }
        int totalDays = days(periodStart, periodEnd);
        int remainingDays = days(effectiveAt, periodEnd);
        BigDecimal ratio = BigDecimal.valueOf(remainingDays)
                .divide(BigDecimal.valueOf(totalDays), 8, RoundingMode.HALF_UP);

        BigDecimal currentRecurring = recurring(subscription, current, subscription.seats());
        BigDecimal targetRecurring = BigDecimal.ZERO;
        if (!"CANCELLATION".equals(type)) {
            PlanRepository.VersionRow targetVersion = current;
            if ("PLAN_CHANGE".equals(type)) {
                if (request.targetPlanCode() == null || request.targetPlanCode().isBlank()) {
                    throw BillingErrors.invalid("换套餐折算必须指定 targetPlanCode");
                }
                targetVersion = plans.requirePublishedVersion(request.targetPlanCode(),
                        request.targetPlanVersion());
            }
            int targetSeats = request.seats() == null ? subscription.seats() : request.seats();
            if (targetSeats < 1) {
                throw BillingErrors.invalid("折算席位必须 ≥1");
            }
            targetRecurring = recurring(subscription, targetVersion, targetSeats);
        }
        BigDecimal credit = currentRecurring.multiply(ratio).setScale(4, RoundingMode.HALF_UP);
        BigDecimal charge = targetRecurring.multiply(ratio).setScale(4, RoundingMode.HALF_UP);
        BigDecimal taxRate = properties.getTaxRate();
        BigDecimal tax = charge.subtract(credit).multiply(taxRate).setScale(4, RoundingMode.HALF_UP);
        BigDecimal net = charge.subtract(credit).add(tax).setScale(4, RoundingMode.HALF_UP);
        return new Calculation(type, current.currency(), effectiveAt, periodStart, periodEnd,
                totalDays, remainingDays, currentRecurring, targetRecurring, credit, charge, tax,
                net);
    }

    /**
     * 当前账期经常性收入：套餐基础价 + 超出席位价 + 加购单元价。
     * 换套餐时按目标版本价格重算仍在售的加购单元，已不在目标版本的单元不再计费。
     */
    private BigDecimal recurring(SubscriptionRow subscription, PlanRepository.VersionRow version,
                                 int seats) {
        BigDecimal amount = version.basePrice();
        int extraSeats = Math.max(0, seats - plans.includedSeats(version));
        amount = amount.add(plans.seatPrice(version).multiply(BigDecimal.valueOf(extraSeats)));
        for (ItemRow item : subscriptions.items(subscription.subscriptionId())) {
            if (!"ACTIVE".equals(item.status()) || !"UNIT".equals(item.itemType())) {
                continue;
            }
            PlanRepository.UnitRow unit = plans.findUnit(version.planCode(), version.version(),
                    item.itemCode()).orElse(null);
            if (unit == null || unit.included() || unit.addonPrice().signum() <= 0) {
                continue;
            }
            amount = amount.add(unit.addonPrice().multiply(item.quantity()));
        }
        return amount.setScale(4, RoundingMode.HALF_UP);
    }

    private AdjustmentRow createInternal(SubscriptionRow subscription, Calculation calculation,
                                         String idempotencyKey, String operator) {
        Instant now = Instant.now(clock);
        String adjustmentId = "adj_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        long seq = documents.nextSequence("adjustment_no");
        String adjustmentNo = "ADJ" + NO_DAY.format(now) + String.format("%06d", seq % 1000000);
        List<AdjustmentLineRow> lines = new ArrayList<>();
        int order = 10;
        if (calculation.credit.signum() > 0) {
            lines.add(adjustmentLine("CREDIT",
                    "按天折算退还未使用部分（剩余 " + calculation.remainingDays + "/"
                            + calculation.totalDays + " 天）",
                    BigDecimal.valueOf(calculation.remainingDays),
                    calculation.credit.negate(), calculation.credit.negate(), order));
            order += 10;
        }
        if (calculation.charge.signum() > 0) {
            lines.add(adjustmentLine("CHARGE",
                    "按天折算收取新配置（剩余 " + calculation.remainingDays + "/"
                            + calculation.totalDays + " 天）",
                    BigDecimal.valueOf(calculation.remainingDays),
                    calculation.charge, calculation.charge, order));
        }
        // 以行税额汇总作为调整单/账单表头税额，避免逐行四舍五入后与表头出现分差
        BigDecimal taxAmount = lines.stream().map(AdjustmentLineRow::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        BigDecimal netAmount = calculation.charge.subtract(calculation.credit).add(taxAmount)
                .setScale(4, RoundingMode.HALF_UP);
        AdjustmentRow row = new AdjustmentRow(adjustmentId, subscription.tenantId(),
                subscription.subscriptionId(), adjustmentNo, calculation.type, null,
                calculation.currency, calculation.credit, calculation.charge, taxAmount,
                netAmount, "DRAFT", null, calculation.effectiveAt, calculation.periodStart,
                calculation.periodEnd, idempotencyKey, operator, now, now);
        adjustments.insert(row);
        for (AdjustmentLineRow line : lines) {
            adjustments.insertLine(adjustmentId, line);
        }
        if (netAmount.signum() > 0) {
            BillingDtos.BillView bill = bills.createAdjustmentBill(subscription, adjustmentNo,
                    calculation.effectiveAt, calculation.periodEnd,
                    lines.stream().map(line -> new BillingDocumentRepository.LineRow(
                            "bl_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                            line.lineType().equals("CREDIT") ? "ADJUST_CREDIT" : "ADJUST_CHARGE",
                            "PRORATION", line.description(), line.quantity(), line.unitPrice(),
                            line.amount(), line.taxRate(), line.taxAmount(), line.sortOrder()))
                            .toList(),
                    calculation.charge.subtract(calculation.credit), taxAmount,
                    netAmount, "比例折算调整账单 " + adjustmentNo, operator);
            adjustments.updateStatus(adjustmentId, "DRAFT", bill.billId(), now);
        } else if (netAmount.signum() < 0) {
            refunds.createForAdjustment(requireAdjustment(adjustmentId),
                    netAmount.negate(), "比例折算退款 " + adjustmentNo);
        }
        return requireAdjustment(adjustmentId);
    }

    private AdjustmentLineRow adjustmentLine(String type, String description, BigDecimal quantity,
                                             BigDecimal amount, BigDecimal taxBase, int order) {
        BigDecimal tax = taxBase.multiply(properties.getTaxRate()).setScale(4, RoundingMode.HALF_UP);
        BigDecimal unitPrice = quantity.signum() == 0 ? BigDecimal.ZERO
                : amount.divide(quantity, 4, RoundingMode.HALF_UP);
        return new AdjustmentLineRow("ajl_" + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 20), type, description, quantity, unitPrice, amount,
                properties.getTaxRate(), tax, order);
    }

    private static int days(Instant from, Instant to) {
        long seconds = Duration.between(from, to).getSeconds();
        if (seconds <= 0) {
            return 0;
        }
        return (int) Math.ceil(seconds / 86400.0);
    }

    private String manualKey(SubscriptionRow subscription, BillingDtos.AdjustmentRequest request) {
        return "manual:" + request.adjustmentType() + ":"
                + (request.targetPlanCode() == null ? "-" : request.targetPlanCode()) + ":"
                + (request.seats() == null ? subscription.seats() : request.seats()) + ":"
                + (request.effectiveAt() == null ? "now" : request.effectiveAt());
    }

    private AdjustmentRow requireAdjustment(String adjustmentId) {
        return adjustments.find(adjustmentId)
                .orElseThrow(() -> BillingErrors.notFound("调整单不存在：" + adjustmentId));
    }

    private SubscriptionRow require(String subscriptionId) {
        return subscriptions.findById(subscriptionId)
                .orElseThrow(() -> BillingErrors.notFound("订阅不存在：" + subscriptionId));
    }

    private void publish(AdjustmentRow row, String changeType) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("adjustmentId", row.adjustmentId());
        payload.put("adjustmentNo", row.adjustmentNo());
        payload.put("subscriptionId", row.subscriptionId());
        payload.put("adjustmentType", row.adjustmentType());
        payload.put("status", row.status());
        payload.put("netAmount", BillingDtos.money(row.netAmount()));
        payload.put("currency", row.currency());
        payload.put("changeType", changeType);
        events.publish(BillingEventPublisher.TOPIC_ADJUSTMENT_ISSUED, row.tenantId(), payload);
    }

    private BillingDtos.AdjustmentView view(AdjustmentRow row) {
        List<BillingDtos.AdjustmentLineView> lines = adjustments.lines(row.adjustmentId()).stream()
                .map(line -> new BillingDtos.AdjustmentLineView(line.lineId(), line.lineType(),
                        line.description(), BillingDtos.qty(line.quantity()),
                        BillingDtos.money(line.unitPrice()), BillingDtos.money(line.amount()),
                        line.taxRate().toPlainString(), BillingDtos.money(line.taxAmount()),
                        line.sortOrder()))
                .toList();
        return new BillingDtos.AdjustmentView(row.adjustmentId(), row.tenantId(),
                row.subscriptionId(), row.adjustmentNo(), row.adjustmentType(), row.status(),
                row.currency(), BillingDtos.money(row.creditAmount()),
                BillingDtos.money(row.chargeAmount()), BillingDtos.money(row.taxAmount()),
                BillingDtos.money(row.netAmount()), BillingDtos.iso(row.effectiveAt()),
                BillingDtos.iso(row.periodStart()), BillingDtos.iso(row.periodEnd()),
                row.billId(), row.reason(), BillingDtos.iso(row.createdAt()), lines);
    }

    private record Calculation(String type, String currency, Instant effectiveAt, Instant periodStart,
                               Instant periodEnd, int totalDays, int remainingDays,
                               BigDecimal currentRecurring, BigDecimal targetRecurring,
                               BigDecimal credit, BigDecimal charge, BigDecimal tax, BigDecimal net) {
    }
}
