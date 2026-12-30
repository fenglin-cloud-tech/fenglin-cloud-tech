package com.fenglin.cloud.suite.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 套件工厂配置（fl.suite.*）。
 */
@ConfigurationProperties(prefix = "fl.suite")
public class SuiteFactoryProperties {

    private String storageDir = System.getProperty("java.io.tmpdir") + "/fl-suite";
    private String publicBaseUrl = "http://localhost:8103";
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

    /**
     * 处理相关数据，入参依次为storageDir 入参。
     *
     * @param storageDir storageDir 入参
     */
    public void setStorageDir(String storageDir) {
        this.storageDir = storageDir;
    }

    public String getPublicBaseUrl() {
        return publicBaseUrl;
    }

    /**
     * 处理相关数据，入参依次为publicBaseUrl 入参。
     *
     * @param publicBaseUrl publicBaseUrl 入参
     */
    public void setPublicBaseUrl(String publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public String getPlatformVersion() {
        return platformVersion;
    }

    /**
     * 处理平台，入参依次为平台。
     *
     * @param platformVersion 平台
     */
    public void setPlatformVersion(String platformVersion) {
        this.platformVersion = platformVersion;
    }

    public String getSandboxTenantId() {
        return sandboxTenantId;
    }

    /**
     * 处理租户，入参依次为租户。
     *
     * @param sandboxTenantId 租户
     */
    public void setSandboxTenantId(String sandboxTenantId) {
        this.sandboxTenantId = sandboxTenantId;
    }

    public long getUploadTtlSeconds() {
        return uploadTtlSeconds;
    }

    /**
     * 处理相关数据，入参依次为uploadTtlSeconds 入参。
     *
     * @param uploadTtlSeconds uploadTtlSeconds 入参
     */
    public void setUploadTtlSeconds(long uploadTtlSeconds) {
        this.uploadTtlSeconds = uploadTtlSeconds;
    }

    public long getExportTtlSeconds() {
        return exportTtlSeconds;
    }

    /**
     * 处理相关数据，入参依次为exportTtlSeconds 入参。
     *
     * @param exportTtlSeconds exportTtlSeconds 入参
     */
    public void setExportTtlSeconds(long exportTtlSeconds) {
        this.exportTtlSeconds = exportTtlSeconds;
    }

    public long getMaxArchiveBytes() {
        return maxArchiveBytes;
    }

    /**
     * 处理档案，入参依次为档案。
     *
     * @param maxArchiveBytes 档案
     */
    public void setMaxArchiveBytes(long maxArchiveBytes) {
        this.maxArchiveBytes = maxArchiveBytes;
    }

    public long getMaxUncompressedBytes() {
        return maxUncompressedBytes;
    }

    /**
     * 处理相关数据，入参依次为maxUncompressedBytes 入参。
     *
     * @param maxUncompressedBytes maxUncompressedBytes 入参
     */
    public void setMaxUncompressedBytes(long maxUncompressedBytes) {
        this.maxUncompressedBytes = maxUncompressedBytes;
    }

    public long getMaxConfigFileBytes() {
        return maxConfigFileBytes;
    }

    /**
     * 处理配置文件，入参依次为配置文件。
     *
     * @param maxConfigFileBytes 配置文件
     */
    public void setMaxConfigFileBytes(long maxConfigFileBytes) {
        this.maxConfigFileBytes = maxConfigFileBytes;
    }

    public String getTenantBaseUrl() {
        return tenantBaseUrl;
    }

    /**
     * 处理租户，入参依次为租户。
     *
     * @param tenantBaseUrl 租户
     */
    public void setTenantBaseUrl(String tenantBaseUrl) {
        this.tenantBaseUrl = tenantBaseUrl;
    }

    public ImportSettings getImport() {
        return importSettings;
    }

    public List<TrustedKey> getTrustedKeys() {
        return trustedKeys;
    }

    /**
     * 处理相关数据，入参依次为trustedKeys 入参。
     *
     * @param trustedKeys trustedKeys 入参
     */
    public void setTrustedKeys(List<TrustedKey> trustedKeys) {
        this.trustedKeys = trustedKeys;
    }

    public ExportSigning getExportSigning() {
        return exportSigning;
    }

    /**
     * 套件域导入组件。
     */
    public static class ImportSettings {
        private String mode = "ASYNC";
        private int workerCore = 2;
        private int workerMax = 4;
        private int workerQueue = 50;

        public String getMode() {
            return mode;
        }

        /**
         * 处理相关数据，入参依次为mode 入参。
         *
         * @param mode mode 入参
         */
        public void setMode(String mode) {
            this.mode = mode;
        }

        public int getWorkerCore() {
            return workerCore;
        }

        /**
         * 处理相关数据，入参依次为workerCore 入参。
         *
         * @param workerCore workerCore 入参
         */
        public void setWorkerCore(int workerCore) {
            this.workerCore = workerCore;
        }

        public int getWorkerMax() {
            return workerMax;
        }

        /**
         * 处理相关数据，入参依次为workerMax 入参。
         *
         * @param workerMax workerMax 入参
         */
        public void setWorkerMax(int workerMax) {
            this.workerMax = workerMax;
        }

        public int getWorkerQueue() {
            return workerQueue;
        }

        /**
         * 处理相关数据，入参依次为workerQueue 入参。
         *
         * @param workerQueue workerQueue 入参
         */
        public void setWorkerQueue(int workerQueue) {
            this.workerQueue = workerQueue;
        }
    }

    /**
     * 套件域密钥组件。
     */
    public static class TrustedKey {
        private String keyId;
        private String algorithm = "SM2-SM3";
        private String publicKey;
        private String publisherId;

        public String getKeyId() {
            return keyId;
        }

        /**
         * 处理密钥，入参依次为密钥。
         *
         * @param keyId 密钥
         */
        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }

        public String getAlgorithm() {
            return algorithm;
        }

        /**
         * 处理相关数据，入参依次为algorithm 入参。
         *
         * @param algorithm algorithm 入参
         */
        public void setAlgorithm(String algorithm) {
            this.algorithm = algorithm;
        }

        public String getPublicKey() {
            return publicKey;
        }

        /**
         * 处理密钥，入参依次为密钥。
         *
         * @param publicKey 密钥
         */
        public void setPublicKey(String publicKey) {
            this.publicKey = publicKey;
        }

        public String getPublisherId() {
            return publisherId;
        }

        /**
         * 处理相关数据，入参依次为publisherId 入参。
         *
         * @param publisherId publisherId 入参
         */
        public void setPublisherId(String publisherId) {
            this.publisherId = publisherId;
        }
    }

    /**
     * 套件域ExportSigning组件。
     */
    public static class ExportSigning {
        private String keyId = "";
        private String algorithm = "Ed25519";
        private String privateKey = "";

        public String getKeyId() {
            return keyId;
        }

        /**
         * 处理密钥，入参依次为密钥。
         *
         * @param keyId 密钥
         */
        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }

        public String getAlgorithm() {
            return algorithm;
        }

        /**
         * 处理相关数据，入参依次为algorithm 入参。
         *
         * @param algorithm algorithm 入参
         */
        public void setAlgorithm(String algorithm) {
            this.algorithm = algorithm;
        }

        public String getPrivateKey() {
            return privateKey;
        }

        /**
         * 处理密钥，入参依次为密钥。
         *
         * @param privateKey 密钥
         */
        public void setPrivateKey(String privateKey) {
            this.privateKey = privateKey;
        }
    }
}
