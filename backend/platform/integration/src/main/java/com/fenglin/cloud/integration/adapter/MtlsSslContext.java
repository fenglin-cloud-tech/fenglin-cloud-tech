package com.fenglin.cloud.integration.adapter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/**
 * MTLS 客户端证书装载（设计 02 §4.1 MTLS）：证书/私钥 PEM 只用于构建 SSLContext，
 * 不落盘、不写日志。
 */
final class MtlsSslContext {

    private MtlsSslContext() {
    }

    static SSLContext create(String certificatePem, String privateKeyPem) {
        try {
            List<Certificate> chain = new ArrayList<>(
                    CertificateFactory.getInstance("X.509").generateCertificates(
                            new ByteArrayInputStream(pemBytes(certificatePem))));
            PrivateKey privateKey = privateKey(privateKeyPem);
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(null, null);
            char[] password = "fl-mtls".toCharArray();
            keyStore.setKeyEntry("client", privateKey, password,
                    chain.toArray(new Certificate[0]));
            KeyManagerFactory factory = KeyManagerFactory.getInstance(
                    KeyManagerFactory.getDefaultAlgorithm());
            factory.init(keyStore, password);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(factory.getKeyManagers(), null, null);
            return context;
        } catch (GeneralSecurityException | IOException ex) {
            throw new AdapterException(AdapterException.FailureType.AUTH,
                    "MTLS 客户端证书装载失败：" + ex.getMessage());
        }
    }

    private static PrivateKey privateKey(String pem) throws GeneralSecurityException {
        byte[] bytes = pemBytes(pem);
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(bytes);
        for (String algorithm : new String[]{"RSA", "EC", "Ed25519"}) {
            try {
                return KeyFactory.getInstance(algorithm).generatePrivate(spec);
            } catch (GeneralSecurityException ignored) {
                // 尝试下一个算法
            }
        }
        throw new IllegalArgumentException("不支持 PKCS#8 私钥算法");
    }

    private static byte[] pemBytes(String pem) {
        String normalized = pem.replace("\\n", "\n")
                .replaceAll("-----BEGIN [^-]+-----", "")
                .replaceAll("-----END [^-]+-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(normalized);
    }
}
