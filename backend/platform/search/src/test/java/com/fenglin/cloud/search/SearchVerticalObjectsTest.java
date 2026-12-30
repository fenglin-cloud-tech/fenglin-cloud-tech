package com.fenglin.cloud.search;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static com.fenglin.cloud.search.SearchTestSupport.as;
import static com.fenglin.cloud.search.SearchTestSupport.event;
import static com.fenglin.cloud.search.SearchTestSupport.upsert;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 垂直对象索引（P46 缺口补齐）：cln 患者/挂号、edu 学生/班级、scm 运单、crm POS 订单。
 *
 * <p>验证：6 类对象可检索/可联想；四层 ACL（租户、单元、数据范围、权限码）逐层过滤；
 * 跨租户隔离；分页与空结果；事件投影（created/updated/deleted）真实落索引。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:search_vertical;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class SearchVerticalObjectsTest {

    private static final String TENANT = "tnt_v";
    private static final String OTHER_TENANT = "tnt_w";
    private static final String UNITS = "CLN-V01,CLN-V02a,EDU-STU,EDU-ACA,SCM-TMS-01,CRM-V01";
    private static final String PERMS = "search:read,cln:patient:read,cln:registration:read,"
            + "edu:student:read,edu:academic:read,scm:tms:order:read,crm:pos:read";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void allSixVerticalObjectsAreSearchableAndSuggestable() throws Exception {
        seedVerticalDocuments();

        // 患者：姓名命中
        mockMvc.perform(as(get("/api/search").param("q", "MRN0001"), TENANT, "u_v", UNITS, "ALL",
                        "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].docId").value("cln.patient:pat_v_001"))
                .andExpect(jsonPath("$.data.items[0].type").value("cln.patient"));

        // 挂号：挂号单号命中
        mockMvc.perform(as(get("/api/search").param("q", "GH20261221001"), TENANT, "u_v", UNITS,
                        "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].type").value("cln.registration"));

        // 学生：学号命中
        mockMvc.perform(as(get("/api/search").param("q", "2026010001"), TENANT, "u_v", UNITS,
                        "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].type").value("edu.student"));

        // 班级：班级名命中
        mockMvc.perform(as(get("/api/search").param("q", "CLS2026001"), TENANT, "u_v", UNITS,
                        "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].type").value("edu.class"));

        // 运单：运单号命中
        mockMvc.perform(as(get("/api/search").param("q", "YD20261221001"), TENANT, "u_v", UNITS,
                        "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].type").value("scm.waybill"));

        // POS 订单：订单号命中
        mockMvc.perform(as(get("/api/search").param("q", "POS20261221001"), TENANT, "u_v", UNITS,
                        "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].type").value("crm.pos_order"));

        // 联想：患者姓名前缀
        mockMvc.perform(as(get("/api/search/suggest").param("q", "张").param("limit", "10"),
                        TENANT, "u_v", UNITS, "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].text").value("张伟"))
                .andExpect(jsonPath("$.data.items[0].type").value("cln.patient"));

        // 联想：班级前缀
        mockMvc.perform(as(get("/api/search/suggest").param("q", "2026 级大数据").param("limit", "10"),
                        TENANT, "u_v", UNITS, "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].type").value("edu.class"));
    }

    @Test
    void permissionUnitAndTenantLayersFilterVerticals() throws Exception {
        seedVerticalDocuments();

        // 权限码缺失：看不到患者，但学生仍可见
        mockMvc.perform(as(get("/api/search").param("q", "MRN0001"), TENANT, "u_v", UNITS, "ALL",
                        "/", "search:read", "edu:student:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(as(get("/api/search").param("q", "2026010001"), TENANT, "u_v", UNITS,
                        "ALL", "/", "search:read", "edu:student:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // 单元未订阅：只给 EDU-STU，运单不可见
        mockMvc.perform(as(get("/api/search").param("q", "YD20261221001"), TENANT, "u_v",
                        "EDU-STU", "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        // 单元 A 不能借权限看到单元 B 的对象
        mockMvc.perform(as(get("/api/search").param("q", "POS20261221001"), TENANT, "u_v",
                        "CLN-V01", "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        // 跨租户：同关键词换租户为 0
        mockMvc.perform(as(get("/api/search").param("q", "MRN0001"), OTHER_TENANT, "u_v", UNITS,
                        "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        // 数据范围 SELF：ownerId 非本人则不可见
        mockMvc.perform(as(get("/api/search").param("q", "MRN0001"), TENANT, "u_v", UNITS, "SELF",
                        "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(as(get("/api/search").param("q", "MRN0001"), TENANT, "u_pat", UNITS, "SELF",
                        "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void verticalSearchSupportsPagingAndEmptyResult() throws Exception {
        seedVerticalDocuments();

        mockMvc.perform(as(get("/api/search").param("q", "垂直对象").param("page", "1")
                                .param("size", "4"), TENANT, "u_v", UNITS, "ALL", "/",
                        PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(6))
                .andExpect(jsonPath("$.data.items.length()").value(4))
                .andExpect(jsonPath("$.data.page.page").value(1))
                .andExpect(jsonPath("$.data.page.size").value(4))
                .andExpect(jsonPath("$.data.page.total").value(6));

        mockMvc.perform(as(get("/api/search").param("q", "垂直对象").param("page", "2")
                                .param("size", "4"), TENANT, "u_v", UNITS, "ALL", "/",
                        PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(6))
                .andExpect(jsonPath("$.data.items.length()").value(2));

        mockMvc.perform(as(get("/api/search").param("q", "完全不存在的关键词"), TENANT, "u_v", UNITS,
                        "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void indexEventsProjectAndDeleteVerticalDocument() throws Exception {
        String docId = "edu.student:stu_event_001";
        mockMvc.perform(event(post("/internal/events"), TENANT, SearchVerticalEvents.UPDATED)
                        .content(envelope("evt_vertical_created", SearchVerticalEvents.UPDATED,
                                "edu.student", docId, "事件索引学生 垂直对象", "EDU-STU",
                                "edu:student:read", "u_v", 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));

        mockMvc.perform(as(get("/api/search").param("q", "事件索引学生"), TENANT, "u_v", UNITS,
                        "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].docId").value(docId));

        // 删除墓碑：随后的 deleted 事件让文档不可见
        mockMvc.perform(event(post("/internal/events"), TENANT, SearchVerticalEvents.DELETED)
                        .content(envelope("evt_vertical_deleted", SearchVerticalEvents.DELETED,
                                "edu.student", docId, "事件索引学生 垂直对象", "EDU-STU",
                                "edu:student:read", "u_v", 2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));

        mockMvc.perform(as(get("/api/search").param("q", "事件索引学生"), TENANT, "u_v", UNITS,
                        "ALL", "/", PERMS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    // ---------------------------------------------------------------- 数据构造

    private static final class SearchVerticalEvents {
        static final String UPDATED = "fl.search.document.updated.v1";
        static final String DELETED = "fl.search.document.deleted.v1";
    }

    private void seedVerticalDocuments() throws Exception {
        index("cln.patient", "cln.patient:pat_v_001", "张伟", "MRN0001",
                "垂直对象 患者 张伟 病历号 MRN0001", "CLN-V01", "cln:patient:read", "u_pat", 2);
        index("cln.registration", "cln.registration:reg_v_001", "挂号 GH20261221001",
                "张伟 · 2026-12-21 · dep_inner",
                "垂直对象 挂号 GH20261221001 科室 dep_inner", "CLN-V02a",
                "cln:registration:read", "u_pat", 1);
        index("edu.student", "edu.student:stu_v_001", "李同学", "2026010001 · 大数据技术",
                "垂直对象 学号 2026010001 专业 大数据技术", "EDU-STU", "edu:student:read",
                "u_stu", 1);
        index("edu.class", "edu.class:cls_v_001", "2026 级大数据技术 1 班", "CLS2026001 · 2026-2027-1",
                "垂直对象 班级 CLS2026001 教师 李老师", "EDU-ACA", "edu:academic:read",
                "u_stu", 1);
        index("scm.waybill", "scm.waybill:way_v_001", "YD20261221001", "杭州云启科技 · 上海→苏州",
                "垂直对象 运单 YD20261221001 上海 苏州 冷链", "SCM-TMS-01",
                "scm:tms:order:read", "u_tms", 3);
        index("crm.pos_order", "crm.pos_order:pos_v_001", "POS20261221001",
                "浦东门店 · 128.00 CNY", "垂直对象 POS 订单 POS20261221001 会员 王女士",
                "CRM-V01", "crm:pos:read", "u_pos", 1);
    }

    private void index(String type, String docId, String title, String summary, String body,
                       String unit, String permission, String owner, int version) throws Exception {
        String payload = """
                {
                  "tenantId": "%s",
                  "type": "%s",
                  "docId": "%s",
                  "title": "%s",
                  "summary": "%s",
                  "body": "%s",
                  "unitCode": "%s",
                  "permissionCode": "%s",
                  "ownerId": "%s",
                  "orgPath": "/",
                  "status": "ACTIVE",
                  "url": "/apps/%s",
                  "version": %d,
                  "updatedAt": "2026-12-21T02:00:00Z"
                }
                """.formatted(TENANT, type, docId, title, summary, body, unit, permission, owner,
                type, version);
        mockMvc.perform(upsert(TENANT, type, docId, "idem-vertical-" + docId, payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.indexed").value(true));
    }

    private String envelope(String eventId, String eventType, String type, String docId,
                            String title, String unit, String permission, String owner,
                            int version) {
        return """
                {
                  "eventId": "%s",
                  "eventType": "%s",
                  "schemaVersion": 1,
                  "source": "fl-biz-edu",
                  "tenantId": "%s",
                  "actorId": "%s",
                  "actorName": "索引测试",
                  "clientId": "c_test",
                  "requestId": "req_%s",
                  "occurredAt": "%s",
                  "payload": {
                    "type": "%s",
                    "docId": "%s",
                    "title": "%s",
                    "summary": "事件方式写入",
                    "body": "事件索引 垂直对象",
                    "unitCode": "%s",
                    "permissionCode": "%s",
                    "ownerId": "%s",
                    "orgPath": "/",
                    "status": "ACTIVE",
                    "url": "/apps/edu",
                    "version": %d,
                    "updatedAt": "%s"
                  }
                }
                """.formatted(eventId, eventType, TENANT, owner, eventId, Instant.now(),
                type, docId, title, unit, permission, owner, version, Instant.now());
    }
}
