package com.fenglin.tenant.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PLAT-21 分区健康巡检：hub_api_call_log / hub_ai_metering / hub_metering。
 *
 * <p>只读 pg_catalog / pg_stat_user_tables，不写入业务表。告警条件：
 * default 分区有数据、未来月份缺分区、hub_metering 有数据但没有月分区。</p>
 */
@Component
public class PartitionHealthMonitor {

    private static final Logger log = LoggerFactory.getLogger(PartitionHealthMonitor.class);

    private static final Pattern MONTH_SUFFIX = Pattern.compile("_(\\d{6})$");
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyyMM");

    private static final List<String> PARENTS = List.of(
            "hub_api_call_log", "hub_ai_metering", "hub_metering");

    private final JdbcTemplate jdbcTemplate;
    private final boolean enabled;

    public PartitionHealthMonitor(JdbcTemplate jdbcTemplate,
                                  @Value("${fenglin.tenant.partition-health-enabled:true}") boolean enabled) {
        this.jdbcTemplate = jdbcTemplate;
        this.enabled = enabled;
    }

    @Scheduled(initialDelayString = "${fenglin.tenant.partition-health-initial-delay-ms:30000}",
            fixedDelayString = "${fenglin.tenant.partition-health-interval-ms:3600000}")
    public void check() {
        if (!enabled) {
            return;
        }
        int nextMonth = Integer.parseInt(YearMonth.now().plusMonths(1).format(MONTH_FORMAT));
        for (String parent : PARENTS) {
            try {
                checkParent(parent, nextMonth);
            } catch (RuntimeException ex) {
                log.error("PLAT-21 分区巡检失败 parent={} reason={}", parent, ex.getMessage(), ex);
            }
        }
    }

    private void checkParent(String parent, int nextMonth) {
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT to_regclass(?) IS NOT NULL", Boolean.class, "fenglin_hub." + parent);
        if (!Boolean.TRUE.equals(exists)) {
            log.warn("PLAT-21 分区巡检跳过：表不存在 parent={}", parent);
            return;
        }

        long totalRows = countFamilyRows(parent);
        long defaultRows = countRows(parent + "_default");
        Integer maxSuffix = maxPartitionSuffix(parent);

        if (defaultRows > 0) {
            log.error("PLAT-21 分区告警：default 分区有数据 parent={} default_rows={} total_rows={}",
                    parent, defaultRows, totalRows);
        }

        if ("hub_metering".equals(parent)) {
            if (totalRows > 0 && maxSuffix == null) {
                log.error("PLAT-21 分区告警：hub_metering 有数据但没有月分区 total_rows={}", totalRows);
            } else {
                log.info("PLAT-21 分区巡检通过 parent={} total_rows={} monthly_partitions={}",
                        parent, totalRows, maxSuffix == null ? "none" : maxSuffix);
            }
            return;
        }

        if (maxSuffix == null || maxSuffix < nextMonth) {
            log.error("PLAT-21 分区告警：缺少未来月份分区 parent={} next_month={} max_partition={}",
                    parent, nextMonth, maxSuffix);
        } else {
            log.info("PLAT-21 分区巡检通过 parent={} total_rows={} next_month={} max_partition={}",
                    parent, totalRows, nextMonth, maxSuffix);
        }
    }

    private long countFamilyRows(String parent) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(n_live_tup), 0)
                  FROM pg_stat_user_tables
                 WHERE schemaname = 'fenglin_hub'
                   AND (relname = ? OR relname LIKE ? ESCAPE '\\')
                """, Long.class, parent, parent + "\\_%");
        return count == null ? 0 : count;
    }

    private long countRows(String relation) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(n_live_tup), 0)
                  FROM pg_stat_user_tables
                 WHERE schemaname = 'fenglin_hub'
                   AND relname = ?
                """, Long.class, relation);
        return count == null ? 0 : count;
    }

    private Integer maxPartitionSuffix(String parent) {
        List<String> partitions = jdbcTemplate.queryForList("""
                SELECT child.relname
                  FROM pg_inherits i
                  JOIN pg_class child ON child.oid = i.inhrelid
                  JOIN pg_namespace n ON n.oid = child.relnamespace
                 WHERE n.nspname = 'fenglin_hub'
                   AND i.inhparent = ?::regclass
                """, String.class, "fenglin_hub." + parent);
        Integer max = null;
        for (String partition : partitions) {
            Matcher matcher = MONTH_SUFFIX.matcher(partition);
            if (matcher.find()) {
                int suffix = Integer.parseInt(matcher.group(1));
                if (max == null || suffix > max) {
                    max = suffix;
                }
            }
        }
        return max;
    }
}
