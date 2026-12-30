package com.fenglin.cloud.eventbus.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 事件总线与 Outbox 配置。transport=logging 为本地默认（内存 + 日志），
 * transport=kafka 使用 Kafka 适配器，transport=http 使用内部事件端点投递；
 * 审计事件始终走高可靠 HTTP 投递。
 */
@ConfigurationProperties(prefix = "fl.events")
public class FlEventBusProperties {

    private boolean enabled = true;
    private String transport = "logging";

    /**
     * 提交后是否在**请求线程内**同步投递一次（内联 flush）。
     *
     * <p>P4 压测定位：默认 true 时，写接口（如报销提交）要在请求线程内同步 POST
     * 审计中心 + 每个领域事件订阅方，写链路 P95 的绝大部分是这几段下游 HTTP 等待
     * （线程转储里请求线程停在 {@code SocketInputStream.read}）。
     * 改为 false 后仍「同事务写 Outbox → 中继按 interval 异步投递」，
     * 审计不丢、不弱化（仍是事务性 Outbox + 至少一次 + 幂等消费），
     * 只是把投递延迟从「请求内」变成「≤ 一个中继周期」。</p>
     */
    private boolean inlineFlush = false;
    private final Relay relay = new Relay();
    private final Kafka kafka = new Kafka();
    private final Http http = new Http();
    private final Consumer consumer = new Consumer();

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 处理相关数据，入参依次为enabled 入参。
     *
     * @param enabled enabled 入参
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getTransport() {
        return transport;
    }

    /**
     * 处理传输，入参依次为传输。
     *
     * @param transport 传输
     */
    public void setTransport(String transport) {
        this.transport = transport;
    }

    public boolean isInlineFlush() {
        return inlineFlush;
    }

    /**
     * 处理相关数据，入参依次为inlineFlush 入参。
     *
     * @param inlineFlush inlineFlush 入参
     */
    public void setInlineFlush(boolean inlineFlush) {
        this.inlineFlush = inlineFlush;
    }

    public Relay getRelay() {
        return relay;
    }

    public Kafka getKafka() {
        return kafka;
    }

    public Http getHttp() {
        return http;
    }

    public Consumer getConsumer() {
        return consumer;
    }

    /**
     * 事件总线调度：按既定节奏投递或重试。
     */
    public static class Relay {
        /**
         * 单次抢占批量：写压测 200 VU ≈ 1,400 rps（审计 + 领域事件 ≈ 2 条/请求 ⇒ ≈2,900 条/s），
         * 原 50 条/批在 1s 周期下最多 50 条/s，Outbox 会持续积压并放大审计可见延迟。
         * 500 条/批 × 200ms 周期 = 抢占能力 2,500 条/s，配合分片中继（worker 数）才能与写入速率持平。
         */
        private int batchSize = 500;
        /**
         * 中继工作线程数（按 {@code hash(tenant_id) % workers} 分片）。
         *
         * <p>单线程实测排空上限 400~443 条/s，而 200 VU 写入约 1,020 条/s；
         * 4 个分片可覆盖 1,600 条/s，8 个分片在订阅方还能承受时可达 3,000+ 条/s。
         * 同租户事件固定落到同一分片，租户内顺序不变。</p>
         */
        private int workers = 4;
        /** 空转轮询间隔（毫秒）。满批时立即继续，避免等一个周期。 */
        private long pollInterval = 200;
        /** 启动后首次排空延迟（毫秒），与旧版 @Scheduled 的 initialDelay 对齐。 */
        private long initialDelay = 2000;
        /** SENDING 行回收周期（毫秒）：崩溃恢复扫描，按周期而不是每个轮询都跑。 */
        private long recoverInterval = 30_000;
        private int maxAttempts = 8;
        private long backoffMillis = 1000;
        private long staleMillis = 300_000;
        private String source = "fl-platform";

        public int getBatchSize() {
            return batchSize;
        }

        /**
         * 处理批次，入参依次为批次。
         *
         * @param batchSize 批次
         */
        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public int getWorkers() {
            return workers;
        }

        /**
         * 处理相关数据，入参依次为workers 入参。
         *
         * @param workers workers 入参
         */
        public void setWorkers(int workers) {
            this.workers = workers;
        }

        public long getPollInterval() {
            return pollInterval;
        }

        /**
         * 处理相关数据，入参依次为pollInterval 入参。
         *
         * @param pollInterval pollInterval 入参
         */
        public void setPollInterval(long pollInterval) {
            this.pollInterval = pollInterval;
        }

        public long getInitialDelay() {
            return initialDelay;
        }

        /**
         * 处理相关数据，入参依次为initialDelay 入参。
         *
         * @param initialDelay initialDelay 入参
         */
        public void setInitialDelay(long initialDelay) {
            this.initialDelay = initialDelay;
        }

        public long getRecoverInterval() {
            return recoverInterval;
        }

        /**
         * 处理相关数据，入参依次为recoverInterval 入参。
         *
         * @param recoverInterval recoverInterval 入参
         */
        public void setRecoverInterval(long recoverInterval) {
            this.recoverInterval = recoverInterval;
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

        public long getBackoffMillis() {
            return backoffMillis;
        }

        /**
         * 处理相关数据，入参依次为backoffMillis 入参。
         *
         * @param backoffMillis backoffMillis 入参
         */
        public void setBackoffMillis(long backoffMillis) {
            this.backoffMillis = backoffMillis;
        }

        public long getStaleMillis() {
            return staleMillis;
        }

        /**
         * 处理相关数据，入参依次为staleMillis 入参。
         *
         * @param staleMillis staleMillis 入参
         */
        public void setStaleMillis(long staleMillis) {
            this.staleMillis = staleMillis;
        }

        public String getSource() {
            return source;
        }

        /**
         * 处理来源，入参依次为来源。
         *
         * @param source 来源
         */
        public void setSource(String source) {
            this.source = source;
        }
    }

    /**
     * 事件总线域Kafka组件。
     */
    public static class Kafka {
        private String bootstrapServers = "localhost:9092";
        private String clientId = "fl-eventbus";
        private long timeoutMillis = 5000;

        public String getBootstrapServers() {
            return bootstrapServers;
        }

        /**
         * 处理相关数据，入参依次为bootstrapServers 入参。
         *
         * @param bootstrapServers bootstrapServers 入参
         */
        public void setBootstrapServers(String bootstrapServers) {
            this.bootstrapServers = bootstrapServers;
        }

        public String getClientId() {
            return clientId;
        }

        /**
         * 处理客户端，入参依次为客户端。
         *
         * @param clientId 客户端
         */
        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public long getTimeoutMillis() {
            return timeoutMillis;
        }

        /**
         * 处理相关数据，入参依次为timeoutMillis 入参。
         *
         * @param timeoutMillis timeoutMillis 入参
         */
        public void setTimeoutMillis(long timeoutMillis) {
            this.timeoutMillis = timeoutMillis;
        }
    }

    /**
     * HTTP 事件投递配置：subscribers 为订阅方内部事件端点（如 http://localhost:8086/internal/events）。
     */
    public static class Http {
        private List<String> subscribers = new ArrayList<>();
        private long timeoutMillis = 3000;

        public List<String> getSubscribers() {
            return subscribers;
        }

        /**
         * 处理相关数据，入参依次为subscribers 入参。
         *
         * @param subscribers subscribers 入参
         */
        public void setSubscribers(List<String> subscribers) {
            this.subscribers = subscribers == null ? new ArrayList<>() : subscribers;
        }

        public long getTimeoutMillis() {
            return timeoutMillis;
        }

        /**
         * 处理相关数据，入参依次为timeoutMillis 入参。
         *
         * @param timeoutMillis timeoutMillis 入参
         */
        public void setTimeoutMillis(long timeoutMillis) {
            this.timeoutMillis = timeoutMillis;
        }
    }

    /**
     * 事件总线事件消费者：按 eventId 幂等处理事件。
     */
    public static class Consumer {
        private int maxAttempts = 3;
        private long backoffMillis = 100;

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

        public long getBackoffMillis() {
            return backoffMillis;
        }

        /**
         * 处理相关数据，入参依次为backoffMillis 入参。
         *
         * @param backoffMillis backoffMillis 入参
         */
        public void setBackoffMillis(long backoffMillis) {
            this.backoffMillis = backoffMillis;
        }
    }
}
