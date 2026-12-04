package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.MfaChallengeEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface MfaChallengeMapper extends BaseMapper<MfaChallengeEntity> {

    @Update("""
            UPDATE hub_auth_mfa_challenge
               SET fail_count = fail_count + 1
             WHERE tenant_id = #{tenantId} AND challenge_id = #{challengeId} AND consumed_at IS NULL
            """)
    int incrementFailCount(@Param("tenantId") Long tenantId, @Param("challengeId") String challengeId);

    @Update("""
            UPDATE hub_auth_mfa_challenge
               SET consumed_at = now()
             WHERE tenant_id = #{tenantId} AND challenge_id = #{challengeId} AND consumed_at IS NULL
            """)
    int consume(@Param("tenantId") Long tenantId, @Param("challengeId") String challengeId);
}
