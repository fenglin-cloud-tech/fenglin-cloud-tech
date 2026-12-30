package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.createTask;
import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static com.fenglin.cloud.oac.OacTestSupport.updateTaskStatus;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 任务：列表范围、状态流转合法性、评论与改派事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_task;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OacTaskFlowTest {

    private static String createdTaskId;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void listScopesPersonalAndTeamTasks() throws Exception {
        JsonNode page = read(mockMvc, get("/api/oac/tasks"), null);
        assertEquals(9, page.path("total").asInt());
        assertEquals(3, page.path("statusCounts").path("TODO").asInt());
        assertEquals(3, page.path("statusCounts").path("IN_PROGRESS").asInt());
        assertEquals(3, page.path("statusCounts").path("DONE").asInt());
        assertEquals(1, page.path("statusCounts").path("CANCELLED").asInt());

        JsonNode mine = read(mockMvc, get("/api/oac/tasks?assigneeId=u_zhangsan"), null);
        assertEquals(6, mine.path("total").asInt());

        JsonNode team = read(mockMvc, get("/api/oac/tasks?taskType=TEAM"), null);
        assertEquals(7, team.path("total").asInt());
    }

    @Test
    @Order(2)
    void taskStatusMachineAndCompletion() throws Exception {
        JsonNode created = createTask(mockMvc, "对接协同办公任务视图", "u_zhangsan", "2026-12-26");
        createdTaskId = created.path("id").asText();
        assertEquals("TODO", created.path("status").asText());
        assertEquals("待处理", created.path("statusLabel").asText());
        assertEquals(1, countEvents());

        JsonNode started = updateTaskStatus(mockMvc, createdTaskId, "IN_PROGRESS");
        assertEquals("IN_PROGRESS", started.path("status").asText());

        JsonNode review = updateTaskStatus(mockMvc, createdTaskId, "REVIEW");
        assertEquals("REVIEW", review.path("status").asText());
        assertEquals("待验收", review.path("statusLabel").asText());

        JsonNode rejected = updateTaskStatus(mockMvc, createdTaskId, "IN_PROGRESS");
        assertEquals("IN_PROGRESS", rejected.path("status").asText());

        updateTaskStatus(mockMvc, createdTaskId, "REVIEW");
        JsonNode done = updateTaskStatus(mockMvc, createdTaskId, "DONE");
        assertEquals("DONE", done.path("status").asText());
        assertFalse(done.path("completedAt").asText().isBlank());

        expectError(mockMvc, put("/api/oac/tasks/" + createdTaskId),
                "{\"status\":\"TODO\"}", 409);
        expectError(mockMvc, put("/api/oac/tasks/" + createdTaskId),
                "{\"status\":\"BLOCKED\"}", 400);
        assertEquals(1, countEvents(), "状态流转不重复发布指派事件");
    }

    @Test
    @Order(3)
    void commentsAreAppendedAndListed() throws Exception {
        JsonNode before = read(mockMvc, get("/api/oac/tasks/task_demo_001/comments"), null);
        int size = before.size();

        JsonNode comment = read(mockMvc, post("/api/oac/tasks/task_demo_001/comments"),
                "{\"content\":\"已补充跨租户隔离用例。\"}");
        assertEquals("u_zhangsan", comment.path("authorId").asText());

        JsonNode after = read(mockMvc, get("/api/oac/tasks/task_demo_001/comments"), null);
        assertEquals(size + 1, after.size());

        JsonNode detail = read(mockMvc, get("/api/oac/tasks/task_demo_001"), null);
        assertEquals(size + 1, detail.path("comments").size());

        expectError(mockMvc, post("/api/oac/tasks/task_demo_001/comments"),
                "{\"content\":\"\"}", 400);
    }

    @Test
    @Order(4)
    void reassignmentPublishesNewEventOnlyWhenAssigneeChanges() throws Exception {
        read(mockMvc, put("/api/oac/tasks/" + createdTaskId),
                "{\"title\":\"对接协同办公任务视图（修订）\"}");
        assertEquals(1, countEvents(), "仅修改标题不得重复发布指派事件");

        JsonNode reassigned = read(mockMvc, put("/api/oac/tasks/" + createdTaskId),
                "{\"assigneeId\":\"u_tadmin\",\"assigneeName\":\"租户管理员\"}");
        assertEquals("u_tadmin", reassigned.path("assigneeId").asText());
        assertEquals(2, countEvents());
    }

    @Test
    @Order(5)
    void permissionsAndPersonalTaskVisibility() throws Exception {
        expectError(mockMvc, "tnt_demo", "u_reader", "EMPLOYEE", OacTestSupport.READ_ONLY,
                post("/api/oac/tasks"), """
                        {"title":"只读用户创建任务","taskType":"TEAM","assigneeId":"u_reader"}
                        """, 403);

        JsonNode personal = read(mockMvc, post("/api/oac/tasks"), """
                {"title":"个人待办：整理会议纪要","taskType":"PERSONAL","assigneeId":"u_zhangsan",
                 "assigneeName":"张三","priority":"LOW","dueDate":"2026-12-29"}
                """);
        assertEquals("PERSONAL", personal.path("taskType").asText());

        expectError(mockMvc, "tnt_demo", "u_writer", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS,
                get("/api/oac/tasks/" + personal.path("id").asText()), null, 403);
    }

    private int countEvents() {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, OacTopics.TASK_ASSIGNED);
        return value == null ? 0 : value;
    }
}
