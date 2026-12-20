package com.fenglin.cloud.billing;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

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
}
