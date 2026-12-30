package com.fenglin.cloud.tenant.suite;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 平台业务单元目录（66 个原子单元 = 47 个通用单元 + 19 个行业垂直单元）。
 *
 * <p>通用单元编码沿用交付批次编号（P0/P1/P2），与设计文档 01 §3.1 一致；
 * 垂直单元编码沿用行业矩阵口径（CLN-Vxx / FIN-Vxx / EDU-xxx / SCM-TMS-xx /
 * CRM-Vxx / MOM-Vxx / PM-Vxx），
 * 与 docs/vertical-prd 的模块编号一致。套件的 {@code unitCode} 统一归一化为这里的编码，
 * 行业内容里的 {@code delivery_id} 即该编码，{@code unit_code}（如 FL-MOM-01）作为
 * 官方编码放入单元配置。</p>
 */
public final class SuiteUnits {

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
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

        // ---------------------------------------------------------------- 行业垂直单元（MVP 已交付）
        // 医疗门诊闭环：后端 fl-biz-cln:8104，前端 web/cln（微应用 fl-cln-web）
        add("CLN-V01", "患者主索引（EMPI）", "CLN", "/apps/cln?tab=patient",
                "fl-cln-patient", "fl-cln-web");
        add("CLN-V02a", "号源与挂号", "CLN", "/apps/cln?tab=registration",
                "fl-cln-registration", "fl-cln-web");
        add("CLN-V02b", "签到分诊与接诊", "CLN", "/apps/cln?tab=visit",
                "fl-cln-visit", "fl-cln-web");
        add("CLN-V03", "医嘱与门诊病历", "CLN", "/apps/cln?tab=emr",
                "fl-cln-emr", "fl-cln-web");
        add("FIN-V01a", "医疗收费", "FIN", "/apps/cln?tab=charge",
                "fl-fin-medical", "fl-cln-web");
        add("FIN-V01b", "医保结算", "FIN", "/apps/cln?tab=insurance",
                "fl-fin-insurance", "fl-cln-web");

        // 教育招生—学籍—教务—收费：后端 fl-biz-edu:8105，前端 web/edu
        add("EDU-ADM", "招生与录取", "EDU", "/apps/edu?tab=admission", "fl-edu-admission");
        add("EDU-STU", "学籍与异动", "EDU", "/apps/edu?tab=student", "fl-edu-student");
        add("EDU-ACA", "教务排课与考务", "EDU", "/apps/edu?tab=academic", "fl-edu-academic");
        add("EDU-FEE", "教育收费与退费", "EDU", "/apps/fin?tab=education", "fl-fin-education");

        // 物流运输闭环：后端 fl-biz-scm:8094，前端 web/tms
        add("SCM-TMS-01", "TMS 运输订单", "TMS", "/apps/scm?tab=tms&tv=order",
                "fl-scm-tms-order");
        add("SCM-TMS-02", "调度与派车", "TMS", "/apps/scm?tab=tms&tv=dispatch",
                "fl-scm-tms-dispatch");
        add("SCM-TMS-03", "GPS 轨迹与温控", "TMS", "/apps/scm?tab=tms&tv=tracking",
                "fl-scm-tms-tracking");
        add("SCM-TMS-04", "运费计费与对账", "TMS", "/apps/scm?tab=freight",
                "fl-scm-freight");

        // 零售前台扩展：后端 fl-biz-crm:8095（/api/crm/retail、/api/crm/pos、
        // /api/crm/promotions、/api/crm/omni），入口由零售 POS 微应用
        // web/pos（wb_app：fl-pos）按 tab=pos/omni/promo 承载
        add("CRM-V01", "POS 收银与门店日结", "CRM", "/apps/pos?tab=pos", "fl-crm-pos");
        add("CRM-V02", "全渠道订单中心", "CRM", "/apps/pos?tab=omni", "fl-crm-omni");
        add("CRM-V03", "促销与价格引擎", "CRM", "/apps/pos?tab=promo", "fl-crm-promo");

        // 制造成本核算：后端 fl-biz-mom:8098（/api/mom/cost/**），入口由 mom 微应用 tab=cost 承载
        add("MOM-V01", "制造成本核算", "MOM", "/apps/mom?tab=cost", "fl-mom-cost");

        // 工程进度计量与产值结算：后端 fl-biz-pm:8096（/api/pm/projects/{id}/boq-items 等），
        // 入口由 pm 微应用 tab=measurement 承载
        add("PM-V01", "工程进度计量与产值结算", "PM", "/apps/pm?tab=measurement",
                "fl-pm-measurement");
    }

    private SuiteUnits() {
    }

    private static void add(String unitCode, String unitName, String domain, String entryPath,
                            String... appIds) {
        UNITS.put(unitCode, new Unit(unitCode, unitName, List.of(appIds), domain, entryPath));
    }

    /**
     * 处理相关数据，入参依次为编码。
     *
     * @param unitCode 编码
     *
     * @return 相关数据
     */
    public static boolean contains(String unitCode) {
        return unitCode != null && UNITS.containsKey(unitCode);
    }

    /**
     * 查询应用，入参依次为应用。
     *
     * @param appId 应用
     *
     * @return 应用
     */
    public static Optional<Unit> findByAppId(String appId) {
        if (appId == null || appId.isBlank()) {
            return Optional.empty();
        }
        return UNITS.values().stream()
                .filter(unit -> unit.appIds().contains(appId.trim()))
                .findFirst();
    }

    /**
     * 查询相关数据，入参依次为编码。
     *
     * @param unitCode 编码
     *
     * @return 相关数据
     */
    public static Optional<Unit> find(String unitCode) {
        return Optional.ofNullable(unitCode == null ? null : UNITS.get(unitCode));
    }

    public static List<Unit> all() {
        return List.copyOf(UNITS.values());
    }

    /**
     * 行业内容里的 {@code delivery_id} / {@code unit_code} 归一化为平台单元编码。
     * 找不到时原样返回，安装校验会以 FL110101 拒绝未知必选单元。
     */
    public static String canonical(String deliveryId, String officialCode, String fallback) {
        if (contains(deliveryId)) {
            return deliveryId.trim();
        }
        if (contains(officialCode)) {
            return officialCode.trim();
        }
        // 可选单元清单只给 unit_id（应用编码），需反查平台单元编码。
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
