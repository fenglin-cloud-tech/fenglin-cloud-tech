package com.fenglin.cloud.fin.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ConsolidationRun;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ConsolidationRunPage;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ConsolidationRunRequest;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.EntityFigure;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.EntityFigureRequest;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.GroupEntity;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.GroupEntityList;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.GroupEntityRequest;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.InternalTransaction;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.InternalTransactionCreate;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.InternalTransactionPage;
import com.fenglin.cloud.fin.dto.FinConsolidationDtos.ReconciliationReport;
import com.fenglin.cloud.fin.service.FinConsolidationService;

/**
 * 集团合并接口：合并架构与持股比例、主体报表数、内部交易与往来对账、抵消分录、
 * 合并报表（资产负债表/利润表/现金流量表）与多口径披露。
 *
 * <p>权限点：{@code fin:consolidation:read/write/run}；合并批次完成发布
 * {@code fl.fin.consolidation.completed.v1}。</p>
 */
@Tag(name = "财务 · FinConsolidation")
@RestController
@RequestMapping({"/api/v1/fin/consolidation", "/api/fin/consolidation"})
public class FinConsolidationController {

    private final FinConsolidationService consolidationService;

    public FinConsolidationController(FinConsolidationService consolidationService) {
        this.consolidationService = consolidationService;
    }

    // ---------------------------------------------------------------- 合并架构

    @GetMapping("/entities")
    @RequirePermission({"fin:consolidation:read"})
    public ApiResponse<GroupEntityList> entities() {
        return ApiResponse.ok(consolidationService.entities());
    }

    /**
     * 处理相关数据，入参依次为entityId 入参。
     *
     * @param entityId entityId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/entities/{entityId}")
    @RequirePermission({"fin:consolidation:read"})
    public ApiResponse<GroupEntity> entity(@PathVariable String entityId) {
        return ApiResponse.ok(consolidationService.entity(entityId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/entities")
    @RequirePermission({"fin:consolidation:write"})
    public ApiResponse<GroupEntity> createEntity(@Valid @RequestBody GroupEntityRequest request) {
        return ApiResponse.ok(consolidationService.createEntity(request));
    }

    @PutMapping("/entities/{entityId}")
    @RequirePermission({"fin:consolidation:write"})
    public ApiResponse<GroupEntity> updateEntity(@PathVariable String entityId,
                                                 @Valid @RequestBody GroupEntityRequest request) {
        return ApiResponse.ok(consolidationService.updateEntity(entityId, request));
    }

    // ---------------------------------------------------------------- 主体报表数

    @GetMapping("/figures")
    @RequirePermission({"fin:consolidation:read"})
    public ApiResponse<List<EntityFigure>> figures(@RequestParam(required = false) String periodNo,
                                                   @RequestParam(required = false) String entityId,
                                                   @RequestParam(required = false)
                                                   String statement,
                                                   @RequestParam(required = false)
                                                   String caliber) {
        return ApiResponse.ok(consolidationService.figures(periodNo, entityId, statement,
                caliber));
    }

    @PostMapping("/figures")
    @RequirePermission({"fin:consolidation:write"})
    public ApiResponse<List<EntityFigure>> importFigures(
            @Valid @RequestBody List<EntityFigureRequest> requests) {
        return ApiResponse.ok(consolidationService.importFigures(requests));
    }

    // ---------------------------------------------------------------- 内部交易与对账

    @GetMapping("/internal-transactions")
    @RequirePermission({"fin:consolidation:read"})
    public ApiResponse<InternalTransactionPage> internalTransactions(
            @RequestParam(required = false) String periodNo,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(consolidationService.internalTransactions(periodNo, status));
    }

    @PostMapping("/internal-transactions")
    @RequirePermission({"fin:consolidation:write"})
    public ApiResponse<InternalTransaction> createInternalTransaction(
            @Valid @RequestBody InternalTransactionCreate request) {
        return ApiResponse.ok(consolidationService.createInternalTransaction(request));
    }

    /**
     * 处理相关数据，入参依次为periodNo 入参。
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    @PostMapping("/internal-transactions/reconcile")
    @RequirePermission({"fin:consolidation:write"})
    public ApiResponse<ReconciliationReport> reconcile(@RequestParam String periodNo) {
        return ApiResponse.ok(consolidationService.reconcile(periodNo));
    }

    /**
     * 处理相关数据，入参依次为periodNo 入参。
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    @GetMapping("/internal-transactions/reconciliation")
    @RequirePermission({"fin:consolidation:read"})
    public ApiResponse<ReconciliationReport> reconciliation(@RequestParam String periodNo) {
        return ApiResponse.ok(consolidationService.reconciliation(periodNo));
    }

    // ---------------------------------------------------------------- 合并批次

    @GetMapping("/runs")
    @RequirePermission({"fin:consolidation:read"})
    public ApiResponse<ConsolidationRunPage> runs(@RequestParam(required = false) String periodNo,
                                                  @RequestParam(required = false) String status) {
        return ApiResponse.ok(consolidationService.runs(periodNo, status));
    }

    /**
     * 执行相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/runs/{runId}")
    @RequirePermission({"fin:consolidation:read"})
    public ApiResponse<ConsolidationRun> run(@PathVariable String runId) {
        return ApiResponse.ok(consolidationService.run(runId));
    }

    @PostMapping("/runs")
    @RequirePermission({"fin:consolidation:run"})
    public ApiResponse<ConsolidationRun> runConsolidation(
            @Valid @RequestBody ConsolidationRunRequest request) {
        return ApiResponse.ok(consolidationService.runConsolidation(request));
    }
}
