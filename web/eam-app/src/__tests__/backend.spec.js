import { describe, expect, it } from 'vitest'
import {
  toAccessPermissions,
  toAccessRecords,
  toActionRequest,
  toAsset,
  toAssetDetail,
  toAssetPage,
  toBooking,
  toBookingPage,
  toBookingRequest,
  toDepreciationPreview,
  toEnergyAllocations,
  toEnergyMeters,
  toFacilityBuildings,
  toFacilityOverview,
  toInventoryPlan,
  toMeetingRooms,
  toMeta,
  toMeterReadingRequest,
  toOverview,
  toSeatPage,
  toSeatAssignRequest,
  toVisitor,
  toVisitorRequest,
  toVisitors,
  toWorkOrder,
  toWorkOrders,
  toWorkOrderRequest
} from '../backend'

describe('真实接口适配层', () => {
  it('兼容 originalCost / netBookValue 等契约字段命名', () => {
    const asset = toAsset({
      id: 'a1',
      code: 'FA-0001',
      assetName: '测试服务器',
      category: { id: 'cat_it', name: '电子设备' },
      department: { id: 'd_rd', name: '平台研发部' },
      location: { id: 'loc_sh', name: '上海张江', company: '上海总部' },
      status: 'IN_USE',
      originalCost: 100000,
      accumulatedDepreciation: 20000,
      netBookValue: 80000,
      monthlyAmount: 1500,
      depreciationMethod: 'STRAIGHT_LINE',
      usefulLife: 60,
      inServiceDate: '2025-01-01',
      movements: [{ occurredAt: '2026-12-01T10:00:00', title: '领用', operator: '管理员' }],
      files: [{ fileName: '发票.pdf', fileSize: '1 MB' }],
      depreciations: [{ periodNo: '2026-11', amount: 1500, accumulated: 20000, netBookValue: 80000 }]
    })

    expect(asset.assetNo).toBe('FA-0001')
    expect(asset.name).toBe('测试服务器')
    expect(asset.categoryName).toBe('电子设备')
    expect(asset.departmentName).toBe('平台研发部')
    expect(asset.locationName).toBe('上海张江')
    expect(asset.originalValue).toBe(100000)
    expect(asset.netValue).toBe(80000)
    expect(asset.monthlyDepreciation).toBe(1500)
    expect(asset.startDate).toBe('2025-01-01')
    expect(asset.timeline[0].title).toBe('领用')
    expect(asset.attachments[0].name).toBe('发票.pdf')
    expect(asset.depreciationSchedule[0].period).toBe('2026-11')
  })

  it('台账分页兼容 items 与 records', () => {
    const page = toAssetPage({
      records: [{ id: 'a1', name: '资产 A', originalValue: 100, netValue: 80 }],
      total: 21,
      page: 2,
      size: 10
    })
    expect(page.items).toHaveLength(1)
    expect(page.total).toBe(21)
    expect(page.page).toBe(2)
  })

  it('总览兼容 categories / statuses 结构', () => {
    const overview = toOverview({
      period: '2026-12',
      totals: { assetCount: 21, originalCost: 1000, netBookValue: 600, currentMonthDepreciation: 10 },
      categories: [{ id: 'cat_it', categoryName: '电子设备', count: 5, originalCost: 800, netBookValue: 500, ratio: 0.8 }],
      statuses: [{ status: 'IN_USE', label: '使用中', count: 18, ratio: 0.9 }],
      movements: [{ assetId: 'a1', assetNo: 'FA-1', name: '资产 A', at: '2026-12-01', title: '领用' }]
    })

    expect(overview.totals.count).toBe(21)
    expect(overview.totals.originalValue).toBe(1000)
    expect(overview.byCategory[0].name).toBe('电子设备')
    expect(overview.byStatus[0].name).toBe('使用中')
    expect(overview.recentMovements[0].assetName).toBe('资产 A')
  })

  it('动作入参仅提交契约字段', () => {
    expect(
      toActionRequest('transfer', {
        departmentId: 'd_rd',
        locationId: 'loc_sh',
        date: '2026-12-18',
        remark: '组织调整',
        userName: '不应提交'
      })
    ).toEqual({
      departmentId: 'd_rd',
      departmentName: null,
      custodianId: null,
      custodianName: null,
      locationId: 'loc_sh',
      date: '2026-12-18',
      reason: '组织调整'
    })

    expect(
      toActionRequest('dispose', {
        scrapReason: '老化',
        scrapDate: '2026-12-18',
        income: 800
      })
    ).toEqual({
      disposeType: 'SCRAP',
      disposeDate: '2026-12-18',
      income: 800,
      reason: '老化'
    })
  })

  it('基础数据与盘点任务兼容契约返回', () => {
    const meta = toMeta({
      currentPeriod: '2026-12',
      categories: [{ id: 'c1', code: 'EAM-IT', name: '电子设备', usefulLife: 36, salvageRate: 0.05 }],
      locations: [{ id: 'l1', code: 'LOC-1', name: '上海张江' }],
      departments: [{ id: 'd1', name: '平台研发部' }]
    })
    expect(meta.categories[0].usefulLifeMonths).toBe(36)
    expect(meta.categories[0].residualRate).toBe(0.05)
    expect(meta.departments[0].name).toBe('平台研发部')

    const plan = toInventoryPlan(
      {
        id: 'p1',
        planNo: 'INV-2026-001',
        status: 'IN_PROGRESS',
        startDate: '2026-12-20',
        gainCount: 1,
        lossCount: 2,
        tasks: [
          {
            id: 't1',
            assetNo: 'FA-1',
            assetName: '资产 A',
            result: 'MISSING',
            handled: false,
            expectedLocationName: '上海张江'
          }
        ]
      },
      { withTasks: true }
    )
    expect(plan.code).toBe('INV-2026-001')
    expect(plan.plannedDate).toBe('2026-12-20')
    expect(plan.surplusCount).toBe(1)
    expect(plan.deficitCount).toBe(2)
    expect(plan.tasks[0].result).toBe('MISSING')
    expect(plan.tasks[0].name).toBe('资产 A')
    expect(plan.tasks[0].expectedLocationName).toBe('上海张江')

    const preview = toDepreciationPreview({
      period: '2026-12',
      assetCount: 1,
      totalAmount: 100,
      items: [{ assetId: 'a1', assetNo: 'FA-1', assetName: '资产 A', amount: 100, netBefore: 1000 }]
    })
    expect(preview.amount).toBe(100)
    expect(preview.items[0].name).toBe('资产 A')
    expect(preview.items[0].accumulatedBefore).toBe(1000)
    expect(preview.items[0].status).toBe('NORMAL')
  })

  it('详情接口 { asset, timeline } 包装被展开', () => {
    const detail = toAssetDetail({
      asset: { id: 'a1', assetNo: 'FA-1', name: '资产 A', status: 'IN_USE' },
      timeline: [
        {
          id: 'e1',
          eventType: 'PURCHASE',
          eventTypeLabel: '购置入账',
          eventDate: '2026-01-01',
          operator: '资产管理员',
          remark: '验收入账'
        }
      ]
    })
    expect(detail.assetNo).toBe('FA-1')
    expect(detail.timeline[0].title).toBe('购置入账')
    expect(detail.timeline[0].at).toBe('2026-01-01')
    expect(detail.timeline[0].detail).toBe('验收入账')
  })

  it('设施与访客契约字段兼容：capacity / seatNo / bookingDate / checkedInAt', () => {
    const overview = toFacilityOverview({
      buildingCount: 3,
      floorCount: 8,
      roomCount: 22,
      seats: { count: 210, occupiedCount: 164, vacantCount: 28, occupancyRate: 0.78 },
      meetingRooms: { total: 6, bookingCount: 6, conflicts: 1 },
      visitors: { total: 10, pending: 2, checkedIn: 2, checkedOut: 2 },
      energy: { period: '2026-12', meters: 6, usage: 165000, totalAmount: 141900 },
      workOrders: { total: 8, open: 6, overdue: 1 }
    })
    expect(overview.buildings).toBe(3)
    expect(overview.seats.total).toBe(210)
    expect(overview.seats.occupancyRate).toBe(0.78)
    expect(overview.meeting.conflictCount).toBe(1)
    expect(overview.visitors.onSite).toBe(2)
    expect(overview.energy.amount).toBe(141900)
    expect(overview.workOrders.active).toBe(6)

    const buildings = toFacilityBuildings({
      items: [
        {
          id: 'b1',
          name: '上海张江总部大厦',
          floors: [
            {
              id: 'f1',
              floorName: '12F',
              rooms: [{ id: 'r1', roomNo: '12F-01', roomName: '研发区', roomType: 'OFFICE', capacity: 16, occupied: 12 }]
            }
          ]
        }
      ]
    })
    expect(buildings[0].floors[0].name).toBe('12F')
    expect(buildings[0].floors[0].rooms[0].seatTotal).toBe(16)
    expect(buildings[0].floors[0].rooms[0].seatVacant).toBe(4)

    const seats = toSeatPage({
      records: [
        { id: 's1', seatNo: '12F-01-01', occupant: '陈涛', occupantNo: 'FL001', status: 'OCCUPIED' }
      ]
    })
    expect(seats.items[0].code).toBe('12F-01-01')
    expect(seats.items[0].assignee).toBe('陈涛')
    expect(seats.items[0].employeeNo).toBe('FL001')

    const bookings = toBookingPage({
      items: [
        {
          id: 'bk1',
          roomId: 'r1',
          bookingDate: '2026-12-19',
          start: '09:00',
          end: '10:00',
          subject: '产品评审'
        }
      ]
    })
    expect(bookings.items[0].date).toBe('2026-12-19')
    expect(bookings.items[0].startTime).toBe('09:00')
    expect(bookings.items[0].title).toBe('产品评审')

    const visitors = toVisitors({
      items: [{ id: 'v1', visitorName: '郭晓', checkedInAt: '2026-12-19 10:00', status: 'CHECKED_IN' }]
    })
    expect(visitors[0].name).toBe('郭晓')
    expect(visitors[0].checkInAt).toBe('2026-12-19 10:00')

    const allocations = toEnergyAllocations({
      period: '2026-12',
      records: [{ periodNo: '2026-12', departmentName: '平台研发部', cost: 39732, ratio: 0.28 }]
    })
    expect(allocations.period).toBe('2026-12')
    expect(allocations.items[0].department).toBe('平台研发部')
    expect(allocations.totalAmount).toBe(39732)

    const orders = toWorkOrders({
      items: [{ id: 'w1', orderNo: 'WO-1', orderType: 'REPAIR', reporterName: '周敏', handler: '物业班组' }]
    })
    expect(orders[0].no).toBe('WO-1')
    expect(orders[0].type).toBe('REPAIR')
    expect(orders[0].reporter).toBe('周敏')
    expect(orders[0].assignee).toBe('物业班组')
  })
})

// 以下样例取自 ecosystem/contracts/openapi/eam.yaml 的设施与空间 schema
describe('设施与空间契约映射', () => {
  it('FacilityOverview 按 totals / todayBookings / activeVisitors 汇总', () => {
    const overview = toFacilityOverview({
      period: '2026-12',
      totals: {
        buildings: 3,
        floors: 8,
        rooms: 22,
        meetingRooms: 6,
        totalSeats: 210,
        occupiedSeats: 164,
        occupancyRate: 0.781,
        bookingsToday: 6,
        visitorsToday: 10,
        pendingVisitors: 2,
        openWorkOrders: 4,
        energyAmount: 141900
      },
      byBuilding: [{ buildingId: 'bld_1', totalSeats: 210, occupiedSeats: 164, occupancyRate: 0.781 }],
      todayBookings: [
        {
          id: 'bkg_1',
          meetingRoomId: 'mr_1',
          roomName: '5F 大会议室',
          bookingDate: '2026-12-19',
          startTime: '09:00',
          endTime: '10:30',
          title: '产品评审',
          attendeeCount: 6,
          status: 'BOOKED'
        },
        {
          id: 'bkg_2',
          meetingRoomId: 'mr_1',
          roomName: '5F 大会议室',
          bookingDate: '2026-12-19',
          startTime: '10:00',
          endTime: '11:00',
          title: '架构讨论',
          attendeeCount: 4,
          status: 'BOOKED'
        },
        {
          id: 'bkg_3',
          meetingRoomId: 'mr_1',
          bookingDate: '2026-12-19',
          startTime: '10:00',
          endTime: '11:00',
          title: '已取消',
          status: 'CANCELLED'
        }
      ],
      activeVisitors: [
        { id: 'vis_1', visitorName: '张伟', scheduledStart: '2026-12-19T10:00:00', status: 'REGISTERED' },
        { id: 'vis_2', visitorName: '郭晓', scheduledStart: '2026-12-19T09:00:00', status: 'CHECKED_IN' }
      ],
      energyAllocations: [
        {
          id: 'alloc_1',
          period: '2026-12',
          buildingName: '上海总部大厦',
          basis: 'AREA',
          shareRatio: 0.28,
          usageAmount: 46200,
          allocatedAmount: 39732
        }
      ],
      openWorkOrders: [
        {
          id: 'wo_1',
          orderType: 'REPAIR',
          title: '净水器漏水',
          description: '进水管接口渗水',
          priority: 'URGENT',
          status: 'IN_PROGRESS',
          submittedAt: '2026-12-19T08:00:00'
        }
      ]
    })

    expect(overview.buildings).toBe(3)
    expect(overview.floors).toBe(8)
    expect(overview.rooms).toBe(22)
    expect(overview.seats).toMatchObject({ total: 210, occupied: 164, vacant: 46, occupancyRate: 0.781 })
    expect(overview.meeting).toMatchObject({ roomCount: 6, todayBookingCount: 6, conflictCount: 1 })
    expect(overview.visitors).toMatchObject({ total: 10, pending: 2, approved: 1, onSite: 1, finished: 0 })
    expect(overview.energy).toMatchObject({ period: '2026-12', usage: 46200, amount: 141900 })
    expect(overview.workOrders).toMatchObject({ total: 1, pending: 0, active: 4 })
    expect(Number.isInteger(overview.workOrders.overdue)).toBe(true)
    // 契约总览不含门禁统计，缺失时按 0 展示
    expect(overview.access).toEqual({ permissionCount: 0, todayRecordCount: 0, deniedCount: 0 })
  })

  it('FacilityWorkstation 映射为工位视图模型', () => {
    const page = toSeatPage(
      [
        {
          id: 'ws_1',
          buildingId: 'bld_1',
          buildingName: '上海总部大厦',
          floorId: 'fl_1',
          floorName: '5F',
          roomId: 'rm_1',
          code: 'WS-HQ-503',
          zoneName: 'A 区',
          seatType: 'FLEX',
          status: 'OCCUPIED',
          occupantId: 'u_zhangsan',
          occupantName: '张三',
          departmentId: 'dept_rd',
          departmentName: '研发中心',
          assignedAt: '2026-12-01T09:00:00'
        }
      ],
      { rooms: [{ id: 'rm_1', name: '研发开放区', roomType: 'OFFICE' }] }
    )

    expect(page.items[0]).toMatchObject({
      code: 'WS-HQ-503',
      roomId: 'rm_1',
      roomName: '研发开放区',
      roomType: 'OFFICE',
      zone: 'A 区',
      seatType: 'FLEX',
      assignee: '张三',
      department: '研发中心',
      status: 'OCCUPIED'
    })
    expect(page.summary).toEqual({ total: 1, occupied: 1, vacant: 0 })
  })

  it('会议室 equipment 字符串拆成标签数组，状态映射 AVAILABLE', () => {
    const rooms = toMeetingRooms([
      {
        id: 'mr_1',
        buildingId: 'bld_1',
        buildingName: '上海总部大厦',
        floorName: '5F',
        code: 'MR-501',
        name: '5F 大会议室',
        capacity: 16,
        equipment: '4K 视频会议、无线投屏、电子白板',
        openTime: '08:30',
        closeTime: '19:00',
        status: 'ACTIVE'
      }
    ])

    expect(rooms[0].equipment).toEqual(['4K 视频会议', '无线投屏', '电子白板'])
    expect(rooms[0].status).toBe('AVAILABLE')
    expect(rooms[0].capacity).toBe(16)
  })

  it('FacilityBooking 状态与字段映射到预约视图模型', () => {
    const page = toBookingPage(
      {
        items: [
          {
            id: 'bkg_1',
            meetingRoomId: 'mr_1',
            roomCode: 'MR-501',
            roomName: '5F 大会议室',
            buildingId: 'bld_1',
            floorId: 'fl_1',
            title: '产品评审会',
            organizerId: 'u_linqing',
            organizerName: '林清',
            departmentName: '产品设计部',
            bookingDate: '2026-12-22',
            startTime: '10:00',
            endTime: '11:30',
            attendeeCount: 8,
            status: 'BOOKED',
            remark: '需准备投屏'
          },
          { id: 'bkg_2', meetingRoomId: 'mr_1', title: '已结束', status: 'FINISHED' },
          { id: 'bkg_3', meetingRoomId: 'mr_1', title: '已取消', status: 'CANCELLED' }
        ],
        total: 3,
        page: 1,
        size: 20
      },
      { date: '2026-12-22' }
    )

    expect(page.date).toBe('2026-12-22')
    expect(page.items[0]).toMatchObject({
      roomId: 'mr_1',
      roomName: '5F 大会议室',
      date: '2026-12-22',
      organizer: '林清',
      department: '产品设计部',
      attendees: 8,
      status: 'CONFIRMED'
    })
    expect(page.items[1].status).toBe('CONFIRMED')
    expect(page.items[2].status).toBe('CANCELLED')
    expect(toBooking({ id: 'b', meetingRoomId: 'mr_1', status: 'BOOKED' }).attendees).toBe(1)
  })

  it('门禁权限按 ACTIVE / EXPIRED / EXPIRING / SUSPENDED 派生，通行结果 ALLOWED → PASS', () => {
    const permissions = toAccessPermissions([
      {
        id: 'rule_1',
        subjectType: 'EMPLOYEE',
        subjectId: 'u_zhangsan',
        subjectName: '张三',
        buildingId: 'bld_1',
        buildingName: '上海总部大厦',
        floorName: '5F',
        zoneName: '研发区',
        timeStart: '08:00',
        timeEnd: '20:00',
        validFrom: '2026-01-01',
        validTo: '2099-12-31',
        status: 'ACTIVE'
      },
      {
        id: 'rule_2',
        subjectType: 'DEPARTMENT',
        subjectId: 'dept_rd',
        subjectName: '研发中心',
        validTo: '2000-01-01',
        status: 'ACTIVE'
      },
      { id: 'rule_3', subjectType: 'EMPLOYEE', subjectId: 'u_lin', status: 'DISABLED' }
    ])

    expect(permissions[0]).toMatchObject({
      subject: '张三',
      subjectType: 'EMPLOYEE',
      scope: '研发区',
      doorGroups: '5F / 研发区 / 08:00-20:00',
      status: 'ACTIVE'
    })
    expect(permissions[1].status).toBe('EXPIRED')
    expect(permissions[2].status).toBe('SUSPENDED')

    const records = toAccessRecords({
      items: [
        {
          id: 'rec_1',
          subjectType: 'EMPLOYEE',
          subjectId: 'u_zhangsan',
          subjectName: '张三',
          buildingId: 'bld_1',
          deviceId: 'dev_hq6_east',
          deviceName: '5F 东侧闸机',
          direction: 'IN',
          result: 'ALLOWED',
          occurredAt: '2026-12-19T08:06:12'
        },
        {
          id: 'rec_2',
          subjectType: 'VISITOR',
          subjectName: '郭晓',
          deviceName: '1F 访客通道',
          direction: 'IN',
          result: 'DENIED',
          reason: '预约未审批放行',
          occurredAt: '2026-12-19T14:36:21'
        }
      ],
      total: 2,
      page: 1,
      size: 20
    })

    expect(records[0]).toMatchObject({ person: '张三', door: '5F 东侧闸机', result: 'PASS' })
    expect(records[1]).toMatchObject({ result: 'DENIED', reason: '预约未审批放行' })
  })

  it('FacilityVisitor 状态与来访时间映射，REGISTERED → 已通过', () => {
    const visitor = toVisitor({
      id: 'vis_1',
      visitNo: 'VS-2026-0001',
      visitorName: '张伟',
      visitorPhone: '138****7789',
      visitorCompany: '阿里云计算有限公司',
      hostId: 'u_jiangpeng',
      hostName: '蒋鹏',
      hostDepartment: '平台研发部',
      purpose: '云资源方案评审',
      buildingName: '上海总部大厦',
      scheduledStart: '2026-12-22T10:00:00',
      scheduledEnd: '2026-12-22T11:00:00',
      status: 'REGISTERED',
      badgeNo: 'B-0001',
      checkedInAt: '2026-12-22T10:02:00'
    })

    expect(visitor).toMatchObject({
      name: '张伟',
      company: '阿里云计算有限公司',
      phone: '138****7789',
      host: '蒋鹏',
      hostDept: '平台研发部',
      visitDate: '2026-12-22',
      visitTime: '10:00',
      gate: '上海总部大厦',
      status: 'APPROVED',
      checkInAt: '2026-12-22T10:02:00'
    })
    expect(toVisitors({ items: [{ id: 'v', visitorName: '徐宁', status: 'CHECKED_OUT' }] })[0].status).toBe(
      'CHECKED_OUT'
    )
  })

  it('能耗表计合并当期抄表记录，分摊按 basis / shareRatio 映射', () => {
    const meters = toEnergyMeters(
      [
        {
          id: 'mtr_1',
          meterNo: 'MET-HQ-ELEC',
          name: '总部用电总表',
          meterType: 'ELECTRICITY',
          buildingId: 'bld_1',
          buildingName: '上海总部大厦',
          unit: 'kWh',
          unitPrice: 0.86,
          status: 'ACTIVE'
        },
        { id: 'mtr_2', meterNo: 'MET-HQ-GAS', name: '燃气表', meterType: 'GAS', unit: 'm3', status: 'ACTIVE' }
      ],
      {
        readings: [
          { meterId: 'mtr_1', readingDate: '2026-11-19', previousReading: 100, currentReading: 200, usageAmount: 100 },
          { meterId: 'mtr_1', readingDate: '2026-12-19', previousReading: 15280, currentReading: 15846, usageAmount: 45280 }
        ]
      }
    )

    expect(meters[0]).toMatchObject({
      meterNo: 'MET-HQ-ELEC',
      type: 'ELECTRICITY',
      previousReading: 15280,
      lastReading: 15846,
      periodUsage: 45280,
      price: 0.86,
      status: 'NORMAL'
    })
    expect(meters[1].status).toBe('PENDING')

    const allocations = toEnergyAllocations(
      [
        {
          id: 'alloc_1',
          period: '2026-12',
          buildingId: 'bld_1',
          buildingName: '上海总部大厦',
          floorName: '5F',
          meterType: 'ELECTRICITY',
          basis: 'AREA',
          basisLabel: '按面积分摊',
          shareRatio: 0.28,
          usageAmount: 46200,
          allocatedAmount: 39732
        }
      ],
      { period: '2026-12' }
    )

    expect(allocations.items[0]).toMatchObject({
      department: '5F',
      scope: '上海总部大厦 · 5F',
      usage: 46200,
      ratio: 0.28,
      amount: 39732,
      method: '按面积分摊',
      status: 'POSTED'
    })
    expect(allocations.totalAmount).toBe(39732)
    expect(allocations.totalUsage).toBe(46200)
  })

  it('FacilityWorkOrder 类型 / 优先级 / 状态双向映射', () => {
    const submitted = toWorkOrder({
      id: 'wo_1',
      orderNo: 'WO-2026-0001',
      orderType: 'REPAIR',
      orderTypeLabel: '报修',
      title: '5F 大会议室投影仪无信号',
      description: '无线投屏无法连接',
      buildingId: 'bld_1',
      buildingName: '上海总部大厦',
      locationText: '5F 大会议室',
      priority: 'NORMAL',
      status: 'SUBMITTED',
      reporterName: '周敏',
      submittedAt: '2026-12-19T08:10:00'
    })

    expect(submitted).toMatchObject({
      no: 'WO-2026-0001',
      type: 'REPAIR',
      location: '5F 大会议室',
      priority: 'MEDIUM',
      status: 'PENDING',
      reporter: '周敏',
      createdAt: '2026-12-19T08:10:00',
      slaHours: 24
    })

    const processing = toWorkOrder({
      id: 'wo_2',
      orderNo: 'WO-2026-0002',
      orderType: 'SECURITY',
      title: '闸机异常',
      description: '识别延迟',
      priority: 'URGENT',
      status: 'IN_PROGRESS',
      assigneeName: '安保班组 · 王强',
      submittedAt: '2026-12-19T07:45:00'
    })
    expect(processing).toMatchObject({
      priority: 'HIGH',
      status: 'PROCESSING',
      assignee: '安保班组 · 王强',
      slaHours: 4
    })

    const closed = toWorkOrders({
      items: [
        { id: 'wo_3', orderNo: 'WO-2026-0003', orderType: 'CLEANING', title: '会后保洁', priority: 'LOW', status: 'CLOSED', closedAt: '2026-12-19T18:00:00' }
      ]
    })
    expect(closed[0]).toMatchObject({ status: 'COMPLETED', priority: 'LOW', completedAt: '2026-12-19T18:00:00' })
  })

  it('表单字段翻译为契约请求体并补齐必填项', () => {
    expect(
      toSeatAssignRequest({ assignee: '张三', employeeNo: 'FL20210018', department: '研发中心', remark: '靠窗' })
    ).toEqual({
      occupantId: 'FL20210018',
      occupantName: '张三',
      departmentId: null,
      departmentName: '研发中心'
    })

    expect(
      toBookingRequest({
        roomId: 'mr_1',
        date: '2026-12-22',
        startTime: '10:00',
        endTime: '11:30',
        title: '产品评审会',
        organizer: '林清',
        department: '产品设计部',
        attendees: 8
      })
    ).toEqual({
      meetingRoomId: 'mr_1',
      title: '产品评审会',
      bookingDate: '2026-12-22',
      startTime: '10:00',
      endTime: '11:30',
      organizerId: null,
      organizerName: '林清',
      departmentName: '产品设计部',
      attendeeCount: 8,
      remark: null
    })

    const visitorRequest = toVisitorRequest({
      name: '张伟',
      company: '阿里云计算有限公司',
      phone: '138****7789',
      host: '蒋鹏',
      hostDept: '平台研发部',
      visitDate: '2026-12-22',
      visitTime: '10:00',
      gate: '张江 1F 访客通道',
      companions: 1
    })
    expect(visitorRequest).toMatchObject({
      visitorName: '张伟',
      visitorCompany: '阿里云计算有限公司',
      visitorPhone: '138****7789',
      hostName: '蒋鹏',
      hostDepartment: '平台研发部',
      scheduledStart: '2026-12-22T10:00:00',
      // 表单无结束时间，默认 1 小时
      scheduledEnd: '2026-12-22T11:00:00'
    })

    expect(toMeterReadingRequest({ meterId: 'mtr_1', reading: 15846, readAt: '2026-12-19 18:00', operator: '工程组' })).toEqual({
      meterId: 'mtr_1',
      period: '2026-12',
      readingDate: '2026-12-19',
      currentReading: 15846,
      reader: '工程组',
      remark: null
    })

    expect(
      toWorkOrderRequest({
        type: 'REPAIR',
        title: '投影无信号',
        buildingId: 'bld_1',
        location: '5F 大会议室',
        priority: 'MEDIUM',
        reporter: '周敏',
        description: ''
      })
    ).toMatchObject({
      orderType: 'REPAIR',
      title: '投影无信号',
      description: '投影无信号',
      locationText: '5F 大会议室',
      priority: 'NORMAL',
      reporterName: '周敏'
    })
  })
})
