package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.PlatformWriteExecutionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * OPEN-06 二期 2.1：跨租户写执行记录（全局表）。
 */
@Mapper
public interface PlatformWriteExecutionMapper extends BaseMapper<PlatformWriteExecutionEntity> {

    /** 网关在下游非 2xx 时回填失败原因；已成功/已回滚的记录不覆盖。 */
    @Update("""
            UPDATE hub_platform_write_execution
               SET result = 'FAILED',
                   error_msg = #{errorMsg,jdbcType=VARCHAR},
                   occurred_at = now(),
                   updated_at = now(),
                   version = version + 1
             WHERE id = #{id} AND deleted = 0 AND result = 'FAILED'
            """)
    int markFailed(@Param("id") long id, @Param("errorMsg") String errorMsg);
}
