package com.fenglin.cloud.common.crypto;

import java.time.Instant;

/**
 * 密钥版本元数据（不含密钥材料），可用于审计、接口展示与轮换核对。
 */
public record KmsKeyRef(String keyId, String algorithm, String status, Instant createdAt) {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_RETIRED = "RETIRED";
}
