package com.fenglin.cloud.cln.service;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 门诊组织字典：院区、科室与可排班医生。
 *
 * <p>号源/挂号只存 id，此前前端只能凭历史号源拼出下拉，新租户或新科室只能手填标识
 * （例如把科室填成 {@code D001}），列表联表查不到名称就退化成裸 ID。这里把字典显式暴露，
 * 并在写入号源时按 id 或 code 归一化为 id，保证查询侧永远有中文名可联。</p>
 */
@Service
public class ClnOrgService {

    private final JdbcTemplate jdbc;

    ClnOrgService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 组织记录，作为临床医疗域内部传递的数据载体。
     */
    public record OrgOptions(List<Option> campuses, List<Option> departments,
                             List<Doctor> doctors) {
    }

    /**
     * 选项记录，作为临床医疗域内部传递的数据载体。
     */
    public record Option(String id, String code, String name, String campusId) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record Doctor(String id, String name, String departmentId) {
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public OrgOptions options() {
        String tenantId = ClnSupport.requireTenant();
        List<Option> campuses = jdbc.query("""
                SELECT id, code, name FROM cln_campus
                 WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY code
                """, (rs, index) -> new Option(rs.getString("id"), rs.getString("code"),
                rs.getString("name"), null), tenantId).stream()
                .filter(item -> ClnSupport.allCampus()
                        || ClnSupport.allowedCampuses().contains(item.id())).toList();
        List<Option> departments = jdbc.query("""
                SELECT id, code, name, campus_id FROM cln_department
                 WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY code
                """, (rs, index) -> new Option(rs.getString("id"), rs.getString("code"),
                rs.getString("name"), rs.getString("campus_id")), tenantId);
        List<Doctor> doctors = jdbc.query("""
                SELECT DISTINCT doctor_id, doctor_name, department_id
                  FROM cln_schedule_slot
                 WHERE tenant_id = ? AND doctor_id IS NOT NULL
                 ORDER BY doctor_name
                """, (rs, index) -> new Doctor(rs.getString("doctor_id"),
                rs.getString("doctor_name"), rs.getString("department_id")), tenantId);
        return new OrgOptions(campuses, departments, doctors);
    }

    /** 院区按 id 或 code 归一化为 id；字典未登记时给出可读错误而不是静默写入裸标识。 */
    public String requireCampusId(String value) {
        return resolve("cln_campus", "院区", value);
    }

    /** 科室按 id 或 code 归一化为 id；字典未登记时给出可读错误。 */
    public String requireDepartmentId(String value) {
        return resolve("cln_department", "科室", value);
    }

    private String resolve(String table, String label, String value) {
        String tenantId = ClnSupport.requireTenant();
        String trimmed = ClnSupport.requireText(value, label);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, code FROM " + table
                        + " WHERE tenant_id = ? AND status = 'ACTIVE'"
                        + " AND (id = ? OR UPPER(code) = UPPER(?))",
                tenantId, trimmed, trimmed);
        if (rows.isEmpty()) {
            throw ClnErrors.slotParamInvalid(label + "不存在：" + trimmed
                    + "，请从" + label + "字典选择（如不显示请联系管理员维护组织字典）");
        }
        return String.valueOf(rows.get(0).get("id"));
    }
}
