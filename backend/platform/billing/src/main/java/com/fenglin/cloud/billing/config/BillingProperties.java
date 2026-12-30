package com.fenglin.cloud.billing.config;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 计费控制面配置（对应设计文档 02 §9）。
 */
@ConfigurationProperties(prefix = "fl.billing")
public class BillingProperties {

    private String mode = "SAAS";
    private String currency = "CNY";
    private BigDecimal taxRate = new BigDecimal("0.06");
    private int trialDays = 14;
    private int graceDays = 7;
    private int suspendDays = 30;
    private boolean seatEnforcement = true;
    private boolean usageEnforcement = false;
    private boolean autoInvoice = false;
    private boolean billFirstPeriodOnActivate = true;
    private boolean schedulerEnabled = true;
    private String billRunCron = "0 0 3 * * ?";
    private String renewalScanCron = "0 0 1 * * ?";
    private String delinquencyScanCron = "0 0 2 * * ?";
    private String usageSnapshotCron = "0 30 2 * * ?";
    private String iamUri = "http://localhost:8081";
    /** 变更即时生效时按天折算生成调整账单；关闭后仅保留人工调整入口。 */
    private boolean prorationEnabled = true;
    /** 允许按套餐配额拒绝请求（存储/导出/事件推送）；关闭后只统计不拦截。 */
    private boolean quotaEnforcement = true;
    private Payment payment = new Payment();
    private Tax tax = new Tax();

    /** 在线支付渠道配置：channels 键为 alipay / wechat / unionpay。 */
    public static class Payment {
        private boolean sandbox = true;
        private int callbackWindowSeconds = 300;
        private String offlineInstruction = "支付渠道未配置，请线下转账后由财务登记收款";
        private Map<String, Channel> channels = new LinkedHashMap<>();

        public boolean isSandbox() {
            return sandbox;
        }

        /**
         * 处理相关数据，入参依次为sandbox 入参。
         *
         * @param sandbox sandbox 入参
         */
        public void setSandbox(boolean sandbox) {
            this.sandbox = sandbox;
        }

        public int getCallbackWindowSeconds() {
            return callbackWindowSeconds;
        }

        /**
         * 处理相关数据，入参依次为callbackWindowSeconds 入参。
         *
         * @param callbackWindowSeconds callbackWindowSeconds 入参
         */
        public void setCallbackWindowSeconds(int callbackWindowSeconds) {
            this.callbackWindowSeconds = callbackWindowSeconds;
        }

        public String getOfflineInstruction() {
            return offlineInstruction;
        }

        /**
         * 处理相关数据，入参依次为offlineInstruction 入参。
         *
         * @param offlineInstruction offlineInstruction 入参
         */
        public void setOfflineInstruction(String offlineInstruction) {
            this.offlineInstruction = offlineInstruction;
        }

        public Map<String, Channel> getChannels() {
            return channels;
        }

        /**
         * 处理相关数据，入参依次为channels 入参。
         *
         * @param channels channels 入参
         */
        public void setChannels(Map<String, Channel> channels) {
            this.channels = channels;
        }
    }

    /**
     * 计费域渠道组件。
     */
    public static class Channel {
        private boolean enabled;
        private String appId;
        private String merchantId;
        private String signKey;
        private String publicKey;
        private String gatewayUrl;
        private String notifyUrl;

        public boolean isEnabled() {
            return enabled;
        }

        /**
         * 处理相关数据，入参依次为enabled 入参。
         *
         * @param enabled enabled 入参
         */
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getAppId() {
            return appId;
        }

        /**
         * 处理应用，入参依次为应用。
         *
         * @param appId 应用
         */
        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getMerchantId() {
            return merchantId;
        }

        /**
         * 处理相关数据，入参依次为merchantId 入参。
         *
         * @param merchantId merchantId 入参
         */
        public void setMerchantId(String merchantId) {
            this.merchantId = merchantId;
        }

        public String getSignKey() {
            return signKey;
        }

        /**
         * 处理密钥，入参依次为密钥。
         *
         * @param signKey 密钥
         */
        public void setSignKey(String signKey) {
            this.signKey = signKey;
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

        public String getGatewayUrl() {
            return gatewayUrl;
        }

        /**
         * 处理网关，入参依次为网关。
         *
         * @param gatewayUrl 网关
         */
        public void setGatewayUrl(String gatewayUrl) {
            this.gatewayUrl = gatewayUrl;
        }

        public String getNotifyUrl() {
            return notifyUrl;
        }

        /**
         * 处理相关数据，入参依次为notifyUrl 入参。
         *
         * @param notifyUrl notifyUrl 入参
         */
        public void setNotifyUrl(String notifyUrl) {
            this.notifyUrl = notifyUrl;
        }
    }

    /** 金税税控接口：provider=SANDBOX 本地仿真；HTTP 走可替换税控网关。 */
    public static class Tax {
        private String provider = "SANDBOX";
        private String baseUrl = "";
        private String appId = "";
        private String secret = "";
        private String sellerTaxNo = "";

        public String getProvider() {
            return provider;
        }

        /**
         * 处理提供者，入参依次为提供者。
         *
         * @param provider 提供者
         */
        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        /**
         * 处理相关数据，入参依次为baseUrl 入参。
         *
         * @param baseUrl baseUrl 入参
         */
        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getAppId() {
            return appId;
        }

        /**
         * 处理应用，入参依次为应用。
         *
         * @param appId 应用
         */
        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getSecret() {
            return secret;
        }

        /**
         * 处理密钥，入参依次为密钥。
         *
         * @param secret 密钥
         */
        public void setSecret(String secret) {
            this.secret = secret;
        }

        public String getSellerTaxNo() {
            return sellerTaxNo;
        }

        /**
         * 处理个税，入参依次为个税。
         *
         * @param sellerTaxNo 个税
         */
        public void setSellerTaxNo(String sellerTaxNo) {
            this.sellerTaxNo = sellerTaxNo;
        }
    }

    public boolean isPrivateMode() {
        return "PRIVATE".equalsIgnoreCase(mode);
    }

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

    public String getCurrency() {
        return currency;
    }

    /**
     * 处理相关数据，入参依次为currency 入参。
     *
     * @param currency currency 入参
     */
    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    /**
     * 处理个税速率，入参依次为个税速率。
     *
     * @param taxRate 个税速率
     */
    public void setTaxRate(BigDecimal taxRate) {
        this.taxRate = taxRate;
    }

    public int getTrialDays() {
        return trialDays;
    }

    /**
     * 处理相关数据，入参依次为trialDays 入参。
     *
     * @param trialDays trialDays 入参
     */
    public void setTrialDays(int trialDays) {
        this.trialDays = trialDays;
    }

    public int getGraceDays() {
        return graceDays;
    }

    /**
     * 处理相关数据，入参依次为graceDays 入参。
     *
     * @param graceDays graceDays 入参
     */
    public void setGraceDays(int graceDays) {
        this.graceDays = graceDays;
    }

    public int getSuspendDays() {
        return suspendDays;
    }

    /**
     * 处理相关数据，入参依次为suspendDays 入参。
     *
     * @param suspendDays suspendDays 入参
     */
    public void setSuspendDays(int suspendDays) {
        this.suspendDays = suspendDays;
    }

    public boolean isSeatEnforcement() {
        return seatEnforcement;
    }

    /**
     * 处理席位，入参依次为席位。
     *
     * @param seatEnforcement 席位
     */
    public void setSeatEnforcement(boolean seatEnforcement) {
        this.seatEnforcement = seatEnforcement;
    }

    public boolean isUsageEnforcement() {
        return usageEnforcement;
    }

    /**
     * 处理用量，入参依次为用量。
     *
     * @param usageEnforcement 用量
     */
    public void setUsageEnforcement(boolean usageEnforcement) {
        this.usageEnforcement = usageEnforcement;
    }

    public boolean isAutoInvoice() {
        return autoInvoice;
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param autoInvoice 发票
     */
    public void setAutoInvoice(boolean autoInvoice) {
        this.autoInvoice = autoInvoice;
    }

    public boolean isBillFirstPeriodOnActivate() {
        return billFirstPeriodOnActivate;
    }

    /**
     * 处理相关数据，入参依次为billFirstPeriodOnActivate 入参。
     *
     * @param billFirstPeriodOnActivate billFirstPeriodOnActivate 入参
     */
    public void setBillFirstPeriodOnActivate(boolean billFirstPeriodOnActivate) {
        this.billFirstPeriodOnActivate = billFirstPeriodOnActivate;
    }

    public boolean isSchedulerEnabled() {
        return schedulerEnabled;
    }

    /**
     * 处理调度器，入参依次为调度器。
     *
     * @param schedulerEnabled 调度器
     */
    public void setSchedulerEnabled(boolean schedulerEnabled) {
        this.schedulerEnabled = schedulerEnabled;
    }

    public String getBillRunCron() {
        return billRunCron;
    }

    /**
     * 处理相关数据，入参依次为billRunCron 入参。
     *
     * @param billRunCron billRunCron 入参
     */
    public void setBillRunCron(String billRunCron) {
        this.billRunCron = billRunCron;
    }

    public String getRenewalScanCron() {
        return renewalScanCron;
    }

    /**
     * 处理相关数据，入参依次为renewalScanCron 入参。
     *
     * @param renewalScanCron renewalScanCron 入参
     */
    public void setRenewalScanCron(String renewalScanCron) {
        this.renewalScanCron = renewalScanCron;
    }

    public String getDelinquencyScanCron() {
        return delinquencyScanCron;
    }

    /**
     * 处理相关数据，入参依次为delinquencyScanCron 入参。
     *
     * @param delinquencyScanCron delinquencyScanCron 入参
     */
    public void setDelinquencyScanCron(String delinquencyScanCron) {
        this.delinquencyScanCron = delinquencyScanCron;
    }

    public String getUsageSnapshotCron() {
        return usageSnapshotCron;
    }

    /**
     * 处理用量，入参依次为用量。
     *
     * @param usageSnapshotCron 用量
     */
    public void setUsageSnapshotCron(String usageSnapshotCron) {
        this.usageSnapshotCron = usageSnapshotCron;
    }

    public String getIamUri() {
        return iamUri;
    }

    /**
     * 处理身份，入参依次为身份。
     *
     * @param iamUri 身份
     */
    public void setIamUri(String iamUri) {
        this.iamUri = iamUri;
    }

    public boolean isProrationEnabled() {
        return prorationEnabled;
    }

    /**
     * 处理相关数据，入参依次为prorationEnabled 入参。
     *
     * @param prorationEnabled prorationEnabled 入参
     */
    public void setProrationEnabled(boolean prorationEnabled) {
        this.prorationEnabled = prorationEnabled;
    }

    public boolean isQuotaEnforcement() {
        return quotaEnforcement;
    }

    /**
     * 处理相关数据，入参依次为quotaEnforcement 入参。
     *
     * @param quotaEnforcement quotaEnforcement 入参
     */
    public void setQuotaEnforcement(boolean quotaEnforcement) {
        this.quotaEnforcement = quotaEnforcement;
    }

    public Payment getPayment() {
        return payment;
    }

    /**
     * 处理支付，入参依次为支付。
     *
     * @param payment 支付
     */
    public void setPayment(Payment payment) {
        this.payment = payment;
    }

    public Tax getTax() {
        return tax;
    }

    /**
     * 处理个税，入参依次为个税。
     *
     * @param tax 个税
     */
    public void setTax(Tax tax) {
        this.tax = tax;
    }
}
