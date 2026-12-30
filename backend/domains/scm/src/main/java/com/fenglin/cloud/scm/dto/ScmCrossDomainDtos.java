package com.fenglin.cloud.scm.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 跨域库存内部接口 DTO：预留、按预留出库、销售退货入库与按来源释放。
 * 所有行都带 {@code reservationKey}，由调用方生成并作为幂等业务键。
 */
public final class ScmCrossDomainDtos {

    private ScmCrossDomainDtos() {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record ReserveLine(String reservationKey, String materialCode, BigDecimal quantity) {
    }

    /**
     * 批次记录，作为供应链域内部传递的数据载体。
     */
    public record ReserveBatch(String sourceType, String sourceRef, String orderId,
                               String warehouseId, String expiresAt, List<ReserveLine> lines) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record IssueLine(String reservationKey, String materialCode, BigDecimal quantity) {
    }

    /**
     * 批次记录，作为供应链域内部传递的数据载体。
     */
    public record IssueBatch(String sourceType, String sourceRef, String warehouseId,
                             List<IssueLine> lines) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record ReturnLine(String materialCode, BigDecimal quantity, BigDecimal unitPrice) {
    }

    /**
     * 批次记录，作为供应链域内部传递的数据载体。
     */
    public record ReturnBatch(String sourceType, String sourceRef, String orderId,
                              String warehouseId, List<ReturnLine> lines) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record ReleaseRequest(String sourceRef, String reason) {
    }
}
