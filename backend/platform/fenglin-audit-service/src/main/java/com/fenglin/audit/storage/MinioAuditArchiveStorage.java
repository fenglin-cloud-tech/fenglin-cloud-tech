package com.fenglin.audit.storage;

import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.ObjectWriteResponse;
import io.minio.PutObjectArgs;
import io.minio.messages.Retention;
import io.minio.messages.RetentionMode;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;

/**
 * MinIO/S3 对象锁存储：对象以 COMPLIANCE 模式写入，保留到归档保留期结束。
 * 只有桶已启用 Object Lock 时才会使用本实现；否则由工厂降级为本地冷存储。
 */
public class MinioAuditArchiveStorage implements AuditArchiveStorage {

    private final MinioClient client;
    private final String bucket;

    public MinioAuditArchiveStorage(MinioClient client, String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    @Override
    public String wormMode() {
        return S3_OBJECT_LOCK;
    }

    @Override
    public StoredObject put(String objectKey, byte[] content, Instant retainUntil) {
        try {
            ObjectWriteResponse response = client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(new ByteArrayInputStream(content), content.length, -1)
                    .contentType(contentType(objectKey))
                    .retention(new Retention(RetentionMode.COMPLIANCE,
                            retainUntil.atZone(ZoneOffset.UTC)))
                    .build());
            String uri = "s3://" + bucket + "/" + objectKey;
            return new StoredObject(objectKey, uri, sha256(content), response.versionId());
        } catch (Exception ex) {
            throw new IllegalStateException("对象锁归档写入失败: " + objectKey, ex);
        }
    }

    private String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    @Override
    public byte[] get(String objectKey) {
        try (var stream = client.getObject(GetObjectArgs.builder()
                .bucket(bucket).object(objectKey).build())) {
            return stream.readAllBytes();
        } catch (Exception ex) {
            throw new IllegalStateException("对象锁归档读取失败: " + objectKey, ex);
        }
    }

    @Override
    public String objectKey(String uri) {
        String prefix = "s3://" + bucket + "/";
        if (uri == null || !uri.startsWith(prefix)) {
            throw new IllegalArgumentException("无法解析对象锁归档 URI: " + uri);
        }
        return uri.substring(prefix.length());
    }

    private String contentType(String objectKey) {
        if (objectKey.endsWith(".json")) {
            return "application/json";
        }
        return "application/gzip";
    }
}
