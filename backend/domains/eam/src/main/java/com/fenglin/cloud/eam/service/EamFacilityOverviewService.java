package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.eam.dto.EamFacilityDtos.Booking;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyAllocation;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.FacilityOverview;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.FacilityTotals;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Occupancy;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Visitor;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkOrder;

/**
 * 设施与空间总览：空间规模、工位占用率、当日会议与访客、未闭环物业工单与当期能耗分摊。
 * 金额与占用率口径与各明细页保持一致。
 */
@Service
public class EamFacilityOverviewService {

    private final JdbcTemplate jdbc;
    private final EamSpaceService spaceService;
    private final EamBookingService bookingService;
    private final EamVisitorService visitorService;
    private final EamWorkOrderService workOrderService;
    private final EamEnergyService energyService;

    public EamFacilityOverviewService(JdbcTemplate jdbc, EamSpaceService spaceService,
                                      EamBookingService bookingService,
                                      EamVisitorService visitorService,
                                      EamWorkOrderService workOrderService,
                                      EamEnergyService energyService) {
        this.jdbc = jdbc;
        this.spaceService = spaceService;
        this.bookingService = bookingService;
        this.visitorService = visitorService;
        this.workOrderService = workOrderService;
        this.energyService = energyService;
    }

    /**
     * 处理相关数据，入参依次为期间。
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public FacilityOverview overview(String period) {
        String tenantId = EamSupport.requireTenant();
        YearMonth month = period == null || period.isBlank()
                ? YearMonth.now() : EamFacilitySupport.period(period, "统计期间");
        String periodNo = month.toString();
        LocalDate today = LocalDate.now();
        Occupancy occupancy = spaceService.occupancy(null);
        int buildings = count("SELECT COUNT(*) FROM eam_building WHERE tenant_id = ?", tenantId);
        int floors = count("SELECT COUNT(*) FROM eam_floor WHERE tenant_id = ?", tenantId);
        int rooms = count("SELECT COUNT(*) FROM eam_room WHERE tenant_id = ?", tenantId);
        int meetingRooms = count(
                "SELECT COUNT(*) FROM eam_meeting_room WHERE tenant_id = ?", tenantId);
        int bookingsToday = count("""
                SELECT COUNT(*) FROM eam_room_booking
                WHERE tenant_id = ? AND booking_date = ? AND status = 'BOOKED'
                """, tenantId, today);
        List<Booking> todayBookings = bookingService.bookingsOn(today, 5);
        List<Visitor> activeVisitors = visitorService.byStatus("CHECKED_IN", 5);
        List<WorkOrder> openWorkOrders = workOrderService.openOrders(5);
        List<EnergyAllocation> allocations = energyService.allocations(periodNo);
        BigDecimal energyAmount = energyService.energyAmount(tenantId, periodNo);
        FacilityTotals totals = new FacilityTotals(buildings, floors, rooms, meetingRooms,
                occupancy.totalSeats(), occupancy.occupiedSeats(), occupancy.occupancyRate(),
                bookingsToday, visitorService.countOn(today),
                visitorService.countByStatus("PENDING"), workOrderService.openCount(), energyAmount);
        return new FacilityOverview(periodNo, totals, occupancy.byBuilding(), todayBookings,
                activeVisitors, allocations, openWorkOrders);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
