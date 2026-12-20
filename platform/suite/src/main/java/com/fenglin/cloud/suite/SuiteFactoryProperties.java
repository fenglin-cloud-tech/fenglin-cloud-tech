package com.fenglin.cloud.suite;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 套件工厂配置（fl.suite.*）。
 */
@ConfigurationProperties(prefix = "fl.suite")
public class SuiteFactoryProperties {

    private String storageDir = System.getProperty("java.io.tmpdir") + "/fl-suite";
    private String publicBaseUrl = "http://localhost:8086";
    private String platformVersion = "5.0.0";
    private String sandboxTenantId = "__sandbox__";
    private long uploadTtlSeconds = 86400;
    private long exportTtlSeconds = 86400;
    private long maxArchiveBytes = 209_715_200L;
    private long maxUncompressedBytes = 1_073_741_824L;
    private long maxConfigFileBytes = 52_428_800L;
    private String tenantBaseUrl = "";
    private final ImportSettings importSettings = new ImportSettings();
    private List<TrustedKey> trustedKeys = new ArrayList<>();
    private final ExportSigning exportSigning = new ExportSigning();

    public String getStorageDir() {
        return storageDir;
    }

    public void setStorageDir(String storageDir) {
        this.storageDir = storageDir;
    }

    public String getPublicBaseUrl() {
        return publicBaseUrl;
    }

    public void setPublicBaseUrl(String publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public String getPlatformVersion() {
        return platformVersion;
    }

    public void setPlatformVersion(String platformVersion) {
        this.platformVersion = platformVersion;
    }

    public String getSandboxTenantId() {
        return sandboxTenantId;
    }

    public void setSandboxTenantId(String sandboxTenantId) {
        this.sandboxTenantId = sandboxTenantId;
    }

    public long getUploadTtlSeconds() {
        return uploadTtlSeconds;
    }

    public void setUploadTtlSeconds(long uploadTtlSeconds) {
        this.uploadTtlSeconds = uploadTtlSeconds;
    }

    public long getExportTtlSeconds() {
        return exportTtlSeconds;
    }

    public void setExportTtlSeconds(long exportTtlSeconds) {
        this.exportTtlSeconds = exportTtlSeconds;
    }

    public long getMaxArchiveBytes() {
        return maxArchiveBytes;
    }

    public void setMaxArchiveBytes(long maxArchiveBytes) {
        this.maxArchiveBytes = maxArchiveBytes;
    }

    public long getMaxUncompressedBytes() {
        return maxUncompressedBytes;
    }

    public void setMaxUncompressedBytes(long maxUncompressedBytes) {
        this.maxUncompressedBytes = maxUncompressedBytes;
    }

    public long getMaxConfigFileBytes() {
        return maxConfigFileBytes;
    }

    public void setMaxConfigFileBytes(long maxConfigFileBytes) {
        this.maxConfigFileBytes = maxConfigFileBytes;
    }

    public String getTenantBaseUrl() {
        return tenantBaseUrl;
    }

    public void setTenantBaseUrl(String tenantBaseUrl) {
        this.tenantBaseUrl = tenantBaseUrl;
    }

    public ImportSettings getImport() {
        return importSettings;
    }

    public List<TrustedKey> getTrustedKeys() {
        return trustedKeys;
    }

    public void setTrustedKeys(List<TrustedKey> trustedKeys) {
        this.trustedKeys = trustedKeys;
    }

    public ExportSigning getExportSigning() {
        return exportSigning;
    }

    public static class ImportSettings {
        private String mode = "ASYNC";
        private int workerCore = 2;
        private int workerMax = 4;
        private int workerQueue = 50;

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public int getWorkerCore() {
            return workerCore;
        }

        public void setWorkerCore(int workerCore) {
            this.workerCore = workerCore;
        }

        public int getWorkerMax() {
            return workerMax;
        }

        public void setWorkerMax(int workerMax) {
            this.workerMax = workerMax;
        }

        public int getWorkerQueue() {
            return workerQueue;
        }

        public void setWorkerQueue(int workerQueue) {
            this.workerQueue = workerQueue;
        }
    }

    public static class TrustedKey {
        private String keyId;
        private String algorithm = "SM2-SM3";
        private String publicKey;
        private String publisherId;

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }

        public String getAlgorithm() {
            return algorithm;
        }

        public void setAlgorithm(String algorithm) {
            this.algorithm = algorithm;
        }

        public String getPublicKey() {
            return publicKey;
        }

        public void setPublicKey(String publicKey) {
            this.publicKey = publicKey;
        }

        public String getPublisherId() {
            return publisherId;
        }

        public void setPublisherId(String publisherId) {
            this.publisherId = publisherId;
        }
    }

    public static class ExportSigning {
        private String keyId = "";
        private String algorithm = "Ed25519";
        private String privateKey = "";

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }

        public String getAlgorithm() {
            return algorithm;
        }

        public void setAlgorithm(String algorithm) {
            this.algorithm = algorithm;
        }

        public String getPrivateKey() {
            return privateKey;
        }

        public void setPrivateKey(String privateKey) {
            this.privateKey = privateKey;
        }
    }
}
