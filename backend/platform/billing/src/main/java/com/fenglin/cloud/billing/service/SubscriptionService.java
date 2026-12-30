package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.config.BillingProperties;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository;
import com.fenglin.cloud.billing.repository.PlanRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository.ChangeRow;
import com.fenglin.cloud.billing.repository.SubscriptionRepository.ItemRow;
import com.fenglin.cloud.billing.repository.SubscriptionRepository.SubscriptionRow;
import com.fenglin.cloud.billing.repository.UsageRepository;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 订阅生命周期状态机：试用、开通、变更、续费、停用、恢复、取消、过期。
 * 订阅事实唯一写入口；降级/减席位写入 subscription_change，下期生效。
 */
@Service
public class SubscriptionService {

    static final Set<String> LIVE_STATUSES = Set.of("TRIAL", "ACTIVE", "PAST_DUE", "SUSPENDED");

    private final SubscriptionRepository subscriptions;
    private final PlanRepository planRepository;
    private final PlanCatalogService plans;
    private final UsageRepository usage;
    private final BillingDocumentRepository documents;
    private final BillingProperties properties;
    private final BillingEventPublisher events;
    private final BillingJson json;
    private final BillService bills;
    private final ProrationService proration;
    private final Clock clock;

    public SubscriptionService(SubscriptionRepository subscriptions, PlanRepository planRepository,
                               PlanCatalogService plans, UsageRepository usage,
                               BillingDocumentRepository documents,
                               BillingProperties properties, BillingEventPublisher events,
                               BillingJson json, BillService bills, ProrationService proration,
                               Clock clock) {
        this.subscriptions = subscriptions;
        this.planRepository = planRepository;
        this.plans = plans;
        this.usage = usage;
        this.documents = documents;
        this.properties = properties;
        this.events = events;
        this.json = json;
        this.bills = bills;
        this.proration = proration;
        this.clock = clock;
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.SubscriptionView create(BillingDtos.CreateSubscriptionRequest request) {
        if (request == null || request.tenantId() == null || request.tenantId().isBlank()) {
            throw BillingErrors.invalid("tenantId 必填");
        }
        if (request.planCode() == null || request.planCode().isBlank()) {
            throw BillingErrors.invalid("planCode 必填");
        }
        PlanRepository.PlanRow plan = planRepository.findPlan(request.planCode())
                .orElseThrow(() -> BillingErrors.notFound("套餐不存在：" + request.planCode()));
        if (!"ACTIVE".equals(plan.status())) {
            throw BillingErrors.invalid("套餐已停用：" + request.planCode());
        }
        PlanRepository.VersionRow version = plans.requirePublishedVersion(request.planCode(),
                request.planVersion() == null ? plan.latestVersion() : request.planVersion());
        if (subscriptions.findCurrent(request.tenantId(), plan.productCode()).isPresent()) {
            throw BillingErrors.subscriptionState("租户已有有效订阅，不能重复开通");
        }
        int seats = request.seats() == null ? version.minSeats() : request.seats();
        if (seats < 1) {
            throw BillingErrors.invalid("购买席位必须 ≥1");
        }
        if (seats > version.maxSeats()) {
            throw BillingErrors.seatExceeded("席位超过套餐上限（" + version.maxSeats() + "），请加购或升级套餐");
        }
        int trialDays = request.trialDays() == null ? 0 : request.trialDays();
        if (trialDays < 0 || trialDays > 30) {
            throw BillingErrors.invalid("试用天数必须在 0–30 之间");
        }
        Map<String, PlanRepository.UnitRow> planUnits = new LinkedHashMap<>();
        plans.units(request.planCode(), version.version()) // 单元目录来自已发布版本快照
                .forEach(unit -> planUnits.put(unit.unitCode(), unit));
        List<PlanRepository.UnitRow> addons = new ArrayList<>();
        LinkedHashSet<String> required = new LinkedHashSet<>();
        if (request.requiredUnits() != null) {
            required.addAll(request.requiredUnits());
        }
        List<String> missing = new ArrayList<>();
        for (String unitCode : required) {
            PlanRepository.UnitRow unit = planUnits.get(unitCode);
            if (unit == null) {
                missing.add(unitCode);
                continue;
            }
            if (!unit.included()) {
                if (unit.addonPrice().signum() <= 0) {
                    missing.add(unitCode);
                } else {
                    addons.add(unit);
                }
            }
        }
        if (!missing.isEmpty()) {
            throw BillingErrors.suiteUnitMissing("套餐未覆盖套件必选单元且不可加购：" + String.join(",", missing));
        }

        Instant now = Instant.now(clock);
        String subscriptionId = "sub_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Instant periodEnd = trialDays > 0 ? now.plusSeconds(trialDays * 86400L)
                : cycleEnd(now, version.billingCycle());
        Instant trialEnd = trialDays > 0 ? periodEnd : null;
        String status = trialDays > 0 ? "TRIAL" : "ACTIVE";
        String source = request.source() == null ? "ADMIN" : request.source();
        String cycle = request.billingCycle() == null ? version.billingCycle() : request.billingCycle();
        SubscriptionRow row = new SubscriptionRow(subscriptionId, request.tenantId(),
                plan.productCode(), request.planCode(), version.version(), status, cycle, now, now,
                periodEnd, trialEnd, false, seats, request.autoRenew() == null || request.autoRenew(),
                source, 1, now, now);
        subscriptions.insert(row);
        documents.ensureAccount(request.tenantId(), version.currency(), now);
        insertItem(row, "PLAN", request.planCode(), BigDecimal.ONE, version.basePrice(), now);
        insertItem(row, "SEAT", "SEAT", BigDecimal.valueOf(seats), plans.seatPrice(version), now);
        for (PlanRepository.UnitRow addon : addons) {
            insertItem(row, "UNIT", addon.unitCode(), BigDecimal.ONE, addon.addonPrice(), now);
        }
        subscriptions.insertEvent(eventId(), subscriptionId, request.tenantId(),
                trialDays > 0 ? "START_TRIAL" : "ACTIVATE", null, status, now,
                json.write(Map.of("planCode", request.planCode(), "seats", seats,
                        "trialDays", trialDays, "suites", request.suites() == null
                                ? List.of() : request.suites())),
                currentActorId(), currentActorName(), null, now);
        publishChanged(row, trialDays > 0 ? "TRIAL_STARTED" : "ACTIVATED", now);
        return view(row);
    }

    /**
     * 处理相关数据，入参依次为订阅、变更原因。
     *
     * @param subscriptionId 订阅
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.SubscriptionView activate(String subscriptionId, String reason) {
        SubscriptionRow row = require(subscriptionId);
        if ("ACTIVE".equals(row.status())) {
            return view(row);
        }
        if (!"TRIAL".equals(row.status())) {
            throw BillingErrors.subscriptionState("仅试用订阅可转正，当前状态：" + row.status());
        }
        Instant now = Instant.now(clock);
        Instant periodEnd = cycleEnd(now, row.billingCycle());
        subscriptions.updatePeriod(subscriptionId, now, periodEnd, null, "ACTIVE", now);
        subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "ACTIVATE",
                row.status(), "ACTIVE", now, null, currentActorId(), currentActorName(), reason, now);
        SubscriptionRow updated = require(subscriptionId);
        publishChanged(updated, "ACTIVATED", now);
        if (properties.isBillFirstPeriodOnActivate()) {
            bills.generate(updated, updated.currentPeriodStart(), updated.currentPeriodEnd(),
                    currentActorId());
        }
        return view(updated);
    }

    @Transactional
    public BillingDtos.SubscriptionView changePlan(String subscriptionId,
                                                   BillingDtos.ChangePlanRequest request) {
        SubscriptionRow row = require(subscriptionId);
        requireLive(row);
        if (request == null || request.targetPlanCode() == null) {
            throw BillingErrors.invalid("targetPlanCode 必填");
        }
        PlanRepository.PlanRow targetPlan = planRepository.findPlan(request.targetPlanCode())
                .orElseThrow(() -> BillingErrors.notFound("目标套餐不存在：" + request.targetPlanCode()));
        PlanRepository.VersionRow target = plans.requirePublishedVersion(request.targetPlanCode(),
                request.targetPlanVersion() == null ? targetPlan.latestVersion()
                        : request.targetPlanVersion());
        PlanRepository.VersionRow current = plans.requirePublishedVersion(row.planCode(),
                row.planVersion());
        int seats = request.seats() == null ? row.seats() : request.seats();
        if (seats < 1 || seats > target.maxSeats()) {
            throw BillingErrors.seatExceeded("目标套餐席位区间为 " + target.minSeats()
                    + "–" + target.maxSeats());
        }
        boolean downgrade = target.basePrice().compareTo(current.basePrice()) < 0
                || plans.units(target.planCode(), target.version()).stream()
                        .filter(PlanRepository.UnitRow::included).count()
                   < plans.units(current.planCode(), current.version()).stream()
                        .filter(PlanRepository.UnitRow::included).count();
        String mode = request.effectiveMode() == null ? "IMMEDIATE" : request.effectiveMode();
        Instant now = Instant.now(clock);
        if (downgrade || "NEXT_PERIOD".equals(mode)) {
            Map<String, Object> targetJson = new LinkedHashMap<>();
            targetJson.put("planCode", target.planCode());
            targetJson.put("planVersion", target.version());
            targetJson.put("seats", seats);
            subscriptions.insertChange(new ChangeRow(changeId(), subscriptionId, row.tenantId(),
                    "PLAN", json.write(targetJson), row.currentPeriodEnd(), "PENDING",
                    request.reason(), now, null));
            subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "CHANGE_SCHEDULED",
                    row.status(), row.status(), row.currentPeriodEnd(),
                    json.write(targetJson), currentActorId(), currentActorName(), request.reason(), now);
            return view(row);
        }
        proration.recordPlanChange(row, target, seats, now);
        applyPlan(row, target, seats, now);
        subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "CHANGE_PLAN",
                row.status(), row.status(), now, json.write(Map.of(
                        "fromPlan", row.planCode(), "toPlan", target.planCode(), "seats", seats)),
                currentActorId(), currentActorName(), request.reason(), now);
        SubscriptionRow updated = require(subscriptionId);
        publishChanged(updated, "PLAN_CHANGED", now);
        return view(updated);
    }

    @Transactional
    public BillingDtos.SubscriptionView changeSeats(String subscriptionId,
                                                    BillingDtos.SeatsRequest request) {
        SubscriptionRow row = require(subscriptionId);
        requireLive(row);
        if (request == null || request.seats() == null || request.seats() < 1) {
            throw BillingErrors.invalid("席位必须 ≥1");
        }
        PlanRepository.VersionRow version = plans.requirePublishedVersion(row.planCode(),
                row.planVersion());
        if (request.seats() > version.maxSeats()) {
            throw BillingErrors.seatExceeded("席位超过套餐上限（" + version.maxSeats() + "）");
        }
        BigDecimal activeSeats = usage.latestQuantity(row.tenantId(), "seat_active");
        if (BigDecimal.valueOf(request.seats()).compareTo(activeSeats) < 0) {
            throw BillingErrors.seatExceeded("席位不能低于当前活跃席位（" + activeSeats.toPlainString() + "）");
        }
        Instant now = Instant.now(clock);
        boolean nextPeriod = "NEXT_PERIOD".equals(request.effectiveMode())
                || request.seats() < row.seats();
        if (nextPeriod) {
            Map<String, Object> targetJson = Map.of("seats", request.seats());
            subscriptions.insertChange(new ChangeRow(changeId(), subscriptionId, row.tenantId(),
                    "SEATS", json.write(targetJson), row.currentPeriodEnd(), "PENDING",
                    request.reason(), now, null));
            subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "SEATS_SCHEDULED",
                    row.status(), row.status(), row.currentPeriodEnd(), json.write(targetJson),
                    currentActorId(), currentActorName(), request.reason(), now);
            return view(row);
        }
        proration.recordSeatChange(row, request.seats(), now);
        subscriptions.updateSeats(subscriptionId, request.seats(), now);
        subscriptions.findActiveItem(subscriptionId, "SEAT", "SEAT").ifPresent(item ->
                subscriptions.updateItemQuantity(item.itemId(), BigDecimal.valueOf(request.seats())));
        subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "ADD_SEATS",
                row.status(), row.status(), now, json.write(Map.of("seats", request.seats())),
                currentActorId(), currentActorName(), request.reason(), now);
        SubscriptionRow updated = require(subscriptionId);
        publishChanged(updated, "SEATS_CHANGED", now);
        return view(updated);
    }

    @Transactional
    public BillingDtos.SubscriptionView changeItem(String subscriptionId,
                                                   BillingDtos.ItemRequest request) {
        SubscriptionRow row = require(subscriptionId);
        requireLive(row);
        if (request == null || request.itemCode() == null || request.itemCode().isBlank()) {
            throw BillingErrors.invalid("itemCode 必填");
        }
        if (request.itemType() != null && !"UNIT".equals(request.itemType())) {
            throw BillingErrors.invalid("本期仅支持 UNIT 类型订阅项");
        }
        PlanRepository.UnitRow unit = planRepository.findUnit(row.planCode(), row.planVersion(),
                        request.itemCode())
                .orElseThrow(() -> BillingErrors.unitNotAddon("单元不在当前套餐中：" + request.itemCode()));
        String action = request.action() == null ? "ADD" : request.action();
        int quantity = request.quantity() == null ? 1 : request.quantity();
        if (quantity < 1) {
            throw BillingErrors.invalid("quantity 必须 ≥1");
        }
        Instant now = Instant.now(clock);
        boolean nextPeriod = "NEXT_PERIOD".equals(request.effectiveMode());
        if ("ADD".equals(action)) {
            if (unit.included()) {
                throw BillingErrors.unitNotAddon("单元已包含在套餐中，无需加购：" + unit.unitCode());
            }
            if (unit.addonPrice().signum() <= 0) {
                throw BillingErrors.unitNotAddon("单元不允许加购：" + unit.unitCode());
            }
            if (subscriptions.findActiveItem(subscriptionId, "UNIT", unit.unitCode()).isPresent()) {
                return view(row);
            }
            if (nextPeriod) {
                scheduleUnitChange(row, "ADD", unit.unitCode(), quantity, now, request.reason());
                return view(row);
            }
            insertItem(row, "UNIT", unit.unitCode(), BigDecimal.valueOf(quantity),
                    unit.addonPrice(), now);
            subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "ADD_UNIT",
                    row.status(), row.status(), now, json.write(Map.of("unitCode", unit.unitCode())),
                    currentActorId(), currentActorName(), request.reason(), now);
        } else if ("REMOVE".equals(action)) {
            ItemRow item = subscriptions.findActiveItem(subscriptionId, "UNIT", unit.unitCode())
                    .orElseThrow(() -> BillingErrors.notFound("订阅项不存在：" + unit.unitCode()));
            if (unit.included()) {
                throw BillingErrors.unitNotAddon("套餐包含的单元不能移除：" + unit.unitCode());
            }
            subscriptions.insertChange(new ChangeRow(changeId(), subscriptionId, row.tenantId(),
                    "UNIT", json.write(Map.of("action", "REMOVE", "itemCode", unit.unitCode(),
                    "itemId", item.itemId())), row.currentPeriodEnd(), "PENDING",
                    request.reason(), now, null));
            subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "REMOVE_UNIT_SCHEDULED",
                    row.status(), row.status(), row.currentPeriodEnd(),
                    json.write(Map.of("unitCode", unit.unitCode())),
                    currentActorId(), currentActorName(), request.reason(), now);
        } else {
            throw BillingErrors.invalid("action 必须为 ADD/REMOVE");
        }
        SubscriptionRow updated = require(subscriptionId);
        publishChanged(updated, "ADD".equals(action) ? "UNIT_ADDED" : "UNIT_REMOVAL_SCHEDULED", now);
        return view(updated);
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.SubscriptionView renew(String subscriptionId) {
        SubscriptionRow row = require(subscriptionId);
        if (!Set.of("ACTIVE", "PAST_DUE").contains(row.status())) {
            throw BillingErrors.subscriptionState("当前状态不允许续费：" + row.status());
        }
        if (row.cancelAtPeriodEnd()) {
            throw BillingErrors.subscriptionState("订阅已取消续费，到期后转过期");
        }
        Instant now = Instant.now(clock);
        if (bills.hasOutstanding(row.tenantId())) {
            subscriptions.updateStatus(subscriptionId, "PAST_DUE", row.trialEndAt(),
                    row.cancelAtPeriodEnd(), now);
            subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "RENEWAL_FAILED",
                    row.status(), "PAST_DUE", now, json.write(Map.of("reason", "OUTSTANDING_BILL")),
                    currentActorId(), currentActorName(), null, now);
            publishChanged(require(subscriptionId), "RENEWAL_FAILED", now);
            throw BillingErrors.subscriptionState("存在未结账单，续费失败并转入 PAST_DUE");
        }
        Instant newStart = row.currentPeriodEnd().isAfter(now) ? row.currentPeriodEnd() : now;
        Instant newEnd = cycleEnd(newStart, row.billingCycle());
        subscriptions.updatePeriod(subscriptionId, newStart, newEnd, row.trialEndAt(), "ACTIVE", now);
        subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "RENEW",
                row.status(), "ACTIVE", now, json.write(Map.of("periodEnd", newEnd.toString())),
                currentActorId(), currentActorName(), null, now);
        SubscriptionRow updated = require(subscriptionId);
        publishChanged(updated, "RENEWED", now);
        bills.generate(updated, newStart, newEnd, currentActorId());
        return view(updated);
    }

    /**
     * 处理相关数据，入参依次为订阅、变更原因。
     *
     * @param subscriptionId 订阅
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.SubscriptionView suspend(String subscriptionId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BillingErrors.invalid("停用原因必填");
        }
        SubscriptionRow row = require(subscriptionId);
        if ("SUSPENDED".equals(row.status())) {
            return view(row);
        }
        if (!LIVE_STATUSES.contains(row.status()) || "CANCELLED".equals(row.status())) {
            throw BillingErrors.subscriptionState("当前状态不允许停用：" + row.status());
        }
        Instant now = Instant.now(clock);
        subscriptions.updateStatus(subscriptionId, "SUSPENDED", row.trialEndAt(),
                row.cancelAtPeriodEnd(), now);
        subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "SUSPEND",
                row.status(), "SUSPENDED", now, null, currentActorId(), currentActorName(), reason, now);
        SubscriptionRow updated = require(subscriptionId);
        publishChanged(updated, "SUSPENDED", now);
        return view(updated);
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.SubscriptionView resume(String subscriptionId) {
        SubscriptionRow row = require(subscriptionId);
        if (!"SUSPENDED".equals(row.status())) {
            throw BillingErrors.subscriptionState("仅 SUSPENDED 订阅可恢复，当前：" + row.status());
        }
        if (bills.hasOutstanding(row.tenantId())) {
            throw BillingErrors.subscriptionState("存在未结账单，不能恢复订阅");
        }
        Instant now = Instant.now(clock);
        Instant periodStart = row.currentPeriodStart();
        Instant periodEnd = row.currentPeriodEnd();
        if (periodEnd.isBefore(now)) {
            periodStart = now;
            periodEnd = cycleEnd(now, row.billingCycle());
        }
        subscriptions.updatePeriod(subscriptionId, periodStart, periodEnd, row.trialEndAt(),
                "ACTIVE", now);
        subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "RESUME",
                row.status(), "ACTIVE", now, null, currentActorId(), currentActorName(), null, now);
        SubscriptionRow updated = require(subscriptionId);
        publishChanged(updated, "RESUMED", now);
        return view(updated);
    }

    /**
     * 取消相关数据，入参依次为订阅、变更原因。
     *
     * @param subscriptionId 订阅
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.SubscriptionView cancel(String subscriptionId, String reason) {
        SubscriptionRow row = require(subscriptionId);
        if ("CANCELLED".equals(row.status()) || "EXPIRED".equals(row.status())) {
            return view(row);
        }
        if (!LIVE_STATUSES.contains(row.status())) {
            throw BillingErrors.subscriptionState("当前状态不允许取消：" + row.status());
        }
        Instant now = Instant.now(clock);
        proration.recordCancellation(row, now);
        subscriptions.updateStatus(subscriptionId, "CANCELLED", row.trialEndAt(), true, now);
        subscriptions.insertEvent(eventId(), subscriptionId, row.tenantId(), "CANCEL",
                row.status(), "CANCELLED", now, null, currentActorId(), currentActorName(), reason, now);
        SubscriptionRow updated = require(subscriptionId);
        publishChanged(updated, "CANCELLED", now);
        return view(updated);
    }

    /**
     * 到期任务：CANCELLED 到期转 EXPIRED；PAST_DUE 超宽限转 SUSPENDED；SUSPENDED 超期转 EXPIRED。
     */
    @Transactional
    public int expireDue(Instant now) {
        int changed = 0;
        for (SubscriptionRow row : subscriptions.findPeriodEndingBefore("CANCELLED", now)) {
            transition(row, "EXPIRED", now, "CANCELLED 到期自动过期");
            changed++;
        }
        Instant graceCutoff = now.minusSeconds(properties.getGraceDays() * 86400L);
        for (SubscriptionRow row : subscriptions.findPeriodEndingBefore("PAST_DUE", graceCutoff)) {
            transition(row, "SUSPENDED", now, "欠费超过宽限期自动停用");
            changed++;
        }
        Instant suspendCutoff = now.minusSeconds(
                (properties.getGraceDays() + properties.getSuspendDays()) * 86400L);
        for (SubscriptionRow row : subscriptions.findPeriodEndingBefore("SUSPENDED", suspendCutoff)) {
            transition(row, "EXPIRED", now, "停用超期自动过期");
            changed++;
        }
        return changed;
    }

    /**
     * 提交相关数据，入参依次为now 入参。
     *
     * @param now now 入参
     *
     * @return 相关数据
     */
    @Transactional
    public int applyDueChanges(Instant now) {
        int applied = 0;
        for (ChangeRow change : subscriptions.dueChanges(now)) {
            SubscriptionRow row = subscriptions.findById(change.subscriptionId()).orElse(null);
            if (row == null || !LIVE_STATUSES.contains(row.status())) {
                subscriptions.cancelChange(change.changeId(), now);
                continue;
            }
            Map<String, Object> target = json.readMap(change.targetJson());
            switch (change.changeType()) {
                case "PLAN" -> {
                    PlanRepository.VersionRow version = plans.requirePublishedVersion(
                            String.valueOf(target.get("planCode")),
                            ((Number) target.get("planVersion")).intValue());
                    applyPlan(row, version, ((Number) target.get("seats")).intValue(), now);
                }
                case "SEATS" -> {
                    int seats = ((Number) target.get("seats")).intValue();
                    subscriptions.updateSeats(row.subscriptionId(), seats, now);
                    subscriptions.findActiveItem(row.subscriptionId(), "SEAT", "SEAT")
                            .ifPresent(item -> subscriptions.updateItemQuantity(item.itemId(),
                                    BigDecimal.valueOf(seats)));
                }
                case "UNIT" -> {
                    String action = String.valueOf(target.get("action"));
                    String unitCode = String.valueOf(target.get("itemCode"));
                    if ("REMOVE".equals(action)) {
                        String itemId = String.valueOf(target.get("itemId"));
                        subscriptions.closeItem(itemId, now);
                    } else {
                        PlanRepository.UnitRow unit = planRepository.findUnit(row.planCode(),
                                        row.planVersion(), unitCode)
                                .orElseThrow(() -> BillingErrors.unitNotAddon("单元不存在：" + unitCode));
                        insertItem(row, "UNIT", unitCode,
                                BigDecimal.valueOf(((Number) target.get("quantity")).longValue()),
                                unit.addonPrice(), now);
                    }
                }
                default -> {
                }
            }
            subscriptions.applyChange(change.changeId(), now);
            SubscriptionRow updated = require(row.subscriptionId());
            subscriptions.insertEvent(eventId(), row.subscriptionId(), row.tenantId(),
                    "SCHEDULED_CHANGE_APPLIED", row.status(), updated.status(), now,
                    change.targetJson(), currentActorId(), currentActorName(), change.reason(), now);
            publishChanged(updated, "SCHEDULED_CHANGE_APPLIED", now);
            applied++;
        }
        return applied;
    }

    /**
     * 获取相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    public BillingDtos.SubscriptionView get(String subscriptionId) {
        return view(require(subscriptionId));
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public BillingDtos.SubscriptionView current(String tenantId) {
        return view(subscriptions.findCurrent(tenantId, "FL-HUB")
                .orElseThrow(() -> BillingErrors.notFound("租户无有效订阅：" + tenantId)));
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public BillingDtos.PlanSnapshot snapshot(String tenantId) {
        SubscriptionRow row = subscriptions.findCurrent(tenantId, "FL-HUB")
                .orElseThrow(() -> BillingErrors.notFound("租户无有效订阅：" + tenantId));
        return plans.snapshot(row);
    }

    /**
     * 校验相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public BillingDtos.EntitlementCheckResponse checkUnits(BillingDtos.EntitlementCheckRequest request) {
        if (request == null || request.tenantId() == null) {
            throw BillingErrors.invalid("tenantId 必填");
        }
        BillingDtos.PlanSnapshot snapshot = snapshot(request.tenantId());
        Set<String> units = new LinkedHashSet<>(snapshot.units());
        List<String> missing = request.requiredUnits() == null ? List.of()
                : request.requiredUnits().stream().filter(unit -> !units.contains(unit)).toList();
        return new BillingDtos.EntitlementCheckResponse(request.tenantId(), snapshot.planCode(),
                snapshot.subscriptionStatus(), missing.isEmpty(), missing);
    }

    /**
     * 处理视图，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 视图
     */
    public BillingDtos.SubscriptionView view(SubscriptionRow row) {
        List<BillingDtos.SubscriptionItemView> items = subscriptions.items(row.subscriptionId())
                .stream().map(item -> new BillingDtos.SubscriptionItemView(item.itemId(),
                        item.itemType(), item.itemCode(), BillingDtos.qty(item.quantity()),
                        BillingDtos.money(item.unitPrice()), item.currency(),
                        BillingDtos.iso(item.effectiveFrom()), BillingDtos.iso(item.effectiveTo()),
                        item.status()))
                .toList();
        List<String> units = plans.snapshot(row).units();
        return new BillingDtos.SubscriptionView(row.subscriptionId(), row.tenantId(),
                row.productCode(), row.planCode(), row.planVersion(), row.status(),
                row.billingCycle(), row.seats(), row.autoRenew(), BillingDtos.iso(row.startAt()),
                BillingDtos.iso(row.currentPeriodStart()), BillingDtos.iso(row.currentPeriodEnd()),
                BillingDtos.iso(row.trialEndAt()), row.cancelAtPeriodEnd(), row.revision(),
                items, units);
    }

    private void applyPlan(SubscriptionRow row, PlanRepository.VersionRow target, int seats,
                           Instant now) {
        if (seats > target.maxSeats() || seats < 1) {
            throw BillingErrors.seatExceeded("目标套餐席位区间为 " + target.minSeats()
                    + "–" + target.maxSeats());
        }
        subscriptions.updatePlan(row.subscriptionId(), target.planCode(), target.version(), seats,
                target.billingCycle(), now);
        subscriptions.findActiveItem(row.subscriptionId(), "PLAN", row.planCode()).ifPresent(item -> {
            subscriptions.updateItemPrice(item.itemId(), target.basePrice());
        });
        subscriptions.findActiveItem(row.subscriptionId(), "SEAT", "SEAT").ifPresent(item -> {
            subscriptions.updateItemPrice(item.itemId(), plans.seatPrice(target));
            subscriptions.updateItemQuantity(item.itemId(), BigDecimal.valueOf(seats));
        });
        for (ItemRow item : subscriptions.items(row.subscriptionId())) {
            if (!"ACTIVE".equals(item.status()) || !"UNIT".equals(item.itemType())) {
                continue;
            }
            PlanRepository.UnitRow unit = planRepository.findUnit(target.planCode(), target.version(),
                    item.itemCode()).orElse(null);
            if (unit == null || unit.included()) {
                subscriptions.closeItem(item.itemId(), now);
            } else {
                subscriptions.updateItemPrice(item.itemId(), unit.addonPrice());
            }
        }
    }

    private void scheduleUnitChange(SubscriptionRow row, String action, String unitCode, int quantity,
                                    Instant now, String reason) {
        subscriptions.insertChange(new ChangeRow(changeId(), row.subscriptionId(), row.tenantId(),
                "UNIT", json.write(Map.of("action", action, "itemCode", unitCode,
                "quantity", quantity)), row.currentPeriodEnd(), "PENDING", reason, now, null));
    }

    private void transition(SubscriptionRow row, String status, Instant now, String reason) {
        subscriptions.updateStatus(row.subscriptionId(), status, row.trialEndAt(),
                row.cancelAtPeriodEnd(), now);
        subscriptions.insertEvent(eventId(), row.subscriptionId(), row.tenantId(),
                "AUTO_" + status, row.status(), status, now, null,
                currentActorId(), currentActorName(), reason, now);
        publishChanged(require(row.subscriptionId()), status, now);
    }

    private void insertItem(SubscriptionRow row, String type, String code, BigDecimal quantity,
                            BigDecimal price, Instant now) {
        subscriptions.insertItem(new ItemRow("sit_" + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 20), row.subscriptionId(), row.tenantId(), type, code, quantity,
                price, properties.getCurrency(), now, null, "ACTIVE"));
    }

    private void publishChanged(SubscriptionRow row, String changeType, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("subscriptionId", row.subscriptionId());
        payload.put("planCode", row.planCode());
        payload.put("planVersion", row.planVersion());
        payload.put("status", row.status());
        payload.put("seats", row.seats());
        payload.put("changeType", changeType);
        payload.put("revision", row.revision());
        payload.put("currentPeriodStart", BillingDtos.iso(row.currentPeriodStart()));
        payload.put("currentPeriodEnd", BillingDtos.iso(row.currentPeriodEnd()));
        payload.put("occurredAt", now.toString());
        events.publish(BillingEventPublisher.TOPIC_SUBSCRIPTION_CHANGED, row.tenantId(), payload);
    }

    private SubscriptionRow require(String subscriptionId) {
        return subscriptions.findById(subscriptionId)
                .orElseThrow(() -> BillingErrors.notFound("订阅不存在：" + subscriptionId));
    }

    private static void requireLive(SubscriptionRow row) {
        if (!Set.of("TRIAL", "ACTIVE", "PAST_DUE").contains(row.status())) {
            throw BillingErrors.subscriptionState("订阅状态不允许该操作：" + row.status());
        }
    }

    static Instant cycleEnd(Instant start, String cycle) {
        ZonedDateTime zoned = start.atZone(ZoneOffset.UTC);
        return ("MONTH".equalsIgnoreCase(cycle) ? zoned.plusMonths(1) : zoned.plusYears(1)).toInstant();
    }

    private static String eventId() {
        return "sevt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }

    private static String changeId() {
        return "chg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }

    private static String currentActorId() {
        return TenantContext.userId();
    }

    private static String currentActorName() {
        return TenantContext.userName();
    }
}
