package com.fenglin.cloud.edu.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Campus;
import com.fenglin.cloud.edu.dto.EduMasterDtos.ClassInfo;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Course;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Grade;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Page;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Semester;
import com.fenglin.cloud.edu.service.EduMasterDataService;

/**
 * 教育主数据只读接口：校区、学期、年级、课程、班级的列表与详情。
 *
 * <p>校区/学期/年级面向招生、学籍、教务三类岗位（任一权限即可读）；
 * 课程与班级仅教务读写权限可读。写操作沿用 /api/edu/academic 既有接口。</p>
 */
@Tag(name = "教育 · EduMasterData")
@RestController
@RequestMapping({"/api/v1/edu/master", "/api/edu/master"})
public class EduMasterDataController {

    private final EduMasterDataService masterDataService;

    EduMasterDataController(EduMasterDataService masterDataService) {
        this.masterDataService = masterDataService;
    }

    @GetMapping("/campuses")
    @RequirePermission({"edu:academic:read", "edu:admission:read", "edu:student:read"})
    public ApiResponse<Page<Campus>> campuses(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) String page,
                                              @RequestParam(required = false) String size) {
        return ApiResponse.ok(masterDataService.campuses(keyword, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为campusId 入参。
     *
     * @param campusId campusId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/campuses/{campusId}")
    @RequirePermission({"edu:academic:read", "edu:admission:read", "edu:student:read"})
    public ApiResponse<Campus> campus(@PathVariable String campusId) {
        return ApiResponse.ok(masterDataService.campus(campusId));
    }

    @GetMapping("/semesters")
    @RequirePermission({"edu:academic:read", "edu:admission:read", "edu:student:read"})
    public ApiResponse<Page<Semester>> semesters(@RequestParam(required = false) String schoolYear,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String page,
                                                 @RequestParam(required = false) String size) {
        return ApiResponse.ok(masterDataService.semesters(schoolYear, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为semesterId 入参。
     *
     * @param semesterId semesterId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/semesters/{semesterId}")
    @RequirePermission({"edu:academic:read", "edu:admission:read", "edu:student:read"})
    public ApiResponse<Semester> semester(@PathVariable String semesterId) {
        return ApiResponse.ok(masterDataService.semester(semesterId));
    }

    @GetMapping("/grades")
    @RequirePermission({"edu:academic:read", "edu:admission:read", "edu:student:read"})
    public ApiResponse<Page<Grade>> grades(@RequestParam(required = false) String level,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(masterDataService.grades(level, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为gradeId 入参。
     *
     * @param gradeId gradeId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/grades/{gradeId}")
    @RequirePermission({"edu:academic:read", "edu:admission:read", "edu:student:read"})
    public ApiResponse<Grade> grade(@PathVariable String gradeId) {
        return ApiResponse.ok(masterDataService.grade(gradeId));
    }

    @GetMapping("/courses")
    @RequirePermission({"edu:academic:read"})
    public ApiResponse<Page<Course>> courses(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String courseType,
                                             @RequestParam(required = false) String departmentId,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(masterDataService.courses(keyword, courseType, departmentId, page,
                size));
    }

    /**
     * 处理相关数据，入参依次为课程标识。
     *
     * @param courseId 课程标识
     *
     * @return 相关数据
     */
    @GetMapping("/courses/{courseId}")
    @RequirePermission({"edu:academic:read"})
    public ApiResponse<Course> course(@PathVariable String courseId) {
        return ApiResponse.ok(masterDataService.course(courseId));
    }

    @GetMapping("/classes")
    @RequirePermission({"edu:academic:read"})
    public ApiResponse<Page<ClassInfo>> classes(@RequestParam(required = false) String term,
                                                @RequestParam(required = false) String classType,
                                                @RequestParam(required = false) String campusId,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String page,
                                                @RequestParam(required = false) String size) {
        return ApiResponse.ok(masterDataService.classes(term, classType, campusId, status, page,
                size));
    }

    /**
     * 处理相关数据，入参依次为classId 入参。
     *
     * @param classId classId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/classes/{classId}")
    @RequirePermission({"edu:academic:read"})
    public ApiResponse<ClassInfo> clazz(@PathVariable String classId) {
        return ApiResponse.ok(masterDataService.clazz(classId));
    }
}
