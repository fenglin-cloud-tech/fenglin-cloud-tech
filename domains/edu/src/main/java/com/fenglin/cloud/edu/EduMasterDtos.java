package com.fenglin.cloud.edu;

import java.math.BigDecimal;
import java.util.List;

/**
 * 教育主数据（校区/学期/年级/课程/班级）对外视图：
 * 字段与 docs/vertical-prd/contracts/education.openapi.yaml 的 /api/edu/master/** 一一对应。
 */
public final class EduMasterDtos {

    private EduMasterDtos() {
    }

    public record Campus(String id, String campusNo, String name, String city, String address,
                         String contactName, String contactPhone, String status,
                         String createdAt, String updatedAt) {
    }

    public record Semester(String id, String term, String name, String schoolYear, String startDate,
                           String endDate, String status, boolean current) {
    }

    public record Grade(String id, String gradeCode, String name, String level, int entryYear,
                        String status) {
    }

    public record Course(String id, String courseCode, String name, BigDecimal credits,
                         int totalHours, int theoryHours, int practiceHours, String courseType,
                         String assessmentType, String departmentId, boolean active, int version) {
    }

    public record ClassInfo(String id, String classNo, String className, String classType,
                            String term, String courseId, String teachingPlanId, String teacherId,
                            String teacherName, String campusId, String departmentId,
                            String majorCode, String grade, int capacity, int studentCount,
                            String status, String publishStatus, String headTeacherId, int version) {
    }

    public record Page<T>(List<T> items, int total, int page, int size, int pages) {
    }
}
