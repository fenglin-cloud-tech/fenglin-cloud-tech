package com.fenglin.common.security;

/**
 * PLAT-44 字段级可见矩阵：把 email / mobile / address / payroll 等高敏字段的可见口径集中为可复用策略。
 *
 * <p>规则：</p>
 * <ol>
 *   <li>同租户内，必须持有对应权限点才可见明文；</li>
 *   <li>跨租户请求（{@code X-Cross-Tenant=on}）一律强制脱敏，即使持有点位也不放开；</li>
 *   <li>薪资类字段（PAYROLL）与任何跨租户明文查看需走与 LEG-02/LEG-03 同构的申请-审批，
 *       审批通过仅能在同租户内放开，不能突破第 2 条。</li>
 * </ol>
 */
public final class FieldVisibilityPolicy {

    /** 二次审批口径标记：下游若需要明文，应先走申请-审批流程。 */
    public static final String SECOND_APPROVAL_REQUIRED = "PII_SECOND_APPROVAL_REQUIRED";

    public enum FieldGroup {
        /** 联系方式：email / mobile / address。 */
        CONTACT("talent:employee:pii:view"),
        /** 薪酬金额：base/gross/net 等。 */
        PAYROLL("talent:payroll:amount:view");

        private final String permission;

        FieldGroup(String permission) {
            this.permission = permission;
        }

        public String permission() {
            return permission;
        }
    }

    private FieldVisibilityPolicy() {
    }

    /** 同一租户且持有字段权限时可见；跨租户强制脱敏。 */
    public static boolean visible(String permissions, FieldGroup group, boolean crossTenant) {
        return !crossTenant && PermissionGuard.has(permissions, group.permission());
    }

    /** PAYROLL 类字段默认要求二次审批；联系方式在跨租户时也要求审批（但审批不解除跨租户脱敏）。 */
    public static boolean requiresSecondApproval(FieldGroup group, boolean crossTenant) {
        return group == FieldGroup.PAYROLL || crossTenant;
    }

    /** 邮箱脱敏：保留首字符与域名，如 a***@example.com。 */
    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return email;
        }
        int at = email.indexOf('@');
        if (at <= 0 || at == email.length() - 1) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }

    /** 手机号脱敏：保留前 3 位与后 4 位，如 138****5678。 */
    public static String maskMobile(String mobile) {
        if (mobile == null || mobile.isBlank()) {
            return mobile;
        }
        String digits = mobile.replaceAll("[^0-9]", "");
        if (digits.length() < 7) {
            return "***";
        }
        return digits.substring(0, 3) + "****" + digits.substring(digits.length() - 4);
    }

    /** 地址脱敏：保留前 6 个字符（通常到省市区），其余以 **** 代替。 */
    public static String maskAddress(String address) {
        if (address == null || address.isBlank()) {
            return address;
        }
        if (address.length() <= 6) {
            return "***";
        }
        return address.substring(0, 6) + "****";
    }

    /** 金额脱敏：不返回任何数值，避免通过位数或格式反推。 */
    public static String maskAmount(Object amount) {
        return amount == null ? null : "***";
    }
}
