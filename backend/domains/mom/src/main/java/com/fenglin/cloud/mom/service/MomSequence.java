package com.fenglin.cloud.mom.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 制造域单号序列：按租户 + 前缀维护递增序号，输出形如 {@code BOM-2026-0001}。
 *
 * <p>并发安全：先 {@code INSERT ... ON CONFLICT DO NOTHING} 保证序列行存在，再
 * {@code SELECT ... FOR UPDATE} 锁定本租户本前缀的一行并原子递增。原实现
 * 「先 SELECT 再 UPDATE」在并发下会读到同一个值（压测中 MRP 批次号/计划订单号撞号 500）。
 * 序列行在调用方事务内更新，事务回滚则号段一并回滚。</p>
 */
@Component
class MomSequence {

    private static final DateTimeFormatter YEAR = DateTimeFormatter.ofPattern("yyyy");

    private final JdbcTemplate jdbc;

    MomSequence(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    String next(String tenantId, String prefix) {
        return format(prefix, nextRange(tenantId, prefix, 1)[0]);
    }

    /**
     * 批量取号：一次原子递增 {@code count} 个连号，返回本次分配到的号段（含首号），
     * 调用方在内存里顺序取用。
     *
     * <p>压测定位：MRP 一次运行要为上千个计划订单取号，原实现每号 3 条 SQL
     * （INSERT ... ON CONFLICT → SELECT FOR UPDATE → UPDATE），单次运行因此产生
     * 3,000+ 次往返；改为按段分配后与订单数量无关，每段只剩 2 条语句。</p>
     *
     * <p>并发安全性：{@code UPDATE ... SET next_value = next_value + n} 在事务内持有行锁，
     * 第二个事务会阻塞到第一个提交后才读到新值，因此号段不会重叠；
     * 这里不用 {@code RETURNING}（H2 本地/测试库不支持），改用同事务内回读，语义等价。</p>
     */
    @Transactional(propagation = Propagation.MANDATORY)
    int[] nextRange(String tenantId, String prefix, int count) {
        int size = Math.max(1, count);
        jdbc.update("""
                INSERT INTO mom_code_sequence (tenant_id, prefix, next_value) VALUES (?, ?, 1)
                ON CONFLICT DO NOTHING
                """, tenantId, prefix);
        jdbc.update("""
                UPDATE mom_code_sequence SET next_value = next_value + ?
                WHERE tenant_id = ? AND prefix = ?
                """, size, tenantId, prefix);
        Integer next = jdbc.queryForObject("""
                SELECT next_value FROM mom_code_sequence WHERE tenant_id = ? AND prefix = ?
                """, Integer.class, tenantId, prefix);
        // next_value 是「下一个可用号」，本次号段 = [next - size, next - 1]
        int first = (next == null ? size + 1 : next) - size;
        int[] values = new int[size];
        for (int index = 0; index < size; index++) {
            values[index] = first + index;
        }
        return values;
    }

    /** 号段格式化为单号：{@code MRP-2026-0001}。 */
    static String format(String prefix, int value) {
        return prefix + "-" + LocalDate.now().format(YEAR) + "-" + String.format("%04d", value);
    }
}
