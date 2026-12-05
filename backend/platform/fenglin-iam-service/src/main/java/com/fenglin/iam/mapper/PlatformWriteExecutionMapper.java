package com.fenglin.iam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.iam.entity.PlatformWriteExecutionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * OPEN-06 二期 2.1：跨租户写执行记录（全局表）。
 */
@Mapper
public interface PlatformWriteExecutionMapper extends BaseMapper<PlatformWriteExecutionEntity> {

    /** IAM 成功执行后回填 before/after 哈希并置 SUCCESS。 */
    @Update("""
            UPDATE hub_platform_write_execution
               SET result = 'SUCCESS',
                   before_hash = #{beforeHash,jdbcType=VARCHAR},
                   after_hash = #{afterHash,jdbcType=VARCHAR},
                   error_msg = NULL,
                   occurred_at = now(),
                   updated_at = now(),
                   version = version + 1
             WHERE id = #{id} AND deleted = 0 AND result <> 'ROLLED_BACK'
            """)
    int markSuccess(@Param("id") long id,
                    @Param("beforeHash") String beforeHash,
                    @Param("afterHash") String afterHash);

    /** 回滚后把原执行记录标记 ROLLED_BACK，防止重复回滚。 */
    @Update("""
            UPDATE hub_platform_write_execution
               SET result = 'ROLLED_BACK',
                   updated_at = now(),
                   version = version + 1
             WHERE id = #{id} AND deleted = 0 AND result = 'SUCCESS'
            """)
    int markRolledBack(@Param("id") long id);
}
