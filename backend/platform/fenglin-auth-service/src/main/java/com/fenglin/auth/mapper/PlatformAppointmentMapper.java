package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.PlatformAppointmentEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * OPEN-06 二期 P2-2：平台运维任命单。全局表，不使用租户条件。
 */
@Mapper
public interface PlatformAppointmentMapper extends BaseMapper<PlatformAppointmentEntity> {

    /** 按主体串行化任命/撤销/续期，避免并发重复生效。 */
    @Select("SELECT 1 FROM pg_advisory_xact_lock(#{key})")
    Integer lockSubject(@Param("key") long key);

    /** 全局生命周期锁：保证“最后一名平台运维”判定与罢免提交串行。 */
    @Select("SELECT 1 FROM pg_advisory_xact_lock(772002)")
    Integer lockLifecycle();
}
