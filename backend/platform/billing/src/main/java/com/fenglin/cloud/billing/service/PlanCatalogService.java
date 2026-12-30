package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.config.BillingProperties;
import com.fenglin.cloud.billing.repository.PlanRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;

/**
 * 套餐与版本目录：版本发布后不可变；价格、配额、权益均来自 plan_version 快照，不写死在代码。
 */
@Service
public class PlanCatalogService {

    static final Set<String> EDITIONS = Set.of("BASIC", "PRO", "ULTIMATE", "INTERNAL");
    /** 单元编码：通用单元（P0-x/P1-x/P2-xx）+ 行业垂直单元（CLN/FIN/EDU/SCM-TMS）。 */
    static final Pattern UNIT_CODE = Pattern.compile(
            "P[0-2]-\\d{1,2}|CLN-V0[123][ab]?|FIN-V01[ab]?|EDU-(ADM|STU|ACA|FEE)|SCM-TMS-0[1-4]");
    static final Set<String> METERS = Set.of("seat_active", "unit_subscribed", "api_calls",
            "storage_gb", "event_pushes", "workflow_instances", "export_rows");
    /** 可写入 plan_quota 的数值型配额键；seat/seatPrice 仍留在 quota_json 中。 */
    static final Map<String, String> QUOTA_KEYS = Map.of(
            "apiQps", "QPS", "storageGb", "GB", "exportRows", "ROW", "eventPushes", "COUNT");

    private final PlanRepository plans;
    private final SubscriptionRepository subscriptions;
    private final BillingJson json;
    private final BillingProperties properties;
    private final Clock clock;

    public PlanCatalogService(PlanRepository plans, SubscriptionRepository subscriptions,
                              BillingJson json, BillingProperties properties, Clock clock) {
        this.plans = plans;
        this.subscriptions = subscriptions;
        this.json = json;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 查询列表相关数据。
     *
     * @return 相关数据
     */
    public List<BillingDtos.PlanSummary> list() {
        return plans.listPlans().stream()
                .map(p -> new BillingDtos.PlanSummary(p.planCode(), p.productCode(), p.planName(),
                        p.edition(), p.status(), p.latestVersion(), p.description()))
                .toList();
    }

    /**
     * 处理明细，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 明细
     */
    public BillingDtos.PlanDetail detail(String planCode, Integer version) {
        PlanRepository.PlanRow plan = plans.findPlan(planCode)
                .orElseThrow(() -> BillingErrors.notFound("套餐不存在：" + planCode));
        PlanRepository.VersionRow row;
        if (version == null) {
            row = plans.findVersion(planCode, plan.latestVersion())
                    .orElseGet(() -> plans.listVersions(planCode).stream().findFirst().orElse(null));
        } else {
            row = plans.findVersion(planCode, version)
                    .orElseThrow(() -> BillingErrors.notFound("套餐版本不存在：" + planCode + " v" + version));
        }
        if (row == null) {
            return new BillingDtos.PlanDetail(plan.planCode(), plan.productCode(), plan.planName(),
                    plan.edition(), plan.status(), plan.latestVersion(), plan.description(),
                    null, List.of(), List.of(), Map.of());
        }
        Map<String, String> entitlements = new LinkedHashMap<>();
        plans.entitlements(planCode, row.version())
                .forEach(item -> entitlements.put(item[0], item[1]));
        return new BillingDtos.PlanDetail(plan.planCode(), plan.productCode(), plan.planName(),
                plan.edition(), plan.status(), plan.latestVersion(), plan.description(),
                toVersionView(row),
                plans.meters(planCode, row.version()).stream()
                        .map(m -> new BillingDtos.MeterView(m.meterCode(),
                                BillingDtos.qty(m.includedQty()), BillingDtos.money(m.overagePrice()),
                                m.aggregation(), m.resetPeriod(), m.enforcement(),
                                tiers(m.tiersJson())))
                        .toList(),
                plans.units(planCode, row.version()).stream()
                        .map(u -> new BillingDtos.UnitView(u.unitCode(), u.included(),
                                BillingDtos.money(u.addonPrice()), u.defaultSeats()))
                        .toList(),
                entitlements);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.PlanDetail createPlan(BillingDtos.CreatePlanRequest request) {
        if (request == null || request.planCode() == null
                || !request.planCode().matches("[A-Z][A-Z0-9_]{2,31}")) {
            throw BillingErrors.invalid("套餐编码必须匹配 ^[A-Z][A-Z0-9_]{2,31}$");
        }
        if (request.edition() == null || !EDITIONS.contains(request.edition())) {
            throw BillingErrors.invalid("套餐版本类型必须为 BASIC/PRO/ULTIMATE/INTERNAL");
        }
        if (plans.findPlan(request.planCode()).isPresent()) {
            throw BillingErrors.subscriptionState("套餐编码已存在：" + request.planCode());
        }
        Instant now = Instant.now(clock);
        plans.insertPlan(new PlanRepository.PlanRow(request.planCode(),
                request.productCode() == null ? "FL-HUB" : request.productCode(),
                request.planName() == null ? request.planCode() : request.planName(),
                request.edition(), "ACTIVE", 0, request.description()), now);
        return detail(request.planCode(), null);
    }

    /**
     * 创建相关数据，入参依次为编码、请求体。
     *
     * @param planCode 编码
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.PlanDetail createVersion(String planCode, BillingDtos.VersionRequest request) {
        plans.findPlan(planCode).orElseThrow(() -> BillingErrors.notFound("套餐不存在：" + planCode));
        if (request == null) {
            throw BillingErrors.invalid("版本请求不能为空");
        }
        String cycle = request.billingCycle() == null ? "YEAR" : request.billingCycle();
        if (!Set.of("MONTH", "YEAR").contains(cycle)) {
            throw BillingErrors.invalid("计费周期必须为 MONTH/YEAR");
        }
        BigDecimal basePrice = decimal(request.basePrice(), "basePrice");
        if (basePrice.signum() < 0) {
            throw BillingErrors.invalid("基础价格不能为负");
        }
        int minSeats = request.minSeats() == null ? 1 : request.minSeats();
        int maxSeats = request.maxSeats() == null ? minSeats : request.maxSeats();
        if (minSeats < 1 || maxSeats < minSeats) {
            throw BillingErrors.invalid("席位区间非法：minSeats 必须 ≥1 且 maxSeats ≥ minSeats");
        }
        List<PlanRepository.MeterRow> meters = new ArrayList<>();
        if (request.meters() != null) {
            Set<String> seen = new LinkedHashSet<>();
            for (BillingDtos.MeterInput meter : request.meters()) {
                if (meter.meterCode() == null || !METERS.contains(meter.meterCode())) {
                    throw BillingErrors.invalid("未知计量项：" + meter.meterCode());
                }
                if (!seen.add(meter.meterCode())) {
                    throw BillingErrors.invalid("计量项重复：" + meter.meterCode());
                }
                List<UsagePricing.Tier> tiers = parseTiers(meter);
                meters.add(new PlanRepository.MeterRow(meter.meterCode(),
                        decimalOrZero(meter.includedQty()), decimalOrZero(meter.overagePrice()),
                        meter.aggregation() == null ? "SUM" : meter.aggregation(),
                        meter.resetPeriod() == null ? "MONTH" : meter.resetPeriod(),
                        meter.enforcement() == null ? "SOFT" : meter.enforcement(),
                        tiers.isEmpty() ? null : json.write(tiers.stream().map(tier -> {
                            Map<String, Object> row = new LinkedHashMap<>();
                            row.put("fromQty", tier.fromQty().toPlainString());
                            row.put("toQty", tier.toQty() == null
                                    ? null : tier.toQty().toPlainString());
                            row.put("unitPrice", tier.unitPrice().toPlainString());
                            return row;
                        }).toList())));
            }
        }
        List<PlanRepository.UnitRow> units = new ArrayList<>();
        if (request.units() != null) {
            Set<String> seen = new LinkedHashSet<>();
            for (BillingDtos.UnitInput unit : request.units()) {
                if (unit.unitCode() == null || !UNIT_CODE.matcher(unit.unitCode()).matches()) {
                    throw BillingErrors.invalid("单元编码非法：" + unit.unitCode());
                }
                if (!seen.add(unit.unitCode())) {
                    throw BillingErrors.invalid("单元重复：" + unit.unitCode());
                }
                boolean included = Boolean.TRUE.equals(unit.included());
                BigDecimal addonPrice = decimalOrZero(unit.addonPrice());
                if (!included && addonPrice.signum() <= 0) {
                    throw BillingErrors.invalid("未包含单元必须设置加购价格：" + unit.unitCode());
                }
                units.add(new PlanRepository.UnitRow(unit.unitCode(), included, addonPrice,
                        unit.defaultSeats()));
            }
        }
        if (units.isEmpty()) {
            throw BillingErrors.invalid("套餐版本必须声明至少一个单元");
        }
        int version = plans.nextVersion(planCode);
        Instant now = Instant.now(clock);
        Map<String, Object> quota = request.quota() == null ? Map.of() : request.quota();
        Map<String, Object> entitlement = request.entitlement() == null ? Map.of() : request.entitlement();
        List<String[]> entitlementRows = new ArrayList<>();
        entitlement.forEach((key, value) -> entitlementRows.add(new String[]{key, json.write(value)}));
        String checksum = json.sha256(json.write(Map.of(
                "planCode", planCode, "version", version, "billingCycle", cycle,
                "currency", request.currency() == null ? properties.getCurrency() : request.currency(),
                "basePrice", basePrice.toPlainString(), "minSeats", minSeats, "maxSeats", maxSeats,
                "quota", quota, "entitlement", entitlement,
                "units", units.stream().map(u -> u.unitCode() + ":" + u.included()
                        + ":" + u.addonPrice().toPlainString()).toList())));
        PlanRepository.VersionRow row = new PlanRepository.VersionRow(planCode, version, cycle,
                request.currency() == null ? properties.getCurrency() : request.currency(),
                basePrice, minSeats, maxSeats, json.write(quota), json.write(entitlement),
                now, null, "DRAFT", checksum, null);
        plans.insertVersion(row, meters, units, entitlementRows);
        QUOTA_KEYS.forEach((key, unit) -> {
            Object value = quota.get(key);
            if (value instanceof Number number) {
                plans.insertQuota(planCode, version, key, number.longValue(), unit);
            }
        });
        return detail(planCode, version);
    }

    /**
     * 发布相关数据，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.PlanDetail publish(String planCode, int version) {
        PlanRepository.VersionRow row = plans.findVersion(planCode, version)
                .orElseThrow(() -> BillingErrors.notFound("套餐版本不存在：" + planCode + " v" + version));
        if (!"DRAFT".equals(row.status())) {
            throw BillingErrors.subscriptionState("套餐版本已发布或已停用：" + planCode + " v" + version);
        }
        plans.publish(planCode, version, Instant.now(clock));
        return detail(planCode, version);
    }

    /**
     * 处理相关数据，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public PlanRepository.VersionRow requirePublishedVersion(String planCode, Integer version) {
        int resolved = version == null
                ? plans.findPlan(planCode)
                        .orElseThrow(() -> BillingErrors.notFound("套餐不存在：" + planCode))
                        .latestVersion()
                : version;
        PlanRepository.VersionRow row = plans.findPublishedVersion(planCode, resolved)
                .orElseThrow(() -> BillingErrors.notFound("套餐版本未发布：" + planCode + " v" + resolved));
        return row;
    }

    /**
     * 处理相关数据，入参依次为编码。
     *
     * @param planCode 编码
     *
     * @return 相关数据
     */
    public PlanRepository.VersionRow latestPublished(String planCode) {
        return requirePublishedVersion(planCode, null);
    }

    /**
     * 处理相关数据，入参依次为版本号。
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public Map<String, Object> quota(PlanRepository.VersionRow version) {
        return json.readMap(version.quotaJson());
    }

    /** 套餐配额上限：优先 plan_quota，缺失时回退 quota_json（兼容历史版本）。 */
    public Map<String, Long> quotaLimits(PlanRepository.VersionRow version) {
        Map<String, Long> limits = new LinkedHashMap<>(
                plans.quotas(version.planCode(), version.version()));
        Map<String, Object> legacy = quota(version);
        QUOTA_KEYS.keySet().forEach(key -> {
            if (limits.containsKey(key)) {
                return;
            }
            Object value = legacy.get(key);
            if (value instanceof Number number) {
                limits.put(key, number.longValue());
            } else if (value != null) {
                try {
                    limits.put(key, Long.parseLong(String.valueOf(value)));
                } catch (NumberFormatException ignored) {
                    // 非数值配额键忽略
                }
            }
        });
        return limits;
    }

    /** 套餐计量项阶梯价；未配置阶梯时返回空列表。 */
    public List<UsagePricing.Tier> usageTiers(PlanRepository.MeterRow meter) {
        List<UsagePricing.Tier> tiers = new ArrayList<>();
        for (Map<String, Object> row : json.readList(meter.tiersJson())) {
            Object from = row.get("fromQty");
            Object to = row.get("toQty");
            Object price = row.get("unitPrice");
            tiers.add(new UsagePricing.Tier(from == null ? BigDecimal.ZERO
                    : new BigDecimal(String.valueOf(from)),
                    to == null ? null : new BigDecimal(String.valueOf(to)),
                    price == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(price))));
        }
        return tiers;
    }

    private List<BillingDtos.TierView> tiers(String tiersJson) {
        return json.readList(tiersJson).stream()
                .map(row -> new BillingDtos.TierView(
                        row.get("fromQty") == null ? null : String.valueOf(row.get("fromQty")),
                        row.get("toQty") == null ? null : String.valueOf(row.get("toQty")),
                        row.get("unitPrice") == null ? null : String.valueOf(row.get("unitPrice"))))
                .toList();
    }

    private static List<UsagePricing.Tier> parseTiers(BillingDtos.MeterInput meter) {
        if (meter.tiers() == null || meter.tiers().isEmpty()) {
            return List.of();
        }
        List<UsagePricing.Tier> tiers = new ArrayList<>();
        BigDecimal expectedFrom = BigDecimal.ZERO;
        boolean openEnded = false;
        for (BillingDtos.TierInput input : meter.tiers()) {
            if (openEnded) {
                throw BillingErrors.invalid("仅最后一档阶梯可省略 toQty：" + meter.meterCode());
            }
            BigDecimal from = decimal(input.fromQty(), "tiers.fromQty");
            BigDecimal to = input.toQty() == null || input.toQty().isBlank()
                    ? null : decimal(input.toQty(), "tiers.toQty");
            BigDecimal price = decimal(input.unitPrice(), "tiers.unitPrice");
            if (from.signum() < 0 || price.signum() < 0) {
                throw BillingErrors.invalid("阶梯价数量与单价不能为负：" + meter.meterCode());
            }
            if (from.compareTo(expectedFrom) != 0) {
                throw BillingErrors.invalid("阶梯价必须从 0 开始且连续不重叠：" + meter.meterCode());
            }
            if (to != null && to.compareTo(from) <= 0) {
                throw BillingErrors.invalid("阶梯价 toQty 必须大于 fromQty：" + meter.meterCode());
            }
            tiers.add(new UsagePricing.Tier(from, to, price));
            if (to == null) {
                openEnded = true;
            } else {
                expectedFrom = to;
            }
        }
        return tiers;
    }

    /**
     * 处理相关数据，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public List<PlanRepository.MeterRow> meters(String planCode, int version) {
        return plans.meters(planCode, version);
    }

    /**
     * 处理相关数据，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public List<PlanRepository.UnitRow> units(String planCode, int version) {
        return plans.units(planCode, version);
    }

    public Optional<PlanRepository.UnitRow> findUnit(String planCode, int version,
                                                               String unitCode) {
        return plans.findUnit(planCode, version, unitCode);
    }

    /**
     * 处理相关数据，入参依次为版本号。
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public int includedSeats(PlanRepository.VersionRow version) {
        Object value = quota(version).get("seat");
        return value instanceof Number number ? number.intValue() : version.minSeats();
    }

    /**
     * 处理席位，入参依次为版本号。
     *
     * @param version 版本号
     *
     * @return 席位
     */
    public BigDecimal seatPrice(PlanRepository.VersionRow version) {
        Object value = quota(version).get("seatPrice");
        return value == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(value));
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscription 订阅
     *
     * @return 相关数据
     */
    public BillingDtos.PlanSnapshot snapshot(SubscriptionRepository.SubscriptionRow subscription) {
        PlanRepository.VersionRow version = requirePublishedVersion(subscription.planCode(),
                subscription.planVersion());
        List<PlanRepository.UnitRow> planUnits = plans.units(subscription.planCode(),
                subscription.planVersion());
        LinkedHashSet<String> units = new LinkedHashSet<>();
        planUnits.stream().filter(PlanRepository.UnitRow::included)
                .forEach(unit -> units.add(unit.unitCode()));
        subscriptions.items(subscription.subscriptionId()).stream()
                .filter(item -> "ACTIVE".equals(item.status()) && "UNIT".equals(item.itemType()))
                .forEach(item -> units.add(item.itemCode()));
        Map<String, String> features = new LinkedHashMap<>();
        plans.entitlements(subscription.planCode(), subscription.planVersion())
                .forEach(item -> features.put(item[0], item[1]));
        Map<String, String> quotas = new LinkedHashMap<>();
        quota(version).forEach((key, value) -> quotas.put(key, String.valueOf(value)));
        quotaLimits(version).forEach((key, value) -> quotas.put(key, String.valueOf(value)));
        quotas.put("seatQuota", Integer.toString(subscription.seats()));
        quotas.put("planIncludedSeats", Integer.toString(includedSeats(version)));
        return new BillingDtos.PlanSnapshot(subscription.tenantId(), subscription.subscriptionId(),
                subscription.planCode(), subscription.planVersion(), subscription.status(),
                subscription.seats(), BillingDtos.money(seatPrice(version)), new ArrayList<>(units),
                features, quotas, BillingDtos.iso(subscription.currentPeriodStart()),
                BillingDtos.iso(subscription.currentPeriodEnd()),
                BillingDtos.iso(subscription.trialEndAt()));
    }

    private BillingDtos.PlanVersionView toVersionView(PlanRepository.VersionRow row) {
        return new BillingDtos.PlanVersionView(row.version(), row.billingCycle(), row.currency(),
                BillingDtos.money(row.basePrice()), row.minSeats(), row.maxSeats(),
                json.readMap(row.quotaJson()), BillingDtos.iso(row.effectiveFrom()), row.status(),
                row.checksum(), BillingDtos.iso(row.publishedAt()));
    }

    private static BigDecimal decimal(String value, String field) {
        if (value == null || value.isBlank()) {
            throw BillingErrors.invalid("金额字段缺失：" + field);
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException ex) {
            throw BillingErrors.invalid("金额字段格式非法：" + field);
        }
    }

    private static BigDecimal decimalOrZero(String value) {
        return value == null || value.isBlank() ? BigDecimal.ZERO : new BigDecimal(value.trim());
    }
}
