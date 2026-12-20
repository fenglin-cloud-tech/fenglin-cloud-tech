package com.fenglin.cloud.tenant.suite;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 平台业务单元目录（47 个原子单元）。
 *
 * <p>编码沿用交付批次编号（P0/P1/P2），与设计文档 01 §3.1 一致；套件的
 * {@code unitCode} 统一归一化为这里的编码，行业内容里的 {@code delivery_id}
 * 即该编码，{@code unit_code}（如 FL-MOM-01）作为官方编码放入单元配置。</p>
 */
public final class SuiteUnits {

    public record Unit(String unitCode, String unitName, List<String> appIds,
                       String domain, String entryPath) {
    }

    private static final Map<String, Unit> UNITS = new LinkedHashMap<>();

    static {
        add("P0-1", "费用报销", "EXP", "/apps/expense", "fl-exp");
        add("P0-2", "组织人事", "HCM", "/apps/hcm", "fl-hcm");
        add("P0-3", "考勤与排班", "HCM", "/apps/hcm?tab=attendance", "fl-hcm-att");
        add("P0-4", "财务会计（总账）", "FIN", "/apps/fin", "fl-fin");
        add("P0-5", "固定资产", "EAM", "/apps/eam", "fl-asset");
        add("P0-6", "合同全生命周期", "GRC", "/apps/grc", "fl-ctr");
        add("P0-7", "薪酬与个税", "PAY", "/apps/pay", "fl-pay");
        add("P0-8", "协同办公", "OAC", "/apps/oac", "fl-oa");
        add("P1-1", "招聘与人才", "HCM", "/apps/hcm?tab=recruit", "fl-hcm-recruit");
        add("P1-2", "绩效与目标", "HCM", "/apps/hcm?tab=performance", "fl-hcm-perf");
        add("P1-3", "应收与收入", "FIN", "/apps/fin?tab=ar", "fl-fin-ar");
        add("P1-4", "应付与结算", "FIN", "/apps/fin?tab=ap", "fl-fin-ap");
        add("P1-5", "全面预算", "FIN", "/apps/fin?tab=budget", "fl-fin-budget");
        add("P1-6", "税务与发票", "FIN", "/apps/fin?tab=tax", "fl-fin-tax");
        add("P1-7", "供应商管理", "SCM", "/apps/scm?tab=supplier", "fl-scm-supplier");
        add("P1-8", "采购管理", "SCM", "/apps/scm?tab=purchase", "fl-scm-purchase");
        add("P1-9", "库存与仓储", "SCM", "/apps/scm?tab=inventory", "fl-scm-inventory");
        add("P1-10", "客户 360", "CRM", "/apps/crm?tab=account", "fl-crm-account");
        add("P1-11", "线索与商机", "CRM", "/apps/crm?tab=lead", "fl-crm-lead");
        add("P1-12", "报价与销售合同", "CRM", "/apps/crm?tab=quote", "fl-crm-quote");
        add("P1-13", "订单与履约", "CRM", "/apps/crm?tab=order", "fl-crm-order");
        add("P1-14", "会员与营销", "CRM", "/apps/crm?tab=member", "fl-crm-member");
        add("P1-15", "立项与计划", "PM", "/apps/pm?tab=project", "fl-pm-project");
        add("P1-16", "执行与工时", "PM", "/apps/pm?tab=execution", "fl-pm-execution");
        add("P1-17", "成本与收入", "PM", "/apps/pm?tab=finance", "fl-pm-finance");
        add("P1-18", "经营分析驾驶舱", "BI", "/apps/bi?tab=dashboard", "fl-bi");
        add("P1-19", "自助分析与报表", "BI", "/apps/bi?tab=analysis", "fl-bi-analysis");
        add("P1-20", "指标与数据资产", "BI", "/apps/bi?tab=metric", "fl-bi-metric");
        add("P1-21", "档案与知识", "OAC", "/apps/oac?tab=archive|knowledge",
                "fl-oac-archive", "fl-oac-knowledge");
        add("P2-01", "工艺与 BOM", "MOM", "/apps/mom?tab=bom", "fl-mom-bom");
        add("P2-02", "生产计划与排程", "MOM", "/apps/mom?tab=planning", "fl-mom-planning");
        add("P2-03", "生产执行", "MOM", "/apps/mom?tab=execution", "fl-mom-execution");
        add("P2-04", "质量管理", "MOM", "/apps/mom?tab=quality", "fl-mom-quality");
        add("P2-05", "设备与 TPM", "MOM", "/apps/mom?tab=equipment", "fl-mom-equipment");
        add("P2-06", "商旅与差旅", "FIN", "/apps/fin?tab=travel", "fl-fin-travel");
        add("P2-07", "资金与银企", "FIN", "/apps/fin?tab=treasury", "fl-fin-treasury");
        add("P2-08", "集团合并", "FIN", "/apps/fin?tab=consolidation", "fl-fin-consolidation");
        add("P2-09", "法务与诉讼", "GRC", "/apps/grc?tab=legal", "fl-grc-legal");
        add("P2-10", "内控与审计", "GRC", "/apps/grc?tab=audit", "fl-grc-audit");
        add("P2-11", "物流与运输", "SCM", "/apps/scm?tab=logistics", "fl-scm-logistics");
        add("P2-12", "需求计划与补货", "SCM", "/apps/scm?tab=replenishment",
                "fl-scm-replenishment");
        add("P2-13", "售后服务与工单", "CRM", "/apps/crm?tab=service", "fl-crm-service");
        add("P2-14", "渠道与经销", "CRM", "/apps/crm?tab=channel", "fl-crm-channel");
        add("P2-15", "培训与学习", "HCM", "/apps/hcm?tab=training", "fl-hcm-training");
        add("P2-16", "设施与空间", "EAM", "/apps/eam?tab=facility", "fl-eam-facility");
        add("P2-17", "行政服务", "OAC", "/apps/oac?tab=admin", "fl-oac-admin");
        add("P2-18", "智能预测与 AI", "AI", "/apps/ai?tab=forecast|risk|audit|assistant",
                "fl-ai", "fl-ai-risk", "fl-ai-audit", "fl-ai-assistant");
    }

    private SuiteUnits() {
    }

    private static void add(String unitCode, String unitName, String domain, String entryPath,
                            String... appIds) {
        UNITS.put(unitCode, new Unit(unitCode, unitName, List.of(appIds), domain, entryPath));
    }

    public static boolean contains(String unitCode) {
        return unitCode != null && UNITS.containsKey(unitCode);
    }

    public static Optional<Unit> findByAppId(String appId) {
        if (appId == null || appId.isBlank()) {
            return Optional.empty();
        }
        return UNITS.values().stream()
                .filter(unit -> unit.appIds().contains(appId.trim()))
                .findFirst();
    }

    public static Optional<Unit> find(String unitCode) {
        return Optional.ofNullable(unitCode == null ? null : UNITS.get(unitCode));
    }

    public static List<Unit> all() {
        return List.copyOf(UNITS.values());
    }

    /**
     * 行业内容里的 {@code delivery_id} / {@code unit_code} 归一化为 47 单元编码。
     * 找不到时原样返回，安装校验会以 FL110101 拒绝未知必选单元。
     */
    public static String canonical(String deliveryId, String officialCode, String fallback) {
        if (contains(deliveryId)) {
            return deliveryId.trim();
        }
        if (contains(officialCode)) {
            return officialCode.trim();
        }
        // 可选单元清单只给 unit_id（应用编码），需反查 47 单元编码。
        Optional<Unit> byApp = findByAppId(fallback == null ? deliveryId : fallback);
        if (byApp.isPresent()) {
            return byApp.get().unitCode();
        }
        if (deliveryId != null && !deliveryId.isBlank()) {
            return deliveryId.trim();
        }
        if (officialCode != null && !officialCode.isBlank()) {
            return officialCode.trim();
        }
        return fallback;
    }
}
