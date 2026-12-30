import { describe, expect, it } from 'vitest'
import { createAdminApi } from '../adapters/admin'

const A = '/api/oac/admin'

// 用假 request 按契约样例断言路径、请求体与出参映射
function createStub(handler) {
  const calls = []
  const request = async (path, options = {}) => {
    const call = { path, method: options.method || 'GET', body: options.body }
    calls.push(call)
    return handler(path, call)
  }
  const withQuery = (path, params = {}) => {
    const search = new URLSearchParams()
    Object.entries(params).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') {
        search.append(key, value)
      }
    })
    const text = search.toString()
    return text ? `${path}?${text}` : path
  }
  return {
    calls,
    api: createAdminApi({ request, withQuery, mock: false })
  }
}

const trip = {
  id: 'car_1',
  requestNo: 'CAR-2026-0133',
  applicantName: '许砚',
  departmentId: 'dep_cs',
  purpose: '机场接机',
  origin: '公司总部',
  destination: '首都机场 T3',
  passengerCount: 2,
  startTime: '2026-12-20T14:00:00',
  endTime: '2026-12-20T17:30:00',
  status: 'DISPATCHED',
  approverName: '何知远',
  approvedAt: '2026-12-19T09:00:00',
  rejectReason: null,
  vehicleId: 'veh_1',
  vehiclePlate: '京A·8F216',
  driverId: 'drv_1',
  driverName: '周立',
  startMileage: 1200,
  endMileage: 1320,
  distance: 120,
  dispatchedAt: '2026-12-20T13:30:00',
  returnedAt: '2026-12-20T18:00:00',
  createdAt: '2026-12-19T08:05:00'
}

describe('行政服务适配层 · 契约对齐', () => {
  it('车辆与司机列表按 /admin/vehicles、/admin/drivers 拉取并映射资源状态', async () => {
    const { api, calls } = createStub(path => {
      if (path === `${A}/vehicles`) {
        return [
          { id: 'veh_1', plateNo: '京A·8F216', model: '丰麟 A8', seats: 4, status: 'IN_USE' },
          { id: 'veh_2', plateNo: '京A·6K903', model: '别克 GL8', seats: 7, status: 'AVAILABLE' }
        ]
      }
      if (path === `${A}/drivers`) {
        return [
          { id: 'drv_1', name: '周立', status: 'AVAILABLE' },
          { id: 'drv_2', name: '李强', status: 'AVAILABLE' }
        ]
      }
      throw new Error(`未预期的路径：${path}`)
    })

    const list = await api.adminVehicles()

    expect(calls.map(call => call.path)).toEqual([`${A}/vehicles`, `${A}/drivers`])
    expect(list[0]).toMatchObject({
      id: 'veh_1',
      name: '丰麟 A8',
      plateNo: '京A·8F216',
      type: 'SEDAN',
      seats: 4,
      driverId: 'drv_1',
      driverName: '周立',
      status: 'DISPATCHED'
    })
    expect(list[1]).toMatchObject({ driverId: 'drv_2', status: 'AVAILABLE' })
  })

  it('用车申请按 AdminVehicleTrip 映射到视图字段', async () => {
    const { api, calls } = createStub(path => {
      expect(path.startsWith(`${A}/vehicle-requests?status=PENDING`)).toBe(true)
      return {
        items: [trip, { ...trip, id: 'car_2', status: 'REJECTED', rejectReason: '车辆不足' }],
        total: 2,
        page: 1,
        size: 100,
        statusCounts: { PENDING: 1, REJECTED: 1 }
      }
    })

    const page = await api.adminVehicleRequests({ status: 'PENDING', page: 1, size: 100 })

    expect(calls).toHaveLength(1)
    expect(page.total).toBe(2)
    expect(page.items[0]).toMatchObject({
      code: 'CAR-2026-0133',
      purpose: '机场接机',
      destination: '首都机场 T3',
      passengerCount: 2,
      vehicleType: 'SEDAN',
      applicant: '许砚',
      department: 'dep_cs',
      status: 'DISPATCHED',
      vehicleName: '京A·8F216',
      plateNo: '京A·8F216',
      driverName: '周立',
      mileage: 1320
    })
    expect(page.items[1].status).toBe('REJECTED')
  })

  it('派车先补审批再调 dispatch，并按 startMileage 传体', async () => {
    const { api, calls } = createStub((path, call) => {
      if (path === `${A}/vehicle-requests/car_1`) {
        return { ...trip, status: 'PENDING', vehiclePlate: null, driverName: null }
      }
      if (path === `${A}/vehicle-requests/car_1/approve`) {
        return { ...trip, status: 'APPROVED' }
      }
      if (path === `${A}/vehicle-requests/car_1/dispatch`) {
        expect(call.body).toEqual({ vehicleId: 'veh_1', driverId: 'drv_1', startMileage: 1200 })
        return trip
      }
      throw new Error(`未预期的路径：${path}`)
    })

    const result = await api.adminDispatchVehicle({
      id: 'car_1',
      vehicleId: 'veh_1',
      driverId: 'drv_1',
      startMileage: 1200,
      note: '集合地点 A 座'
    })

    expect(calls.map(call => `${call.method} ${call.path}`)).toEqual([
      `GET ${A}/vehicle-requests/car_1`,
      `POST ${A}/vehicle-requests/car_1/approve`,
      `POST ${A}/vehicle-requests/car_1/dispatch`
    ])
    expect(result).toMatchObject({ status: 'DISPATCHED', vehicleName: '京A·8F216', driverName: '周立' })
  })

  it('归还里程按 { endMileage, remark } 提交', async () => {
    const { api, calls } = createStub(() => ({ ...trip, status: 'RETURNED' }))

    const result = await api.adminReturnVehicle({ id: 'car_1', mileage: 1320, note: '满油归还' })

    expect(calls[0]).toMatchObject({
      path: `${A}/vehicle-requests/car_1/return`,
      method: 'POST',
      body: { endMileage: 1320, remark: '满油归还' }
    })
    expect(result).toMatchObject({ status: 'RETURNED', mileage: 1320 })
  })

  it('用品领用把单行请求包装成 lines，出库先补审批', async () => {
    const supplyRequest = {
      id: 'sup_1',
      requestNo: 'SUP-2026-0031',
      requesterName: '许砚',
      departmentId: 'dep_cs',
      purpose: '季度补货',
      status: 'PENDING',
      totalQuantity: 5,
      warehouseId: 'wh_1',
      createdAt: '2026-12-18T10:00:00',
      lines: [
        {
          id: 'line_1',
          itemId: 'it_1',
          itemCode: 'ST-001',
          itemName: 'A4 复印纸',
          unit: '包',
          quantity: 5,
          issuedQuantity: null,
          unitPrice: 22,
          amount: 110
        }
      ]
    }
    const { api, calls } = createStub(path => {
      if (path === `${A}/supply-requests`) {
        return supplyRequest
      }
      if (path === `${A}/supply-requests/sup_1`) {
        return supplyRequest
      }
      if (path === `${A}/supply-requests/sup_1/approve`) {
        return { ...supplyRequest, status: 'APPROVED' }
      }
      if (path === `${A}/supply-requests/sup_1/issue`) {
        return {
          ...supplyRequest,
          status: 'ISSUED',
          issuedAt: '2026-12-19T10:00:00',
          lines: [{ ...supplyRequest.lines[0], issuedQuantity: 5 }],
          issue: { id: 'iss_1', issueNo: 'SI-2026-0002', totalQuantity: 5, status: 'ISSUED' }
        }
      }
      throw new Error(`未预期的路径：${path}`)
    })

    const created = await api.adminCreateSupplyRequest({
      itemId: 'it_1',
      quantity: 5,
      reason: '季度补货',
      neededBy: '2026-12-25'
    })
    expect(calls[0].body).toMatchObject({
      purpose: '季度补货',
      lines: [{ itemId: 'it_1', quantity: 5 }]
    })
    expect(created).toMatchObject({
      code: 'SUP-2026-0031',
      itemId: 'it_1',
      itemName: 'A4 复印纸',
      unit: '包',
      quantity: 5,
      reason: '季度补货',
      applicant: '许砚'
    })

    const issued = await api.adminIssueSupplyRequest({ id: 'sup_1', issuedQuantity: 5, note: '签收' })
    expect(calls.map(call => `${call.method} ${call.path}`)).toEqual([
      `POST ${A}/supply-requests`,
      `GET ${A}/supply-requests/sup_1`,
      `POST ${A}/supply-requests/sup_1/approve`,
      `POST ${A}/supply-requests/sup_1/issue`
    ])
    expect(calls[3].body).toEqual({ warehouseId: 'wh_1', remark: '签收' })
    expect(issued).toMatchObject({ status: 'ISSUED', issuedQuantity: 5 })
  })

  it('食堂菜单按日期逐日拉取并映射菜单内容', async () => {
    const { api, calls } = createStub(path => {
      const date = new URL(path, 'http://localhost').searchParams.get('date')
      return [{
        id: `menu_${date}`,
        menuDate: date,
        mealType: 'LUNCH',
        mealTypeLabel: '午餐',
        items: '红烧肉、清炒时蔬、米饭',
        price: 22,
        cutoffTime: '17:00',
        status: 'OPEN'
      }]
    })

    const menus = await api.adminMealMenus({ from: '2026-12-14', to: '2026-12-20' })

    expect(calls).toHaveLength(7)
    expect(calls[0].path).toBe(`${A}/meal-menus?date=2026-12-14`)
    expect(menus).toHaveLength(7)
    expect(menus[0]).toMatchObject({
      date: '2026-12-14',
      mealType: 'LUNCH',
      dishes: ['红烧肉', '清炒时蔬', '米饭'],
      title: '红烧肉 等 3 道',
      price: 22,
      remaining: null
    })
  })

  it('订餐状态 ORDERED/CONSUMED 映射为视图 RESERVED/SERVED，取消走 /cancel', async () => {
    const { api, calls } = createStub(path => {
      if (path.startsWith(`${A}/meal-orders?`)) {
        return {
          items: [{
            id: 'mo_1',
            orderNo: 'MO-2026-0088',
            menuId: 'menu_1',
            menuDate: '2026-12-20',
            mealType: 'LUNCH',
            userName: '许砚',
            departmentId: 'dep_cs',
            quantity: 1,
            unitPrice: 22,
            status: 'CONSUMED',
            remark: '少辣',
            createdAt: '2026-12-19T10:00:00'
          }],
          total: 1,
          page: 1,
          size: 100
        }
      }
      if (path === `${A}/meal-orders/mo_1/cancel`) {
        return { id: 'mo_1', orderNo: 'MO-2026-0088', menuDate: '2026-12-20', status: 'CANCELLED' }
      }
      throw new Error(`未预期的路径：${path}`)
    })

    const page = await api.adminMealOrders({ date: '2026-12-20', status: 'SERVED' })

    expect(calls[0].path).toBe(`${A}/meal-orders?date=2026-12-20&size=100`)
    expect(page.items[0]).toMatchObject({
      code: 'MO-2026-0088',
      date: '2026-12-20',
      applicant: '许砚',
      note: '少辣',
      status: 'SERVED'
    })

    const cancelled = await api.adminCancelMealOrder('mo_1')
    expect(calls[1]).toMatchObject({ path: `${A}/meal-orders/mo_1/cancel`, method: 'POST' })
    expect(cancelled.status).toBe('CANCELLED')
  })

  it('宿舍房间状态 ACTIVE/DISABLED 映射为 AVAILABLE/MAINTENANCE，退宿走 /check-out', async () => {
    const { api, calls } = createStub(path => {
      if (path.startsWith(`${A}/dorm-rooms`)) {
        return [
          {
            id: 'room_1',
            building: '1 号楼',
            roomNo: '302',
            capacity: 4,
            occupied: 2,
            gender: 'MALE',
            status: 'ACTIVE'
          },
          {
            id: 'room_2',
            building: '2 号楼',
            roomNo: '105',
            capacity: 2,
            occupied: 0,
            gender: 'FEMALE',
            status: 'DISABLED'
          }
        ]
      }
      if (path === `${A}/dorm-assignments/as_1/check-out`) {
        return {
          id: 'as_1',
          roomId: 'room_1',
          building: '1 号楼',
          roomNo: '302',
          employeeId: 'u_zhou',
          employeeName: '周予安',
          departmentId: 'dep_dev',
          checkInDate: '2026-06-01',
          checkOutDate: '2026-12-31',
          status: 'CHECKED_OUT',
          remark: '钥匙已还'
        }
      }
      throw new Error(`未预期的路径：${path}`)
    })

    const rooms = await api.adminDormRooms({ status: 'AVAILABLE' })
    expect(calls[0].path).toBe(`${A}/dorm-rooms?status=ACTIVE`)
    expect(rooms[0]).toMatchObject({
      building: '1 号楼',
      roomNo: '302',
      capacity: 4,
      occupied: 2,
      gender: 'MALE',
      floor: 0,
      monthlyFee: 0,
      status: 'AVAILABLE'
    })
    expect(rooms[1].status).toBe('MAINTENANCE')

    const checkedOut = await api.adminCheckoutDormAssignment({
      id: 'as_1',
      checkOutDate: '2026-12-31',
      note: '钥匙已还'
    })
    expect(calls[1]).toMatchObject({
      path: `${A}/dorm-assignments/as_1/check-out`,
      method: 'POST',
      body: { checkOutDate: '2026-12-31', remark: '钥匙已还' }
    })
    expect(checkedOut).toMatchObject({
      employeeName: '周予安',
      department: 'dep_dev',
      status: 'CHECKED_OUT',
      checkOutDate: '2026-12-31'
    })
  })

  it('行政费用走 /admin/expenses，审批按 approved 分流 approve/reject', async () => {
    const expense = {
      id: 'exp_1',
      expenseNo: 'EXP-2026-0221',
      category: 'OFFICE',
      categoryLabel: '办公费',
      title: '年度供应商大会物料',
      amount: 1280,
      occurredOn: '2026-12-10',
      departmentId: 'dep_cs',
      applicantName: '许砚',
      status: 'REJECTED',
      description: '含展架与印刷品',
      approverName: '何知远',
      approvedAt: '2026-12-11T10:00:00',
      rejectReason: '超预算',
      createdAt: '2026-12-10T09:00:00'
    }
    const { api, calls } = createStub(path => {
      if (path === `${A}/expenses`) {
        return expense
      }
      if (path.startsWith(`${A}/expenses?`)) {
        return { items: [expense], total: 1, page: 1, size: 100, statusCounts: { REJECTED: 1 } }
      }
      if (path === `${A}/expenses/exp_1`) {
        return { ...expense, status: 'DRAFT' }
      }
      if (path === `${A}/expenses/exp_1/submit`) {
        return { ...expense, status: 'PENDING' }
      }
      if (path === `${A}/expenses/exp_1/approve` || path === `${A}/expenses/exp_1/reject`) {
        return { ...expense, status: path.endsWith('approve') ? 'APPROVED' : 'REJECTED' }
      }
      throw new Error(`未预期的路径：${path}`)
    })

    const page = await api.adminExpenses({ status: 'ALL', category: 'OFFICE', page: 1, size: 100 })
    expect(calls[0].path).toBe(`${A}/expenses?category=OFFICE&page=1&size=100`)
    expect(page.items[0]).toMatchObject({
      code: 'EXP-2026-0221',
      category: 'OFFICE',
      amount: 1280,
      reason: '年度供应商大会物料',
      occurredAt: '2026-12-10',
      applicant: '许砚',
      department: 'dep_cs',
      status: 'REJECTED',
      approver: '何知远',
      comment: '超预算',
      note: '含展架与印刷品'
    })

    await api.adminCreateExpense({
      category: 'TRAVEL',
      amount: 500,
      occurredAt: '2026-12-10',
      reason: '客户拜访差旅',
      note: '高铁往返'
    })
    expect(calls[1].body).toEqual({
      category: 'OTHER',
      title: '客户拜访差旅',
      amount: 500,
      occurredOn: '2026-12-10',
      departmentId: undefined,
      description: '高铁往返'
    })

    const approved = await api.adminReviewExpense({ id: 'exp_1', approved: true, comment: '同意' })
    expect(calls[2]).toMatchObject({ path: `${A}/expenses/exp_1`, method: 'GET' })
    expect(calls[3]).toMatchObject({ path: `${A}/expenses/exp_1/submit`, method: 'POST' })
    expect(calls[4]).toMatchObject({ path: `${A}/expenses/exp_1/approve`, method: 'POST' })
    expect(calls[4].body).toBeUndefined()
    expect(approved.status).toBe('APPROVED')

    await api.adminReviewExpense({ id: 'exp_1', approved: false, comment: '超预算' })
    expect(calls[7]).toMatchObject({
      path: `${A}/expenses/exp_1/reject`,
      method: 'POST',
      body: { reason: '超预算' }
    })
  })

  it('服务台走 /admin/service-catalogs 与 /admin/tickets，指派/办结映射 accept/complete', async () => {
    const ticket = {
      id: 'tkt_1',
      ticketNo: 'TKT-2026-0451',
      catalogId: 'cat_1',
      catalogName: '办公设备报修',
      title: '12F 打印机频繁卡纸',
      description: '12F 东侧复合机连续卡纸',
      priority: 'HIGH',
      requesterName: '林清越',
      departmentId: 'dep_dev',
      assigneeName: '沈聿',
      status: 'SUBMITTED',
      submittedAt: '2026-12-19T09:15:00',
      completedAt: null,
      solution: null
    }
    const { api, calls } = createStub(path => {
      if (path === `${A}/service-catalogs`) {
        return [{
          id: 'cat_1',
          code: 'ADM-01',
          name: '办公设备报修',
          category: 'REPAIR',
          categoryLabel: '设施维修',
          slaHours: 4,
          description: '打印机、投影与办公家具报修',
          status: 'ACTIVE'
        }]
      }
      if (path.startsWith(`${A}/tickets?`)) {
        return { items: [ticket, { ...ticket, id: 'tkt_2', status: 'COMPLETED', completedAt: '2026-12-19T12:00:00' }], total: 2, page: 1, size: 100 }
      }
      if (path === `${A}/tickets/tkt_1`) {
        return { ticket, logs: [] }
      }
      if (path === `${A}/tickets/tkt_1/accept`) {
        return { ...ticket, status: 'ACCEPTED', assigneeName: '沈聿' }
      }
      if (path === `${A}/tickets/tkt_2`) {
        return { ticket: { ...ticket, id: 'tkt_2', status: 'ACCEPTED' }, logs: [] }
      }
      if (path === `${A}/tickets/tkt_2/complete`) {
        return {
          ...ticket,
          id: 'tkt_2',
          status: 'COMPLETED',
          solution: '已更换搓纸轮',
          completedAt: '2026-12-19T12:00:00'
        }
      }
      throw new Error(`未预期的路径：${path}`)
    })

    const catalog = await api.adminServiceCatalog()
    expect(calls[0].path).toBe(`${A}/service-catalogs`)
    expect(catalog[0]).toMatchObject({
      code: 'ADM-01',
      name: '办公设备报修',
      category: '设施维修',
      sla: '4 小时',
      owner: '',
      icon: '办'
    })

    const page = await api.adminServiceTickets({ status: 'ALL', page: 1, size: 100 })
    expect(calls[1].path).toBe(`${A}/tickets?page=1&size=100`)
    expect(page.items[0]).toMatchObject({
      code: 'TKT-2026-0451',
      catalogName: '办公设备报修',
      requester: '林清越',
      assignee: '沈聿',
      status: 'OPEN',
      createdAt: '2026-12-19T09:15:00'
    })
    expect(page.items[1].status).toBe('RESOLVED')
    expect(page.items[1].resolvedAt).toBe('2026-12-19T12:00:00')

    const assigned = await api.adminAssignServiceTicket({ id: 'tkt_1', assignee: '沈聿', note: '尽快' })
    expect(calls[2]).toMatchObject({ path: `${A}/tickets/tkt_1`, method: 'GET' })
    expect(calls[3]).toMatchObject({
      path: `${A}/tickets/tkt_1/accept`,
      method: 'POST',
      body: { assigneeName: '沈聿', remark: '尽快' }
    })
    expect(assigned).toMatchObject({ status: 'ASSIGNED', assignee: '沈聿' })

    const resolved = await api.adminResolveServiceTicket({ id: 'tkt_2', solution: '已更换搓纸轮' })
    expect(calls[4]).toMatchObject({ path: `${A}/tickets/tkt_2`, method: 'GET' })
    expect(calls[5]).toMatchObject({
      path: `${A}/tickets/tkt_2/complete`,
      method: 'POST',
      body: { solution: '已更换搓纸轮' }
    })
    expect(resolved).toMatchObject({ status: 'RESOLVED', solution: '已更换搓纸轮' })
  })

  it('服务台状态查询按契约枚举下发，ASSIGNED 多值状态转前端过滤', async () => {
    const { api, calls } = createStub(() => ({
      items: [
        { id: 'tkt_1', ticketNo: 'TKT-1', status: 'ACCEPTED', createdAt: '2026-12-19T09:00:00' },
        { id: 'tkt_2', ticketNo: 'TKT-2', status: 'PROCESSING', createdAt: '2026-12-19T10:00:00' }
      ],
      total: 2,
      page: 1,
      size: 100
    }))

    const page = await api.adminServiceTickets({ status: 'ASSIGNED', page: 1, size: 100 })
    expect(calls[0].path).toBe(`${A}/tickets?page=1&size=100`)
    expect(page.items).toHaveLength(2)
    expect(page.items.every(item => item.status === 'ASSIGNED')).toBe(true)

    await api.adminServiceTickets({ status: 'OPEN', page: 1, size: 100 })
    expect(calls[1].path).toBe(`${A}/tickets?status=SUBMITTED&page=1&size=100`)
  })

  it('办公用品补货在契约缺接口时显式降级', async () => {
    const { api } = createStub(() => [])

    await expect(api.adminRestockSupplyItem({ id: 'it_1', quantity: 10 }))
      .rejects.toThrow('契约未提供办公用品补货接口')
  })

  it('演示模式仍走 mock transport 的既有路径并返回视图模型', async () => {
    const calls = []
    const request = async (path, options = {}) => {
      calls.push({ path, method: options.method || 'GET', body: options.body })
      return [{
        id: 'veh_a8',
        name: '丰麟 A8',
        plateNo: '京A·8F216',
        type: 'SEDAN',
        seats: 4,
        driverId: 'd_zhouli',
        driverName: '周立',
        status: 'AVAILABLE'
      }]
    }
    const withQuery = (path, params = {}) => path + (Object.keys(params).length ? '?x=1' : '')
    const api = createAdminApi({ request, withQuery, mock: true })

    const vehicles = await api.adminVehicles()

    expect(calls[0].path).toBe('/api/oac/vehicles')
    expect(vehicles[0]).toMatchObject({ name: '丰麟 A8', driverName: '周立', status: 'AVAILABLE' })
  })
})
