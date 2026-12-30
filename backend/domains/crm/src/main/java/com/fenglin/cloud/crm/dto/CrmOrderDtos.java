package com.fenglin.cloud.crm.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 订单与履约接口数据传输对象：字段与 ecosystem/contracts/openapi/crm.yaml 一一对应。
 * 金额使用 BigDecimal（DECIMAL(20,2)），数量与单价使用 BigDecimal（DECIMAL(20,4)）。
 */
public final class CrmOrderDtos {

    private CrmOrderDtos() {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record OrderLineInput(String productCode, String productName, String spec, String unit,
                                 BigDecimal quantity, BigDecimal listPrice, BigDecimal unitPrice,
                                 String remark) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record OrderLine(String id, int lineNo, String productCode, String productName,
                            String spec, String unit, BigDecimal quantity, BigDecimal listPrice,
                            BigDecimal unitPrice, BigDecimal amount, BigDecimal allocatedQuantity,
                            String warehouseId, String warehouseName, BigDecimal shippedQuantity,
                            BigDecimal receivedQuantity, BigDecimal returnedQuantity,
                            String remark) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record OrderRequest(String name, String accountId, String quoteId, String contractId,
                               String orderDate, BigDecimal discountAmount, String ownerId,
                               String ownerName, String remark, List<OrderLineInput> lines) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record Order(String id, String orderNo, String name, String sourceType,
                        String sourceLabel, String quoteId, String contractId, String accountId,
                        String accountName, String orderDate, String currency,
                        BigDecimal subtotalAmount, BigDecimal discountAmount,
                        BigDecimal totalAmount, String status, String statusLabel,
                        String paymentStatus, String paymentStatusLabel, BigDecimal paidAmount,
                        BigDecimal invoicedAmount, String invoiceStatus, String invoiceStatusLabel,
                        String ownerId, String ownerName, String confirmedAt, String confirmedBy,
                        String allocatedAt, String shippedAt, String receivedAt, String closedAt,
                        String cancelReason, String remark, List<OrderLine> lines,
                        List<OrderShipment> shipments, List<OrderReturn> returns,
                        List<OrderPayment> payments, List<OrderInvoice> invoices,
                        String createdAt, String updatedAt) {
    }

    /**
     * 订单分页记录，作为客户关系域内部传递的数据载体。
     */
    public record OrderPage(List<Order> items, int total, int page, int size,
                            Map<String, Integer> statusCounts) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record AllocationLineInput(String orderLineId, BigDecimal quantity) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record AllocationRequest(@NotBlank String warehouseId, String warehouseName,
                                    List<AllocationLineInput> lines) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record ShipLineInput(String orderLineId, BigDecimal quantity) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ShipRequest(String warehouseId, String warehouseName, String carrier,
                              String trackingNo, String remark, List<ShipLineInput> lines) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ReceiveRequest(String receiverName, String remark) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record OrderShipmentLine(String id, String orderLineId, String productCode,
                                    String productName, BigDecimal quantity) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record OrderShipment(String id, String shipmentNo, String orderId, String status,
                                String statusLabel, String warehouseId, String warehouseName,
                                String carrier, String trackingNo, String shippedAt,
                                String shippedBy, String receivedAt, String receivedBy,
                                String receiverName, String remark,
                                List<OrderShipmentLine> lines) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record ReturnLineInput(String orderLineId, BigDecimal quantity) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ReturnRequest(String shipmentId, String reason, List<ReturnLineInput> lines) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record OrderReturnLine(String id, String orderLineId, String productCode,
                                  String productName, BigDecimal quantity, BigDecimal amount) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record OrderReturn(String id, String returnNo, String orderId, String shipmentId,
                              String reason, String status, String statusLabel,
                              BigDecimal quantity, BigDecimal amount, String createdAt,
                              List<OrderReturnLine> lines) {
    }

    /**
     * 支付请求体，字段与契约 schema 一一对应。
     */
    public record PaymentRequest(String paymentNo, BigDecimal amount, String paidAt, String method,
                                 String remark) {
    }

    /**
     * 订单支付记录，作为客户关系域内部传递的数据载体。
     */
    public record OrderPayment(String id, String paymentNo, BigDecimal amount, String paidAt,
                               String method, String remark, String createdAt) {
    }

    /**
     * 发票请求体，字段与契约 schema 一一对应。
     */
    public record InvoiceRequest(@NotBlank String invoiceNo, String invoiceDate, BigDecimal amount,
                                 String status, String remark) {
    }

    /**
     * 订单发票记录，作为客户关系域内部传递的数据载体。
     */
    public record OrderInvoice(String id, String invoiceNo, String invoiceDate, BigDecimal amount,
                               String status, String sourceSystem, String remark,
                               String createdAt) {
    }
}
