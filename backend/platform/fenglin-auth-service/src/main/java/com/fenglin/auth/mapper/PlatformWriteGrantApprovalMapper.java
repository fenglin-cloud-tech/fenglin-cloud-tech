package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.PlatformWriteGrantApprovalEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * OPEN-06 二期 2.1：跨租户写工单审批记录（全局表）。
 */
@Mapper
public interface PlatformWriteGrantApprovalMapper extends BaseMapper<PlatformWriteGrantApprovalEntity> {
}
