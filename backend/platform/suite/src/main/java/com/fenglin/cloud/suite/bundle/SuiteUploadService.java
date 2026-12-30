package com.fenglin.cloud.suite.bundle;

import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.suite.config.SuiteFactoryProperties;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.UploadRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.UploadView;

/**
 * 上传登记：申请上传 URL → 客户端直传对象存储（本地为 PUT content 适配器）→ 导入前复核 size/sha256。
 */
@Service
public class SuiteUploadService {

    private static final Pattern FILE_NAME = Pattern.compile("^[A-Za-z0-9._-]+\\.flsuite$");
    private static final Pattern SHA256 = Pattern.compile("^[a-f0-9]{64}$");

    private final SuiteArtifactRepository repository;
    private final SuiteStorage storage;
    private final SuiteFactoryProperties properties;

    public SuiteUploadService(SuiteArtifactRepository repository, SuiteStorage storage,
                              SuiteFactoryProperties properties) {
        this.repository = repository;
        this.storage = storage;
        this.properties = properties;
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public UploadView create(UploadRequest request) {
        if (request == null || request.fileName() == null
                || !FILE_NAME.matcher(request.fileName()).matches()) {
            throw SuiteFactoryErrors.manifestInvalid("文件名必须匹配 ^[A-Za-z0-9._-]+\\\\.flsuite$");
        }
        if (request.sizeBytes() == null || request.sizeBytes() < 1
                || request.sizeBytes() > properties.getMaxArchiveBytes()) {
            throw SuiteFactoryErrors.manifestInvalid("单包大小必须在 1 ~ "
                    + properties.getMaxArchiveBytes() + " 字节");
        }
        if (request.sha256() == null || !SHA256.matcher(request.sha256()).matches()) {
            throw SuiteFactoryErrors.manifestInvalid("sha256 必须是 64 位小写十六进制");
        }
        String uploadId = "upl_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.getUploadTtlSeconds());
        repository.insertUpload(new SuiteArtifactRepository.UploadRow(uploadId, request.fileName(),
                request.sizeBytes(), request.sha256(), null, "PENDING", TenantContext.userId(),
                now, expiresAt));
        String uploadUrl = properties.getPublicBaseUrl()
                + "/api/admin/suite-bundles/uploads/" + uploadId + "/content";
        return new UploadView(uploadId, uploadUrl, expiresAt.toString());
    }

    /**
     * 处理存储，入参依次为uploadId 入参、content 入参。
     *
     * @param uploadId uploadId 入参
     *
     * @param content content 入参
     */
    public void store(String uploadId, byte[] content) {
        SuiteArtifactRepository.UploadRow upload = repository.findUpload(uploadId)
                .orElseThrow(() -> ApiException.notFound(
                        "上传记录不存在：" + uploadId));
        if (!"PENDING".equals(upload.status())) {
            throw SuiteFactoryErrors.conflict("上传记录状态不允许写入：" + upload.status());
        }
        if (upload.expiresAt() != null && upload.expiresAt().isBefore(Instant.now())) {
            throw SuiteFactoryErrors.conflict("上传 URL 已过期");
        }
        if (content == null || content.length != upload.sizeBytes()) {
            throw SuiteFactoryErrors.manifestInvalid("上传大小与登记不一致");
        }
        if (!Jcs.sha256Hex(content).equals(upload.sha256())) {
            throw SuiteFactoryErrors.signatureInvalid("上传内容 sha256 与登记不一致");
        }
        Path path = storage.writeUpload(uploadId, content);
        repository.markUploaded(uploadId, path.toString());
    }
}
