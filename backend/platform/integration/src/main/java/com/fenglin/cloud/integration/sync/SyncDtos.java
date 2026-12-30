package com.fenglin.cloud.integration.sync;

import java.time.Instant;
import java.util.Map;

import com.fenglin.cloud.integration.sync.SyncRunRepository.Counters;

/**
 * 同步 API DTO（contracts/connector.openapi.yaml Sync）。
 */
public final class SyncDtos {

    private SyncDtos() {
    }

    /**
     * 排班记录，作为集成平台域内部传递的数据载体。
     */
    public record Schedule(String type, Integer intervalSeconds, String cron) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record Window(Integer lookbackMinutes, Integer pageSize) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record LoopPrevention(Boolean enabled, Integer windowMinutes) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record JobCreateRequest(String objectCode, String direction, Schedule schedule,
                                   Window window, String conflictPolicy, String deletePolicy,
                                   LoopPrevention loopPrevention) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record RunRequest(String mode, Instant windowStart, Instant windowEnd) {
    }

    /**
     * 集成平台视图对象，仅承载对外展示字段。
     */
    public record CursorView(String watermark, String lastExternalId) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record JobStats(Instant lastRunAt, Instant lastSuccessAt, double successRate24h,
                           long lagSeconds) {
    }

    /**
     * 集成平台视图对象，仅承载对外展示字段。
     */
    public record JobView(String jobId, String instanceId, String objectCode, String direction,
                          String status, Map<String, Object> schedule, CursorView cursor,
                          JobStats stats) {
    }

    /**
     * 集成平台视图对象，仅承载对外展示字段。
     */
    public record RunView(String runId, String jobId, String mode, String status,
                          Counters counters, Instant startedAt, Instant finishedAt,
                          String errorCode, String errorMessage) {
    }
}
