package com.fenglin.cloud.scm;

import java.math.BigDecimal;
import java.util.List;

/**
 * 跨域库存内部接口 DTO：预留、按预留出库、销售退货入库与按来源释放。
 * 所有行都带 {@code reservationKey}，由调用方生成并作为幂等业务键。
 */
public final class ScmCrossDomainDtos {

    private ScmCrossDomainDtos() {
    }

    public record ReserveLine(String reservationKey, String materialCode, BigDecimal quantity) {
    }

    public record ReserveBatch(String sourceType, String sourceRef, String orderId,
                               String warehouseId, String expiresAt, List<ReserveLine> lines) {
    }

    public record IssueLine(String reservationKey, String materialCode, BigDecimal quantity) {
    }

    public record IssueBatch(String sourceType, String sourceRef, String warehouseId,
                             List<IssueLine> lines) {
    }

    public record ReturnLine(String materialCode, BigDecimal quantity, BigDecimal unitPrice) {
    }

    public record ReturnBatch(String sourceType, String sourceRef, String orderId,
                              String warehouseId, List<ReturnLine> lines) {
    }

    public record ReleaseRequest(String sourceRef, String reason) {
    }
}
