package com.fenglin.audit.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 审计保留/归档相关全局表访问。
 * <p>四张表均不带租户 RLS，访问控制由 Controller 的 platform 权限 + 平台运维白名单完成；
 * 跨租户分区数据（日志/链）的读取走 {@code AuditArchiveReader} 的独立 DDL 属主连接。</p>
 */
@Mapper
public interface AuditRetentionMapper {

    // ------------------------------------------------------------------ 策略

    @Select("""
            SELECT id, scope, tenant_id, event_class, online_months, archive_years, enabled, remark,
                   created_at, updated_at
              FROM hub_audit_retention_policy
             WHERE deleted = 0
             ORDER BY scope DESC, tenant_id NULLS FIRST, event_class
            """)
    List<Map<String, Object>> findPolicies();

    @Select("""
            SELECT id, scope, tenant_id, event_class, online_months, archive_years, enabled, remark
              FROM hub_audit_retention_policy
             WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> findPolicyById(@Param("id") long id);

    @Select("""
            SELECT id, scope, tenant_id, event_class, online_months, archive_years, enabled, remark
              FROM hub_audit_retention_policy
             WHERE deleted = 0 AND event_class = #{eventClass}
               AND ((scope = 'GLOBAL' AND tenant_id IS NULL)
                    OR (scope = 'TENANT' AND tenant_id = #{tenantId}))
            """)
    List<Map<String, Object>> findPoliciesForClass(@Param("tenantId") long tenantId,
                                                   @Param("eventClass") String eventClass);

    /**
     * 该类别下所有启用策略（全局 + 全部租户）。用于整月退役时的“所有租户都满足”判定。
     */
    @Select("""
            SELECT id, scope, tenant_id, event_class, online_months, archive_years
              FROM hub_audit_retention_policy
             WHERE deleted = 0 AND enabled = 1 AND event_class = #{eventClass}
            """)
    List<Map<String, Object>> findEnabledPoliciesForClass(@Param("eventClass") String eventClass);

    @Insert("""
            INSERT INTO hub_audit_retention_policy
                (id, scope, tenant_id, event_class, online_months, archive_years, enabled, remark,
                 created_by, created_at, updated_at, deleted, version)
            VALUES (#{id}, #{scope}, #{tenantId,jdbcType=BIGINT}, #{eventClass}, #{onlineMonths},
                    #{archiveYears}, #{enabled}, #{remark}, #{operatorId}, now(), now(), 0, 0)
            ON CONFLICT (scope, coalesce(tenant_id, 0), event_class) WHERE deleted = 0
            DO UPDATE SET online_months = EXCLUDED.online_months,
                          archive_years = EXCLUDED.archive_years,
                          enabled = EXCLUDED.enabled,
                          remark = EXCLUDED.remark,
                          updated_at = now(),
                          version = hub_audit_retention_policy.version + 1
            """)
    int upsertPolicy(@Param("id") long id,
                     @Param("scope") String scope,
                     @Param("tenantId") Long tenantId,
                     @Param("eventClass") String eventClass,
                     @Param("onlineMonths") int onlineMonths,
                     @Param("archiveYears") int archiveYears,
                     @Param("enabled") int enabled,
                     @Param("remark") String remark,
                     @Param("operatorId") Long operatorId);

    @Update("""
            UPDATE hub_audit_retention_policy
               SET online_months = #{onlineMonths},
                   archive_years = #{archiveYears},
                   enabled = #{enabled},
                   remark = #{remark},
                   updated_at = now(),
                   version = version + 1
             WHERE id = #{id} AND deleted = 0
            """)
    int updatePolicy(@Param("id") long id,
                     @Param("onlineMonths") int onlineMonths,
                     @Param("archiveYears") int archiveYears,
                     @Param("enabled") int enabled,
                     @Param("remark") String remark);

    // -------------------------------------------------------------- legal hold

    @Select("""
            <script>
            SELECT id, tenant_id, case_no, reason, from_month, to_month, status,
                   set_by, set_at, released_by, released_at, release_reason
              FROM hub_audit_legal_hold
             WHERE deleted = 0
             <if test="status != null and status != ''">AND status = #{status}</if>
             ORDER BY from_month, to_month, id
            </script>
            """)
    List<Map<String, Object>> findHolds(@Param("status") String status);

    @Select("""
            SELECT id, tenant_id, case_no, reason, from_month, to_month, status,
                   set_by, set_at, released_by, released_at, release_reason
              FROM hub_audit_legal_hold
             WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> findHold(@Param("id") long id);

    @Select("""
            SELECT count(*) FROM hub_audit_legal_hold
             WHERE deleted = 0 AND status = 'ACTIVE'
               AND from_month <= #{partitionKey} AND to_month >= #{partitionKey}
            """)
    long countActiveHoldCoveringMonth(@Param("partitionKey") String partitionKey);

    @Insert("""
            INSERT INTO hub_audit_legal_hold
                (id, tenant_id, case_no, reason, from_month, to_month, status,
                 set_by, set_at, created_at, updated_at, deleted, version)
            VALUES (#{id}, #{tenantId}, #{caseNo}, #{reason}, #{fromMonth}, #{toMonth}, 'ACTIVE',
                    #{operatorId}, now(), now(), now(), 0, 0)
            """)
    int insertHold(@Param("id") long id,
                   @Param("tenantId") long tenantId,
                   @Param("caseNo") String caseNo,
                   @Param("reason") String reason,
                   @Param("fromMonth") String fromMonth,
                   @Param("toMonth") String toMonth,
                   @Param("operatorId") Long operatorId);

    @Update("""
            UPDATE hub_audit_legal_hold
               SET status = 'RELEASED',
                   released_by = #{operatorId},
                   released_at = now(),
                   release_reason = #{reason},
                   updated_at = now(),
                   version = version + 1
             WHERE id = #{id} AND deleted = 0 AND status = 'ACTIVE'
            """)
    int releaseHold(@Param("id") long id,
                    @Param("operatorId") Long operatorId,
                    @Param("reason") String reason);

    // ------------------------------------------------------------------ 归档

    @Insert("""
            INSERT INTO hub_audit_archive
                (id, tenant_id, partition_key, partition_name, period_from, period_to, max_event_class,
                 log_count, chain_count, chain_verified, first_chain_hash, last_chain_hash,
                 archive_uri, manifest_uri, archive_sha256, manifest_sha256, worm_mode, retain_until,
                 object_version_id, status, archived_at, archived_by, created_at, updated_at, deleted, version)
            VALUES (#{id}, #{tenantId}, #{partitionKey}, #{partitionName}, #{periodFrom}, #{periodTo},
                    #{eventClass}, #{logCount}, #{chainCount}, #{chainVerified}, #{firstChainHash},
                    #{lastChainHash}, #{archiveUri}, #{manifestUri}, #{archiveSha256}, #{manifestSha256},
                    #{wormMode}, #{retainUntil}, #{objectVersionId}, 'ARCHIVED', now(), #{operatorId},
                    now(), now(), 0, 0)
            ON CONFLICT (tenant_id, partition_key) WHERE deleted = 0
            DO UPDATE SET partition_name = EXCLUDED.partition_name,
                          period_from = EXCLUDED.period_from,
                          period_to = EXCLUDED.period_to,
                          max_event_class = EXCLUDED.max_event_class,
                          log_count = EXCLUDED.log_count,
                          chain_count = EXCLUDED.chain_count,
                          chain_verified = EXCLUDED.chain_verified,
                          first_chain_hash = EXCLUDED.first_chain_hash,
                          last_chain_hash = EXCLUDED.last_chain_hash,
                          archive_uri = EXCLUDED.archive_uri,
                          manifest_uri = EXCLUDED.manifest_uri,
                          archive_sha256 = EXCLUDED.archive_sha256,
                          manifest_sha256 = EXCLUDED.manifest_sha256,
                          worm_mode = EXCLUDED.worm_mode,
                          retain_until = EXCLUDED.retain_until,
                          object_version_id = EXCLUDED.object_version_id,
                          status = 'ARCHIVED',
                          archived_at = now(),
                          archived_by = EXCLUDED.archived_by,
                          purged_at = NULL,
                          failure_reason = NULL,
                          updated_at = now(),
                          version = hub_audit_archive.version + 1
            """)
    int upsertArchive(@Param("id") long id,
                      @Param("tenantId") long tenantId,
                      @Param("partitionKey") String partitionKey,
                      @Param("partitionName") String partitionName,
                      @Param("periodFrom") Instant periodFrom,
                      @Param("periodTo") Instant periodTo,
                      @Param("eventClass") String eventClass,
                      @Param("logCount") long logCount,
                      @Param("chainCount") long chainCount,
                      @Param("chainVerified") int chainVerified,
                      @Param("firstChainHash") String firstChainHash,
                      @Param("lastChainHash") String lastChainHash,
                      @Param("archiveUri") String archiveUri,
                      @Param("manifestUri") String manifestUri,
                      @Param("archiveSha256") String archiveSha256,
                      @Param("manifestSha256") String manifestSha256,
                      @Param("wormMode") String wormMode,
                      @Param("retainUntil") Instant retainUntil,
                      @Param("objectVersionId") String objectVersionId,
                      @Param("operatorId") Long operatorId);

    @Select("""
            <script>
            SELECT id, tenant_id, partition_key, partition_name, period_from, period_to, max_event_class,
                   log_count, chain_count, chain_verified, first_chain_hash, last_chain_hash,
                   archive_uri, manifest_uri, archive_sha256, manifest_sha256, worm_mode, retain_until,
                   object_version_id, status, archived_at, purged_at, failure_reason, restored_at
              FROM hub_audit_archive
             WHERE deleted = 0
             <if test="partitionKey != null and partitionKey != ''">AND partition_key = #{partitionKey}</if>
             <if test="tenantId != null">AND tenant_id = #{tenantId}</if>
             <if test="status != null and status != ''">AND status = #{status}</if>
             ORDER BY partition_key DESC, tenant_id
            </script>
            """)
    List<Map<String, Object>> findArchives(@Param("partitionKey") String partitionKey,
                                           @Param("tenantId") Long tenantId,
                                           @Param("status") String status);

    @Select("""
            SELECT id, tenant_id, partition_key, partition_name, period_from, period_to, max_event_class,
                   log_count, chain_count, chain_verified, first_chain_hash, last_chain_hash,
                   archive_uri, manifest_uri, archive_sha256, manifest_sha256, worm_mode, retain_until,
                   object_version_id, status, archived_at, purged_at, failure_reason, restored_at
              FROM hub_audit_archive
             WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> findArchiveById(@Param("id") long id);

    /**
     * 在线查询/链校验用：区间内已退役或已清除月份的归档记录。
     * tenantId 为空表示平台视角（全部租户），否则只看该租户。
     */
    @Select("""
            <script>
            SELECT a.tenant_id, a.partition_key, a.max_event_class, a.log_count, a.chain_count,
                   a.chain_verified, a.first_chain_hash, a.last_chain_hash, a.archive_uri,
                   a.manifest_uri, a.archive_sha256, a.manifest_sha256, a.worm_mode, a.retain_until,
                   a.object_version_id, a.status, a.archived_at, r.status AS retirement_status,
                   r.retire_after, r.purge_after
              FROM hub_audit_archive a
              JOIN hub_audit_partition_retirement r ON r.partition_key = a.partition_key
             WHERE a.deleted = 0 AND a.status IN ('ARCHIVED', 'PURGED')
               AND r.status IN ('RETIRED', 'PURGED')
               AND a.partition_key &gt;= #{fromKey} AND a.partition_key &lt;= #{toKey}
             <if test="tenantId != null">AND a.tenant_id = #{tenantId}</if>
             ORDER BY a.partition_key, a.tenant_id
            </script>
            """)
    List<Map<String, Object>> findArchivedMonths(@Param("fromKey") String fromKey,
                                                 @Param("toKey") String toKey,
                                                 @Param("tenantId") Long tenantId);

    @Update("""
            UPDATE hub_audit_archive
               SET status = 'PURGED', purged_at = #{purgedAt}, updated_at = now(), version = version + 1
             WHERE deleted = 0 AND partition_key = #{partitionKey} AND status = 'ARCHIVED'
            """)
    int markArchivesPurged(@Param("partitionKey") String partitionKey,
                           @Param("purgedAt") Instant purgedAt);

    @Update("""
            UPDATE hub_audit_archive
               SET restored_at = #{restoredAt}, updated_at = now(), version = version + 1
             WHERE id = #{id} AND deleted = 0
            """)
    int markArchiveRestored(@Param("id") long id, @Param("restoredAt") Instant restoredAt);

    // -------------------------------------------------------------- 退役状态

    @Select("""
            SELECT partition_key, partition_name, period_from, period_to, max_event_class, status,
                   archive_count, archive_verified, retire_after, purge_after, attempt_count,
                   last_error, block_reason, updated_at
              FROM hub_audit_partition_retirement
             WHERE partition_key = #{partitionKey} AND deleted = 0
            """)
    Map<String, Object> findRetirement(@Param("partitionKey") String partitionKey);

    @Select("""
            <script>
            SELECT partition_key, partition_name, period_from, period_to, max_event_class, status,
                   archive_count, archive_verified, retire_after, purge_after, attempt_count,
                   last_error, block_reason, updated_at
              FROM hub_audit_partition_retirement
             WHERE deleted = 0
             <if test="status != null and status != ''">AND status = #{status}</if>
             ORDER BY partition_key DESC
            </script>
            """)
    List<Map<String, Object>> findRetirements(@Param("status") String status);

    @Select("""
            SELECT partition_key FROM hub_audit_partition_retirement
             WHERE deleted = 0 AND status = 'RETIRED' AND retire_after <= #{now}
             ORDER BY partition_key
            """)
    List<String> findPurgeDue(@Param("now") Instant now);

    @Insert("""
            INSERT INTO hub_audit_partition_retirement
                (partition_key, partition_name, period_from, period_to, status,
                 created_at, updated_at, deleted, version)
            VALUES (#{partitionKey}, #{partitionName}, #{periodFrom}, #{periodTo}, 'CANDIDATE',
                    now(), now(), 0, 0)
            ON CONFLICT (partition_key) DO NOTHING
            """)
    int insertCandidate(@Param("partitionKey") String partitionKey,
                        @Param("partitionName") String partitionName,
                        @Param("periodFrom") Instant periodFrom,
                        @Param("periodTo") Instant periodTo);

    /**
     * 并发 claim：只有非终态月份能被占用；ARCHIVED 之后不再 claim，直接走 DETACH 重试。
     */
    @Update("""
            UPDATE hub_audit_partition_retirement
               SET status = 'ARCHIVING', attempt_count = attempt_count + 1,
                   last_error = NULL, block_reason = NULL, updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0
               AND status IN ('CANDIDATE', 'FAILED', 'BLOCKED')
            """)
    int claim(@Param("partitionKey") String partitionKey);

    @Update("""
            UPDATE hub_audit_partition_retirement
               SET status = 'CANDIDATE', max_event_class = #{eventClass},
                   updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0 AND status = 'ARCHIVING'
            """)
    int releaseToCandidate(@Param("partitionKey") String partitionKey,
                           @Param("eventClass") String eventClass);

    @Update("""
            UPDATE hub_audit_partition_retirement
               SET status = 'BLOCKED', max_event_class = #{eventClass}, block_reason = #{reason},
                   updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0
            """)
    int markBlocked(@Param("partitionKey") String partitionKey,
                    @Param("eventClass") String eventClass,
                    @Param("reason") String reason);

    @Update("""
            UPDATE hub_audit_partition_retirement
               SET status = 'FAILED', max_event_class = #{eventClass}, last_error = #{error},
                   updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0
            """)
    int markFailed(@Param("partitionKey") String partitionKey,
                   @Param("eventClass") String eventClass,
                   @Param("error") String error);

    @Update("""
            UPDATE hub_audit_partition_retirement
               SET status = 'ARCHIVED', max_event_class = #{eventClass},
                   archive_count = #{archiveCount}, archive_verified = #{archiveVerified},
                   last_error = NULL, block_reason = NULL, updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0
            """)
    int markArchived(@Param("partitionKey") String partitionKey,
                     @Param("eventClass") String eventClass,
                     @Param("archiveCount") int archiveCount,
                     @Param("archiveVerified") int archiveVerified);

    @Update("""
            UPDATE hub_audit_partition_retirement
               SET status = 'RETIRED', retire_after = #{retireAfter}, purge_after = #{purgeAfter},
                   last_error = #{lastError}, updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0
            """)
    int markRetired(@Param("partitionKey") String partitionKey,
                    @Param("retireAfter") Instant retireAfter,
                    @Param("purgeAfter") Instant purgeAfter,
                    @Param("lastError") String lastError);

    @Update("""
            UPDATE hub_audit_partition_retirement
               SET status = 'PURGED', updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0
            """)
    int markPurged(@Param("partitionKey") String partitionKey);

    @Update("""
            UPDATE hub_audit_partition_retirement
               SET status = 'RESTORED', retire_after = NULL, purge_after = NULL,
                   updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0 AND status = 'RETIRED'
            """)
    int markRestored(@Param("partitionKey") String partitionKey);

    @Update("""
            UPDATE hub_audit_partition_retirement
               SET last_error = #{error}, updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0 AND status = 'ARCHIVED'
            """)
    int noteArchivedError(@Param("partitionKey") String partitionKey, @Param("error") String error);

    @Update("""
            UPDATE hub_audit_partition_retirement
               SET last_error = #{error}, updated_at = now(), version = version + 1
             WHERE partition_key = #{partitionKey} AND deleted = 0 AND status = 'RETIRED'
            """)
    int noteRetiredError(@Param("partitionKey") String partitionKey, @Param("error") String error);
}
