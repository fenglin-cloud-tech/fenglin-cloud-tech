package com.fenglin.cloud.suite.api;

import java.util.ArrayList;
import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.MarketEntryPage;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.MarketEntryView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.PageInfo;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ReviewRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ReviewTaskView;
import com.fenglin.cloud.suite.market.MarketRepository;
import com.fenglin.cloud.suite.market.ReviewService;

/**
 * 套件市场与评审 API（contracts/suite-factory.openapi.yaml · Market）。
 */
@Tag(name = "行业套件 · SuiteMarket")
@RestController
@RequestMapping({"/api/v1/admin/suite-market", "/api/admin/suite-market"})
public class SuiteMarketController {

    private final MarketRepository repository;
    private final ReviewService reviewService;
    private final SuitePathGuard guard;

    public SuiteMarketController(MarketRepository repository, ReviewService reviewService,
                                 SuitePathGuard guard) {
        this.repository = repository;
        this.reviewService = reviewService;
        this.guard = guard;
    }

    @GetMapping("/entries")
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<MarketEntryPage> list(@RequestParam(required = false) String industryCode,
                                             @RequestParam(required = false) String pricing,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        int currentPage = Math.max(1, parseInt(page, 1));
        int pageSize = Math.min(100, Math.max(1, parseInt(size, 20)));
        List<MarketEntryView> entries = new ArrayList<>();
        for (MarketRepository.EntryRow row : repository.listEntries(industryCode, pricing)) {
            entries.add(new MarketEntryView(row.entryId(), row.suiteCode(), row.version(),
                    row.title(), row.industryCode(), row.pricing(), row.certified(),
                    row.installCount(), row.rating(), row.status(),
                    row.listedAt() == null ? null : row.listedAt().toString()));
        }
        int total = entries.size();
        int from = Math.min((currentPage - 1) * pageSize, total);
        int to = Math.min(from + pageSize, total);
        return ApiResponse.ok(new MarketEntryPage(new ArrayList<>(entries.subList(from, to)),
                new PageInfo(currentPage, pageSize, total)));
    }

    @PostMapping("/entries/{entryId}/reviews")
    @RequirePermission({"admin.suite.review"})
    public ApiResponse<ReviewTaskView> review(@PathVariable String entryId,
                                              @RequestHeader("Idempotency-Key") String idempotencyKey,
                                              @Valid @RequestBody ReviewRequest request) {
        guard.idempotencyKey(idempotencyKey);
        if (request == null) {
            throw SuiteFactoryErrors.reviewForbidden("评审请求体不能为空");
        }
        return ApiResponse.ok(reviewService.submit(entryId, request));
    }

    private static int parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw SuiteFactoryErrors.manifestInvalid("分页参数必须是整数：" + value);
        }
    }
}
