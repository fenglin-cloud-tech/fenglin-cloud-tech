package com.fenglin.cloud.common.crypto;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 本地 KMS 实现：密钥材料来自挂载文件（推荐）或环境变量，支持多版本与轮换。
 *
 * <p>密钥来源优先级：</p>
 * <ol>
 *   <li>{@code FL_KMS_KEY_FILE}：Properties 格式密钥库，{@code chmod 600}，轮换可持久化；</li>
 *   <li>{@code FL_KMS_KEY}：Base64 的 32 字节密钥，由编排平台的 Secret 注入；</li>
 *   <li>{@code FL_CRYPTO_SALT}：仅本地开发兜底，派生单版本密钥并打印告警（不得用于生产）。</li>
 * </ol>
 *
 * <p>轮换：{@link #rotate(String)} 生成新版本并置为 ACTIVE，旧版本保留为 RETIRED，
 * 旧密文按密文中携带的 keyId 继续解密；全部存量数据重加密后可删除旧版本。</p>
 */
public class LocalKmsProvider implements KmsProvider {

    private static final Logger log = LoggerFactory.getLogger(LocalKmsProvider.class);
    private static final String CIPHER_PREFIX = "kms:v1:";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BYTES = 32;

    private final Path keyFile;
    private final String bootstrapSeed;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, KeyEntry> keys = new LinkedHashMap<>();
    private final String providerId;
    private String activeKeyId;

    /**
     * 构造本地 KMS 提供者，按优先级选择密钥来源。
     *
     * @param keyFile       密钥库文件路径，为空表示不使用文件后端
     * @param inlineKey     Base64 的 32 字节密钥，为空表示不使用环境变量后端
     * @param bootstrapSeed 开发兜底种子（FL_CRYPTO_SALT），为空表示禁止兜底
     */
    public LocalKmsProvider(Path keyFile, String inlineKey, String bootstrapSeed) {
        this.keyFile = keyFile;
        this.bootstrapSeed = bootstrapSeed;
        if (keyFile != null) {
            loadOrCreateFile();
            this.providerId = "local-file";
        } else if (inlineKey != null && !inlineKey.isBlank()) {
            byte[] material = decodeInlineKey(inlineKey);
            keys.put("env", new KeyEntry("env", material, Instant.now(), KmsKeyRef.STATUS_ACTIVE));
            activeKeyId = "env";
            this.providerId = "local-env";
        } else if (bootstrapSeed != null && !bootstrapSeed.isBlank()) {
            byte[] material = sha256(("fl-local-kms:" + bootstrapSeed).getBytes(StandardCharsets.UTF_8));
            keys.put("bootstrap", new KeyEntry("bootstrap", material, Instant.now(),
                    KmsKeyRef.STATUS_ACTIVE));
            activeKeyId = "bootstrap";
            this.providerId = "local-bootstrap";
            log.warn("KMS 使用 FL_CRYPTO_SALT 派生的本地兜底密钥，仅限开发环境；"
                    + "生产必须配置 FL_KMS_KEY_FILE 或 FL_KMS_KEY");
        } else {
            throw new IllegalArgumentException("安全配置缺失：未配置 KMS 密钥。"
                    + "请设置 FL_KMS_KEY_FILE 或 FL_KMS_KEY（生产禁止兜底密钥）。");
        }
    }

    @Override
    public String providerId() {
        return providerId;
    }

    @Override
    public synchronized KmsKeyRef activeKey() {
        return refOf(keys.get(activeKeyId));
    }

    @Override
    public synchronized List<KmsKeyRef> keys() {
        List<KmsKeyRef> refs = new ArrayList<>(keys.size());
        keys.values().forEach(entry -> refs.add(refOf(entry)));
        return List.copyOf(refs);
    }

    @Override
    public String encrypt(String plaintext, String context) {
        if (plaintext == null || plaintext.isBlank() || isCiphertext(plaintext)) {
            return plaintext;
        }
        String keyId;
        SecretKeySpec key;
        synchronized (this) {
            keyId = activeKeyId;
            key = new SecretKeySpec(keys.get(keyId).material(), "AES");
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            if (context != null && !context.isBlank()) {
                cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            }
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return CIPHER_PREFIX + keyId + ":"
                    + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("KMS 加密失败", ex);
        }
    }

    @Override
    public String decrypt(String ciphertext, String context) {
        if (ciphertext == null || ciphertext.isBlank() || !isCiphertext(ciphertext)) {
            return ciphertext;
        }
        String body = ciphertext.substring(CIPHER_PREFIX.length());
        int separator = body.indexOf(':');
        if (separator <= 0) {
            throw new IllegalArgumentException("KMS 密文格式不合法");
        }
        String keyId = body.substring(0, separator);
        byte[] payload;
        try {
            payload = Base64.getDecoder().decode(body.substring(separator + 1));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("KMS 密文 Base64 不合法", ex);
        }
        KeyEntry entry;
        synchronized (this) {
            entry = keys.get(keyId);
        }
        if (entry == null) {
            throw new IllegalStateException("KMS 密钥不存在或已销毁：" + keyId);
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(entry.material(), "AES"),
                    new GCMParameterSpec(TAG_BITS, payload, 0, IV_BYTES));
            if (context != null && !context.isBlank()) {
                cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            }
            byte[] plain = cipher.doFinal(payload, IV_BYTES, payload.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("KMS 解密失败：密钥不匹配或密文被篡改", ex);
        }
    }

    @Override
    public boolean isCiphertext(String value) {
        return value != null && value.startsWith(CIPHER_PREFIX);
    }

    @Override
    public synchronized KmsKeyRef rotate(String reason) {
        if (keyFile == null) {
            throw new IllegalStateException("当前 KMS 后端（" + providerId
                    + "）不支持在线轮换，请通过编排平台轮换 Secret 并重启");
        }
        String newId = "k" + DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                .withZone(ZoneOffset.UTC).format(Instant.now())
                + HexFormat.of().formatHex(randomBytes(2));
        keys.values().stream()
                .filter(entry -> KmsKeyRef.STATUS_ACTIVE.equals(entry.status()))
                .forEach(entry -> entry.markRetired());
        keys.put(newId, new KeyEntry(newId, randomBytes(KEY_BYTES), Instant.now(),
                KmsKeyRef.STATUS_ACTIVE));
        activeKeyId = newId;
        persist();
        log.info("KMS 密钥已轮换：{} → {}，原因={}", keys.values().stream()
                .filter(entry -> KmsKeyRef.STATUS_RETIRED.equals(entry.status()))
                .reduce((first, second) -> second).map(KeyEntry::keyId).orElse("-"),
                newId, reason);
        return refOf(keys.get(newId));
    }

    @Override
    public String hmacHex(byte[] data, String algorithm) {
        byte[] material;
        synchronized (this) {
            material = keys.get(activeKeyId).material();
        }
        byte[] macKey = sha256(concat("fl-kms-hmac:".getBytes(StandardCharsets.UTF_8), material));
        if (SmCrypto.ALGORITHM_HMAC_SM3.equalsIgnoreCase(algorithm)
                || SmCrypto.ALGORITHM_SM3.equalsIgnoreCase(algorithm)) {
            return SmCrypto.hmacSm3Hex(macKey, data);
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(macKey, HMAC_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(data));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC 计算失败", ex);
        }
    }

    private void loadOrCreateFile() {
        if (!Files.exists(keyFile)) {
            if (bootstrapSeed == null || bootstrapSeed.isBlank()) {
                throw new IllegalArgumentException("KMS 密钥库不存在且未提供兜底种子：" + keyFile);
            }
            keys.put("k1", new KeyEntry("k1", randomBytes(KEY_BYTES), Instant.now(),
                    KmsKeyRef.STATUS_ACTIVE));
            activeKeyId = "k1";
            persist();
            log.warn("KMS 密钥库不存在，已生成新密钥库：{}（请纳入备份与访问控制）", keyFile);
            return;
        }
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(keyFile)) {
            properties.load(in);
        } catch (IOException ex) {
            throw new IllegalStateException("读取 KMS 密钥库失败：" + keyFile, ex);
        }
        activeKeyId = properties.getProperty("active");
        for (String name : properties.stringPropertyNames()) {
            if (!name.startsWith("key.") || !name.endsWith(".material")) {
                continue;
            }
            String keyId = name.substring("key.".length(), name.length() - ".material".length());
            byte[] material = Base64.getDecoder().decode(properties.getProperty(name));
            String status = properties.getProperty("key." + keyId + ".status",
                    KmsKeyRef.STATUS_RETIRED);
            Instant createdAt;
            try {
                createdAt = Instant.parse(properties.getProperty("key." + keyId + ".createdAt",
                        Instant.now().toString()));
            } catch (RuntimeException ex) {
                createdAt = Instant.now();
            }
            keys.put(keyId, new KeyEntry(keyId, material, createdAt, status));
        }
        if (activeKeyId == null || !keys.containsKey(activeKeyId)) {
            throw new IllegalStateException("KMS 密钥库缺少有效的 active 密钥：" + keyFile);
        }
    }

    private void persist() {
        if (keyFile == null) {
            return;
        }
        Properties properties = new Properties();
        properties.setProperty("format", "1");
        properties.setProperty("active", activeKeyId);
        keys.values().forEach(entry -> {
            properties.setProperty("key." + entry.keyId() + ".material",
                    Base64.getEncoder().encodeToString(entry.material()));
            properties.setProperty("key." + entry.keyId() + ".status", entry.status());
            properties.setProperty("key." + entry.keyId() + ".createdAt",
                    entry.createdAt().toString());
        });
        try {
            Path parent = keyFile.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temp = Files.createTempFile(parent, ".kms-", ".tmp");
            try (OutputStream out = Files.newOutputStream(temp)) {
                properties.store(out, "Fenglin Cloud Hub local KMS keystore - CONFIDENTIAL");
            }
            Set<PosixFilePermission> permissions = EnumSet.of(
                    PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
            try {
                Files.setPosixFilePermissions(temp, permissions);
            } catch (UnsupportedOperationException ex) {
                // 非 POSIX 文件系统（如 Windows 开发机）跳过权限设置


                    log.debug("非 POSIX 文件系统（如 Windows 开发机）跳过权限设置", ex);

                }
            Files.move(temp, keyFile, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            throw new IllegalStateException("写入 KMS 密钥库失败：" + keyFile, ex);
        }
    }

    private KmsKeyRef refOf(KeyEntry entry) {
        return new KmsKeyRef(entry.keyId(), "AES-256-GCM", entry.status(), entry.createdAt());
    }

    private static byte[] decodeInlineKey(String inlineKey) {
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(inlineKey.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("FL_KMS_KEY 必须为 Base64 编码的 32 字节密钥", ex);
        }
        if (decoded.length != KEY_BYTES) {
            throw new IllegalArgumentException("FL_KMS_KEY 长度必须为 32 字节（当前 "
                    + decoded.length + "）");
        }
        return decoded;
    }

    private byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 缺少 SHA-256", ex);
        }
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] result = new byte[first.length + second.length];
        System.arraycopy(first, 0, result, 0, first.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    private static final class KeyEntry {
        private final String keyId;
        private final byte[] material;
        private final Instant createdAt;
        private String status;

        private KeyEntry(String keyId, byte[] material, Instant createdAt, String status) {
            this.keyId = keyId;
            this.material = material;
            this.createdAt = createdAt;
            this.status = status;
        }

        private String keyId() {
            return keyId;
        }

        private byte[] material() {
            return material;
        }

        private Instant createdAt() {
            return createdAt;
        }

        private String status() {
            return status;
        }

        private void markRetired() {
            this.status = KmsKeyRef.STATUS_RETIRED;
        }
    }
}
