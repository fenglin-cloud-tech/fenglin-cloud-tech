package com.fenglin.cloud.workbench;

import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import com.fenglin.cloud.eventbus.dao.ProcessedEventStore;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * 缺陷 D2 的 PostgreSQL 语义验证（默认跳过，需显式提供测试库）：
 * H2 在唯一键冲突后不会把事务置为 aborted，只有真实 PostgreSQL 才能复现
 * {@code current transaction is aborted, commands ignored until end of transaction block}。
 *
 * <p>运行方式：</p>
 * <pre>
 * mvn -B -pl domains/workbench test -Dtest=WorkbenchIdempotencyPostgresTest \
 *     -Dfl.it.pg.url=jdbc:postgresql://127.0.0.1:5432/fl_it_workbench \
 *     -Dfl.it.pg.user=fenglin -Dfl.it.pg.password=FlPerf#2026pg
 * </pre>
 */
class WorkbenchIdempotencyPostgresTest {

    @Test
    void duplicateInsertsKeepPostgresTransactionUsable() {
        String url = System.getProperty("fl.it.pg.url", "").trim();
        assumeTrue(!url.isEmpty(), "未提供 -Dfl.it.pg.url，跳过 PostgreSQL aborted 事务语义验证");

        DataSource dataSource = new DriverManagerDataSource(url,
                System.getProperty("fl.it.pg.user", "fenglin"),
                System.getProperty("fl.it.pg.password", "FlPerf#2026pg"));
        Flyway.configure().dataSource(dataSource)
                .locations("classpath:db/migration")
                .load().migrate();

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        WorkbenchRepository repository = new WorkbenchRepository(jdbc);
        ProcessedEventStore store = new ProcessedEventStore(jdbc);
        TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String messageId = "msg_it_" + suffix;
        String eventId = "evt_it_" + suffix;

        tx.executeWithoutResult(status -> {
            WorkbenchRepository.MessageRow row = new WorkbenchRepository.MessageRow(messageId,
                    "tnt_it", "SYSTEM", "幂等测试", "重复投递只落一条", "NORMAL", false,
                    "/workbench/messages", Instant.now());
            repository.insertMessageIfAbsent(row);
            // 重复插入：修复前这里抛出 DuplicateKeyException 并让事务进入 aborted
            repository.insertMessageIfAbsent(row);
            assertTrue(store.mark("it-consumer", eventId));
            assertFalse(store.mark("it-consumer", eventId));
            // 关键断言：冲突之后同一事务内的后续语句仍可执行
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM wb_message WHERE id = ?", Integer.class, messageId));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM consumed_event WHERE event_id = ?", Integer.class, eventId));
        });

        jdbc.update("DELETE FROM wb_message WHERE id = ?", messageId);
        jdbc.update("DELETE FROM consumed_event WHERE event_id = ?", eventId);
    }
}
