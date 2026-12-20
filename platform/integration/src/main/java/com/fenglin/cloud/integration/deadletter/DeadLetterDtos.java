package com.fenglin.cloud.integration.deadletter;

import java.time.Instant;

/**
 * 死信 API DTO（contracts/connector.openapi.yaml DeadLetter）。
 */
public final class DeadLetterDtos {

    private DeadLetterDtos() {
    }

    public record DeadLetterView(String deadLetterId, String source, String refId,
                                 String errorCode, String errorMessage, String payloadHash,
                                 String status, int attempts, Instant createdAt,
                                 Instant replayedAt) {
    }

    public record DiscardRequest(String reason) {
    }

    public static DeadLetterView view(DeadLetterRepository.DeadLetterRow row) {
        return new DeadLetterView(row.deadLetterId(), row.source(), row.refId(),
                row.errorCode(), row.errorMessage(), row.payloadHash(), row.status(),
                row.attempts(), row.createdAt(), row.replayedAt());
    }
}
