package com.fenglin.cloud.gateway;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.ResolvableType;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import com.fenglin.cloud.gateway.config.EntitlementProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 权益白名单配置回归：application.yml 中带「/」的路由前缀必须用 [] 包裹才能绑定到
 * Map&lt;String,List&lt;String&gt;&gt;，否则权益裁剪会静默失效；绑定后按最长前缀命中，
 * 行业垂直单元（/api/cln、/api/edu、/api/fin/medical、/api/scm/tms、/api/scm/freight）
 * 覆盖同域通用前缀，且不误拦相邻路径。
 */
class EntitlementRoutesConfigTest {

    @Test
    void applicationYamlBindsVerticalEntitlementRoutes() throws Exception {
        List<PropertySource<?>> sources =
                new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"));
        ResolvableType routesType = ResolvableType.forClassWithGenerics(Map.class,
                ResolvableType.forClass(String.class),
                ResolvableType.forClassWithGenerics(List.class, String.class));
        Map<String, List<String>> routes = new Binder(ConfigurationPropertySources.from(sources))
                .bind("fl.gateway.entitlement.routes",
                        Bindable.<Map<String, List<String>>>of(routesType))
                .orElseGet(Map::of);

        assertThat(routes).containsKeys("/api/expense", "/api/fin", "/api/scm",
                "/api/cln", "/api/edu", "/api/fin/medical", "/api/scm/tms", "/api/scm/freight");

        EntitlementProperties properties = new EntitlementProperties();
        properties.setRoutes(new LinkedHashMap<>(routes));

        // 行业垂直前缀优先于同域通用前缀
        assertThat(properties.requiredUnits("/api/cln/patients"))
                .containsExactly("CLN-V01", "CLN-V02a", "CLN-V02b", "CLN-V03");
        assertThat(properties.requiredUnits("/api/fin/medical/charges"))
                .containsExactly("FIN-V01a", "FIN-V01b");
        assertThat(properties.requiredUnits("/api/edu/admissions"))
                .containsExactly("EDU-ADM", "EDU-STU", "EDU-ACA");
        assertThat(properties.requiredUnits("/api/scm/tms/orders"))
                .containsExactly("SCM-TMS-01", "SCM-TMS-02", "SCM-TMS-03");
        assertThat(properties.requiredUnits("/api/scm/freight/reconcile"))
                .containsExactly("SCM-TMS-04");

        // 同域非垂直路径回落通用单元，不被垂直白名单误拦
        assertThat(properties.requiredUnits("/api/fin/vouchers")).contains("P0-4").doesNotContain("FIN-V01a");
        assertThat(properties.requiredUnits("/api/scm/purchase/orders")).contains("P1-8")
                .doesNotContain("SCM-TMS-01");

        // 平台能力路由：统一搜索不受单元裁剪门禁（历史缺口：未配置导致网关不注入单元头，
        // /api/search 经网关稳定 0 行）
        List<String> platformPaths = new Binder(ConfigurationPropertySources.from(sources))
                .bind("fl.gateway.entitlement.platform-paths", Bindable.listOf(String.class))
                .orElseGet(List::of);
        assertThat(platformPaths).contains("/api/search");
        properties.setPlatformPaths(platformPaths);
        assertThat(properties.isPlatformPath("/api/search")).isTrue();
        assertThat(properties.isPlatformPath("/api/search/suggest")).isTrue();
        assertThat(properties.isPlatformPath("/api/searchx")).isFalse();
        assertThat(properties.requiredUnits("/api/search")).isEmpty();
    }

    @Test
    void verticalPrefixesDoNotMatchLookalikePaths() {
        EntitlementProperties properties = new EntitlementProperties();
        properties.setRoutes(new LinkedHashMap<>(Map.of(
                "/api/cln", List.of("CLN-V01"),
                "/api/edu", List.of("EDU-ADM"),
                "/api/fin", List.of("P0-4"),
                "/api/fin/medical", List.of("FIN-V01a"),
                "/api/scm", List.of("P1-8"),
                "/api/scm/tms", List.of("SCM-TMS-01"))));

        // 前缀相似但不同路径不得命中垂直白名单，也不得被整体误拦
        assertThat(properties.requiredUnits("/api/clnx")).isEmpty();
        assertThat(properties.requiredUnits("/api/edu-portal")).isEmpty();
        assertThat(properties.requiredUnits("/api/fin/medicalx")).containsExactly("P0-4");
        assertThat(properties.requiredUnits("/api/scm/tmsx")).containsExactly("P1-8");
        // 末尾「/」与无「/」等价
        assertThat(properties.requiredUnits("/api/cln/")).containsExactly("CLN-V01");
        assertThat(properties.requiredUnits("/api/fin/medical/")).containsExactly("FIN-V01a");
    }
}
