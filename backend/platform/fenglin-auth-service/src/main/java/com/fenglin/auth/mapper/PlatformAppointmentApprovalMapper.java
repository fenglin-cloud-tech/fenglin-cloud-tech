package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.PlatformAppointmentApprovalEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * OPEN-06 二期 P2-2：平台运维任命审批记录。全局表，不使用租户条件。
 */
@Mapper
public interface PlatformAppointmentApprovalMapper
        extends BaseMapper<PlatformAppointmentApprovalEntity> {
}
