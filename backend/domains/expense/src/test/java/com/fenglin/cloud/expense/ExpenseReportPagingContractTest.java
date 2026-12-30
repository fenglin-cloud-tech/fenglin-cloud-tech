package com.fenglin.cloud.expense;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 门禁 3 契约断言：OpenAPI 里 /api/expense/reports 必须是分页契约，
 * 且与实现返回的字段一一对应（items/total/page/size/pages、size 上限 100、默认 20）。
 * 运行期字段由 {@link ExpenseIsolationTest#reportsArePagedWithContractFields()} 冒烟覆盖。
 */
class ExpenseReportPagingContractTest {

    private static final Path CONTRACT = Path.of("..", "..", "..", "ecosystem", "contracts",
            "openapi", "expense.yaml");

    @Test
    void reportsEndpointDocumentedAsPagedList() throws Exception {
        assertTrue(Files.exists(CONTRACT), "缺少契约文件：" + CONTRACT.toAbsolutePath());
        String yaml = Files.readString(CONTRACT, StandardCharsets.UTF_8);
        String section = reportsSection(yaml);

        assertTrue(section.contains("page"), "契约缺少 page 参数");
        assertTrue(section.contains("size"), "契约缺少 size 参数");
        assertTrue(section.contains("default: 20"), "契约未声明默认页大小 20");
        assertTrue(section.contains("maximum: 100"), "契约未声明页大小上限 100");
        assertTrue(section.contains("ExpenseReportPage"), "契约未引用分页响应模型");

        assertTrue(yaml.contains("ExpenseReportPage:"), "契约缺少 ExpenseReportPage 模型");
        String model = yaml.substring(yaml.indexOf("ExpenseReportPage:"));
        for (String field : new String[]{"items", "total", "page", "size", "pages"}) {
            assertTrue(model.contains(field + ":"), "分页模型缺少字段：" + field);
        }
    }

    private static String reportsSection(String yaml) {
        int start = yaml.indexOf("/api/expense/reports:");
        assertTrue(start >= 0, "契约缺少 /api/expense/reports");
        int next = yaml.indexOf("\n  /api/expense/", start + 10);
        return next < 0 ? yaml.substring(start) : yaml.substring(start, next);
    }
}
