package com.fenglin.cloud.hcm.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.hcm.dao.HcmRepository;

/**
 * 组织人事字典快照：一次数据范围解析内统一加载部门/岗位/法人/员工姓名，
 * 避免列表映射时逐行回查数据库。
 */
@Component
public class HcmLookup {

    private final HcmRepository repository;

    public HcmLookup(HcmRepository repository) {
        this.repository = repository;
    }

    /**
     * 载入相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Snapshot load(String tenantId) {
        return load(tenantId, null);
    }

    /**
     * 加载字典快照。employeeIds 非空时只加载这些员工（列表页 + 审批人引用），
     * 避免每次分页查询都全量读取本租户员工姓名；传 null 保持全量语义（详情/时间线等）。
     */
    public Snapshot load(String tenantId, Collection<String> employeeIds) {
        Map<String, HcmRepository.DepartmentRow> departments = new LinkedHashMap<>();
        repository.findDepartments(tenantId).forEach(row -> departments.put(row.id(), row));
        Map<String, HcmRepository.PositionRow> positions = new LinkedHashMap<>();
        repository.findPositions(tenantId).forEach(row -> positions.put(row.id(), row));
        Map<String, HcmRepository.LegalEntityRow> legalEntities = new LinkedHashMap<>();
        repository.findLegalEntities(tenantId).forEach(row -> legalEntities.put(row.id(), row));
        Map<String, HcmRepository.EmployeeNameRow> employees = employeeIds == null
                ? repository.findAllEmployeeNames(tenantId)
                : repository.findEmployeeNames(tenantId, employeeIds);
        return new Snapshot(tenantId, departments, positions, legalEntities, employees);
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Snapshot(String tenantId,
                           Map<String, HcmRepository.DepartmentRow> departments,
                           Map<String, HcmRepository.PositionRow> positions,
                           Map<String, HcmRepository.LegalEntityRow> legalEntities,
                           Map<String, HcmRepository.EmployeeNameRow> employees) {
    }
}
