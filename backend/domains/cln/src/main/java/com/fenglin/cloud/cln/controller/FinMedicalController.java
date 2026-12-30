package com.fenglin.cloud.cln.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.cln.dto.FinDtos.ChargeCancelRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ChargeCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePage;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePayRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePayResult;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePreview;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePreviewRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ChargeView;
import com.fenglin.cloud.cln.dto.FinDtos.ClaimCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ClaimView;
import com.fenglin.cloud.cln.dto.FinDtos.DayCloseRequest;
import com.fenglin.cloud.cln.dto.FinDtos.DayCloseView;
import com.fenglin.cloud.cln.dto.FinDtos.DraftLinesRequest;
import com.fenglin.cloud.cln.dto.FinDtos.DrgSimulationView;
import com.fenglin.cloud.cln.dto.FinDtos.InsuranceCatalogPage;
import com.fenglin.cloud.cln.dto.FinDtos.InsuranceCatalogRequest;
import com.fenglin.cloud.cln.dto.FinDtos.InsuranceCatalogView;
import com.fenglin.cloud.cln.dto.FinDtos.InsuranceMappingRequest;
import com.fenglin.cloud.cln.dto.FinDtos.InvoiceRequest;
import com.fenglin.cloud.cln.dto.FinDtos.InvoiceResult;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemPage;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemPriceRequest;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemPriceView;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemRequest;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemView;
import com.fenglin.cloud.cln.dto.FinDtos.ReceiptCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ReceiptView;
import com.fenglin.cloud.cln.dto.FinDtos.ReconDiffPage;
import com.fenglin.cloud.cln.dto.FinDtos.ReconDiffResolveRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ReconDiffView;
import com.fenglin.cloud.cln.dto.FinDtos.RefundApproveRequest;
import com.fenglin.cloud.cln.dto.FinDtos.RefundCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.RefundPage;
import com.fenglin.cloud.cln.dto.FinDtos.RefundView;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementEstimateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementEstimateView;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementPage;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementPreviewRequest;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementPreviewView;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementView;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementVoidRequest;
import com.fenglin.cloud.cln.service.ChargeService;
import com.fenglin.cloud.cln.service.ClnIdempotency;
import com.fenglin.cloud.cln.service.ClnSupport;
import com.fenglin.cloud.cln.service.InsuranceService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 医疗收费与医保结算接口（/api/fin/medical）。
 *
 * <p>MVP 阶段与 CLN 同库部署（FIN 医疗扩展），路径与契约一致；
 * 收费/退费/结算均为幂等写接口，必须携带 Idempotency-Key。</p>
 */
@Tag(name = "连锁医疗 · FinMedical")
@RestController
@RequestMapping({"/api/v1/fin/medical", "/api/fin/medical"})
public class FinMedicalController {

    private final ChargeService chargeService;
    private final InsuranceService insuranceService;
    private final ClnIdempotency idempotency;

    public FinMedicalController(ChargeService chargeService, InsuranceService insuranceService,
                                ClnIdempotency idempotency) {
        this.chargeService = chargeService;
        this.insuranceService = insuranceService;
        this.idempotency = idempotency;
    }

    // ---------------------------------------------------------------- 收费项目

    @GetMapping("/items")
    @RequirePermission({"fin:medical:catalog:read", "fin:medical:charge:write"})
    public ApiResponse<MedicalItemPage> items(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String category,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) String page,
                                              @RequestParam(required = false) String size) {
        return ApiResponse.ok(chargeService.listItems(keyword, category, status, page, size));
    }

    @PostMapping("/items")
    @RequirePermission("fin:medical:catalog:write")
    public ApiResponse<MedicalItemView> createItem(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody MedicalItemRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.item.create", key, request,
                MedicalItemView.class, () -> chargeService.createItem(request)));
    }

    @PutMapping("/items/{itemId}")
    @RequirePermission("fin:medical:catalog:write")
    public ApiResponse<MedicalItemView> updateItem(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String itemId, @Valid @RequestBody MedicalItemRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.item.update", key, request,
                MedicalItemView.class, () -> chargeService.updateItem(itemId, request)));
    }

    @PostMapping("/items/{itemId}/prices")
    @RequirePermission("fin:medical:catalog:write")
    public ApiResponse<MedicalItemPriceView> addPrice(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String itemId, @Valid @RequestBody MedicalItemPriceRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.item.price", key, request,
                MedicalItemPriceView.class, () -> chargeService.addPrice(itemId, request)));
    }

    @PostMapping("/items/{itemId}/insurance-mapping")
    @RequirePermission("fin:medical:catalog:write")
    public ApiResponse<InsuranceCatalogView> mapInsurance(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String itemId, @Valid @RequestBody InsuranceMappingRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.item.insurance", key, request,
                InsuranceCatalogView.class, () -> insuranceService.mapItem(itemId, request)));
    }

    // ---------------------------------------------------------------- 收费单

    @PostMapping("/charges")
    @RequirePermission("fin:medical:charge:write")
    public ApiResponse<ChargeView> createCharge(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ChargeCreateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.charge.create", key, request,
                ChargeView.class, () -> chargeService.createCharge(request)));
    }

    @PostMapping("/charges/draft-lines")
    @RequirePermission("fin:medical:charge:write")
    public ApiResponse<ChargeView> draftLines(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody DraftLinesRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.charge.lines", key, request,
                ChargeView.class, () -> chargeService.addDraftLines(request.visitId(),
                        request.orderIds(), request.campusId())));
    }

    @GetMapping("/charges")
    @RequirePermission("fin:medical:charge:read")
    public ApiResponse<ChargePage> charges(@RequestParam(required = false) String visitId,
                                           @RequestParam(required = false) String patientId,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(chargeService.list(visitId, patientId, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为chargeId 入参。
     *
     * @param chargeId chargeId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/charges/{chargeId}")
    @RequirePermission("fin:medical:charge:read")
    public ApiResponse<ChargeView> charge(@PathVariable String chargeId) {
        return ApiResponse.ok(chargeService.detail(chargeId));
    }

    @PostMapping("/charges/{chargeId}/preview")
    @RequirePermission("fin:medical:charge:read")
    public ApiResponse<ChargePreview> preview(@PathVariable String chargeId,
                                              @Valid @RequestBody ChargePreviewRequest request) {
        return ApiResponse.ok(insuranceService.previewCharge(chargeId, request));
    }

    @PostMapping("/charges/{chargeId}/pay")
    @RequirePermission("fin:medical:charge:pay")
    public ApiResponse<ChargePayResult> pay(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String chargeId, @Valid @RequestBody ChargePayRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.charge.pay", key, request,
                ChargePayResult.class, () -> chargeService.pay(chargeId, request)));
    }

    @PostMapping("/charges/{chargeId}/cancel")
    @RequirePermission("fin:medical:charge:write")
    public ApiResponse<ChargeView> cancelCharge(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String chargeId, @Valid @RequestBody ChargeCancelRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.charge.cancel", key, request,
                ChargeView.class, () -> chargeService.cancel(chargeId, request)));
    }

    @PostMapping("/charges/{chargeId}/refunds")
    @RequirePermission("fin:medical:refund:write")
    public ApiResponse<RefundView> createRefund(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String chargeId, @Valid @RequestBody RefundCreateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.refund.create", key, request,
                RefundView.class, () -> chargeService.createRefund(chargeId, request)));
    }

    @PostMapping("/refunds/{refundId}/approve")
    @RequirePermission("fin:medical:refund:approve")
    public ApiResponse<RefundView> approveRefund(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String refundId, @Valid @RequestBody RefundApproveRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.refund.approve", key, request,
                RefundView.class, () -> chargeService.approveRefund(refundId, request)));
    }

    @GetMapping("/refunds")
    @RequirePermission("fin:medical:read")
    public ApiResponse<RefundPage> refunds(@RequestParam(required = false) String status,
                                           @RequestParam(required = false) String chargeId,
                                           @RequestParam(required = false) String visitId,
                                           @RequestParam(required = false) String patientId,
                                           @RequestParam(required = false) String from,
                                           @RequestParam(required = false) String to,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(chargeService.refunds(status, chargeId, visitId, patientId, from, to,
                page, size));
    }

    /**
     * 处理相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/refunds/{refundId}")
    @RequirePermission("fin:medical:read")
    public ApiResponse<RefundView> refund(@PathVariable String refundId) {
        return ApiResponse.ok(chargeService.refund(refundId));
    }

    @PostMapping("/charges/{chargeId}/invoice")
    @RequirePermission("fin:medical:invoice:write")
    public ApiResponse<InvoiceResult> invoice(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String chargeId, @Valid @RequestBody(required = false) InvoiceRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.invoice.issue", key, request,
                InvoiceResult.class, () -> chargeService.issueInvoice(chargeId, request)));
    }

    // ---------------------------------------------------------------- 日结

    @PostMapping("/day-closes")
    @RequirePermission("fin:medical:dayclose:write")
    public ApiResponse<DayCloseView> dayClose(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody DayCloseRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.dayclose.create", key, request,
                DayCloseView.class, () -> chargeService.createDayClose(request)));
    }

    @GetMapping("/day-closes")
    @RequirePermission("fin:medical:dayclose:read")
    public ApiResponse<Map<String, Object>> dayCloses(@RequestParam(required = false) String closeDate,
                                                      @RequestParam(required = false) String cashierId,
                                                      @RequestParam(required = false) String page,
                                                      @RequestParam(required = false) String size) {
        return ApiResponse.ok(chargeService.listDayCloses(closeDate, cashierId, page, size));
    }

    /**
     * 处理相关数据，入参依次为dayCloseId 入参。
     *
     * @param dayCloseId dayCloseId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/day-closes/{dayCloseId}")
    @RequirePermission("fin:medical:dayclose:read")
    public ApiResponse<DayCloseView> dayClose(@PathVariable String dayCloseId) {
        return ApiResponse.ok(chargeService.dayClose(dayCloseId));
    }

    // ---------------------------------------------------------------- 医保

    @GetMapping("/insurance/catalogs")
    @RequirePermission({"fin:medical:catalog:read", "fin:medical:settlement:write"})
    public ApiResponse<InsuranceCatalogPage> catalogs(@RequestParam(required = false) String regionCode,
                                                      @RequestParam(required = false) String policyVersion,
                                                      @RequestParam(required = false) String itemCode,
                                                      @RequestParam(required = false) String page,
                                                      @RequestParam(required = false) String size) {
        return ApiResponse.ok(insuranceService.catalogs(regionCode, policyVersion, itemCode, page,
                size));
    }

    @PostMapping("/insurance/catalogs")
    @RequirePermission("fin:medical:catalog:write")
    public ApiResponse<InsuranceCatalogView> createCatalog(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody InsuranceCatalogRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.insurance.catalog", key, request,
                InsuranceCatalogView.class, () -> insuranceService.createCatalog(request)));
    }

    @PostMapping({"/insurance/settlements/preview", "/settlements/preview"})
    @RequirePermission("fin:medical:settlement:write")
    public ApiResponse<SettlementPreviewView> previewSettlement(
            @Valid @RequestBody SettlementPreviewRequest request) {
        return ApiResponse.ok(insuranceService.previewSettlement(request));
    }

    @PostMapping({"/insurance/settlements/estimate", "/settlements/estimate"})
    @RequirePermission("fin:medical:settlement:read")
    public ApiResponse<SettlementEstimateView> estimateSettlement(
            @Valid @RequestBody SettlementEstimateRequest request) {
        return ApiResponse.ok(insuranceService.estimate(request));
    }

    @PostMapping("/insurance/settlements")
    @RequirePermission("fin:medical:settlement:write")
    public ApiResponse<SettlementView> createSettlement(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody SettlementCreateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.settlement.create", key, request,
                SettlementView.class, () -> insuranceService.createSettlement(request)));
    }

    @GetMapping("/insurance/settlements")
    @RequirePermission("fin:medical:settlement:read")
    public ApiResponse<SettlementPage> settlements(@RequestParam(required = false) String patientId,
                                                   @RequestParam(required = false) String visitId,
                                                   @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(insuranceService.settlements(patientId, visitId, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为settlementId 入参。
     *
     * @param settlementId settlementId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/insurance/settlements/{settlementId}")
    @RequirePermission("fin:medical:settlement:read")
    public ApiResponse<SettlementView> settlement(@PathVariable String settlementId) {
        return ApiResponse.ok(insuranceService.settlement(settlementId));
    }

    @PostMapping("/insurance/settlements/{settlementId}/confirm")
    @RequirePermission("fin:medical:settlement:confirm")
    public ApiResponse<SettlementView> confirmSettlement(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String settlementId) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.settlement.confirm", key,
                Map.of("settlementId", settlementId), SettlementView.class,
                () -> insuranceService.confirm(settlementId)));
    }

    @PostMapping("/insurance/settlements/{settlementId}/void")
    @RequirePermission("fin:medical:settlement:confirm")
    public ApiResponse<SettlementView> voidSettlement(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String settlementId, @Valid @RequestBody SettlementVoidRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.settlement.void", key, request,
                SettlementView.class,
                () -> insuranceService.voidSettlement(settlementId,
                        request == null ? null : request.reason())));
    }

    @PostMapping("/insurance/claims")
    @RequirePermission("fin:medical:claim:write")
    public ApiResponse<ClaimView> createClaim(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ClaimCreateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.claim.create", key, request,
                ClaimView.class, () -> insuranceService.createClaim(request)));
    }

    @PostMapping("/insurance/claims/{claimId}/submit")
    @RequirePermission("fin:medical:claim:write")
    public ApiResponse<ClaimView> submitClaim(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String claimId) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.claim.submit", key,
                Map.of("claimId", claimId), ClaimView.class,
                () -> insuranceService.submitClaim(claimId)));
    }

    @GetMapping("/insurance/claims")
    @RequirePermission("fin:medical:claim:read")
    public ApiResponse<Map<String, Object>> claims(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(insuranceService.claims(status, page, size));
    }

    /**
     * 处理相关数据，入参依次为claimId 入参。
     *
     * @param claimId claimId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/insurance/claims/{claimId}")
    @RequirePermission("fin:medical:claim:read")
    public ApiResponse<ClaimView> claim(@PathVariable String claimId) {
        return ApiResponse.ok(insuranceService.claim(claimId));
    }

    @PostMapping("/insurance/receipts")
    @RequirePermission("fin:medical:claim:write")
    public ApiResponse<ReceiptView> createReceipt(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ReceiptCreateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.receipt.create", key, request,
                ReceiptView.class, () -> insuranceService.createReceipt(request)));
    }

    @GetMapping("/insurance/recon/diffs")
    @RequirePermission("fin:medical:recon:read")
    public ApiResponse<ReconDiffPage> reconDiffs(@RequestParam(required = false) String claimId,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String page,
                                                 @RequestParam(required = false) String size) {
        return ApiResponse.ok(insuranceService.reconDiffs(claimId, status, page, size));
    }

    @PostMapping("/insurance/recon/diffs/{diffId}/resolve")
    @RequirePermission("fin:medical:recon:write")
    public ApiResponse<ReconDiffView> resolveDiff(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String diffId, @Valid @RequestBody ReconDiffResolveRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.recon.resolve", key, request,
                ReconDiffView.class, () -> insuranceService.resolveDiff(diffId, request)));
    }

    @PostMapping("/insurance/drg/simulate")
    @RequirePermission("fin:medical:settlement:read")
    public ApiResponse<DrgSimulationView> drgSimulate(@RequestParam String visitId,
                                                      @RequestParam(required = false) String regionCode) {
        return ApiResponse.ok(insuranceService.drgSimulate(visitId, regionCode));
    }
}
