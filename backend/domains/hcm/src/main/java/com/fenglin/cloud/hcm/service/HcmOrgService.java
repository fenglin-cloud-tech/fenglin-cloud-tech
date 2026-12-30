package com.fenglin.cloud.hcm.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.hcm.dao.HcmMapper;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dto.HcmDtos.CreateDepartmentRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.CreatePositionRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.Department;
import com.fenglin.cloud.hcm.dto.HcmDtos.DeptNode;
import com.fenglin.cloud.hcm.dto.HcmDtos.Headcount;
import com.fenglin.cloud.hcm.dto.HcmDtos.HeadcountRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.LegalEntity;
import com.fenglin.cloud.hcm.dto.HcmDtos.LegalEntityNode;
import com.fenglin.cloud.hcm.dto.HcmDtos.MetaOptions;
import com.fenglin.cloud.hcm.dto.HcmDtos.Option;
import com.fenglin.cloud.hcm.dto.HcmDtos.OrgTree;
import com.fenglin.cloud.hcm.dto.HcmDtos.Position;
import com.fenglin.cloud.hcm.dto.HcmDtos.Ref;
import com.fenglin.cloud.hcm.dto.HcmDtos.UpdateDepartmentRequest;
import com.fenglin.cloud.hcm.dto.HcmDtos.UpdatePositionRequest;
import com.fenglin.cloud.hcm.event.HcmTopics;

/**
 * 组织架构服务：法人、部门树、岗位、编制与组织变更事件。
 * 组织维护只授予 HR 管理员/租户管理员，数据范围先按组织树收敛。
 */
@Service
public class HcmOrgService {

    private static final Set<String> RECORD_STATUSES = Set.of("ACTIVE", "DISABLED");

    private final HcmRepository repository;
    private final HcmLookup lookup;
    private final HcmScopeResolver scopeResolver;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public HcmOrgService(HcmRepository repository, HcmLookup lookup,
                         HcmScopeResolver scopeResolver, DomainEventPublisher eventPublisher,
                         AuditClient auditClient) {
        this.repository = repository;
        this.lookup = lookup;
        this.scopeResolver = scopeResolver;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 组织树

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public OrgTree tree() {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        Map<String, Long> employeeCounts = repository.employeeCountByDepartment(tenantId);

        List<HcmRepository.DepartmentRow> visible = snapshot.departments().values().stream()
                .filter(row -> "ACTIVE".equals(row.status()))
                .filter(row -> scope.isAll() || scope.canAccessDepartment(row.path()))
                .sorted((a, b) -> {
                    int level = Integer.compare(a.level(), b.level());
                    if (level != 0) {
                        return level;
                    }
                    int sort = Integer.compare(a.sortOrder(), b.sortOrder());
                    return sort != 0 ? sort : a.name().compareTo(b.name());
                })
                .toList();

        Set<String> visibleIds = new LinkedHashSet<>();
        visible.forEach(row -> visibleIds.add(row.id()));
        Map<String, List<HcmRepository.DepartmentRow>> childrenByParent = new LinkedHashMap<>();
        List<HcmRepository.DepartmentRow> roots = new ArrayList<>();
        for (HcmRepository.DepartmentRow row : visible) {
            if (row.parentId() == null || !visibleIds.contains(row.parentId())) {
                roots.add(row);
            } else {
                childrenByParent.computeIfAbsent(row.parentId(), key -> new ArrayList<>()).add(row);
            }
        }

        Map<String, List<DeptNode>> byEntity = new LinkedHashMap<>();
        for (HcmRepository.DepartmentRow root : roots) {
            byEntity.computeIfAbsent(root.legalEntityId(), key -> new ArrayList<>())
                    .add(buildNode(root, childrenByParent, snapshot, employeeCounts));
        }

        List<LegalEntityNode> entities = new ArrayList<>();
        for (HcmRepository.LegalEntityRow entity : snapshot.legalEntities().values()) {
            List<DeptNode> departments = byEntity.getOrDefault(entity.id(), List.of());
            if (scope.isAll() || !departments.isEmpty()) {
                entities.add(new LegalEntityNode(entity.id(), entity.name(), entity.shortName(),
                        departments));
            }
        }
        long employeeCount = visibleIds.stream()
                .mapToLong(id -> employeeCounts.getOrDefault(id, 0L)).sum();
        return new OrgTree(tenantId, entities, visible.size(), (int) employeeCount);
    }

    private DeptNode buildNode(HcmRepository.DepartmentRow row,
                               Map<String, List<HcmRepository.DepartmentRow>> childrenByParent,
                               HcmLookup.Snapshot snapshot, Map<String, Long> employeeCounts) {
        List<DeptNode> children = childrenByParent.getOrDefault(row.id(), List.of()).stream()
                .map(child -> buildNode(child, childrenByParent, snapshot, employeeCounts))
                .toList();
        HcmRepository.EmployeeNameRow manager = row.managerEmployeeId() == null ? null
                : snapshot.employees().get(row.managerEmployeeId());
        return new DeptNode(row.id(), row.code(), row.name(), row.parentId(), row.level(),
                row.managerEmployeeId(), manager == null ? null : manager.name(),
                employeeCounts.getOrDefault(row.id(), 0L), children);
    }

    // ---------------------------------------------------------------- 部门

    /**
     * 处理相关数据，入参依次为检索关键字、parentId 入参。
     *
     * @param keyword 检索关键字
     *
     * @param parentId parentId 入参
     *
     * @return 相关数据
     */
    public List<Department> departments(String keyword, String parentId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        Map<String, Long> counts = repository.employeeCountByDepartment(tenantId);
        String like = keyword == null ? null : keyword.trim().toLowerCase();
        return snapshot.departments().values().stream()
                .filter(row -> scope.isAll() || scope.canAccessDepartment(row.path()))
                .filter(row -> parentId == null || parentId.isBlank() || parentId.equals(row.parentId()))
                .filter(row -> like == null || like.isBlank()
                        || row.name().toLowerCase().contains(like)
                        || row.code().toLowerCase().contains(like))
                .map(row -> HcmMapper.department(row, snapshot, counts))
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Department createDepartment(CreateDepartmentRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        requireOrgAdmin(scope);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String code = HcmSupport.requireText(request.code(), "部门编码").toUpperCase();
        String name = HcmSupport.requireText(request.name(), "部门名称");
        if (repository.departmentCodeExists(tenantId, code, null)) {
            throw HcmSupport.conflict("部门编码已存在：" + code);
        }

        HcmRepository.DepartmentRow parent = null;
        String legalEntityId = HcmSupport.trimToNull(request.legalEntityId());
        String parentId = HcmSupport.trimToNull(request.parentId());
        if (parentId != null) {
            parent = requireDepartment(tenantId, parentId);
            if (!"ACTIVE".equals(parent.status())) {
                throw ApiException.badRequest("上级部门已停用：" + parentId);
            }
            if (legalEntityId != null && !legalEntityId.equals(parent.legalEntityId())) {
                throw ApiException.badRequest("上级部门不属于所选法人");
            }
            legalEntityId = parent.legalEntityId();
        }
        if (legalEntityId == null) {
            throw ApiException.badRequest("法人不能为空");
        }
        String resolvedLegalEntityId = legalEntityId;
        HcmRepository.LegalEntityRow entity = repository.findLegalEntity(tenantId, resolvedLegalEntityId)
                .orElseThrow(() -> ApiException.badRequest("法人不存在：" + resolvedLegalEntityId));
        if (!"ACTIVE".equals(entity.status())) {
            throw ApiException.badRequest("法人已停用：" + resolvedLegalEntityId);
        }
        requireActiveEmployeeIfPresent(tenantId, request.managerEmployeeId(), "部门负责人");

        String id = HcmSupport.newId("dept_");
        String path = parent == null ? "/" + id + "/" : parent.path() + id + "/";
        int level = parent == null ? 1 : parent.level() + 1;
        int sortOrder = request.sortOrder() == null ? 100 : request.sortOrder();
        HcmRepository.DepartmentRow row = new HcmRepository.DepartmentRow(id, tenantId,
                resolvedLegalEntityId, parentId, name, code, path, level,
                HcmSupport.trimToNull(request.managerEmployeeId()), "ACTIVE", sortOrder,
                HcmSupport.trimToNull(request.costCenter()));
        repository.insertDepartment(row);

        publishOrgChanged("DEPARTMENT", id, "CREATED", parentId);
        audit(tenantId, "ORG_DEPARTMENT_CREATE", "hcm_department", id,
                "新建部门 " + name + "（" + code + "）");
        return mapDepartment(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为departmentId 入参、请求体。
     *
     * @param departmentId departmentId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Department updateDepartment(String departmentId, UpdateDepartmentRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        requireOrgAdmin(scope);
        HcmRepository.DepartmentRow existing = requireDepartment(tenantId, departmentId);
        String name = request == null || HcmSupport.trimToNull(request.name()) == null
                ? existing.name() : request.name().trim();
        String status = request == null || HcmSupport.trimToNull(request.status()) == null
                ? existing.status()
                : HcmSupport.requireEnum(request.status(), RECORD_STATUSES, "status", "ACTIVE");
        String managerId = request == null || request.managerEmployeeId() == null
                ? existing.managerEmployeeId() : HcmSupport.trimToNull(request.managerEmployeeId());
        requireActiveEmployeeIfPresent(tenantId, managerId, "部门负责人");
        int sortOrder = request == null || request.sortOrder() == null
                ? existing.sortOrder() : request.sortOrder();
        String costCenter = request == null || request.costCenter() == null
                ? existing.costCenter() : HcmSupport.trimToNull(request.costCenter());
        if ("DISABLED".equals(status) && !"DISABLED".equals(existing.status())) {
            ensureDepartmentCanDisable(tenantId, departmentId);
        }
        repository.updateDepartment(tenantId, departmentId, name, managerId, sortOrder, status,
                costCenter);
        publishOrgChanged("DEPARTMENT", departmentId,
                "DISABLED".equals(status) ? "DISABLED" : "UPDATED", existing.parentId());
        audit(tenantId, "ORG_DEPARTMENT_UPDATE", "hcm_department", departmentId,
                "更新部门 " + name + "，状态=" + status);
        return mapDepartment(tenantId, departmentId);
    }

    /**
     * 停用相关数据，入参依次为departmentId 入参。
     *
     * @param departmentId departmentId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Department disableDepartment(String departmentId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        requireOrgAdmin(scope);
        HcmRepository.DepartmentRow existing = requireDepartment(tenantId, departmentId);
        ensureDepartmentCanDisable(tenantId, departmentId);
        repository.updateDepartment(tenantId, departmentId, existing.name(),
                existing.managerEmployeeId(), existing.sortOrder(), "DISABLED", existing.costCenter());
        publishOrgChanged("DEPARTMENT", departmentId, "DISABLED", existing.parentId());
        audit(tenantId, "ORG_DEPARTMENT_DISABLE", "hcm_department", departmentId,
                "停用部门 " + existing.name());
        return mapDepartment(tenantId, departmentId);
    }

    private void ensureDepartmentCanDisable(String tenantId, String departmentId) {
        if (repository.hasChildDepartment(tenantId, departmentId)) {
            throw HcmSupport.conflict("该部门存在下级部门，无法停用");
        }
        if (repository.countEmployeesInDepartment(tenantId, departmentId) > 0) {
            throw HcmSupport.conflict("该部门仍有在职员工，请先完成调岗");
        }
    }

    // ---------------------------------------------------------------- 岗位

    /**
     * 处理相关数据，入参依次为检索关键字。
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Position> positions(String keyword) {
        String tenantId = HcmSupport.requireTenant();
        Map<String, Long> counts = repository.employeeCountByPosition(tenantId);
        String like = keyword == null ? null : keyword.trim().toLowerCase();
        return repository.findPositions(tenantId).stream()
                .filter(row -> like == null || like.isBlank()
                        || row.name().toLowerCase().contains(like)
                        || row.code().toLowerCase().contains(like))
                .map(row -> HcmMapper.position(row, counts))
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Position createPosition(CreatePositionRequest request) {
        String tenantId = HcmSupport.requireTenant();
        requireOrgAdmin(scopeResolver.resolve(tenantId));
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String code = HcmSupport.requireText(request.code(), "岗位编码").toUpperCase();
        String name = HcmSupport.requireText(request.name(), "岗位名称");
        if (repository.positionCodeExists(tenantId, code, null)) {
            throw HcmSupport.conflict("岗位编码已存在：" + code);
        }
        String id = HcmSupport.newId("pos_");
        repository.insertPosition(new HcmRepository.PositionRow(id, tenantId, code, name,
                HcmSupport.trimToNull(request.jobFamily()), HcmSupport.trimToNull(request.jobLevel()),
                "ACTIVE"));
        publishOrgChanged("POSITION", id, "CREATED", null);
        audit(tenantId, "ORG_POSITION_CREATE", "hcm_position", id,
                "新建岗位 " + name + "（" + code + "）");
        return mapPosition(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为positionId 入参、请求体。
     *
     * @param positionId positionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Position updatePosition(String positionId, UpdatePositionRequest request) {
        String tenantId = HcmSupport.requireTenant();
        requireOrgAdmin(scopeResolver.resolve(tenantId));
        HcmRepository.PositionRow existing = repository.findPosition(tenantId, positionId)
                .orElseThrow(() -> ApiException.notFound("岗位不存在：" + positionId));
        String name = request == null || HcmSupport.trimToNull(request.name()) == null
                ? existing.name() : request.name().trim();
        String jobFamily = request == null || request.jobFamily() == null
                ? existing.jobFamily() : HcmSupport.trimToNull(request.jobFamily());
        String jobLevel = request == null || request.jobLevel() == null
                ? existing.jobLevel() : HcmSupport.trimToNull(request.jobLevel());
        String status = request == null || HcmSupport.trimToNull(request.status()) == null
                ? existing.status()
                : HcmSupport.requireEnum(request.status(), RECORD_STATUSES, "status", "ACTIVE");
        if ("DISABLED".equals(status) && repository.countEmployeesInPosition(tenantId, positionId) > 0) {
            throw HcmSupport.conflict("该岗位仍有在职员工，无法停用");
        }
        repository.updatePosition(tenantId, positionId, name, jobFamily, jobLevel, status);
        publishOrgChanged("POSITION", positionId,
                "DISABLED".equals(status) ? "DISABLED" : "UPDATED", null);
        audit(tenantId, "ORG_POSITION_UPDATE", "hcm_position", positionId,
                "更新岗位 " + name + "，状态=" + status);
        return mapPosition(tenantId, positionId);
    }

    /**
     * 停用相关数据，入参依次为positionId 入参。
     *
     * @param positionId positionId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Position disablePosition(String positionId) {
        String tenantId = HcmSupport.requireTenant();
        requireOrgAdmin(scopeResolver.resolve(tenantId));
        HcmRepository.PositionRow existing = repository.findPosition(tenantId, positionId)
                .orElseThrow(() -> ApiException.notFound("岗位不存在：" + positionId));
        if (repository.countEmployeesInPosition(tenantId, positionId) > 0) {
            throw HcmSupport.conflict("该岗位仍有在职员工，无法停用");
        }
        repository.updatePosition(tenantId, positionId, existing.name(), existing.jobFamily(),
                existing.jobLevel(), "DISABLED");
        publishOrgChanged("POSITION", positionId, "DISABLED", null);
        audit(tenantId, "ORG_POSITION_DISABLE", "hcm_position", positionId,
                "停用岗位 " + existing.name());
        return mapPosition(tenantId, positionId);
    }

    // ---------------------------------------------------------------- 编制

    /**
     * 处理相关数据，入参依次为departmentId 入参。
     *
     * @param departmentId departmentId 入参
     *
     * @return 相关数据
     */
    public List<Headcount> headcounts(String departmentId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        if (departmentId != null && !departmentId.isBlank()) {
            HcmRepository.DepartmentRow department = requireDepartment(tenantId, departmentId);
            requireDepartmentVisible(scope, department);
        }
        return repository.findHeadcounts(tenantId, departmentId).stream()
                .filter(row -> {
                    HcmRepository.DepartmentRow department =
                            snapshot.departments().get(row.departmentId());
                    return scope.isAll() || (department != null
                            && scope.canAccessDepartment(department.path()));
                })
                .map(row -> new Headcount(row.departmentId(), row.departmentName(),
                        row.positionId(), row.positionName(), row.plannedCount(), row.filledCount()))
                .toList();
    }

    /**
     * 保存相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Headcount upsertHeadcount(HeadcountRequest request) {
        String tenantId = HcmSupport.requireTenant();
        requireOrgAdmin(scopeResolver.resolve(tenantId));
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String departmentId = HcmSupport.requireText(request.departmentId(), "部门");
        String positionId = HcmSupport.requireText(request.positionId(), "岗位");
        int planned = request.plannedCount() == null ? 0 : request.plannedCount();
        if (planned < 0) {
            throw ApiException.badRequest("编制数量不能为负数");
        }
        HcmRepository.DepartmentRow department = requireDepartment(tenantId, departmentId);
        if (!"ACTIVE".equals(department.status())) {
            throw ApiException.badRequest("部门已停用：" + departmentId);
        }
        HcmRepository.PositionRow position = repository.findPosition(tenantId, positionId)
                .orElseThrow(() -> ApiException.badRequest("岗位不存在：" + positionId));
        if (!"ACTIVE".equals(position.status())) {
            throw ApiException.badRequest("岗位已停用：" + positionId);
        }
        long filled = repository.countEmployeesInDepartmentPosition(tenantId, departmentId, positionId);
        if (planned < filled) {
            throw HcmSupport.conflict("编制数量不能小于在岗人数 " + filled);
        }
        if (repository.updateHeadcount(tenantId, departmentId, positionId, planned) == 0) {
            repository.insertHeadcount(tenantId, departmentId, positionId, planned);
        }
        publishOrgChanged("HEADCOUNT", departmentId + ":" + positionId, "UPDATED", departmentId);
        audit(tenantId, "ORG_HEADCOUNT_UPDATE", "hcm_headcount",
                departmentId + ":" + positionId,
                "调整编制 " + department.name() + "/" + position.name() + " 为 " + planned);
        return repository.findHeadcount(tenantId, departmentId, positionId)
                .map(row -> new Headcount(row.departmentId(), row.departmentName(),
                        row.positionId(), row.positionName(), row.plannedCount(), row.filledCount()))
                .orElseThrow(() -> HcmSupport.serviceUnavailable("编制保存失败，请重试"));
    }

    // ---------------------------------------------------------------- 法人 / 元数据

    /**
     * 处理法务。
     *
     * @return 法务
     */
    public List<LegalEntity> legalEntities() {
        String tenantId = HcmSupport.requireTenant();
        return repository.findLegalEntities(tenantId).stream()
                .map(row -> new LegalEntity(row.id(), row.name(), row.shortName(),
                        row.creditCode(), row.status()))
                .toList();
    }

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    public MetaOptions metaOptions() {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        List<Ref> departments = snapshot.departments().values().stream()
                .filter(row -> "ACTIVE".equals(row.status()))
                .filter(row -> scope.isAll() || scope.canAccessDepartment(row.path()))
                .map(row -> new Ref(row.id(), row.name(), row.code()))
                .toList();
        List<Ref> positions = snapshot.positions().values().stream()
                .filter(row -> "ACTIVE".equals(row.status()))
                .map(row -> new Ref(row.id(), row.name(), row.code()))
                .toList();
        return new MetaOptions(
                List.of(new Option("MALE", "男"), new Option("FEMALE", "女")),
                List.of(new Option("FULL_TIME", "全职"), new Option("PART_TIME", "兼职"),
                        new Option("INTERN", "实习"), new Option("DISPATCH", "劳务派遣")),
                List.of(new Option("PROBATION", "试用期"), new Option("ACTIVE", "在职"),
                        new Option("LEFT", "已离职")),
                List.of(new Option("FIXED_TERM", "固定期限"), new Option("OPEN_ENDED", "无固定期限"),
                        new Option("INTERNSHIP", "实习协议")),
                List.of(new Option("ONBOARDED", "入职"), new Option("REGULARIZED", "转正"),
                        new Option("TRANSFERRED", "调岗"), new Option("OFFBOARDED", "离职")),
                legalEntities(), departments, positions);
    }

    // ---------------------------------------------------------------- 内部

    HcmRepository.DepartmentRow requireDepartment(String tenantId, String id) {
        return repository.findDepartment(tenantId, id)
                .orElseThrow(() -> ApiException.notFound("部门不存在：" + id));
    }

    HcmRepository.PositionRow requirePosition(String tenantId, String id) {
        return repository.findPosition(tenantId, id)
                .orElseThrow(() -> ApiException.badRequest("岗位不存在：" + id));
    }

    void requireDepartmentVisible(HcmScope scope, HcmRepository.DepartmentRow department) {
        if (!scope.canAccessDepartment(department.path())) {
            throw ApiException.forbidden("无权访问该部门数据");
        }
    }

    void requireActiveEmployeeIfPresent(String tenantId, String employeeId, String field) {
        String id = HcmSupport.trimToNull(employeeId);
        if (id == null) {
            return;
        }
        HcmRepository.EmployeeRow employee = repository.findEmployee(tenantId, id)
                .orElseThrow(() -> ApiException.badRequest(field + "不存在：" + id));
        if ("LEFT".equals(employee.status())) {
            throw ApiException.badRequest(field + "已离职：" + id);
        }
    }

    private void requireOrgAdmin(HcmScope scope) {
        if (!scope.isAll()) {
            throw ApiException.forbidden("仅 HR 管理员可维护组织架构");
        }
    }

    private Department mapDepartment(String tenantId, String id) {
        HcmLookup.Snapshot snapshot = lookup.load(tenantId);
        HcmRepository.DepartmentRow row = snapshot.departments().get(id);
        if (row == null) {
            row = requireDepartment(tenantId, id);
        }
        return HcmMapper.department(row, snapshot, repository.employeeCountByDepartment(tenantId));
    }

    private Position mapPosition(String tenantId, String id) {
        HcmRepository.PositionRow row = repository.findPosition(tenantId, id)
                .orElseThrow(() -> ApiException.notFound("岗位不存在：" + id));
        return HcmMapper.position(row, repository.employeeCountByPosition(tenantId));
    }

    void publishOrgChanged(String entityType, String entityId, String action, String parentId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("entityType", entityType);
        payload.put("entityId", entityId);
        payload.put("action", action);
        payload.put("tenantId", TenantContext.tenantId());
        payload.put("parentId", parentId);
        payload.put("changedAt", Instant.now().toString());
        eventPublisher.publish(HcmTopics.ORG_CHANGED, HcmTopics.ORG_CHANGED, payload);
    }

    void audit(String tenantId, String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, objectType, objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
