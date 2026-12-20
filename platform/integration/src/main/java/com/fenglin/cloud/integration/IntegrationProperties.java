package com.fenglin.cloud.integration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 连接器平台运行参数。默认值与设计 02 §9.2 一致，测试通过 properties 覆盖。
 */
@ConfigurationProperties(prefix = "fl.integration")
public class IntegrationProperties {

    private final Sync sync = new Sync();
    private final Webhook webhook = new Webhook();
    private final Health health = new Health();
    private final Quota quota = new Quota();
    private final Security security = new Security();

    public Sync getSync() {
        return sync;
    }

    public Webhook getWebhook() {
        return webhook;
    }

    public Health getHealth() {
        return health;
    }

    public Quota getQuota() {
        return quota;
    }

    public Security getSecurity() {
        return security;
    }

    public static class Sync {
        /** ASYNC = 接口返回 202 后由有界线程池执行；SYNC 仅供测试/单机排障。 */
        private String mode = "ASYNC";
        private int workerCore = 2;
        private int workerMax = 4;
        private int workerQueue = 100;
        private int maxAttempts = 3;
        private long retryBackoffMs = 200;
        private boolean schedulerEnabled = true;
        private long schedulerDelayMs = 30000;
        private int maxPages = 100;

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public int getWorkerCore() {
            return workerCore;
        }

        public void setWorkerCore(int workerCore) {
            this.workerCore = workerCore;
        }

        public int getWorkerMax() {
            return workerMax;
        }

        public void setWorkerMax(int workerMax) {
            this.workerMax = workerMax;
        }

        public int getWorkerQueue() {
            return workerQueue;
        }

        public void setWorkerQueue(int workerQueue) {
            this.workerQueue = workerQueue;
        }

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public long getRetryBackoffMs() {
            return retryBackoffMs;
        }

        public void setRetryBackoffMs(long retryBackoffMs) {
            this.retryBackoffMs = retryBackoffMs;
        }

        public boolean isSchedulerEnabled() {
            return schedulerEnabled;
        }

        public void setSchedulerEnabled(boolean schedulerEnabled) {
            this.schedulerEnabled = schedulerEnabled;
        }

        public long getSchedulerDelayMs() {
            return schedulerDelayMs;
        }

        public void setSchedulerDelayMs(long schedulerDelayMs) {
            this.schedulerDelayMs = schedulerDelayMs;
        }

        public int getMaxPages() {
            return maxPages;
        }

        public void setMaxPages(int maxPages) {
            this.maxPages = maxPages;
        }
    }

    public static class Webhook {
        private boolean workerEnabled = true;
        private long workerDelayMs = 5000;
        private long connectTimeoutMs = 2000;
        private int pauseMinutes = 10;
        private int circuitConsecutiveFailures = 20;
        private int circuitWindowSeconds = 300;

        public boolean isWorkerEnabled() {
            return workerEnabled;
        }

        public void setWorkerEnabled(boolean workerEnabled) {
            this.workerEnabled = workerEnabled;
        }

        public long getWorkerDelayMs() {
            return workerDelayMs;
        }

        public void setWorkerDelayMs(long workerDelayMs) {
            this.workerDelayMs = workerDelayMs;
        }

        public long getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(long connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getPauseMinutes() {
            return pauseMinutes;
        }

        public void setPauseMinutes(int pauseMinutes) {
            this.pauseMinutes = pauseMinutes;
        }

        public int getCircuitConsecutiveFailures() {
            return circuitConsecutiveFailures;
        }

        public void setCircuitConsecutiveFailures(int circuitConsecutiveFailures) {
            this.circuitConsecutiveFailures = circuitConsecutiveFailures;
        }

        public int getCircuitWindowSeconds() {
            return circuitWindowSeconds;
        }

        public void setCircuitWindowSeconds(int circuitWindowSeconds) {
            this.circuitWindowSeconds = circuitWindowSeconds;
        }
    }

    public static class Health {
        private boolean schedulerEnabled = true;
        private long checkIntervalMs = 300000;

        public boolean isSchedulerEnabled() {
            return schedulerEnabled;
        }

        public void setSchedulerEnabled(boolean schedulerEnabled) {
            this.schedulerEnabled = schedulerEnabled;
        }

        public long getCheckIntervalMs() {
            return checkIntervalMs;
        }

        public void setCheckIntervalMs(long checkIntervalMs) {
            this.checkIntervalMs = checkIntervalMs;
        }
    }

    public static class Quota {
        private int maxInstances = 20;

        public int getMaxInstances() {
            return maxInstances;
        }

        public void setMaxInstances(int maxInstances) {
            this.maxInstances = maxInstances;
        }
    }

    public static class Security {
        private int ingestWindowSeconds = 300;
        private String egressAllowlist = "";
        /** 仅本地开发/自动化测试：允许 http://localhost 与回环地址，生产必须为 false。 */
        private boolean allowInsecureLocalhost = false;

        public int getIngestWindowSeconds() {
            return ingestWindowSeconds;
        }

        public void setIngestWindowSeconds(int ingestWindowSeconds) {
            this.ingestWindowSeconds = ingestWindowSeconds;
        }

        public String getEgressAllowlist() {
            return egressAllowlist;
        }

        public void setEgressAllowlist(String egressAllowlist) {
            this.egressAllowlist = egressAllowlist;
        }

        public boolean isAllowInsecureLocalhost() {
            return allowInsecureLocalhost;
        }

        public void setAllowInsecureLocalhost(boolean allowInsecureLocalhost) {
            this.allowInsecureLocalhost = allowInsecureLocalhost;
        }
    }
}
