package com.fenglin.talent;

import com.fenglin.common.test.EmbeddedPostgresSupport;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TAL-11：候选人标签字典迁移与幂等回填验证（真实 PostgreSQL，无需 Docker）。
 *
 * <p>先迁移到 V2_0_8（建表 + 平台内置字典），写入带 jsonb 标签的候选人，
 * 再迁移 V2_0_9（回填 + 启用 RLS），断言回填条数与重复执行不变。</p>
 */
class TalentCandidateTagBackfillTest {

    @Test
    void backfillsExistingJsonbTagsIdempotently() throws Exception {
        try (EmbeddedPostgresSupport postgres = EmbeddedPostgresSupport.start()) {
            migrate(postgres, "2.0.8");
            try (Connection connection = DriverManager.getConnection(postgres.jdbcUrl(), "postgres", "")) {
                insertCandidate(connection, 101L, 1L, "[\"Java\",\"架构\",\"Java\"]");
                insertCandidate(connection, 101L, 2L, "[\"架构\"]");
                insertCandidate(connection, 102L, 3L, "[\"Java\"]");
                insertCandidate(connection, 103L, 4L, "[]");
                assertThat(count(connection,
                        "SELECT count(1) FROM fenglin_talent.talent_candidate_tag WHERE tenant_id = 0"))
                        .isEqualTo(6);
                assertThat(count(connection,
                        "SELECT count(1) FROM fenglin_talent.talent_candidate_tag WHERE tenant_id <> 0"))
                        .isZero();
            }

            migrate(postgres, "2.0.9");
            try (Connection connection = DriverManager.getConnection(postgres.jdbcUrl(), "postgres", "")) {
                assertThat(count(connection,
                        "SELECT count(1) FROM fenglin_talent.talent_candidate_tag WHERE tenant_id <> 0"))
                        .isEqualTo(3);
                assertThat(count(connection,
                        "SELECT count(1) FROM fenglin_talent.talent_candidate_tag WHERE tenant_id = 101"))
                        .isEqualTo(2);
                assertThat(count(connection,
                        "SELECT count(1) FROM fenglin_talent.talent_candidate_tag WHERE name = 'Java'"))
                        .isEqualTo(2);

                // 重复执行回填脚本应保持 3 条（ON CONFLICT DO NOTHING）。
                String backfill = readResource(
                        "db/talent-migration/V2_0_9__backfill_candidate_tags_and_enable_rls.sql");
                try (Statement statement = connection.createStatement()) {
                    statement.execute(backfill);
                }
                assertThat(count(connection,
                        "SELECT count(1) FROM fenglin_talent.talent_candidate_tag WHERE tenant_id <> 0"))
                        .isEqualTo(3);
            }
        }
    }

    private void migrate(EmbeddedPostgresSupport postgres, String target) {
        Flyway.configure()
                .dataSource(postgres.dataSource())
                .schemas("fenglin_talent")
                .defaultSchema("fenglin_talent")
                .locations("classpath:db/talent-migration")
                .target(target)
                .load()
                .migrate();
    }

    private void insertCandidate(Connection connection, long tenantId, long id, String tags)
            throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO fenglin_talent.talent_candidate "
                        + "(id, tenant_id, name, source, cand_status, tags, created_by) "
                        + "VALUES (?, ?, ?, 'OFFICIAL', 'NEW', CAST(? AS jsonb), 1)")) {
            statement.setLong(1, id);
            statement.setLong(2, tenantId);
            statement.setString(3, "候选人" + id);
            statement.setString(4, tags);
            statement.executeUpdate();
        }
    }

    private long count(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            resultSet.next();
            return resultSet.getLong(1);
        }
    }

    private String readResource(String path) throws Exception {
        try (InputStream input = TalentCandidateTagBackfillTest.class.getClassLoader().getResourceAsStream(path)) {
            assertThat(input).as("迁移脚本应存在于 classpath: %s", path).isNotNull();
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
