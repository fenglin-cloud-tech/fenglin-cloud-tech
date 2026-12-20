package com.fenglin.cloud.tenant.isolation;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 隔离编排配置（前缀 {@code fl.tenancy.isolation}）。
 */
@ConfigurationProperties("fl.tenancy.isolation")
public class IsolationProperties {

    /** 单 L1 共享实例最多租户数（设计 04 §3.5 / 风险表）。 */
    private int l1MaxTenantsPerCluster = 100;
    private String l1ClusterCode = "pg-cluster-a";
    private String l1DatabaseName = "fl_tenant";
    private int l1DefaultPoolSize = 10;
    private int l0DefaultPoolSize = 8;
    private int l2DefaultPoolSize = 20;
    private String dataRegion = "cn-east-1";

    /** 观察期：切流后 72 小时内可回滚。 */
    private int rollbackObservationHours = 72;
    /** 切流确认令牌有效期（分钟）。 */
    private int confirmTokenMinutes = 10;
    /** ASYNC 生产；SYNC 仅测试/单机排障。 */
    private String migrationMode = "ASYNC";
    private int workerCore = 2;
    private int workerMax = 4;
    private int workerQueue = 100;
    private int maxDowntimeSeconds = 60;
    /** 备份保留天数（L1/L2 按合同可覆盖）。 */
    private int backupRetentionDays = 30;
    /**
     * L2 DSN 引用映射（私有化可用 env:/file: 形式）；生产建议由 KMS/Vault 实现替换。
     */
    private Map<String, String> l2Secrets = new LinkedHashMap<>();

    public int getL1MaxTenantsPerCluster() {
        return l1MaxTenantsPerCluster;
    }

    public void setL1MaxTenantsPerCluster(int l1MaxTenantsPerCluster) {
        this.l1MaxTenantsPerCluster = l1MaxTenantsPerCluster;
    }

    public String getL1ClusterCode() {
        return l1ClusterCode;
    }

    public void setL1ClusterCode(String l1ClusterCode) {
        this.l1ClusterCode = l1ClusterCode;
    }

    public String getL1DatabaseName() {
        return l1DatabaseName;
    }

    public void setL1DatabaseName(String l1DatabaseName) {
        this.l1DatabaseName = l1DatabaseName;
    }

    public int getL1DefaultPoolSize() {
        return l1DefaultPoolSize;
    }

    public void setL1DefaultPoolSize(int l1DefaultPoolSize) {
        this.l1DefaultPoolSize = l1DefaultPoolSize;
    }

    public int getL0DefaultPoolSize() {
        return l0DefaultPoolSize;
    }

    public void setL0DefaultPoolSize(int l0DefaultPoolSize) {
        this.l0DefaultPoolSize = l0DefaultPoolSize;
    }

    public int getL2DefaultPoolSize() {
        return l2DefaultPoolSize;
    }

    public void setL2DefaultPoolSize(int l2DefaultPoolSize) {
        this.l2DefaultPoolSize = l2DefaultPoolSize;
    }

    public String getDataRegion() {
        return dataRegion;
    }

    public void setDataRegion(String dataRegion) {
        this.dataRegion = dataRegion;
    }

    public int getRollbackObservationHours() {
        return rollbackObservationHours;
    }

    public void setRollbackObservationHours(int rollbackObservationHours) {
        this.rollbackObservationHours = rollbackObservationHours;
    }

    public int getConfirmTokenMinutes() {
        return confirmTokenMinutes;
    }

    public void setConfirmTokenMinutes(int confirmTokenMinutes) {
        this.confirmTokenMinutes = confirmTokenMinutes;
    }

    public String getMigrationMode() {
        return migrationMode;
    }

    public void setMigrationMode(String migrationMode) {
        this.migrationMode = migrationMode;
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

    public int getMaxDowntimeSeconds() {
        return maxDowntimeSeconds;
    }

    public void setMaxDowntimeSeconds(int maxDowntimeSeconds) {
        this.maxDowntimeSeconds = maxDowntimeSeconds;
    }

    public int getBackupRetentionDays() {
        return backupRetentionDays;
    }

    public void setBackupRetentionDays(int backupRetentionDays) {
        this.backupRetentionDays = backupRetentionDays;
    }

    public Map<String, String> getL2Secrets() {
        return l2Secrets;
    }

    public void setL2Secrets(Map<String, String> l2Secrets) {
        this.l2Secrets = l2Secrets;
    }
}
