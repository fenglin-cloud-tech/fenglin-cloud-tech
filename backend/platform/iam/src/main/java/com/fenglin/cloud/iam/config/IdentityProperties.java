package com.fenglin.cloud.iam.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 身份类安全参数（写进《安全配置基线》第 4 章，可按环境覆盖）：
 * 失败锁定阈值与窗口、口令历史深度、口令最长使用期。
 */
@ConfigurationProperties(prefix = "fl.identity")
public class IdentityProperties {

    private final Login login = new Login();
    private final Password password = new Password();
    /** 席位硬校验开关（拦截点：创建/激活账号）；关闭仅用于离线迁移。 */
    private boolean seatEnforcement = true;
    /**
     * 权益服务不可用时的席位回退值：≥0 为固定上限（默认 50），-1 表示不限（仅离线迁移）。
     * 生产必须配置为合同席位，确保控制面故障时不超卖。
     */
    private int seatQuotaFallback = 50;

    public Login getLogin() {
        return login;
    }

    public Password getPassword() {
        return password;
    }

    public boolean isSeatEnforcement() {
        return seatEnforcement;
    }

    /**
     * 处理席位，入参依次为席位。
     *
     * @param seatEnforcement 席位
     */
    public void setSeatEnforcement(boolean seatEnforcement) {
        this.seatEnforcement = seatEnforcement;
    }

    public int getSeatQuotaFallback() {
        return seatQuotaFallback;
    }

    /**
     * 处理席位，入参依次为席位。
     *
     * @param seatQuotaFallback 席位
     */
    public void setSeatQuotaFallback(int seatQuotaFallback) {
        this.seatQuotaFallback = seatQuotaFallback;
    }

    /**
     * 身份与权限域Login组件。
     */
    public static class Login {
        /** 连续失败次数达到该值即锁定，默认 5 次。 */
        private int maxFailures = 5;
        /** 锁定时长（分钟），默认 15 分钟。 */
        private int lockMinutes = 15;

        public int getMaxFailures() {
            return maxFailures;
        }

        /**
         * 处理相关数据，入参依次为maxFailures 入参。
         *
         * @param maxFailures maxFailures 入参
         */
        public void setMaxFailures(int maxFailures) {
            this.maxFailures = maxFailures;
        }

        public int getLockMinutes() {
            return lockMinutes;
        }

        /**
         * 处理相关数据，入参依次为lockMinutes 入参。
         *
         * @param lockMinutes lockMinutes 入参
         */
        public void setLockMinutes(int lockMinutes) {
            this.lockMinutes = lockMinutes;
        }
    }

    /**
     * 身份与权限域Password组件。
     */
    public static class Password {
        /** 口令历史深度：最近 N 次用过的口令不可复用，默认 5。 */
        private int historySize = 5;
        /** 口令最长使用期（天），默认 90；到期后强制改密。 */
        private int maxAgeDays = 90;

        public int getHistorySize() {
            return historySize;
        }

        /**
         * 处理相关数据，入参依次为historySize 入参。
         *
         * @param historySize historySize 入参
         */
        public void setHistorySize(int historySize) {
            this.historySize = historySize;
        }

        public int getMaxAgeDays() {
            return maxAgeDays;
        }

        /**
         * 处理相关数据，入参依次为maxAgeDays 入参。
         *
         * @param maxAgeDays maxAgeDays 入参
         */
        public void setMaxAgeDays(int maxAgeDays) {
            this.maxAgeDays = maxAgeDays;
        }
    }
}
