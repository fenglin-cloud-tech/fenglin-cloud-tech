package com.fenglin.cloud.integration.sync;

import com.fenglin.cloud.integration.sync.SyncRunRepository.Counters;

import java.time.Instant;
import java.util.Map;

/**
 * 同步 API DTO（contracts/connector.openapi.yaml Sync）。
 */
public final class SyncDtos {

    private SyncDtos() {
    }

    public record Schedule(String type, Integer intervalSeconds, String cron) {
    }

    public record Window(Integer lookbackMinutes, Integer pageSize) {
    }

    public record LoopPrevention(Boolean enabled, Integer windowMinutes) {
    }

    public record JobCreateRequest(String objectCode, String direction, Schedule schedule,
                                   Window window, String conflictPolicy, String deletePolicy,
                                   LoopPrevention loopPrevention) {
    }

    public record RunRequest(String mode, Instant windowStart, Instant windowEnd) {
    }

    public record CursorView(String watermark, String lastExternalId) {
    }

    public record JobStats(Instant lastRunAt, Instant lastSuccessAt, double successRate24h,
                           long lagSeconds) {
    }

    public record JobView(String jobId, String instanceId, String objectCode, String direction,
                          String status, Map<String, Object> schedule, CursorView cursor,
                          JobStats stats) {
    }

    public record RunView(String runId, String jobId, String mode, String status,
                          Counters counters, Instant startedAt, Instant finishedAt,
                          String errorCode, String errorMessage) {
    }
}
