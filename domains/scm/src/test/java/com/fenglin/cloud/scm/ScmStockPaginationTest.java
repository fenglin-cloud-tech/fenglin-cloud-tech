package com.fenglin.cloud.scm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Timestamp;
import java.time.Instant;

import static com.fenglin.cloud.scm.ScmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 缺陷 D3 回归：{@code GET /api/scm/stocks} 必须落实 page/size。
 *
 * <p>压测现象：2,000 行库存一次性返回 831 KB，page/size 被忽略。修复后默认 20 条、
 * 上限 100 条，返回 total 与 pages，既有 warehouseId/materialId/keyword 筛选保持不变。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_stock_page;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmStockPaginationTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_scm_page";
    private static final String[] PERMS = ScmTestSupport.ALL_PERMISSIONS.split(",");
    private static final int INSERTED = 45;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM scm_stock WHERE id LIKE 'stock_page_%'");
    }

    @Test
    void defaultPageSizeAndTotalAreApplied() throws Exception {
        int seedRows = countAll();
        insertRows();

        mockMvc.perform(as(get("/api/scm/stocks"), TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(20))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.total").value(seedRows + INSERTED))
                .andExpect(jsonPath("$.data.pages")
                        .value((int) Math.ceil((seedRows + INSERTED) / 20.0)));
    }

    @Test
    void explicitPageReturnsOnlyRequestedSlice() throws Exception {
        insertRows();
        mockMvc.perform(as(get("/api/scm/stocks?page=3&size=5"), TENANT, USER, "WAREHOUSE_KEEPER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(5))
                .andExpect(jsonPath("$.data.page").value(3))
                .andExpect(jsonPath("$.data.size").value(5));
    }

    @Test
    void filtersStillApplyWithPagination() throws Exception {
        insertRows();
        String body = mockMvc.perform(as(get("/api/scm/stocks?warehouseId=wh_demo_001"
                                + "&materialId=mat_demo_001&keyword=SKU-RAW-001&size=100"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.size").value(100))
                .andReturn().getResponse().getContentAsString();
        var data = new ObjectMapper().readTree(body).path("data");
        assertTrue(data.path("total").asInt() >= INSERTED);
        for (var item : data.path("items")) {
            assertTrue("SKU-RAW-001".equals(item.path("materialCode").asText()),
                    "筛选结果混入其他物料：" + item);
            assertTrue("mat_demo_001".equals(item.path("materialId").asText()));
        }
    }

    @Test
    void sizeAboveLimitIsRejected() throws Exception {
        mockMvc.perform(as(get("/api/scm/stocks?size=101"), TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL100400"));
        mockMvc.perform(as(get("/api/scm/stocks?page=0"), TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isBadRequest());
    }

    private void insertRows() {
        Timestamp now = Timestamp.from(Instant.now());
        for (int index = 0; index < INSERTED; index++) {
            jdbc.update("""
                    INSERT INTO scm_stock (id, tenant_id, warehouse_id, location_id, material_id,
                        material_code, material_name, unit, batch_no, quantity, reserved_quantity,
                        avg_cost, created_at, updated_at)
                    VALUES (?, ?, 'wh_demo_001', 'loc_demo_101', 'mat_demo_001', 'SKU-RAW-001',
                        '冷轧钢板', '张', ?, 10.0000, 0.0000, 12.5000, ?, ?)
                    """, String.format("stock_page_%03d", index), TENANT,
                    String.format("PGB-%02d", index), now, now);
        }
    }

    private int countAll() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM scm_stock WHERE tenant_id = ?", Integer.class, TENANT);
        int rows = count == null ? 0 : count;
        assertTrue(rows >= 0);
        return rows;
    }
}
