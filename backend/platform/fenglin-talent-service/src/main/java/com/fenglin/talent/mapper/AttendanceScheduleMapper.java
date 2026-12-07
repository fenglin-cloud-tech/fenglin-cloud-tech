package com.fenglin.talent.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/**
 * 考勤班次 / 排班 / 规则配置访问。所有查询显式带 tenant_id，RLS 再兜一层。
 */
@Mapper
public interface AttendanceScheduleMapper {

    String SHIFT_COLUMNS = """
            SELECT id AS "id", code AS "code", name AS "name",
                   to_char(work_start, 'HH24:MI') AS "workStart",
                   to_char(work_end, 'HH24:MI') AS "workEnd",
                   cross_day AS "crossDay", break_minutes AS "breakMinutes",
                   late_grace_minutes AS "lateGraceMinutes", early_grace_minutes AS "earlyGraceMinutes",
                   status AS "status", version AS "version"
            FROM fenglin_talent.talent_work_shift
            WHERE tenant_id = #{tenantId} AND deleted = 0
            """;

    String RULE_COLUMNS = """
            SELECT id AS "id", code AS "code", name AS "name",
                   standard_work_minutes AS "standardWorkMinutes",
                   late_grace_minutes AS "lateGraceMinutes", early_grace_minutes AS "earlyGraceMinutes",
                   missing_card_policy AS "missingCardPolicy", makeup_limit_monthly AS "makeupLimitMonthly",
                   to_char(effective_from, 'YYYY-MM-DD') AS "effectiveFrom",
                   to_char(effective_to, 'YYYY-MM-DD') AS "effectiveTo",
                   status AS "status", version AS "version"
            FROM fenglin_talent.talent_attendance_rule
            WHERE tenant_id = #{tenantId} AND deleted = 0
            """;

    String ASSIGNMENT_COLUMNS = """
            SELECT a.id AS "id", a.employee_id AS "employeeId", e.name AS "employeeName",
                   a.shift_id AS "shiftId", s.code AS "shiftCode", s.name AS "shiftName",
                   to_char(a.schedule_date, 'YYYY-MM-DD') AS "scheduleDate",
                   a.dept_id AS "deptId", a.status AS "status", a.remark AS "remark", a.version AS "version"
            FROM fenglin_talent.talent_shift_assignment a
            LEFT JOIN fenglin_talent.talent_employee e
                   ON e.id = a.employee_id AND e.tenant_id = a.tenant_id
            LEFT JOIN fenglin_talent.talent_work_shift s
                   ON s.id = a.shift_id AND s.tenant_id = a.tenant_id AND s.deleted = 0
            WHERE a.tenant_id = #{tenantId} AND a.deleted = 0
            """;

    // ---------- 班次 ----------

    @Select("""
            <script>
            """ + SHIFT_COLUMNS + """
            <if test="status != null"> AND status = #{status}</if>
            <if test="keyword != null"> AND (code ILIKE '%' || #{keyword} || '%' OR name ILIKE '%' || #{keyword} || '%')</if>
            ORDER BY code, id
            </script>
            """)
    List<Map<String, Object>> listShifts(@Param("tenantId") long tenantId, @Param("status") String status,
                                         @Param("keyword") String keyword);

    @Select(SHIFT_COLUMNS + " AND id = #{id}")
    Map<String, Object> findShift(@Param("tenantId") long tenantId, @Param("id") long id);

    @Insert("""
            INSERT INTO fenglin_talent.talent_work_shift
                (id, tenant_id, code, name, work_start, work_end, cross_day, break_minutes,
                 late_grace_minutes, early_grace_minutes, status, created_by)
            VALUES (#{id}, #{tenantId}, #{code}, #{name}, #{workStart}, #{workEnd}, #{crossDay}, #{breakMinutes},
                    #{lateGraceMinutes}, #{earlyGraceMinutes}, #{status}, #{userId})
            """)
    void insertShift(@Param("id") long id, @Param("tenantId") long tenantId, @Param("code") String code,
                     @Param("name") String name, @Param("workStart") LocalTime workStart,
                     @Param("workEnd") LocalTime workEnd, @Param("crossDay") int crossDay,
                     @Param("breakMinutes") int breakMinutes, @Param("lateGraceMinutes") int lateGraceMinutes,
                     @Param("earlyGraceMinutes") int earlyGraceMinutes, @Param("status") String status,
                     @Param("userId") long userId);

    @Update("""
            <script>
            UPDATE fenglin_talent.talent_work_shift
            SET code = #{code}, name = #{name}, work_start = #{workStart}, work_end = #{workEnd},
                cross_day = #{crossDay}, break_minutes = #{breakMinutes},
                late_grace_minutes = #{lateGraceMinutes}, early_grace_minutes = #{earlyGraceMinutes},
                status = #{status}, updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            <if test="version != null"> AND version = #{version}</if>
            </script>
            """)
    int updateShift(@Param("tenantId") long tenantId, @Param("id") long id, @Param("code") String code,
                    @Param("name") String name, @Param("workStart") LocalTime workStart,
                    @Param("workEnd") LocalTime workEnd, @Param("crossDay") int crossDay,
                    @Param("breakMinutes") int breakMinutes, @Param("lateGraceMinutes") int lateGraceMinutes,
                    @Param("earlyGraceMinutes") int earlyGraceMinutes, @Param("status") String status,
                    @Param("userId") long userId, @Param("version") Integer version);

    @Update("""
            UPDATE fenglin_talent.talent_work_shift
            SET deleted = 1, updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int deleteShift(@Param("tenantId") long tenantId, @Param("id") long id, @Param("userId") long userId);

    // ---------- 规则 ----------

    @Select("""
            <script>
            """ + RULE_COLUMNS + """
            <if test="status != null"> AND status = #{status}</if>
            ORDER BY code, id
            </script>
            """)
    List<Map<String, Object>> listRules(@Param("tenantId") long tenantId, @Param("status") String status);

    @Select(RULE_COLUMNS + " AND id = #{id}")
    Map<String, Object> findRule(@Param("tenantId") long tenantId, @Param("id") long id);

    @Select("""
            """ + RULE_COLUMNS + """
              AND status = 'ACTIVE'
              AND (effective_from IS NULL OR effective_from <= #{date})
              AND (effective_to IS NULL OR effective_to >= #{date})
            ORDER BY effective_from DESC NULLS LAST, id DESC
            LIMIT 1
            """)
    Map<String, Object> findEffectiveRule(@Param("tenantId") long tenantId, @Param("date") LocalDate date);

    @Insert("""
            INSERT INTO fenglin_talent.talent_attendance_rule
                (id, tenant_id, code, name, standard_work_minutes, late_grace_minutes, early_grace_minutes,
                 missing_card_policy, makeup_limit_monthly, effective_from, effective_to, status, created_by)
            VALUES (#{id}, #{tenantId}, #{code}, #{name}, #{standardWorkMinutes}, #{lateGraceMinutes},
                    #{earlyGraceMinutes}, #{missingCardPolicy}, #{makeupLimitMonthly}, #{effectiveFrom},
                    #{effectiveTo}, #{status}, #{userId})
            """)
    void insertRule(@Param("id") long id, @Param("tenantId") long tenantId, @Param("code") String code,
                    @Param("name") String name, @Param("standardWorkMinutes") int standardWorkMinutes,
                    @Param("lateGraceMinutes") int lateGraceMinutes,
                    @Param("earlyGraceMinutes") int earlyGraceMinutes,
                    @Param("missingCardPolicy") String missingCardPolicy,
                    @Param("makeupLimitMonthly") int makeupLimitMonthly,
                    @Param("effectiveFrom") LocalDate effectiveFrom, @Param("effectiveTo") LocalDate effectiveTo,
                    @Param("status") String status, @Param("userId") long userId);

    @Update("""
            <script>
            UPDATE fenglin_talent.talent_attendance_rule
            SET code = #{code}, name = #{name}, standard_work_minutes = #{standardWorkMinutes},
                late_grace_minutes = #{lateGraceMinutes}, early_grace_minutes = #{earlyGraceMinutes},
                missing_card_policy = #{missingCardPolicy}, makeup_limit_monthly = #{makeupLimitMonthly},
                effective_from = #{effectiveFrom}, effective_to = #{effectiveTo}, status = #{status},
                updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            <if test="version != null"> AND version = #{version}</if>
            </script>
            """)
    int updateRule(@Param("tenantId") long tenantId, @Param("id") long id, @Param("code") String code,
                   @Param("name") String name, @Param("standardWorkMinutes") int standardWorkMinutes,
                   @Param("lateGraceMinutes") int lateGraceMinutes,
                   @Param("earlyGraceMinutes") int earlyGraceMinutes,
                   @Param("missingCardPolicy") String missingCardPolicy,
                   @Param("makeupLimitMonthly") int makeupLimitMonthly,
                   @Param("effectiveFrom") LocalDate effectiveFrom, @Param("effectiveTo") LocalDate effectiveTo,
                   @Param("status") String status, @Param("userId") long userId,
                   @Param("version") Integer version);

    @Update("""
            UPDATE fenglin_talent.talent_attendance_rule
            SET deleted = 1, updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int deleteRule(@Param("tenantId") long tenantId, @Param("id") long id, @Param("userId") long userId);

    // ---------- 排班 ----------

    @Select("""
            <script>
            """ + ASSIGNMENT_COLUMNS + """
            <if test="employeeId != null"> AND a.employee_id = #{employeeId}</if>
            <if test="from != null"> AND a.schedule_date &gt;= #{from}</if>
            <if test="to != null"> AND a.schedule_date &lt;= #{to}</if>
            ORDER BY a.schedule_date, e.name, a.id
            </script>
            """)
    List<Map<String, Object>> listAssignments(@Param("tenantId") long tenantId,
                                              @Param("employeeId") Long employeeId,
                                              @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Select(ASSIGNMENT_COLUMNS + " AND a.employee_id = #{employeeId} AND a.schedule_date = #{scheduleDate} LIMIT 1")
    Map<String, Object> findByEmployeeAndDate(@Param("tenantId") long tenantId,
                                              @Param("employeeId") long employeeId,
                                              @Param("scheduleDate") LocalDate scheduleDate);

    @Select(ASSIGNMENT_COLUMNS + " AND a.id = #{id}")
    Map<String, Object> findAssignment(@Param("tenantId") long tenantId, @Param("id") long id);

    @Insert("""
            INSERT INTO fenglin_talent.talent_shift_assignment
                (id, tenant_id, employee_id, shift_id, schedule_date, dept_id, status, remark, created_by)
            VALUES (#{id}, #{tenantId}, #{employeeId}, #{shiftId}, #{scheduleDate}, #{deptId}, #{status},
                    #{remark}, #{userId})
            """)
    void insertAssignment(@Param("id") long id, @Param("tenantId") long tenantId,
                          @Param("employeeId") long employeeId, @Param("shiftId") long shiftId,
                          @Param("scheduleDate") LocalDate scheduleDate, @Param("deptId") Long deptId,
                          @Param("status") String status, @Param("remark") String remark,
                          @Param("userId") long userId);

    @Update("""
            <script>
            UPDATE fenglin_talent.talent_shift_assignment
            SET shift_id = #{shiftId}, schedule_date = #{scheduleDate}, dept_id = #{deptId},
                status = #{status}, remark = #{remark}, updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            <if test="version != null"> AND version = #{version}</if>
            </script>
            """)
    int updateAssignment(@Param("tenantId") long tenantId, @Param("id") long id,
                         @Param("shiftId") long shiftId, @Param("scheduleDate") LocalDate scheduleDate,
                         @Param("deptId") Long deptId, @Param("status") String status,
                         @Param("remark") String remark, @Param("userId") long userId,
                         @Param("version") Integer version);

    @Update("""
            UPDATE fenglin_talent.talent_shift_assignment
            SET deleted = 1, updated_by = #{userId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int deleteAssignment(@Param("tenantId") long tenantId, @Param("id") long id, @Param("userId") long userId);
}
