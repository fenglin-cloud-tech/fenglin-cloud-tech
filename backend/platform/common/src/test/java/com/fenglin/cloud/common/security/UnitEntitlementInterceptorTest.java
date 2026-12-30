package com.fenglin.cloud.common.security;

import java.util.Map;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 单元权益拦截：网关注入 X-FL-Units 后，未订阅单元返回 403 + FL110602。
 */
class UnitEntitlementInterceptorTest {

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ProbeController())
            .addInterceptors(new UnitEntitlementInterceptor())
            .build();

    @Test
    void missingHeaderKeepsBackwardCompatibility() throws Exception {
        mockMvc.perform(get("/probe/mom"))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsWhenAnyRequiredUnitMissing() throws Exception {
        mockMvc.perform(get("/probe/mom").header(UnitEntitlementInterceptor.UNITS_HEADER,
                        "P2-01,P2-03"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL110602"))
                .andExpect(jsonPath("$.data.requiredUnits").value(
                        Matchers.contains("P2-01", "P2-02")));
    }

    @Test
    void allowsWhenAllRequiredUnitsPresent() throws Exception {
        mockMvc.perform(get("/probe/mom").header(UnitEntitlementInterceptor.UNITS_HEADER,
                        "P2-01,P2-02,P1-3"))
                .andExpect(status().isOk());
    }

    @Test
    void anySemanticsAllowsSingleMatch() throws Exception {
        mockMvc.perform(get("/probe/fin").header(UnitEntitlementInterceptor.UNITS_HEADER,
                        "P1-3"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/probe/fin").header(UnitEntitlementInterceptor.UNITS_HEADER,
                        "P0-1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL110602"));
    }

    @RestController
    static class ProbeController {

        @GetMapping(value = "/probe/mom", produces = MediaType.APPLICATION_JSON_VALUE)
        @RequireUnit({"P2-01", "P2-02"})
        Map<String, Object> mom() {
            return Map.of("ok", true);
        }

        @GetMapping(value = "/probe/fin", produces = MediaType.APPLICATION_JSON_VALUE)
        @RequireUnit(value = {"P1-3", "P1-4"}, any = true)
        Map<String, Object> fin() {
            return Map.of("ok", true);
        }
    }
}
