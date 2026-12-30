package com.fenglin.cloud.grc.service;

import java.util.List;
import java.util.Set;

/**
 * 法务与诉讼（GRC-02）、内控与审计（GRC-03）枚举字典与中文标签。
 */
public final class GrcLegalAuditSupport {

    static final Set<String> LAW_FIRM_GRADES = Set.of("A", "B", "C");
    static final Set<String> LAW_FIRM_STATUSES = Set.of("ACTIVE", "DISABLED");
    static final Set<String> LAWYER_STATUSES = Set.of("ACTIVE", "DISABLED");

    static final Set<String> CASE_TYPES = Set.of("LITIGATION", "ARBITRATION", "ENFORCEMENT",
            "LABOR", "OTHER");
    public static final List<String> CASE_STAGES = List.of("FILED", "TRIAL", "JUDGMENT", "ENFORCEMENT",
            "CLOSED");
    static final Set<String> CASE_RESULTS = Set.of("WIN", "LOSS", "PARTIAL", "SETTLEMENT");

    static final Set<String> FEE_TYPES = Set.of("AGENCY", "SUCCESS", "CONSULTING", "COURT",
            "PRESERVATION", "OTHER");
    static final Set<String> FEE_STATUSES = Set.of("PENDING", "PAID");
    static final Set<String> RECOVERY_METHODS = Set.of("BANK", "OTHER");

    static final Set<String> CONSULTATION_CATEGORIES = Set.of("CONTRACT", "LABOR", "COMPLIANCE",
            "IP", "OTHER");
    static final Set<String> CONSULTATION_PRIORITIES = Set.of("LOW", "MEDIUM", "HIGH");
    static final Set<String> CONSULTATION_STATUSES = Set.of("OPEN", "ANSWERED", "CLOSED");

    static final Set<String> IP_TYPES = Set.of("TRADEMARK", "PATENT", "SOFTWARE_COPYRIGHT");
    static final Set<String> IP_STATUSES = Set.of("APPLYING", "REGISTERED", "EXPIRING", "EXPIRED",
            "INVALID");

    static final Set<String> LEGAL_RISK_CATEGORIES = Set.of("CONTRACT", "LITIGATION", "COMPLIANCE",
            "IP", "LABOR", "OTHER");
    static final Set<String> LEGAL_RISK_STATUSES = Set.of("OPEN", "MITIGATING", "CLOSED");
    static final Set<String> LEGAL_RISK_SOURCES = Set.of("CASE", "CONTRACT", "OTHER");

    static final Set<String> AUDIT_RISK_CATEGORIES = Set.of("STRATEGIC", "OPERATIONAL",
            "FINANCIAL", "COMPLIANCE", "IT");
    static final Set<String> AUDIT_RISK_RESPONSES = Set.of("AVOID", "MITIGATE", "TRANSFER",
            "ACCEPT");
    static final Set<String> AUDIT_RISK_STATUSES = Set.of("OPEN", "MONITORING", "CLOSED");

    static final Set<String> CONTROL_DOMAINS = Set.of("PROCUREMENT", "SALES", "FINANCE", "HR",
            "IT", "PRODUCTION", "OTHER");
    static final Set<String> CONTROL_TYPES = Set.of("PREVENTIVE", "DETECTIVE");
    static final Set<String> CONTROL_FREQUENCIES = Set.of("PER_TRANSACTION", "DAILY", "WEEKLY",
            "MONTHLY", "QUARTERLY", "ANNUAL");
    static final Set<String> PROCESS_STATUSES = Set.of("ACTIVE", "DISABLED");

    static final Set<String> PLAN_TYPES = Set.of("ANNUAL", "SPECIAL", "FOLLOW_UP");
    static final Set<String> PLAN_STATUSES = Set.of("DRAFT", "APPROVED", "IN_PROGRESS",
            "COMPLETED");
    static final Set<String> AUDIT_TYPES = Set.of("COMPLIANCE", "FINANCIAL", "OPERATIONAL", "IT",
            "SPECIAL");
    static final Set<String> PROJECT_STATUSES = Set.of("PLANNED", "IN_PROGRESS", "FIELDWORK",
            "REPORTING", "CLOSED");

    static final Set<String> WORKPAPER_STATUSES = Set.of("DRAFT", "SUBMITTED", "REVIEWED");
    static final Set<String> FINDING_SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");
    static final Set<String> FINDING_CATEGORIES = Set.of("CONTROL_DESIGN", "CONTROL_OPERATION",
            "COMPLIANCE", "FRAUD", "OTHER");
    static final Set<String> FINDING_STATUSES = Set.of("OPEN", "RECTIFYING", "VERIFIED", "CLOSED");
    static final Set<String> RECTIFICATION_STATUSES = Set.of("PENDING", "IN_PROGRESS",
            "SUBMITTED", "VERIFIED", "REJECTED");

    static final Set<String> REPORT_CHANNELS = Set.of("HOTLINE", "EMAIL", "LETTER", "ONLINE");
    static final Set<String> REPORT_CATEGORIES = Set.of("FRAUD", "BRIBERY",
            "CONFLICT_OF_INTEREST", "SAFETY", "OTHER");
    static final Set<String> REPORT_STATUSES = Set.of("RECEIVED", "INVESTIGATING", "CLOSED");
    static final Set<String> INVESTIGATION_STATUSES = Set.of("OPEN", "ONGOING", "CLOSED");

    private GrcLegalAuditSupport() {
    }

    static int stageIndex(String stage) {
        int index = CASE_STAGES.indexOf(stage);
        return index < 0 ? -1 : index;
    }

    /** 风险矩阵分值 → 等级：≤4 低、≤9 中、≤15 高、其余重大。 */
    static String auditRiskLevel(int score) {
        if (score <= 4) {
            return "LOW";
        }
        if (score <= 9) {
            return "MEDIUM";
        }
        if (score <= 15) {
            return "HIGH";
        }
        return "CRITICAL";
    }

    static String caseTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "LITIGATION" -> "诉讼";
            case "ARBITRATION" -> "仲裁";
            case "ENFORCEMENT" -> "强制执行";
            case "LABOR" -> "劳动争议";
            case "OTHER" -> "其他";
            default -> type;
        };
    }

    static String caseStageLabel(String stage) {
        return switch (stage == null ? "" : stage) {
            case "FILED" -> "立案";
            case "TRIAL" -> "审理";
            case "JUDGMENT" -> "判决";
            case "ENFORCEMENT" -> "执行";
            case "CLOSED" -> "已关闭";
            default -> stage;
        };
    }

    static String caseResultLabel(String result) {
        return switch (result == null ? "" : result) {
            case "WIN" -> "胜诉";
            case "LOSS" -> "败诉";
            case "PARTIAL" -> "部分支持";
            case "SETTLEMENT" -> "和解";
            default -> result;
        };
    }

    static String feeTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "AGENCY" -> "代理费";
            case "SUCCESS" -> "风险代理费";
            case "CONSULTING" -> "咨询费";
            case "COURT" -> "诉讼费";
            case "PRESERVATION" -> "保全费";
            case "OTHER" -> "其他";
            default -> type;
        };
    }

    static String feeStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待支付";
            case "PAID" -> "已支付";
            default -> status;
        };
    }

    static String consultationStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待受理";
            case "ANSWERED" -> "已答复";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    static String priorityLabel(String priority) {
        return switch (priority == null ? "" : priority) {
            case "LOW" -> "低";
            case "MEDIUM" -> "中";
            case "HIGH" -> "高";
            default -> priority;
        };
    }

    static String ipTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "TRADEMARK" -> "商标";
            case "PATENT" -> "专利";
            case "SOFTWARE_COPYRIGHT" -> "软件著作权";
            default -> type;
        };
    }

    static String ipStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "APPLYING" -> "申请中";
            case "REGISTERED" -> "已登记";
            case "EXPIRING" -> "临近到期";
            case "EXPIRED" -> "已到期";
            case "INVALID" -> "已失效";
            default -> status;
        };
    }

    static String legalRiskStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待处置";
            case "MITIGATING" -> "缓释中";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    static String auditRiskCategoryLabel(String category) {
        return switch (category == null ? "" : category) {
            case "STRATEGIC" -> "战略风险";
            case "OPERATIONAL" -> "运营风险";
            case "FINANCIAL" -> "财务风险";
            case "COMPLIANCE" -> "合规风险";
            case "IT" -> "信息技术风险";
            default -> category;
        };
    }

    static String auditRiskLevelLabel(String level) {
        return switch (level == null ? "" : level) {
            case "LOW" -> "低";
            case "MEDIUM" -> "中";
            case "HIGH" -> "高";
            case "CRITICAL" -> "重大";
            default -> level;
        };
    }

    static String auditRiskStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待应对";
            case "MONITORING" -> "监控中";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    static String controlTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "PREVENTIVE" -> "预防性控制";
            case "DETECTIVE" -> "检查性控制";
            default -> type;
        };
    }

    static String planTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "ANNUAL" -> "年度计划";
            case "SPECIAL" -> "专项计划";
            case "FOLLOW_UP" -> "跟踪计划";
            default -> type;
        };
    }

    static String planStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "APPROVED" -> "已批准";
            case "IN_PROGRESS" -> "执行中";
            case "COMPLETED" -> "已完成";
            default -> status;
        };
    }

    static String projectStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PLANNED" -> "已立项";
            case "IN_PROGRESS" -> "审计中";
            case "FIELDWORK" -> "现场阶段";
            case "REPORTING" -> "报告中";
            case "CLOSED" -> "已结项";
            default -> status;
        };
    }

    static String workpaperStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "编制中";
            case "SUBMITTED" -> "已提交";
            case "REVIEWED" -> "已复核";
            default -> status;
        };
    }

    static String findingSeverityLabel(String severity) {
        return switch (severity == null ? "" : severity) {
            case "LOW" -> "一般";
            case "MEDIUM" -> "中等";
            case "HIGH" -> "重要";
            case "CRITICAL" -> "重大";
            default -> severity;
        };
    }

    static String findingStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待整改";
            case "RECTIFYING" -> "整改中";
            case "VERIFIED" -> "已验证";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    static String rectificationStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待开始";
            case "IN_PROGRESS" -> "整改中";
            case "SUBMITTED" -> "待验证";
            case "VERIFIED" -> "已验证";
            case "REJECTED" -> "验证不通过";
            default -> status;
        };
    }

    static String reportCategoryLabel(String category) {
        return switch (category == null ? "" : category) {
            case "FRAUD" -> "舞弊";
            case "BRIBERY" -> "贿赂";
            case "CONFLICT_OF_INTEREST" -> "利益冲突";
            case "SAFETY" -> "安全";
            case "OTHER" -> "其他";
            default -> category;
        };
    }

    static String reportStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "RECEIVED" -> "待受理";
            case "INVESTIGATING" -> "调查中";
            case "CLOSED" -> "已结案";
            default -> status;
        };
    }

    static String investigationStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "已立项";
            case "ONGOING" -> "调查中";
            case "CLOSED" -> "已结案";
            default -> status;
        };
    }

    static String findingCategoryLabel(String category) {
        return switch (category == null ? "" : category) {
            case "CONTROL_DESIGN" -> "控制设计缺陷";
            case "CONTROL_OPERATION" -> "控制执行缺陷";
            case "COMPLIANCE" -> "合规缺陷";
            case "FRAUD" -> "舞弊线索";
            case "OTHER" -> "其他";
            default -> category;
        };
    }
}
