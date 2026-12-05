package com.fenglin.audit.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectLockConfigurationArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.messages.ObjectLockConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

/**
 * 归档存储选择：先探测 MinIO 桶是否具备 Object Lock。
 * 具备则使用 COMPLIANCE 保留；不具备、连接失败或未配置时降级本地冷存储，
 * 由归档记录显式写入 FILESYSTEM_DEV，绝不把非 WORM 存储伪装成对象锁。
 */
@Configuration
public class AuditArchiveStorageConfig {

    private static final Logger log = LoggerFactory.getLogger(AuditArchiveStorageConfig.class);

    @Bean
    public AuditArchiveStorage auditArchiveStorage(
            @Value("${fenglin.audit.retention.archive-dir:${java.io.tmpdir}/fenglin-audit-archive}") String archiveDir,
            @Value("${fenglin.audit.retention.minio.endpoint:}") String endpoint,
            @Value("${fenglin.audit.retention.minio.access-key:}") String accessKey,
            @Value("${fenglin.audit.retention.minio.secret-key:}") String secretKey,
            @Value("${fenglin.audit.retention.minio.bucket:fenglin-audit-archive}") String bucket,
            @Value("${fenglin.audit.retention.object-lock-enabled:true}") boolean objectLockEnabled) {
        AuditArchiveStorage local = new LocalAuditArchiveStorage(Path.of(archiveDir));
        if (!objectLockEnabled || endpoint == null || endpoint.isBlank()) {
            log.info("审计归档使用本地冷存储（非 WORM），目录={}", archiveDir);
            return local;
        }
        try {
            MinioClient client = MinioClient.builder()
                    .endpoint(endpoint)
                    .credentials(accessKey, secretKey)
                    .build();
            if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).objectLock(true).build());
                log.info("已创建启用 Object Lock 的审计归档桶：{}", bucket);
            }
            ObjectLockConfiguration configuration = client.getObjectLockConfiguration(
                    GetObjectLockConfigurationArgs.builder().bucket(bucket).build());
            if (configuration != null && configuration.mode() != null) {
                log.info("审计归档启用对象锁：endpoint={} bucket={} defaultMode={}",
                        endpoint, bucket, configuration.mode());
                return new MinioAuditArchiveStorage(client, bucket);
            }
            log.warn("审计归档桶未启用 Object Lock，降级本地冷存储（非 WORM）：bucket={}", bucket);
        } catch (Exception ex) {
            log.warn("审计归档对象锁探测失败，降级本地冷存储（非 WORM）：endpoint={} bucket={} 原因={}",
                    endpoint, bucket, ex.getMessage());
        }
        return local;
    }
}
