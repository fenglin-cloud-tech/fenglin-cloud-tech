package com.fenglin.cloud.tenant;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.tenant.TenantRepository.SuiteRow;
import com.fenglin.cloud.tenant.TenantRepository.SuiteUnitRow;
import com.fenglin.cloud.tenant.TenantRepository.SuiteVersionRow;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 套件目录：平台级只读视图；版本发布后不可变。
 */
@Service
public class SuiteCatalogService {

    private final TenantRepository repository;

    public SuiteCatalogService(TenantRepository repository) {
        this.repository = repository;
    }

    public List<TenantDtos.SuiteSummary> list(String industryCode, String status, String keyword) {
        return repository.listSuites(industryCode, status, keyword).stream()
                .map(this::summary).toList();
    }

    public TenantDtos.SuiteDetail detail(String suiteCode, String version) {
        SuiteRow suite = repository.findSuite(suiteCode)
                .orElseThrow(() -> TenantErrors.notFound("套件不存在：" + suiteCode));
        SuiteVersionRow resolved = resolveVersion(suite, version);
        List<TenantDtos.SuiteUnitView> units = repository
                .suiteUnits(suiteCode, resolved.version()).stream()
                .map(unit -> new TenantDtos.SuiteUnitView(unit.unitCode(), appIds(unit.appIds()),
                        unit.required(), unit.defaultEnabled(), unit.configJson()))
                .toList();
        List<TenantDtos.FeatureFlagView> flags = repository
                .suiteFlags(suiteCode, resolved.version()).stream()
                .map(flag -> new TenantDtos.FeatureFlagView(flag.flagKey(), flag.defaultValue(),
                        flag.valueType(), flag.unitCode()))
                .toList();
        return new TenantDtos.SuiteDetail(suite.suiteCode(), suite.suiteName(), suite.industryCode(),
                suite.status(), suite.latestVersion(), suite.description(), suite.vendor(),
                resolved.version(), resolved.checksum(), iso(resolved), units, flags);
    }

    public SuiteVersionRow requirePublished(String suiteCode, String version) {
        SuiteRow suite = repository.findSuite(suiteCode)
                .orElseThrow(() -> TenantErrors.notFound("套件不存在：" + suiteCode));
        SuiteVersionRow resolved = resolveVersion(suite, version);
        if (!"PUBLISHED".equals(resolved.status())) {
            throw TenantErrors.versionUnavailable("套件版本不可用：" + suiteCode + " " + resolved.version());
        }
        return resolved;
    }

    public List<String> requiredUnits(String suiteCode, String version) {
        SuiteVersionRow resolved = requirePublished(suiteCode, version);
        return repository.suiteUnits(suiteCode, resolved.version()).stream()
                .filter(SuiteUnitRow::required).map(SuiteUnitRow::unitCode).toList();
    }

    public List<SuiteUnitRow> units(String suiteCode, String version) {
        return repository.suiteUnits(suiteCode, version);
    }

    public List<TenantRepository.SuiteFlagRow> flags(String suiteCode, String version) {
        return repository.suiteFlags(suiteCode, version);
    }

    private SuiteVersionRow resolveVersion(SuiteRow suite, String version) {
        String target = version == null || version.isBlank() ? suite.latestVersion() : version;
        if (target == null) {
            throw TenantErrors.versionUnavailable("套件尚无发布版本：" + suite.suiteCode());
        }
        return repository.findSuiteVersion(suite.suiteCode(), target)
                .orElseThrow(() -> TenantErrors.notFound("套件版本不存在：" + suite.suiteCode() + " " + target));
    }

    private TenantDtos.SuiteSummary summary(SuiteRow row) {
        return new TenantDtos.SuiteSummary(row.suiteCode(), row.suiteName(), row.industryCode(),
                row.status(), row.latestVersion(), row.description(), row.vendor());
    }

    private static List<String> appIds(String json) {
        List<String> result = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return result;
        }
        String trimmed = json.trim();
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            for (String part : trimmed.substring(1, trimmed.length() - 1).split(",")) {
                String value = part.trim().replace("\"", "");
                if (!value.isBlank()) {
                    result.add(value);
                }
            }
        }
        return result;
    }

    private static String iso(SuiteVersionRow row) {
        return row.publishedAt() == null ? null : row.publishedAt().toString();
    }
}
