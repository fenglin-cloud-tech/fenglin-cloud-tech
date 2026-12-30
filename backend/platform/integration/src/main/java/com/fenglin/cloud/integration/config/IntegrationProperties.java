package com.fenglin.cloud.integration.config;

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

    /**
     * 集成平台域同步组件。
     */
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

        /**
         * 处理相关数据，入参依次为mode 入参。
         *
         * @param mode mode 入参
         */
        public void setMode(String mode) {
            this.mode = mode;
        }

        public int getWorkerCore() {
            return workerCore;
        }

        /**
         * 处理相关数据，入参依次为workerCore 入参。
         *
         * @param workerCore workerCore 入参
         */
        public void setWorkerCore(int workerCore) {
            this.workerCore = workerCore;
        }

        public int getWorkerMax() {
            return workerMax;
        }

        /**
         * 处理相关数据，入参依次为workerMax 入参。
         *
         * @param workerMax workerMax 入参
         */
        public void setWorkerMax(int workerMax) {
            this.workerMax = workerMax;
        }

        public int getWorkerQueue() {
            return workerQueue;
        }

        /**
         * 处理相关数据，入参依次为workerQueue 入参。
         *
         * @param workerQueue workerQueue 入参
         */
        public void setWorkerQueue(int workerQueue) {
            this.workerQueue = workerQueue;
        }

        public int getMaxAttempts() {
            return maxAttempts;
        }

        /**
         * 处理相关数据，入参依次为maxAttempts 入参。
         *
         * @param maxAttempts maxAttempts 入参
         */
        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public long getRetryBackoffMs() {
            return retryBackoffMs;
        }

        /**
         * 处理相关数据，入参依次为retryBackoffMs 入参。
         *
         * @param retryBackoffMs retryBackoffMs 入参
         */
        public void setRetryBackoffMs(long retryBackoffMs) {
            this.retryBackoffMs = retryBackoffMs;
        }

        public boolean isSchedulerEnabled() {
            return schedulerEnabled;
        }

        /**
         * 处理调度器，入参依次为调度器。
         *
         * @param schedulerEnabled 调度器
         */
        public void setSchedulerEnabled(boolean schedulerEnabled) {
            this.schedulerEnabled = schedulerEnabled;
        }

        public long getSchedulerDelayMs() {
            return schedulerDelayMs;
        }

        /**
         * 处理调度器，入参依次为调度器。
         *
         * @param schedulerDelayMs 调度器
         */
        public void setSchedulerDelayMs(long schedulerDelayMs) {
            this.schedulerDelayMs = schedulerDelayMs;
        }

        public int getMaxPages() {
            return maxPages;
        }

        /**
         * 处理相关数据，入参依次为maxPages 入参。
         *
         * @param maxPages maxPages 入参
         */
        public void setMaxPages(int maxPages) {
            this.maxPages = maxPages;
        }
    }

    /**
     * 集成平台域回调组件。
     */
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

        /**
         * 处理相关数据，入参依次为workerEnabled 入参。
         *
         * @param workerEnabled workerEnabled 入参
         */
        public void setWorkerEnabled(boolean workerEnabled) {
            this.workerEnabled = workerEnabled;
        }

        public long getWorkerDelayMs() {
            return workerDelayMs;
        }

        /**
         * 处理相关数据，入参依次为workerDelayMs 入参。
         *
         * @param workerDelayMs workerDelayMs 入参
         */
        public void setWorkerDelayMs(long workerDelayMs) {
            this.workerDelayMs = workerDelayMs;
        }

        public long getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        /**
         * 处理相关数据，入参依次为connectTimeoutMs 入参。
         *
         * @param connectTimeoutMs connectTimeoutMs 入参
         */
        public void setConnectTimeoutMs(long connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getPauseMinutes() {
            return pauseMinutes;
        }

        /**
         * 处理相关数据，入参依次为pauseMinutes 入参。
         *
         * @param pauseMinutes pauseMinutes 入参
         */
        public void setPauseMinutes(int pauseMinutes) {
            this.pauseMinutes = pauseMinutes;
        }

        public int getCircuitConsecutiveFailures() {
            return circuitConsecutiveFailures;
        }

        /**
         * 处理相关数据，入参依次为circuitConsecutiveFailures 入参。
         *
         * @param circuitConsecutiveFailures circuitConsecutiveFailures 入参
         */
        public void setCircuitConsecutiveFailures(int circuitConsecutiveFailures) {
            this.circuitConsecutiveFailures = circuitConsecutiveFailures;
        }

        public int getCircuitWindowSeconds() {
            return circuitWindowSeconds;
        }

        /**
         * 处理相关数据，入参依次为circuitWindowSeconds 入参。
         *
         * @param circuitWindowSeconds circuitWindowSeconds 入参
         */
        public void setCircuitWindowSeconds(int circuitWindowSeconds) {
            this.circuitWindowSeconds = circuitWindowSeconds;
        }
    }

    /**
     * 集成平台域Health组件。
     */
    public static class Health {
        private boolean schedulerEnabled = true;
        private long checkIntervalMs = 300000;

        public boolean isSchedulerEnabled() {
            return schedulerEnabled;
        }

        /**
         * 处理调度器，入参依次为调度器。
         *
         * @param schedulerEnabled 调度器
         */
        public void setSchedulerEnabled(boolean schedulerEnabled) {
            this.schedulerEnabled = schedulerEnabled;
        }

        public long getCheckIntervalMs() {
            return checkIntervalMs;
        }

        /**
         * 处理相关数据，入参依次为checkIntervalMs 入参。
         *
         * @param checkIntervalMs checkIntervalMs 入参
         */
        public void setCheckIntervalMs(long checkIntervalMs) {
            this.checkIntervalMs = checkIntervalMs;
        }
    }

    /**
     * 集成平台域Quota组件。
     */
    public static class Quota {
        private int maxInstances = 20;

        public int getMaxInstances() {
            return maxInstances;
        }

        /**
         * 处理相关数据，入参依次为maxInstances 入参。
         *
         * @param maxInstances maxInstances 入参
         */
        public void setMaxInstances(int maxInstances) {
            this.maxInstances = maxInstances;
        }
    }

    /**
     * 集成平台域Security组件。
     */
    public static class Security {
        private int ingestWindowSeconds = 300;
        private String egressAllowlist = "";
        /** 仅本地开发/自动化测试：允许 http://localhost 与回环地址，生产必须为 false。 */
        private boolean allowInsecureLocalhost = false;

        public int getIngestWindowSeconds() {
            return ingestWindowSeconds;
        }

        /**
         * 处理采集，入参依次为采集。
         *
         * @param ingestWindowSeconds 采集
         */
        public void setIngestWindowSeconds(int ingestWindowSeconds) {
            this.ingestWindowSeconds = ingestWindowSeconds;
        }

        public String getEgressAllowlist() {
            return egressAllowlist;
        }

        /**
         * 处理相关数据，入参依次为egressAllowlist 入参。
         *
         * @param egressAllowlist egressAllowlist 入参
         */
        public void setEgressAllowlist(String egressAllowlist) {
            this.egressAllowlist = egressAllowlist;
        }

        public boolean isAllowInsecureLocalhost() {
            return allowInsecureLocalhost;
        }

        /**
         * 处理相关数据，入参依次为allowInsecureLocalhost 入参。
         *
         * @param allowInsecureLocalhost allowInsecureLocalhost 入参
         */
        public void setAllowInsecureLocalhost(boolean allowInsecureLocalhost) {
            this.allowInsecureLocalhost = allowInsecureLocalhost;
        }
    }
}
