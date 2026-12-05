package com.fenglin.audit.storage;

import java.time.Instant;

/**
 * 审计归档对象存储。写入后必须能按 objectKey 读回并复算 SHA-256。
 */
public interface AuditArchiveStorage {

    String S3_OBJECT_LOCK = "S3_OBJECT_LOCK";
    String FILESYSTEM_DEV = "FILESYSTEM_DEV";

    /**
     * 存储模式：S3_OBJECT_LOCK 表示已启用 COMPLIANCE 保留，FILESYSTEM_DEV 明确标记非 WORM。
     */
    String wormMode();

    StoredObject put(String objectKey, byte[] content, Instant retainUntil);

    byte[] get(String objectKey);

    /**
     * 从归档记录中的 URI 还原对象键，供恢复演练重新读取。
     */
    String objectKey(String uri);

    /**
     * @param objectKey 存储对象键
     * @param uri       可供审计记录展示的对象 URI
     * @param sha256    内容 SHA-256（小写十六进制）
     * @param versionId 对象版本号，无版本控制时为 null
     */
    record StoredObject(String objectKey, String uri, String sha256, String versionId) {
    }
}
