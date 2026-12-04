package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.MfaRecoveryCodeEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface MfaRecoveryCodeMapper extends BaseMapper<MfaRecoveryCodeEntity> {

    @Update("""
            UPDATE hub_auth_mfa_recovery_code
               SET deleted = 1, version = version + 1
             WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted = 0
            """)
    int softDeleteByUser(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    @Update("""
            UPDATE hub_auth_mfa_recovery_code
               SET used_at = now(), version = version + 1
             WHERE tenant_id = #{tenantId} AND user_id = #{userId}
               AND code_hash = #{codeHash} AND used_at IS NULL AND deleted = 0
            """)
    int markUsed(@Param("tenantId") Long tenantId, @Param("userId") Long userId,
                 @Param("codeHash") String codeHash);
}
