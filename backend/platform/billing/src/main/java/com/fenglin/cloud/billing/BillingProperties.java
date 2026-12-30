package com.fenglin.cloud.billing;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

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

        public void setSandbox(boolean sandbox) {
            this.sandbox = sandbox;
        }

        public int getCallbackWindowSeconds() {
            return callbackWindowSeconds;
        }

        public void setCallbackWindowSeconds(int callbackWindowSeconds) {
            this.callbackWindowSeconds = callbackWindowSeconds;
        }

        public String getOfflineInstruction() {
            return offlineInstruction;
        }

        public void setOfflineInstruction(String offlineInstruction) {
            this.offlineInstruction = offlineInstruction;
        }

        public Map<String, Channel> getChannels() {
            return channels;
        }

        public void setChannels(Map<String, Channel> channels) {
            this.channels = channels;
        }
    }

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

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getAppId() {
            return appId;
        }

        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getMerchantId() {
            return merchantId;
        }

        public void setMerchantId(String merchantId) {
            this.merchantId = merchantId;
        }

        public String getSignKey() {
            return signKey;
        }

        public void setSignKey(String signKey) {
            this.signKey = signKey;
        }

        public String getPublicKey() {
            return publicKey;
        }

        public void setPublicKey(String publicKey) {
            this.publicKey = publicKey;
        }

        public String getGatewayUrl() {
            return gatewayUrl;
        }

        public void setGatewayUrl(String gatewayUrl) {
            this.gatewayUrl = gatewayUrl;
        }

        public String getNotifyUrl() {
            return notifyUrl;
        }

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

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getAppId() {
            return appId;
        }

        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public String getSellerTaxNo() {
            return sellerTaxNo;
        }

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

    public void setMode(String mode) {
        this.mode = mode;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public void setTaxRate(BigDecimal taxRate) {
        this.taxRate = taxRate;
    }

    public int getTrialDays() {
        return trialDays;
    }

    public void setTrialDays(int trialDays) {
        this.trialDays = trialDays;
    }

    public int getGraceDays() {
        return graceDays;
    }

    public void setGraceDays(int graceDays) {
        this.graceDays = graceDays;
    }

    public int getSuspendDays() {
        return suspendDays;
    }

    public void setSuspendDays(int suspendDays) {
        this.suspendDays = suspendDays;
    }

    public boolean isSeatEnforcement() {
        return seatEnforcement;
    }

    public void setSeatEnforcement(boolean seatEnforcement) {
        this.seatEnforcement = seatEnforcement;
    }

    public boolean isUsageEnforcement() {
        return usageEnforcement;
    }

    public void setUsageEnforcement(boolean usageEnforcement) {
        this.usageEnforcement = usageEnforcement;
    }

    public boolean isAutoInvoice() {
        return autoInvoice;
    }

    public void setAutoInvoice(boolean autoInvoice) {
        this.autoInvoice = autoInvoice;
    }

    public boolean isBillFirstPeriodOnActivate() {
        return billFirstPeriodOnActivate;
    }

    public void setBillFirstPeriodOnActivate(boolean billFirstPeriodOnActivate) {
        this.billFirstPeriodOnActivate = billFirstPeriodOnActivate;
    }

    public boolean isSchedulerEnabled() {
        return schedulerEnabled;
    }

    public void setSchedulerEnabled(boolean schedulerEnabled) {
        this.schedulerEnabled = schedulerEnabled;
    }

    public String getBillRunCron() {
        return billRunCron;
    }

    public void setBillRunCron(String billRunCron) {
        this.billRunCron = billRunCron;
    }

    public String getRenewalScanCron() {
        return renewalScanCron;
    }

    public void setRenewalScanCron(String renewalScanCron) {
        this.renewalScanCron = renewalScanCron;
    }

    public String getDelinquencyScanCron() {
        return delinquencyScanCron;
    }

    public void setDelinquencyScanCron(String delinquencyScanCron) {
        this.delinquencyScanCron = delinquencyScanCron;
    }

    public String getUsageSnapshotCron() {
        return usageSnapshotCron;
    }

    public void setUsageSnapshotCron(String usageSnapshotCron) {
        this.usageSnapshotCron = usageSnapshotCron;
    }

    public String getIamUri() {
        return iamUri;
    }

    public void setIamUri(String iamUri) {
        this.iamUri = iamUri;
    }

    public boolean isProrationEnabled() {
        return prorationEnabled;
    }

    public void setProrationEnabled(boolean prorationEnabled) {
        this.prorationEnabled = prorationEnabled;
    }

    public boolean isQuotaEnforcement() {
        return quotaEnforcement;
    }

    public void setQuotaEnforcement(boolean quotaEnforcement) {
        this.quotaEnforcement = quotaEnforcement;
    }

    public Payment getPayment() {
        return payment;
    }

    public void setPayment(Payment payment) {
        this.payment = payment;
    }

    public Tax getTax() {
        return tax;
    }

    public void setTax(Tax tax) {
        this.tax = tax;
    }
}
