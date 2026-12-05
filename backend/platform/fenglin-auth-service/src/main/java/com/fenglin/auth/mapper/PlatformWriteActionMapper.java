package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.PlatformWriteActionEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * OPEN-06 二期 2.1：跨租户写动作目录（全局表，只读）。
 */
@Mapper
public interface PlatformWriteActionMapper extends BaseMapper<PlatformWriteActionEntity> {
}
