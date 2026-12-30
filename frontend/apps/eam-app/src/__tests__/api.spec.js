import { describe, expect, it } from 'vitest'
import { createApi } from '../api'

/** 记录请求路径与请求体的传输层：用来断言前端调用的端点与契约一致 */
function stubTransport(routes = {}) {
  const calls = []
  const transport = {
    calls,
    async handle(path, { method = 'GET', body } = {}) {
      calls.push({ path, method, body })
      const pathname = path.split('?')[0]
      const handler = routes[pathname]
      if (handler) {
        return handler({ path, method, body })
      }
      return method === 'GET' ? [] : {}
    }
  }
  return transport
}

function apiWith(routes) {
  const transport = stubTransport(routes)
  const client = createApi({ mock: true, transport })
  return { client, calls: transport.calls }
}

function currentPeriod() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

const workOrder = {
  id: 'wo_1',
  orderNo: 'WO-2026-0001',
  orderType: 'REPAIR',
  title: '会议室投影无信号',
  description: '无线投屏无法连接',
  buildingId: 'bld_1',
  buildingName: '上海总部大厦',
  locationText: '5F 大会议室',
  priority: 'NORMAL',
  status: 'SUBMITTED',
  reporterName: '周敏',
  submittedAt: '2026-12-19T08:10:00'
}

describe('设施与空间 client 端点对齐 eam.yaml', () => {
  it('楼宇层级：先取汇总再逐栋取 /buildings/{id}，工位按房间回填占用', async () => {
    const { client, calls } = apiWith({
      '/api/eam/facility/buildings': () => [
        {
          id: 'bld_1',
          code: 'BLD-HQ',
          name: '上海总部大厦',
          address: '上海市浦东新区张江路 88 号',
          areaSqm: 18600,
          floorCount: 1,
          roomCount: 1,
          seatTotal: 2,
          seatOccupied: 1
        }
      ],
      '/api/eam/facility/buildings/bld_1': () => ({
        building: { id: 'bld_1', code: 'BLD-HQ', name: '上海总部大厦', address: '上海市浦东新区张江路 88 号' },
        floors: [{ id: 'fl_1', code: 'F5', name: '5F 行政办公层', floorNo: 5, areaSqm: 2100 }],
        rooms: [
          { id: 'rm_1', floorId: 'fl_1', code: 'RM-501', name: '研发开放区', roomType: 'OFFICE', areaSqm: 620, capacity: 4 }
        ]
      }),
      '/api/eam/facility/workstations': () => [
        { id: 'ws_1', roomId: 'rm_1', status: 'OCCUPIED' },
        { id: 'ws_2', roomId: 'rm_1', status: 'VACANT' }
      ]
    })

    const buildings = await client.facilityBuildings()
    const paths = calls.map(call => call.path.split('?')[0])

    expect(paths).toContain('/api/eam/facility/buildings/bld_1')
    expect(buildings[0].city).toBe('上海')
    expect(buildings[0].area).toBe(18600)
    expect(buildings[0].floors[0].name).toBe('5F 行政办公层')
    expect(buildings[0].floors[0].level).toBe(5)
    expect(buildings[0].floors[0].rooms[0].seatTotal).toBe(2)
    expect(buildings[0].floors[0].rooms[0].seatOccupied).toBe(1)
    expect(buildings[0].floors[0].rooms[0].seatVacant).toBe(1)
  })

  it('工位列表走 /workstations，房间名称由 /rooms 补齐', async () => {
    const { client, calls } = apiWith({
      '/api/eam/facility/workstations': () => [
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
          departmentName: '研发中心',
          assignedAt: '2026-12-01T09:00:00'
        }
      ],
      '/api/eam/facility/rooms': () => [{ id: 'rm_1', name: '研发开放区', roomType: 'OFFICE' }]
    })

    const page = await client.facilitySeats({ status: 'ALL' })

    expect(calls[0].path.split('?')[0]).toBe('/api/eam/facility/workstations')
    expect(calls[0].path).not.toContain('status=ALL')
    expect(page.items[0]).toMatchObject({
      code: 'WS-HQ-503',
      roomName: '研发开放区',
      roomType: 'OFFICE',
      zone: 'A 区',
      assignee: '张三',
      department: '研发中心',
      status: 'OCCUPIED'
    })
    expect(page.summary).toMatchObject({ total: 1, occupied: 1, vacant: 0 })
  })

  it('工位分配 / 释放使用契约请求体与 /workstations 动作路径', async () => {
    const { client, calls } = apiWith({})

    await client.assignSeat('ws_1', {
      assignee: '张三',
      employeeNo: 'FL20210018',
      department: '研发中心',
      assignedAt: '2026-12-19',
      remark: '靠窗工位'
    })
    expect(calls[0].path).toBe('/api/eam/facility/workstations/ws_1/assign')
    expect(calls[0].body).toEqual({
      occupantId: 'FL20210018',
      occupantName: '张三',
      departmentId: null,
      departmentName: '研发中心'
    })

    await client.releaseSeat('ws_1')
    expect(calls[1].path).toBe('/api/eam/facility/workstations/ws_1/release')
    expect(calls[1].method).toBe('POST')
  })

  it('会议室预约走 /bookings，请求体为 FacilityBookingRequest', async () => {
    const { client, calls } = apiWith({
      '/api/eam/facility/meeting-rooms': () => [
        {
          id: 'mr_1',
          buildingId: 'bld_1',
          buildingName: '上海总部大厦',
          floorName: '5F',
          code: 'MR-501',
          name: '5F 大会议室',
          capacity: 16,
          equipment: '4K 视频会议、无线投屏',
          status: 'ACTIVE'
        }
      ],
      '/api/eam/facility/bookings': ({ method }) =>
        method === 'POST'
          ? {
              id: 'bkg_1',
              meetingRoomId: 'mr_1',
              roomName: '5F 大会议室',
              bookingDate: '2026-12-22',
              startTime: '10:00',
              endTime: '11:30',
              title: '产品评审会',
              attendeeCount: 8,
              organizerName: '林清',
              departmentName: '产品设计部',
              status: 'BOOKED'
            }
          : { items: [], total: 0, page: 1, size: 20 }
    })

    const rooms = await client.meetingRooms()
    expect(rooms[0].equipment).toEqual(['4K 视频会议', '无线投屏'])

    await client.bookings({ date: '2026-12-22', status: 'ALL' })
    expect(calls[1].path).toBe('/api/eam/facility/bookings?date=2026-12-22')

    const booking = await client.createBooking({
      roomId: 'mr_1',
      date: '2026-12-22',
      startTime: '10:00',
      endTime: '11:30',
      title: '产品评审会',
      organizer: '林清',
      department: '产品设计部',
      attendees: 8,
      remark: '需准备投屏'
    })
    expect(calls[2].path).toBe('/api/eam/facility/bookings')
    expect(calls[2].body).toEqual({
      meetingRoomId: 'mr_1',
      title: '产品评审会',
      bookingDate: '2026-12-22',
      startTime: '10:00',
      endTime: '11:30',
      organizerId: null,
      organizerName: '林清',
      departmentName: '产品设计部',
      attendeeCount: 8,
      remark: '需准备投屏'
    })
    expect(booking.roomId).toBe('mr_1')
    expect(booking.date).toBe('2026-12-22')
    expect(booking.status).toBe('CONFIRMED')
  })

  it('预约取消走 /bookings/{id}/cancel 并提交 reason', async () => {
    const { client, calls } = apiWith({})
    await client.cancelBooking('bkg_1', { remark: '改期' })
    expect(calls[0].path).toBe('/api/eam/facility/bookings/bkg_1/cancel')
    expect(calls[0].body).toEqual({ reason: '改期' })
  })

  it('门禁权限与通行记录走 /access-rules、/access-records', async () => {
    const { client, calls } = apiWith({
      '/api/eam/facility/access-rules': () => [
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
        }
      ],
      '/api/eam/facility/access-records': () => ({
        items: [
          {
            id: 'rec_1',
            subjectType: 'EMPLOYEE',
            subjectId: 'u_zhangsan',
            subjectName: '张三',
            deviceId: 'dev_hq6_east',
            deviceName: '5F 东侧闸机',
            direction: 'IN',
            result: 'ALLOWED',
            occurredAt: '2026-12-19T08:06:12'
          }
        ],
        total: 1,
        page: 1,
        size: 20
      })
    })

    const permissions = await client.accessPermissions()
    expect(calls[0].path.split('?')[0]).toBe('/api/eam/facility/access-rules')
    expect(permissions[0]).toMatchObject({
      subject: '张三',
      scope: '研发区',
      doorGroups: '5F / 研发区 / 08:00-20:00',
      status: 'ACTIVE'
    })

    const records = await client.accessRecords()
    expect(calls[1].path.split('?')[0]).toBe('/api/eam/facility/access-records')
    expect(records[0]).toMatchObject({
      person: '张三',
      door: '5F 东侧闸机',
      at: '2026-12-19T08:06:12',
      result: 'PASS'
    })
  })

  it('访客走 /facility/visitors，动作 approve 映射为 register', async () => {
    const { client, calls } = apiWith({
      '/api/eam/facility/visitors': ({ method }) =>
        method === 'POST'
          ? {
              id: 'vis_1',
              visitNo: 'VS-2026-0001',
              visitorName: '张伟',
              visitorCompany: '阿里云计算有限公司',
              hostName: '蒋鹏',
              hostDepartment: '平台研发部',
              scheduledStart: '2026-12-22T10:00:00',
              scheduledEnd: '2026-12-22T11:00:00',
              status: 'PENDING'
            }
          : { items: [], total: 0, page: 1, size: 20 }
    })

    await client.visitors({ status: 'ALL' })
    expect(calls[0].path).toBe('/api/eam/facility/visitors')

    const visitor = await client.createVisitor({
      name: '张伟',
      company: '阿里云计算有限公司',
      phone: '138****7789',
      host: '蒋鹏',
      hostDept: '平台研发部',
      purpose: '云资源方案评审',
      visitDate: '2026-12-22',
      visitTime: '10:00',
      gate: '张江 1F 访客通道',
      companions: 1
    })
    expect(calls[1].path).toBe('/api/eam/facility/visitors')
    expect(calls[1].body).toMatchObject({
      visitorName: '张伟',
      visitorCompany: '阿里云计算有限公司',
      visitorPhone: '138****7789',
      hostName: '蒋鹏',
      hostDepartment: '平台研发部',
      scheduledStart: '2026-12-22T10:00:00',
      scheduledEnd: '2026-12-22T11:00:00'
    })
    expect(visitor.name).toBe('张伟')
    expect(visitor.visitDate).toBe('2026-12-22')
    expect(visitor.visitTime).toBe('10:00')

    await client.visitorAction('vis_1', 'approve', {})
    expect(calls[2].path).toBe('/api/eam/facility/visitors/vis_1/register')

    await client.visitorAction('vis_1', 'check-in', {})
    expect(calls[3].path).toBe('/api/eam/facility/visitors/vis_1/check-in')

    await client.visitorAction('vis_1', 'cancel', { remark: '来访取消' })
    expect(calls[4].path).toBe('/api/eam/facility/visitors/vis_1/cancel')
    expect(calls[4].body).toEqual({ reason: '来访取消' })
  })

  it('能耗表计合并当期抄表记录，分摊走后端生成结果', async () => {
    const { client, calls } = apiWith({
      '/api/eam/facility/energy-meters': () => [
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
        }
      ],
      '/api/eam/facility/energy-readings': ({ method }) =>
        method === 'POST'
          ? {
              id: 'read_1',
              meterId: 'mtr_1',
              meterNo: 'MET-HQ-ELEC',
              period: '2026-12',
              readingDate: '2026-12-19',
              previousReading: 15280,
              currentReading: 15846,
              usageAmount: 45280,
              unit: 'kWh'
            }
          : [
              {
                meterId: 'mtr_1',
                period: '2026-12',
                readingDate: '2026-12-19',
                previousReading: 15280,
                currentReading: 15846,
                usageAmount: 45280
              }
            ],
      '/api/eam/facility/energy-allocations': ({ method }) =>
        method === 'POST'
          ? {
              period: '2026-12',
              basis: 'AREA',
              basisLabel: '按面积分摊',
              totalAmount: 141900,
              items: [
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
              ]
            }
          : [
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
            ]
    })

    const meters = await client.energyMeters()
    expect(calls.map(call => call.path.split('?')[0])).toEqual([
      '/api/eam/facility/energy-meters',
      '/api/eam/facility/energy-readings'
    ])
    expect(calls[1].path).toContain(`period=${currentPeriod()}`)
    expect(meters[0]).toMatchObject({
      meterNo: 'MET-HQ-ELEC',
      type: 'ELECTRICITY',
      previousReading: 15280,
      lastReading: 15846,
      periodUsage: 45280,
      price: 0.86,
      status: 'NORMAL'
    })

    const allocations = await client.energyAllocations('2026-12')
    expect(calls[2].path).toContain('/api/eam/facility/energy-allocations')
    expect(allocations.period).toBe('2026-12')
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

    const result = await client.runAllocation({ period: '2026-12' })
    expect(calls[3].body).toEqual({ period: '2026-12' })
    expect(result.totalAmount).toBe(141900)
  })

  it('抄表与工单动作提交契约请求体', async () => {
    const { client, calls } = apiWith({
      '/api/eam/facility/energy-readings': () => ({
        id: 'read_1',
        meterId: 'mtr_1',
        meterNo: 'MET-HQ-ELEC',
        period: '2026-12',
        readingDate: '2026-12-19',
        usageAmount: 45280,
        unit: 'kWh'
      }),
      '/api/eam/facility/work-orders': ({ method }) => (method === 'GET'
        ? { items: [{ ...workOrder, status: 'ACCEPTED' }], total: 1, page: 1, size: 100 }
        : workOrder)
    })

    const reading = await client.recordMeterReading({
      meterId: 'mtr_1',
      reading: 15846,
      readAt: '2026-12-19 18:00',
      operator: '物业工程组'
    })
    expect(calls[0].path).toBe('/api/eam/facility/energy-readings')
    expect(calls[0].body).toEqual({
      meterId: 'mtr_1',
      period: '2026-12',
      readingDate: '2026-12-19',
      currentReading: 15846,
      reader: '物业工程组',
      remark: null
    })
    expect(reading).toMatchObject({ meterNo: 'MET-HQ-ELEC', periodUsage: 45280, period: '2026-12' })

    const order = await client.createWorkOrder({
      type: 'REPAIR',
      title: '会议室投影无信号',
      buildingId: 'bld_1',
      location: '5F 大会议室',
      priority: 'MEDIUM',
      reporter: '周敏',
      description: ''
    })
    expect(calls[1].path).toBe('/api/eam/facility/work-orders')
    expect(calls[1].body).toMatchObject({
      orderType: 'REPAIR',
      title: '会议室投影无信号',
      description: '会议室投影无信号',
      locationText: '5F 大会议室',
      priority: 'NORMAL',
      reporterName: '周敏'
    })
    expect(order).toMatchObject({ no: 'WO-2026-0001', priority: 'MEDIUM', status: 'PENDING' })

    await client.workOrderAction('wo_1', 'accept', { assignee: '物业班组' })
    expect(calls[2].path).toBe('/api/eam/facility/work-orders/wo_1/accept')
    expect(calls[2].body).toEqual({ assigneeId: null, assigneeName: '物业班组', vendor: null })

    await client.workOrderAction('wo_1', 'complete', { remark: '已更换进水软管' })
    expect(calls[3].path).toContain('/api/eam/facility/work-orders?')
    expect(calls[4].path).toBe('/api/eam/facility/work-orders/wo_1/start')
    expect(calls[5].path).toBe('/api/eam/facility/work-orders/wo_1/complete')
    expect(calls[5].body).toEqual({ resolution: '已更换进水软管', cost: 0 })
  })
})

describe('演示数据层（内置 mock）仍可驱动同一套 client', () => {
  it('工位、预约、访客、能耗与工单均能取到演示数据', async () => {
    const client = createApi({ mock: true })

    const seats = await client.facilitySeats({})
    expect(seats.items.length).toBeGreaterThan(0)
    expect(seats.items[0].code).toBeTruthy()

    const bookings = await client.bookings({})
    expect(bookings.items.length).toBeGreaterThan(0)

    const visitors = await client.visitors({})
    expect(visitors.length).toBeGreaterThan(0)

    const meters = await client.energyMeters({})
    expect(meters.length).toBeGreaterThan(0)

    const workOrders = await client.workOrders({})
    expect(workOrders.length).toBeGreaterThan(0)
  })

  it('演示数据层写操作使用表单字段，仍能完成分配、预约、登记、抄表与工单', async () => {
    const client = createApi({ mock: true })

    const seats = await client.facilitySeats({})
    const vacant = seats.items.find(item => item.status === 'VACANT')
    const assigned = await client.assignSeat(vacant.id, {
      assignee: '测试员工',
      employeeNo: 'FL99990001',
      department: '平台研发部',
      assignedAt: '2026-12-19'
    })
    expect(assigned).toMatchObject({ status: 'OCCUPIED', assignee: '测试员工', department: '平台研发部' })

    const rooms = await client.meetingRooms()
    const booking = await client.createBooking({
      roomId: rooms[0].id,
      date: '2099-12-31',
      startTime: '19:00',
      endTime: '20:00',
      title: '演示预约',
      organizer: '测试员工',
      attendees: 3
    })
    expect(booking).toMatchObject({ title: '演示预约', status: 'CONFIRMED' })
    expect(booking.roomId).toBe(rooms[0].id)

    const visitor = await client.createVisitor({
      name: '演示访客',
      company: '演示单位',
      host: '测试员工',
      visitDate: '2099-12-31',
      visitTime: '10:00'
    })
    expect(visitor).toMatchObject({ name: '演示访客', company: '演示单位', status: 'PENDING' })

    const meters = await client.energyMeters({})
    const meter = meters[0]
    const reading = await client.recordMeterReading({
      meterId: meter.id,
      reading: Number(meter.lastReading) + 5,
      readAt: '2026-12-19 18:00',
      operator: '工程组'
    })
    expect(reading.periodUsage).toBeGreaterThan(0)

    const order = await client.createWorkOrder({
      type: 'REPAIR',
      title: '演示工单',
      location: '5F 茶水间',
      priority: 'HIGH',
      reporter: '测试员工'
    })
    expect(order).toMatchObject({ title: '演示工单', priority: 'HIGH', status: 'PENDING' })
  })
})
