package com.fenglin.cloud.expense.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 费用域 HCM 员工投影：只保存报销审批需要的组织字段（部门、成本中心、直属上级、在职状态），
 * 员工档案与组织关系仍以 HCM 为唯一事实来源。
 *
 * <p>写入路径有两条：HCM 领域事件（onboarded/changed/offboarded）与启动/按需 API 同步；
 * 两条路径都按 (tenant_id, employee_id) 覆盖更新，事件消费额外按 eventId 幂等。</p>
 */
@Service
public class EmployeeProjectionService {

    private final JdbcTemplate jdbc;

    public EmployeeProjectionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 保存相关数据，入参依次为投影、来源事件。
     *
     * @param projection 投影
     *
     * @param sourceEventId 来源事件
     */
    @Transactional
    public void upsert(Projection projection, String sourceEventId) {
        if (projection == null || projection.tenantId() == null || projection.employeeId() == null) {
            throw ApiException.badRequest("员工投影缺少租户或员工标识");
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                        UPDATE expense_employee_projection SET
                            employee_no = COALESCE(?, employee_no),
                            name = COALESCE(?, name),
                            iam_user_id = COALESCE(?, iam_user_id),
                            department_id = COALESCE(?, department_id),
                            department_name = COALESCE(?, department_name),
                            cost_center = COALESCE(?, cost_center),
                            manager_id = COALESCE(?, manager_id),
                            manager_name = COALESCE(?, manager_name),
                            status = COALESCE(?, status),
                            source_event_id = COALESCE(?, source_event_id),
                            updated_at = ?
                        WHERE tenant_id = ? AND employee_id = ?
                        """,
                projection.employeeNo(), projection.name(), projection.iamUserId(),
                projection.departmentId(), projection.departmentName(), projection.costCenter(),
                projection.managerId(), projection.managerName(), projection.status(), sourceEventId,
                now, projection.tenantId(), projection.employeeId());
        if (updated > 0) {
            return;
        }
        try {
            jdbc.update("""
                            INSERT INTO expense_employee_projection (tenant_id, employee_id,
                                employee_no, name, iam_user_id, department_id, department_name,
                                cost_center, manager_id, manager_name, status, source_event_id,
                                updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    projection.tenantId(), projection.employeeId(), projection.employeeNo(),
                    projection.name() == null ? projection.employeeId() : projection.name(),
                    projection.iamUserId(), projection.departmentId(), projection.departmentName(),
                    projection.costCenter(), projection.managerId(), projection.managerName(),
                    projection.status() == null ? "ACTIVE" : projection.status(), sourceEventId, now);
        } catch (DuplicateKeyException ex) {
            // 并发首次写入：另一事务已插入，回退为覆盖更新。
            upsert(projection, sourceEventId);
        }
    }

    /**
     * 查询员工，入参依次为租户标识、员工标识。
     *
     * @param tenantId 租户标识
     *
     * @param employeeId 员工标识
     *
     * @return 员工
     */
    public Optional<Projection> findByEmployeeId(String tenantId, String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            return Optional.empty();
        }
        return jdbc.query("""
                        SELECT tenant_id, employee_id, employee_no, name, iam_user_id, department_id,
                               department_name, cost_center, manager_id, manager_name, status
                        FROM expense_employee_projection WHERE tenant_id = ? AND employee_id = ?
                        """,
                (rs, i) -> map(rs), tenantId, employeeId).stream().findFirst();
    }

    /**
     * 查询身份，入参依次为租户标识、身份。
     *
     * @param tenantId 租户标识
     *
     * @param iamUserId 身份
     *
     * @return 身份
     */
    public Optional<Projection> findByIamUserId(String tenantId, String iamUserId) {
        if (iamUserId == null || iamUserId.isBlank()) {
            return Optional.empty();
        }
        return jdbc.query("""
                        SELECT tenant_id, employee_id, employee_no, name, iam_user_id, department_id,
                               department_name, cost_center, manager_id, manager_name, status
                        FROM expense_employee_projection WHERE tenant_id = ? AND iam_user_id = ?
                        """,
                (rs, i) -> map(rs), tenantId, iamUserId).stream().findFirst();
    }

    /**
     * 查询租户，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 租户
     */
    public List<Projection> findByTenant(String tenantId) {
        return jdbc.query("""
                        SELECT tenant_id, employee_id, employee_no, name, iam_user_id, department_id,
                               department_name, cost_center, manager_id, manager_name, status
                        FROM expense_employee_projection WHERE tenant_id = ? ORDER BY employee_no
                        """,
                (rs, i) -> map(rs), tenantId);
    }

    /**
     * 处理同步，入参依次为projections 入参。
     *
     * @param projections projections 入参
     *
     * @return 同步
     */
    @Transactional
    public int replaceFromSync(List<Projection> projections) {
        int count = 0;
        for (Projection projection : projections) {
            upsert(projection, null);
            count++;
        }
        return count;
    }

    private Projection map(ResultSet rs) throws SQLException {
        return new Projection(rs.getString("tenant_id"), rs.getString("employee_id"),
                rs.getString("employee_no"), rs.getString("name"), rs.getString("iam_user_id"),
                rs.getString("department_id"), rs.getString("department_name"),
                rs.getString("cost_center"), rs.getString("manager_id"), rs.getString("manager_name"),
                rs.getString("status"));
    }

    /**
     * 投影记录，作为费用报销域内部传递的数据载体。
     */
    public record Projection(String tenantId, String employeeId, String employeeNo, String name,
                             String iamUserId, String departmentId, String departmentName,
                             String costCenter, String managerId, String managerName, String status) {
        public boolean left() {
            return "LEFT".equals(status);
        }
    }
}
