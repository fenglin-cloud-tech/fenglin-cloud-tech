package com.fenglin.finance.client;

import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * 文件中台内部调用（B29）：报销明细附件与碳排证据统一经 HUB-API-701 上传，
 * 返回的 file_id 再写入云财业务表 / fin_attachment。
 *
 * <p>员工端不直接持有 biz:file:upload 权限，由云财服务以内部身份转发上传，
 * 文件仍由文件中台统一存储、扫描与配额管理。</p>
 */
@Component
public class FileServiceClient {

    private static final String UPLOAD_PERMISSION = "biz:file:upload";

    private final RestClient restClient;
    private final String baseUrl;

    public FileServiceClient(@Value("${fenglin.finance.file-service-url:http://localhost:18086}") String serviceUrl) {
        this.baseUrl = serviceUrl.endsWith("/") ? serviceUrl.substring(0, serviceUrl.length() - 1) : serviceUrl;
        this.restClient = RestClient.create();
    }

    /**
     * 上传附件并返回文件服务 file id。
     *
     * @param bizType 文件中心业务类型，例如 FIN_EXPENSE / FIN_CARBON
     */
    public long upload(long tenantId, long userId, String fileName, byte[] content, String contentType,
                       String bizType) {
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        parts.add("bizType", bizType);
        try {
            Map<String, Object> response = restClient.post()
                    .uri(baseUrl + "/api/hub/v1/files")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .headers(headers -> {
                        headers.set("X-Tenant-Id", String.valueOf(tenantId));
                        headers.set("X-User-Id", String.valueOf(userId));
                        headers.set("X-Client-Type", "SYSTEM");
                        headers.set("X-Permissions", UPLOAD_PERMISSION);
                    })
                    .body(parts)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {
                    });
            Object data = response == null ? null : response.get("data");
            if (data instanceof Map<?, ?> map) {
                Object fileId = map.get("file_id") != null ? map.get("file_id") : map.get("fileId");
                if (fileId != null) {
                    return Long.parseLong(String.valueOf(fileId));
                }
            }
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "文件服务未返回文件 ID");
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "附件写入文件服务失败: " + ex.getMessage());
        }
    }
}
