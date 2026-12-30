package com.fenglin.cloud.integration.instance;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.crypto.KmsProvider;
import com.fenglin.cloud.integration.support.Hashing;
import com.fenglin.cloud.integration.support.Json;

/**
 * 凭据信封加密与指纹（设计 02 §4.2）：
 * 明文凭据组装为 JSON 后用 KMS AES-256-GCM 加密入库；接口只回显 sha256 前 16 位指纹，
 * 永不回显明文。AAD 绑定 instanceId，防止密文跨实例重放。
 */
@Component
public class CredentialCipher {

    private final KmsProvider kmsProvider;
    private final Json json;

    public CredentialCipher(KmsProvider kmsProvider, Json json) {
        this.kmsProvider = kmsProvider;
        this.json = json;
    }

    /**
     * 处理相关数据，入参依次为实例、凭据。
     *
     * @param instanceId 实例
     *
     * @param credential 凭据
     *
     * @return 相关数据
     */
    public String encrypt(String instanceId, Map<String, Object> credential) {
        return kmsProvider.encrypt(json.canonical(credential == null ? Map.of() : credential),
                context(instanceId));
    }

    /**
     * 处理相关数据，入参依次为实例、加解密。
     *
     * @param instanceId 实例
     *
     * @param cipher 加解密
     *
     * @return 相关数据
     */
    public Map<String, Object> decrypt(String instanceId, String cipher) {
        if (cipher == null || cipher.isBlank()) {
            return new LinkedHashMap<>();
        }
        return json.readMap(kmsProvider.decrypt(cipher, context(instanceId)));
    }

    /**
     * 处理相关数据，入参依次为凭据。
     *
     * @param credential 凭据
     *
     * @return 相关数据
     */
    public String fingerprint(Map<String, Object> credential) {
        return Hashing.sha256(json.canonical(credential == null ? Map.of() : credential))
                .substring(0, 16);
    }

    private String context(String instanceId) {
        return "connector-credential/" + instanceId;
    }
}
