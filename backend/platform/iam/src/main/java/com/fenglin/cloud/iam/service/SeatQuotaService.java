package com.fenglin.cloud.iam.service;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.iam.config.IdentityProperties;
import com.fenglin.cloud.iam.dao.IamAccountRepository;

/**
 * 席位配额硬校验：创建/激活账号前检查 tenant_entitlement.seat.quota。
 * 控制面不可用时按配置回退（seat-quota-fallback，-1 表示不限）；限额 0 表示禁止新增。
 */
@Service
public class SeatQuotaService {

    private static final Logger log = LoggerFactory.getLogger(SeatQuotaService.class);

    private final IamAccountRepository repository;
    private final TenantEntitlementClient entitlementClient;
    private final IdentityProperties properties;

    public SeatQuotaService(IamAccountRepository repository,
                            TenantEntitlementClient entitlementClient,
                            IdentityProperties properties) {
        this.repository = repository;
        this.entitlementClient = entitlementClient;
        this.properties = properties;
    }

    /**
     * 席位用量记录，作为身份与权限域内部传递的数据载体。
     */
    public record SeatUsage(int activeSeats, int seatQuota, int entitlementVersion,
                            String planCode, String subscriptionStatus, boolean fallback) {
    }

    /**
     * 处理用量，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 用量
     */
    public SeatUsage usage(String tenantId) {
        int activeSeats = repository.countSeats(tenantId);
        Optional<TenantEntitlementClient.Snapshot> snapshot = entitlementClient.snapshot(tenantId);
        if (snapshot.isEmpty()) {
            log.warn("租户权益不可用，席位回退值={} tenantId={}", properties.getSeatQuotaFallback(), tenantId);
            return new SeatUsage(activeSeats, properties.getSeatQuotaFallback(), 0, null, null, true);
        }
        TenantEntitlementClient.Snapshot value = snapshot.get();
        return new SeatUsage(activeSeats, value.seatQuota(), value.version(), value.planCode(),
                value.subscriptionStatus(), false);
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     */
    public void enforce(String tenantId) {
        if (!properties.isSeatEnforcement()) {
            return;
        }
        SeatUsage usage = usage(tenantId);
        if (usage.seatQuota() >= 0 && usage.activeSeats() >= usage.seatQuota()) {
            throw new ApiException("FL120601",
                    "席位已用尽（已用 " + usage.activeSeats() + " / 上限 " + usage.seatQuota()
                            + "），请加购席位或释放账号", HttpStatus.CONFLICT);
        }
    }
}
