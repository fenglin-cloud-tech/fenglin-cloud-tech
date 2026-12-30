package com.fenglin.cloud.integration.deadletter;

import java.time.Instant;

/**
 * 死信 API DTO（contracts/connector.openapi.yaml DeadLetter）。
 */
public final class DeadLetterDtos {

    private DeadLetterDtos() {
    }

    /**
     * 死信信件视图对象，仅承载对外展示字段。
     */
    public record DeadLetterView(String deadLetterId, String source, String refId,
                                 String errorCode, String errorMessage, String payloadHash,
                                 String status, int attempts, Instant createdAt,
                                 Instant replayedAt) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record DiscardRequest(String reason) {
    }

    /**
     * 处理视图，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 视图
     */
    public static DeadLetterView view(DeadLetterRepository.DeadLetterRow row) {
        return new DeadLetterView(row.deadLetterId(), row.source(), row.refId(),
                row.errorCode(), row.errorMessage(), row.payloadHash(), row.status(),
                row.attempts(), row.createdAt(), row.replayedAt());
    }
}
