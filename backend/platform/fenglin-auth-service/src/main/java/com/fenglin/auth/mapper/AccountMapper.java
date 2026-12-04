package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.AccountEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AccountMapper extends BaseMapper<AccountEntity> {

    /** 登录成功：清零失败次数并解锁（locked_until 需显式置空，updateById 不会写 null） */
    @Update("""
            UPDATE hub_account
               SET fail_count = 0, locked_until = NULL, updated_at = now()
             WHERE tenant_id = #{tenantId} AND user_id = #{userId}
            """)
    int resetFailState(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    /** 记录一次失败，达到阈值时写入锁定截止时间 */
    @Update("""
            UPDATE hub_account
               SET fail_count = #{failCount},
                   locked_until = #{lockedUntil,jdbcType=TIMESTAMP},
                   updated_at = now()
             WHERE tenant_id = #{tenantId} AND user_id = #{userId}
            """)
    int updateFailState(@Param("tenantId") Long tenantId,
                        @Param("userId") Long userId,
                        @Param("failCount") int failCount,
                        @Param("lockedUntil") java.time.Instant lockedUntil);

    /** 自助改密：更新哈希与时间戳，并清零失败计数与锁定时间 */
    @Update("""
            UPDATE hub_account
               SET password_hash = #{passwordHash},
                   password_updated_at = now(),
                   fail_count = 0,
                   locked_until = NULL,
                   updated_at = now()
             WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted = 0
            """)
    int changePassword(@Param("tenantId") Long tenantId,
                       @Param("userId") Long userId,
                       @Param("passwordHash") String passwordHash);

    /** OPEN-06 P2-1：写入待确认的 TOTP 密钥，清除上一次未完成的绑定状态。 */
    @Update("""
            UPDATE hub_account
               SET mfa_secret_enc = #{secretEnc},
                   mfa_confirmed_at = NULL,
                   mfa_last_step = NULL,
                   mfa_fail_count = 0,
                   mfa_locked_until = NULL,
                   updated_at = now()
             WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted = 0
            """)
    int startMfaEnrollment(@Param("tenantId") Long tenantId,
                           @Param("userId") Long userId,
                           @Param("secretEnc") String secretEnc);

    /** 确认绑定：记录确认时间与最近成功步数。 */
    @Update("""
            UPDATE hub_account
               SET mfa_confirmed_at = now(),
                   mfa_last_step = #{lastStep},
                   mfa_fail_count = 0,
                   mfa_locked_until = NULL,
                   mfa_recovery_generated_at = now(),
                   updated_at = now()
             WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted = 0
            """)
    int confirmMfa(@Param("tenantId") Long tenantId,
                   @Param("userId") Long userId,
                   @Param("lastStep") long lastStep);

    /** 验证成功：记录步数防重放并清零失败。 */
    @Update("""
            UPDATE hub_account
               SET mfa_last_step = #{lastStep},
                   mfa_fail_count = 0,
                   mfa_locked_until = NULL,
                   updated_at = now()
             WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted = 0
            """)
    int markMfaSuccess(@Param("tenantId") Long tenantId,
                       @Param("userId") Long userId,
                       @Param("lastStep") long lastStep);

    /** 记录一次 MFA 失败，达到阈值时写入锁定截止时间。 */
    @Update("""
            UPDATE hub_account
               SET mfa_fail_count = #{failCount},
                   mfa_locked_until = #{lockedUntil,jdbcType=TIMESTAMP},
                   updated_at = now()
             WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted = 0
            """)
    int recordMfaFailure(@Param("tenantId") Long tenantId,
                         @Param("userId") Long userId,
                         @Param("failCount") int failCount,
                         @Param("lockedUntil") java.time.Instant lockedUntil);

    /** 重新生成恢复码后刷新批次时间。 */
    @Update("""
            UPDATE hub_account
               SET mfa_recovery_generated_at = now(), updated_at = now()
             WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted = 0
            """)
    int markRecoveryRegenerated(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    /** 关闭或管理员重置：清除全部 MFA 状态。 */
    @Update("""
            UPDATE hub_account
               SET mfa_secret_enc = NULL,
                   mfa_confirmed_at = NULL,
                   mfa_last_step = NULL,
                   mfa_fail_count = 0,
                   mfa_locked_until = NULL,
                   mfa_recovery_generated_at = NULL,
                   updated_at = now()
             WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted = 0
            """)
    int clearMfa(@Param("tenantId") Long tenantId, @Param("userId") Long userId);
}
