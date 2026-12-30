package com.fenglin.cloud.tenant.isolation;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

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

    /**
     * 处理相关数据，入参依次为l1MaxTenantsPerCluster 入参。
     *
     * @param l1MaxTenantsPerCluster l1MaxTenantsPerCluster 入参
     */
    public void setL1MaxTenantsPerCluster(int l1MaxTenantsPerCluster) {
        this.l1MaxTenantsPerCluster = l1MaxTenantsPerCluster;
    }

    public String getL1ClusterCode() {
        return l1ClusterCode;
    }

    /**
     * 处理编码，入参依次为编码。
     *
     * @param l1ClusterCode 编码
     */
    public void setL1ClusterCode(String l1ClusterCode) {
        this.l1ClusterCode = l1ClusterCode;
    }

    public String getL1DatabaseName() {
        return l1DatabaseName;
    }

    /**
     * 处理相关数据，入参依次为l1DatabaseName 入参。
     *
     * @param l1DatabaseName l1DatabaseName 入参
     */
    public void setL1DatabaseName(String l1DatabaseName) {
        this.l1DatabaseName = l1DatabaseName;
    }

    public int getL1DefaultPoolSize() {
        return l1DefaultPoolSize;
    }

    /**
     * 处理相关数据，入参依次为l1DefaultPoolSize 入参。
     *
     * @param l1DefaultPoolSize l1DefaultPoolSize 入参
     */
    public void setL1DefaultPoolSize(int l1DefaultPoolSize) {
        this.l1DefaultPoolSize = l1DefaultPoolSize;
    }

    public int getL0DefaultPoolSize() {
        return l0DefaultPoolSize;
    }

    /**
     * 处理相关数据，入参依次为l0DefaultPoolSize 入参。
     *
     * @param l0DefaultPoolSize l0DefaultPoolSize 入参
     */
    public void setL0DefaultPoolSize(int l0DefaultPoolSize) {
        this.l0DefaultPoolSize = l0DefaultPoolSize;
    }

    public int getL2DefaultPoolSize() {
        return l2DefaultPoolSize;
    }

    /**
     * 处理相关数据，入参依次为l2DefaultPoolSize 入参。
     *
     * @param l2DefaultPoolSize l2DefaultPoolSize 入参
     */
    public void setL2DefaultPoolSize(int l2DefaultPoolSize) {
        this.l2DefaultPoolSize = l2DefaultPoolSize;
    }

    public String getDataRegion() {
        return dataRegion;
    }

    /**
     * 处理数据，入参依次为数据。
     *
     * @param dataRegion 数据
     */
    public void setDataRegion(String dataRegion) {
        this.dataRegion = dataRegion;
    }

    public int getRollbackObservationHours() {
        return rollbackObservationHours;
    }

    /**
     * 处理相关数据，入参依次为rollbackObservationHours 入参。
     *
     * @param rollbackObservationHours rollbackObservationHours 入参
     */
    public void setRollbackObservationHours(int rollbackObservationHours) {
        this.rollbackObservationHours = rollbackObservationHours;
    }

    public int getConfirmTokenMinutes() {
        return confirmTokenMinutes;
    }

    /**
     * 处理令牌，入参依次为令牌。
     *
     * @param confirmTokenMinutes 令牌
     */
    public void setConfirmTokenMinutes(int confirmTokenMinutes) {
        this.confirmTokenMinutes = confirmTokenMinutes;
    }

    public String getMigrationMode() {
        return migrationMode;
    }

    /**
     * 处理相关数据，入参依次为migrationMode 入参。
     *
     * @param migrationMode migrationMode 入参
     */
    public void setMigrationMode(String migrationMode) {
        this.migrationMode = migrationMode;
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

    public int getMaxDowntimeSeconds() {
        return maxDowntimeSeconds;
    }

    /**
     * 处理相关数据，入参依次为maxDowntimeSeconds 入参。
     *
     * @param maxDowntimeSeconds maxDowntimeSeconds 入参
     */
    public void setMaxDowntimeSeconds(int maxDowntimeSeconds) {
        this.maxDowntimeSeconds = maxDowntimeSeconds;
    }

    public int getBackupRetentionDays() {
        return backupRetentionDays;
    }

    /**
     * 处理相关数据，入参依次为backupRetentionDays 入参。
     *
     * @param backupRetentionDays backupRetentionDays 入参
     */
    public void setBackupRetentionDays(int backupRetentionDays) {
        this.backupRetentionDays = backupRetentionDays;
    }

    public Map<String, String> getL2Secrets() {
        return l2Secrets;
    }

    /**
     * 处理相关数据，入参依次为l2Secrets 入参。
     *
     * @param l2Secrets l2Secrets 入参
     */
    public void setL2Secrets(Map<String, String> l2Secrets) {
        this.l2Secrets = l2Secrets;
    }
}
