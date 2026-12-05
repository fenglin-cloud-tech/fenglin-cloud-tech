package com.fenglin.rnd.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.rnd.RndErrorCode;
import com.fenglin.rnd.mapper.CommonsMapper;
import com.fenglin.rnd.mapper.ProductMapper;
import com.fenglin.rnd.support.RndAudit;
import com.fenglin.rnd.support.RndContext;
import com.fenglin.rnd.support.Rows;
import com.fenglin.rnd.web.dto.RndDtos.MemberCreateRequest;
import com.fenglin.rnd.web.dto.RndDtos.MemberUpdateRequest;
import com.fenglin.rnd.web.dto.RndDtos.MemberView;
import com.fenglin.rnd.web.dto.RndDtos.ProductCreateRequest;
import com.fenglin.rnd.web.dto.RndDtos.ProductUpdateRequest;
import com.fenglin.rnd.web.dto.RndDtos.ProductView;
import com.fenglin.rnd.web.dto.RndDtos.StatusSaveRequest;
import com.fenglin.rnd.web.dto.RndDtos.StatusView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * E1 产品与成员：产品创建时落库默认需求状态方案，负责人自动成为 owner 成员。
 */
@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductMapper productMapper;
    private final CommonsMapper commonsMapper;
    private final RndAudit audit;

    public ProductService(ProductMapper productMapper, CommonsMapper commonsMapper, RndAudit audit) {
        this.productMapper = productMapper;
        this.commonsMapper = commonsMapper;
        this.audit = audit;
    }

    @Transactional
    public ProductView create(ProductCreateRequest request) {
        long tenantId = RndContext.tenantId();
        long userId = RndContext.userId();
        String code = RndContext.requireText(request.productCode(), "productCode");
        String name = RndContext.requireText(request.name(), "name");
        if (productMapper.countProductCode(tenantId, code) > 0) {
            throw new BizException(RndErrorCode.PRODUCT_CODE_DUPLICATED);
        }
        long id = IdWorker.getId();
        long ownerId = request.ownerId() == null ? userId : request.ownerId();
        productMapper.insertProduct(id, tenantId, code, name, RndContext.text(request.productLine()), ownerId,
                request.visibility() == null ? "private" : request.visibility(),
                request.sprintCycleDays() == null ? 14 : request.sprintCycleDays(),
                RndContext.text(request.description()), userId);
        commonsMapper.insertDefaultRequirementStatus(IdWorker.getId(), tenantId, id, userId);
        productMapper.insertMember(IdWorker.getId(), tenantId, id, ownerId, "owner", "all", userId);
        audit.publish("PRODUCT_CREATED", "create", "devops_product", id, "medium");
        return get(id);
    }

    @Transactional
    public ProductView update(long id, ProductUpdateRequest request) {
        long tenantId = RndContext.tenantId();
        long userId = RndContext.userId();
        Map<String, Object> row = productMapper.findProduct(tenantId, id);
        if (row == null) {
            throw new BizException(RndErrorCode.RESOURCE_NOT_FOUND);
        }
        String name = request.name() == null ? Rows.str(row, "name")
                : RndContext.requireText(request.name(), "name");
        String productLine = request.productLine() == null
                ? Rows.str(row, "productLine") : request.productLine();
        long ownerId = request.ownerId() == null ? Rows.lng(row, "ownerId") : request.ownerId();
        String visibility = request.visibility() == null ? Rows.str(row, "visibility") : request.visibility();
        int sprintCycleDays = request.sprintCycleDays() == null
                ? Rows.intg(row, "sprintCycleDays") : request.sprintCycleDays();
        String description = request.description() == null
                ? Rows.str(row, "description") : request.description();
        String status = request.status() == null ? Rows.str(row, "status") : request.status();
        productMapper.updateProduct(id, tenantId, name, productLine, ownerId, visibility, sprintCycleDays,
                description, status, userId);
        // 负责人变更时确保新负责人具备 owner 成员身份，避免权限悬空
        if (ownerId != Rows.lng(row, "ownerId") && productMapper.countMember(tenantId, id, ownerId) == 0) {
            productMapper.insertMember(IdWorker.getId(), tenantId, id, ownerId, "owner", "all", userId);
        }
        audit.publish("PRODUCT_UPDATED", "update", "devops_product", id, "medium");
        return get(id);
    }

    /**
     * 产品删除：仅允许删除无任何研发数据的产品；有数据时提示改用归档（status=archived）。
     * 归档走既有 PUT /products/{id} 的状态字段，不新增表也不做物理删除。
     */
    @Transactional
    public void delete(long id) {
        long tenantId = RndContext.tenantId();
        requireProduct(tenantId, id);
        if (productMapper.countProductRefs(tenantId, id) > 0) {
            throw new BizException(RndErrorCode.PRODUCT_NOT_EMPTY);
        }
        productMapper.deleteProduct(tenantId, id, RndContext.userId());
        audit.publish("PRODUCT_DELETED", "delete", "devops_product", id, "medium");
    }

    public ProductView get(long id) {        long tenantId = RndContext.tenantId();
        Map<String, Object> row = productMapper.findProduct(tenantId, id);
        if (row == null) {
            throw new BizException(RndErrorCode.RESOURCE_NOT_FOUND);
        }
        return toView(row);
    }

    public List<ProductView> list(String status, Integer page, Integer size) {
        return productMapper.listProducts(RndContext.tenantId(), RndContext.text(status),
                        RndContext.size(size), RndContext.offset(page, size))
                .stream().map(ProductService::toView).toList();
    }

    @Transactional
    public MemberView addMember(long productId, MemberCreateRequest request) {
        long tenantId = RndContext.tenantId();
        long userId = RndContext.userId();
        requireProduct(tenantId, productId);
        long memberUserId = request.userId() == null ? userId : request.userId();
        if (productMapper.countMember(tenantId, productId, memberUserId) > 0) {
            throw new BizException(RndErrorCode.MEMBER_DUPLICATED);
        }
        long id = IdWorker.getId();
        productMapper.insertMember(id, tenantId, productId, memberUserId,
                request.roleCode() == null ? "developer" : request.roleCode(),
                request.dataScope() == null ? "self" : request.dataScope(), userId);
        audit.publish("DEVOPS_MEMBER_ADDED", "create", "devops_product_member", id, "low");
        return listMembers(productId).stream().filter(m -> m.id() == id).findFirst()
                .orElseThrow(() -> new BizException(RndErrorCode.RESOURCE_NOT_FOUND));
    }

    @Transactional
    public MemberView updateMember(long productId, long memberId, MemberUpdateRequest request) {
        long tenantId = RndContext.tenantId();
        long userId = RndContext.userId();
        requireProduct(tenantId, productId);
        Map<String, Object> row = productMapper.findMember(tenantId, productId, memberId);
        if (row == null) {
            throw new BizException(RndErrorCode.RESOURCE_NOT_FOUND);
        }
        String roleCode = request.roleCode() == null ? Rows.str(row, "roleCode") : request.roleCode();
        String dataScope = request.dataScope() == null ? Rows.str(row, "dataScope") : request.dataScope();
        productMapper.updateMember(tenantId, productId, memberId, roleCode, dataScope, userId);
        audit.publish("DEVOPS_MEMBER_UPDATED", "update", "devops_product_member", memberId, "low");
        return toMemberView(productMapper.findMember(tenantId, productId, memberId));
    }

    @Transactional
    public void deleteMember(long productId, long memberId) {
        long tenantId = RndContext.tenantId();
        requireProduct(tenantId, productId);
        if (productMapper.deleteMember(tenantId, productId, memberId, RndContext.userId()) == 0) {
            throw new BizException(RndErrorCode.RESOURCE_NOT_FOUND);
        }
        audit.publish("DEVOPS_MEMBER_DELETED", "delete", "devops_product_member", memberId, "low");
    }

    public List<MemberView> listMembers(long productId) {
        long tenantId = RndContext.tenantId();
        requireProduct(tenantId, productId);
        return productMapper.listMembers(tenantId, productId).stream()
                .map(ProductService::toMemberView)
                .toList();
    }

    private static MemberView toMemberView(Map<String, Object> row) {
        return new MemberView(Rows.lng(row, "id"), Rows.lng(row, "productId"), Rows.lng(row, "userId"),
                Rows.str(row, "roleCode"), Rows.str(row, "dataScope"), Rows.str(row, "createdAt"));
    }

    public List<StatusView> listStatuses(long productId) {
        long tenantId = RndContext.tenantId();
        requireProduct(tenantId, productId);
        return productMapper.listStatuses(tenantId, productId).stream()
                .map(row -> new StatusView(Rows.lng(row, "id"), Rows.str(row, "statusCode"),
                        Rows.str(row, "statusName"), Rows.str(row, "category"), Rows.str(row, "color"),
                        Rows.intg(row, "sortNo")))
                .toList();
    }

    /**
     * 新增需求状态方案项：编码在产品内唯一，类别限定 todo/doing/done。
     */
    @Transactional
    public StatusView createStatus(long productId, StatusSaveRequest request) {
        long tenantId = RndContext.tenantId();
        long userId = RndContext.userId();
        requireProduct(tenantId, productId);
        String code = normalizeStatusCode(request.statusCode());
        String name = RndContext.requireText(request.statusName(), "statusName");
        String category = normalizeCategory(request.category());
        if (productMapper.countStatusByCode(tenantId, productId, code, 0L) > 0) {
            throw new BizException(RndErrorCode.STATUS_CODE_DUPLICATED);
        }
        long id = IdWorker.getId();
        int sortNo = request.sortNo() == null ? (int) productMapper.countStatuses(tenantId, productId) + 1
                : request.sortNo();
        productMapper.insertStatus(id, tenantId, productId, code, name, category,
                RndContext.text(request.color()), sortNo, userId);
        audit.publish("REQUIREMENT_STATUS_CREATED", "create", "devops_requirement_status", id, "low");
        return toStatusView(productMapper.findStatusById(tenantId, productId, id));
    }

    /**
     * 编辑需求状态方案项：编码不可变，仅允许调整名称、类别、颜色与排序。
     */
    @Transactional
    public StatusView updateStatus(long productId, long statusId, StatusSaveRequest request) {
        long tenantId = RndContext.tenantId();
        long userId = RndContext.userId();
        requireProduct(tenantId, productId);
        Map<String, Object> row = productMapper.findStatusById(tenantId, productId, statusId);
        if (row == null) {
            throw new BizException(RndErrorCode.REQUIREMENT_STATUS_INVALID);
        }
        String name = request.statusName() == null ? Rows.str(row, "statusName")
                : RndContext.requireText(request.statusName(), "statusName");
        String category = request.category() == null ? Rows.str(row, "category")
                : normalizeCategory(request.category());
        String color = request.color() == null ? Rows.str(row, "color") : RndContext.text(request.color());
        int sortNo = request.sortNo() == null ? Rows.intVal(row, "sortNo") : request.sortNo();
        productMapper.updateStatus(tenantId, productId, statusId, name, category, color, sortNo, userId);
        audit.publish("REQUIREMENT_STATUS_UPDATED", "update", "devops_requirement_status", statusId, "low");
        return toStatusView(productMapper.findStatusById(tenantId, productId, statusId));
    }

    /**
     * 删除需求状态方案项：TODO 为需求创建入口，且已被需求引用或为最后一项时禁止删除。
     */
    @Transactional
    public void deleteStatus(long productId, long statusId) {
        long tenantId = RndContext.tenantId();
        long userId = RndContext.userId();
        requireProduct(tenantId, productId);
        Map<String, Object> row = productMapper.findStatusById(tenantId, productId, statusId);
        if (row == null) {
            throw new BizException(RndErrorCode.REQUIREMENT_STATUS_INVALID);
        }
        if ("TODO".equals(Rows.str(row, "statusCode"))) {
            throw new BizException(RndErrorCode.STATUS_DEFAULT_PROTECTED);
        }
        if (productMapper.countStatuses(tenantId, productId) <= 1) {
            throw new BizException(RndErrorCode.STATUS_LAST_REMAINING);
        }
        if (productMapper.countRequirementsByStatus(tenantId, statusId) > 0) {
            throw new BizException(RndErrorCode.STATUS_IN_USE);
        }
        productMapper.deleteStatus(tenantId, productId, statusId, userId);
        audit.publish("REQUIREMENT_STATUS_DELETED", "delete", "devops_requirement_status", statusId, "low");
    }

    private static StatusView toStatusView(Map<String, Object> row) {
        return new StatusView(Rows.lng(row, "id"), Rows.str(row, "statusCode"), Rows.str(row, "statusName"),
                Rows.str(row, "category"), Rows.str(row, "color"), Rows.intg(row, "sortNo"));
    }

    private static String normalizeStatusCode(String value) {
        String code = RndContext.requireText(value, "statusCode").toUpperCase();
        if (!code.matches("[A-Z][A-Z0-9_]{0,31}")) {
            throw new BizException(RndErrorCode.PARAM_INVALID);
        }
        return code;
    }

    private static String normalizeCategory(String value) {
        String category = RndContext.requireText(value, "category").toLowerCase();
        if (!List.of("todo", "doing", "done").contains(category)) {
            throw new BizException(RndErrorCode.PARAM_INVALID);
        }
        return category;
    }

    public void requireProduct(long tenantId, long productId) {
        if (productMapper.countProduct(tenantId, productId) == 0) {
            throw new BizException(RndErrorCode.RESOURCE_NOT_FOUND);
        }
    }

    public static ProductView toView(Map<String, Object> row) {
        return new ProductView(Rows.lng(row, "id"), Rows.str(row, "productCode"), Rows.str(row, "name"),
                Rows.str(row, "productLine"), Rows.lng(row, "ownerId"), Rows.str(row, "visibility"),
                Rows.str(row, "status"), Rows.intg(row, "sprintCycleDays"), Rows.str(row, "description"),
                Rows.str(row, "createdAt"));
    }
}
