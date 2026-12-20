package com.fenglin.cloud.tenant.suite;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 套件内容包加载：真实 content（industry-suites 7 个套件）与多版本测试包。
 */
class SuiteCatalogLoaderTest {

    @Test
    void loadsRealIndustryContent() {
        Path dir = Path.of("../../industry-suites");
        assertThat(Files.isDirectory(dir)).as("行业套件内容目录应存在").isTrue();
        SuiteCatalog catalog = new SuiteCatalog();
        SuiteCatalogLoader loader = new SuiteCatalogLoader(dir.toString(), catalog,
                mock(SuiteRegistryRepository.class));

        assertThat(loader.reload()).isEqualTo(7);
        // 内容包 v3：首发 7 套（教育/医疗/物流移入 _candidates，不参与加载）
        assertThat(catalog.suiteCodes()).containsExactlyInAnyOrder("construction", "distribution",
                "holding-group", "manufacturing", "process-manufacturing",
                "professional-services", "retail-chain");

        SuiteDefinition manufacturing = catalog.latest("manufacturing").orElseThrow();
        assertThat(manufacturing.version()).isEqualTo("1.0.0");
        // 内容包未声明 industry_code，加载器按设计 01 §3.3 映射为行业编码
        assertThat(manufacturing.industryCode()).isEqualTo("MANUFACTURING_DISCRETE");
        assertThat(manufacturing.units()).hasSize(34);
        assertThat(manufacturing.requiredUnitCodes()).hasSize(24);
        assertThat(manufacturing.checksum()).hasSize(64);
        assertThat(manufacturing.menus()).isNotEmpty();
        assertThat(manufacturing.roles()).isNotEmpty();
        assertThat(manufacturing.kpis()).isNotEmpty();
        assertThat(manufacturing.masterData()).isNotEmpty();
        assertThat(manufacturing.featureFlags()).isNotEmpty();

        SuiteDefinition.Unit bom = manufacturing.unit("P2-01");
        assertThat(bom).isNotNull();
        assertThat(bom.appIds()).containsExactly("fl-mom-bom");
        assertThat(bom.officialCode()).isEqualTo("MOM-05");
        assertThat(bom.required()).isTrue();

        SuiteDefinition.Unit optional = manufacturing.unit("P1-10");
        assertThat(optional).isNotNull();
        assertThat(optional.required()).isFalse();
        assertThat(optional.defaultEnabled()).isFalse();
        assertThat(optional.appIds()).containsExactly("fl-crm-account");

        SuiteCatalog.UnitMatrix matrix = catalog.matrix(List.of("manufacturing",
                "retail-chain"));
        assertThat(matrix.suites()).hasSize(2);
        assertThat(matrix.units()).isNotEmpty();
        assertThat(matrix.units().stream()
                .filter(row -> row.unitCode().equals("P2-01"))
                .findFirst().orElseThrow().suites())
                .containsEntry("manufacturing", "REQUIRED")
                .containsEntry("retail-chain", "NONE");
    }

    @Test
    void loadsVersionedFixtureAndKeepsLatest() {
        Path dir = Path.of("src/test/resources/industry-suites");
        SuiteCatalog catalog = new SuiteCatalog();
        SuiteCatalogLoader loader = new SuiteCatalogLoader(dir.toString(), catalog,
                mock(SuiteRegistryRepository.class));

        assertThat(loader.reload()).isEqualTo(2);
        assertThat(catalog.versionsOf("test-suite")).hasSize(2);
        assertThat(catalog.latest("test-suite").orElseThrow().version()).isEqualTo("1.1.0");
        assertThat(catalog.find("test-suite", "1.0.0")).isPresent();
        assertThat(catalog.find("test-suite", "1.0.0").orElseThrow().units())
                .extracting(SuiteDefinition.Unit::unitCode)
                .containsExactly("P0-1", "P1-3", "P1-5");
        assertThat(catalog.find("test-suite", "1.0.0").orElseThrow().roles())
                .filteredOn(role -> role.roleCode().equals("TEST_AR_CLERK"))
                .singleElement()
                .satisfies(role -> {
                    assertThat(role.roleType()).isEqualTo("TENANT");
                    assertThat(role.permissions()).contains("fin:ar:write");
                });
        assertThat(catalog.find("test-suite", "1.1.0").orElseThrow().featureFlags())
                .extracting(SuiteDefinition.FeatureFlag::flagKey)
                .contains("test.expense.autoAudit");
    }
}
