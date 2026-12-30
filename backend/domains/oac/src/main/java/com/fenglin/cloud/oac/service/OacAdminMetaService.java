package com.fenglin.cloud.oac.service;

import org.springframework.stereotype.Service;

import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminMetaOptions;

/**
 * 行政服务元数据：状态机、餐次、费用类别与服务台优先级的统一字典。
 */
@Service
public class OacAdminMetaService {

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    public AdminMetaOptions metaOptions() {
        OacSupport.requireTenant();
        return new AdminMetaOptions(
                OacAdminSupport.options(OacSupport.ADMIN_VEHICLE_STATUSES,
                        OacSupport::adminVehicleStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_DRIVER_STATUSES,
                        OacSupport::adminDriverStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_VEHICLE_REQUEST_STATUSES,
                        OacSupport::adminVehicleRequestStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_VISITOR_STATUSES,
                        OacSupport::adminVisitorStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_ACCESS_PASS_STATUSES,
                        OacSupport::adminAccessPassStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_SUPPLY_REQUEST_STATUSES,
                        OacSupport::adminSupplyRequestStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_MEAL_TYPES,
                        OacSupport::adminMealTypeLabel),
                OacAdminSupport.options(OacSupport.ADMIN_MEAL_ORDER_STATUSES,
                        OacSupport::adminMealOrderStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_SUBSIDY_STATUSES,
                        OacSupport::adminSubsidyStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_DORM_ROOM_STATUSES,
                        OacSupport::adminDormRoomStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_DORM_GENDERS,
                        OacSupport::adminDormGenderLabel),
                OacAdminSupport.options(OacSupport.ADMIN_DORM_ASSIGNMENT_STATUSES,
                        OacSupport::adminDormAssignmentStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_EXPENSE_CATEGORIES,
                        OacSupport::adminExpenseCategoryLabel),
                OacAdminSupport.options(OacSupport.ADMIN_EXPENSE_STATUSES,
                        OacSupport::adminExpenseStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_CLAIM_STATUSES,
                        OacSupport::adminClaimStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_CATALOG_CATEGORIES,
                        OacSupport::adminCatalogCategoryLabel),
                OacAdminSupport.options(OacSupport.ADMIN_TICKET_STATUSES,
                        OacSupport::adminTicketStatusLabel),
                OacAdminSupport.options(OacSupport.ADMIN_TICKET_PRIORITIES,
                        OacSupport::adminPriorityLabel));
    }
}
