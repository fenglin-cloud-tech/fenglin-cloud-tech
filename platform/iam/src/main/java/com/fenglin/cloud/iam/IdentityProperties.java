package com.fenglin.cloud.iam;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 身份类安全参数（写进《安全配置基线》第 4 章，可按环境覆盖）：
 * 失败锁定阈值与窗口、口令历史深度、口令最长使用期。
 */
@ConfigurationProperties(prefix = "fl.identity")
public class IdentityProperties {

    private final Login login = new Login();
    private final Password password = new Password();

    public Login getLogin() {
        return login;
    }

    public Password getPassword() {
        return password;
    }

    public static class Login {
        /** 连续失败次数达到该值即锁定，默认 5 次。 */
        private int maxFailures = 5;
        /** 锁定时长（分钟），默认 15 分钟。 */
        private int lockMinutes = 15;

        public int getMaxFailures() {
            return maxFailures;
        }

        public void setMaxFailures(int maxFailures) {
            this.maxFailures = maxFailures;
        }

        public int getLockMinutes() {
            return lockMinutes;
        }

        public void setLockMinutes(int lockMinutes) {
            this.lockMinutes = lockMinutes;
        }
    }

    public static class Password {
        /** 口令历史深度：最近 N 次用过的口令不可复用，默认 5。 */
        private int historySize = 5;
        /** 口令最长使用期（天），默认 90；到期后强制改密。 */
        private int maxAgeDays = 90;

        public int getHistorySize() {
            return historySize;
        }

        public void setHistorySize(int historySize) {
            this.historySize = historySize;
        }

        public int getMaxAgeDays() {
            return maxAgeDays;
        }

        public void setMaxAgeDays(int maxAgeDays) {
            this.maxAgeDays = maxAgeDays;
        }
    }
}
