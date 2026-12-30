package com.fenglin.cloud.eam.service.impl;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.eam.service.EamAccessDeviceAdapter;

/**
 * 门禁设备适配器 mock 实现：不依赖真实硬件，按设备编号约定模拟设备状态。
 *
 * <p>约定：设备编号以 {@code dev_offline} 开头视为离线（用于验证拒绝通行与记录）；
 * 以 {@code dev_visitor} 开头视为访客闸机；其余视为普通门禁一体机。</p>
 */
@Component
public class MockEamAccessDeviceAdapter implements EamAccessDeviceAdapter {

    private static final String OFFLINE_PREFIX = "dev_offline";
    private static final String VISITOR_PREFIX = "dev_visitor";

    @Override
    public DeviceCheck check(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) {
            return new DeviceCheck("MOCK-GATE-01", true, null);
        }
        if (deviceId.startsWith(OFFLINE_PREFIX)) {
            return new DeviceCheck("门禁-" + deviceId, false, "门禁设备离线，无法验证凭证");
        }
        return new DeviceCheck(deviceName(deviceId), true, null);
    }

    @Override
    public String visitorGateName(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) {
            return "访客闸机-MOCK-01";
        }
        return deviceName(deviceId);
    }

    private String deviceName(String deviceId) {
        if (deviceId.startsWith(VISITOR_PREFIX)) {
            return "访客闸机-" + deviceId.substring(VISITOR_PREFIX.length()).replace("_", " ");
        }
        return "门禁-" + deviceId;
    }
}
