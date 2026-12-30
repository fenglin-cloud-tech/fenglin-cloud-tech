package com.fenglin.cloud.eam.service;

import com.fenglin.cloud.eam.service.impl.MockEamAccessDeviceAdapter;

/**
 * 门禁设备适配器：屏蔽不同厂商闸机/读卡器的协议差异。
 *
 * <p>本期只接入 mock 实现（{@link MockEamAccessDeviceAdapter}），
 * 真实设备通过实现本接口并注册为 Spring Bean 替换，不影响门禁业务与通行记录口径。</p>
 */
public interface EamAccessDeviceAdapter {

    /** 设备自检结果：设备名称、是否在线与不可用原因。 */
    record DeviceCheck(String deviceName, boolean online, String reason) {
    }

    /**
     * 校验门禁设备可用性。
     *
     * @param deviceId 设备编号
     */
    DeviceCheck check(String deviceId);

    /**
     * 访客闸机放行时返回设备显示名称。
     */
    String visitorGateName(String deviceId);
}
