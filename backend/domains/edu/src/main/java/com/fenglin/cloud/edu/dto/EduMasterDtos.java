package com.fenglin.cloud.edu.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 教育主数据（校区/学期/年级/课程/班级）对外视图：
 * 字段与 docs/vertical-prd/contracts/education.openapi.yaml 的 /api/edu/master/** 一一对应。
 */
public final class EduMasterDtos {

    private EduMasterDtos() {
    }

    /**
     * 教育记录，作为教育域内部传递的数据载体。
     */
    public record Campus(String id, String campusNo, String name, String city, String address,
                         String contactName, String contactPhone, String status,
                         String createdAt, String updatedAt) {
    }

    /**
     * 教育记录，作为教育域内部传递的数据载体。
     */
    public record Semester(String id, String term, String name, String schoolYear, String startDate,
                           String endDate, String status, boolean current) {
    }

    /**
     * 教育记录，作为教育域内部传递的数据载体。
     */
    public record Grade(String id, String gradeCode, String name, String level, int entryYear,
                        String status) {
    }

    /**
     * 教育记录，作为教育域内部传递的数据载体。
     */
    public record Course(String id, String courseCode, String name, BigDecimal credits,
                         int totalHours, int theoryHours, int practiceHours, String courseType,
                         String assessmentType, String departmentId, boolean active, int version) {
    }

    /**
     * 教育记录，作为教育域内部传递的数据载体。
     */
    public record ClassInfo(String id, String classNo, String className, String classType,
                            String term, String courseId, String teachingPlanId, String teacherId,
                            String teacherName, String campusId, String departmentId,
                            String majorCode, String grade, int capacity, int studentCount,
                            String status, String publishStatus, String headTeacherId, int version) {
    }

    /**
     * 分页记录，作为教育域内部传递的数据载体。
     */
    public record Page<T>(List<T> items, int total, int page, int size, int pages) {
    }

    /**
     * 统一主数据选项：同时给出 id/code/name 与前端字典键（campusId/departmentId/majorCode/
     * grade/term），使 /api/edu/meta/options 可直接驱动下拉与联动，不必按类型分支解析。
     */
    public record MetaOption(String id, String code, String name, String label, String campusId,
                             String departmentId, String majorCode, String grade, String term,
                             boolean current) {
    }

    /** 主数据聚合：校区、院系、专业、年级、学期；教师/教室暂未建模，返回空列表保持契约稳定。 */
    public record MetaOptions(List<MetaOption> campuses, List<MetaOption> departments,
                              List<MetaOption> majors, List<MetaOption> grades,
                              List<MetaOption> terms, List<MetaOption> teachers,
                              List<MetaOption> rooms, List<String> schoolYears,
                              String currentTerm) {
    }
}
