package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.PlatformWriteGrantEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * OPEN-06 二期 2.1：跨租户写工单。全局表，不使用租户条件。
 */
@Mapper
public interface PlatformWriteGrantMapper extends BaseMapper<PlatformWriteGrantEntity> {

    /** 按工单串行化审批与消费，避免并发重复审批/超额使用。 */
    @Select("SELECT 1 FROM pg_advisory_xact_lock(#{key})")
    Integer lockGrant(@Param("key") long key);

    /** target_filter 为 jsonb，显式 CAST 避免 varchar 隐式转换失败。 */
    @Insert("""
            INSERT INTO hub_platform_write_grant
                (id, target_tenant_id, action_code, target_filter, ticket_no, reason,
                 risk_class, approval_policy, status, requested_by, requested_at,
                 effective_from, effective_to, max_uses, used_count,
                 created_at, updated_at, deleted, version)
            VALUES
                (#{id}, #{targetTenantId}, #{actionCode}, CAST(#{targetFilter} AS jsonb),
                 #{ticketNo}, #{reason}, #{riskClass}, #{approvalPolicy}, #{status},
                 #{requestedBy}, #{requestedAt}, #{effectiveFrom}, #{effectiveTo},
                 #{maxUses}, #{usedCount}, #{createdAt}, #{updatedAt}, #{deleted}, #{version})
            """)
    int insertGrant(PlatformWriteGrantEntity grant);

    /**
     * 原子消费一次写令牌：窗口有效、状态可用且未达上限时 used_count+1；
     * 达到 max_uses 时直接置为 CONSUMED。返回 0 表示授权失败。
     */
    @Update("""
            UPDATE hub_platform_write_grant
               SET used_count = used_count + 1,
                   status = CASE WHEN used_count + 1 >= max_uses THEN 'CONSUMED' ELSE 'ACTIVE' END,
                   updated_at = now(),
                   version = version + 1
             WHERE id = #{id}
               AND deleted = 0
               AND status IN ('APPROVED', 'ACTIVE')
               AND used_count < max_uses
               AND effective_from <= now()
               AND effective_to > now()
            """)
    int consumeOnce(@Param("id") long id);
}
