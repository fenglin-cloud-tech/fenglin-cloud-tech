package com.fenglin.cloud.integration.webhook;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.crypto.KmsProvider;

/**
 * Webhook 签名密钥与投递体加密（设计 02 §7 / §4.2）：
 * 密钥只回显末 4 位；投递体按 PII 策略信封加密存储。
 */
@Component
public class WebhookSecretCipher {

    private final KmsProvider kmsProvider;

    public WebhookSecretCipher(KmsProvider kmsProvider) {
        this.kmsProvider = kmsProvider;
    }

    /**
     * 处理密钥，入参依次为订阅、密钥。
     *
     * @param subscriptionId 订阅
     *
     * @param secret 密钥
     *
     * @return 密钥
     */
    public String encryptSecret(String subscriptionId, String secret) {
        return kmsProvider.encrypt(secret, "webhook-secret/" + subscriptionId);
    }

    /**
     * 处理密钥，入参依次为订阅、加解密。
     *
     * @param subscriptionId 订阅
     *
     * @param cipher 加解密
     *
     * @return 密钥
     */
    public String decryptSecret(String subscriptionId, String cipher) {
        return kmsProvider.decrypt(cipher, "webhook-secret/" + subscriptionId);
    }

    /**
     * 处理相关数据，入参依次为deliveryId 入参、事件载荷。
     *
     * @param deliveryId deliveryId 入参
     *
     * @param payload 事件载荷
     *
     * @return 相关数据
     */
    public String encryptPayload(String deliveryId, String payload) {
        return kmsProvider.encrypt(payload, "webhook-payload/" + deliveryId);
    }

    /**
     * 处理相关数据，入参依次为deliveryId 入参、加解密。
     *
     * @param deliveryId deliveryId 入参
     *
     * @param cipher 加解密
     *
     * @return 相关数据
     */
    public String decryptPayload(String deliveryId, String cipher) {
        return kmsProvider.decrypt(cipher, "webhook-payload/" + deliveryId);
    }
}
