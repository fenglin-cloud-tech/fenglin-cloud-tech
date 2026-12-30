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

    public String encryptSecret(String subscriptionId, String secret) {
        return kmsProvider.encrypt(secret, "webhook-secret/" + subscriptionId);
    }

    public String decryptSecret(String subscriptionId, String cipher) {
        return kmsProvider.decrypt(cipher, "webhook-secret/" + subscriptionId);
    }

    public String encryptPayload(String deliveryId, String payload) {
        return kmsProvider.encrypt(payload, "webhook-payload/" + deliveryId);
    }

    public String decryptPayload(String deliveryId, String cipher) {
        return kmsProvider.decrypt(cipher, "webhook-payload/" + deliveryId);
    }
}
