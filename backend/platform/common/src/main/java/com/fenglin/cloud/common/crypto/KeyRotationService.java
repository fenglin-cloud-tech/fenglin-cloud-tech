package com.fenglin.cloud.common.crypto;

import java.time.Instant;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;

/**
 * 密钥轮换服务：轮换动作本身必须留痕（等保 MM-09 / CE-23）。
 *
 * <p>审计事件 action 固定为 {@code KMS_KEY_ROTATE}，detail 只记录 keyId 与原因，
 * 严禁写入密钥材料。</p>
 */
public class KeyRotationService {

    private final KmsProvider provider;
    private final AuditClient auditClient;

    public KeyRotationService(KmsProvider provider, AuditClient auditClient) {
        this.provider = provider;
        this.auditClient = auditClient;
    }

    public KmsProvider provider() {
        return provider;
    }

    /**
     * 处理相关数据，入参依次为变更原因、actorId 入参、actorName 入参。
     *
     * @param reason 变更原因
     *
     * @param actorId actorId 入参
     *
     * @param actorName actorName 入参
     *
     * @return 相关数据
     */
    public KmsKeyRef rotate(String reason, String actorId, String actorName) {
        KmsKeyRef previous = provider.activeKey();
        KmsKeyRef rotated = provider.rotate(reason);
        if (auditClient != null) {
            auditClient.record(new AuditEvent(null, null, actorId, actorName, "fl-admin",
                    "KMS_KEY_ROTATE", "kms_key", rotated.keyId(), "SUCCESS",
                    "密钥轮换：旧版本=" + previous.keyId() + "，新版本=" + rotated.keyId()
                            + "，原因=" + (reason == null || reason.isBlank() ? "未填写" : reason),
                    null, null, Instant.now()));
        }
        return rotated;
    }
}
