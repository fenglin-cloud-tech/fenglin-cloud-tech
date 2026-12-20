import { describe, expect, it } from 'vitest'
import { createOacState } from '../data'
import { createMockTransport } from '../transport'

function setup() {
  return createMockTransport(createOacState())
}

describe('协同办公演示数据服务', () => {
  it('首页统计与各列表口径一致', () => {
    const transport = setup()
    const overview = transport.handle('/api/oac/overview')
    const announcements = transport.handle('/api/oac/announcements?status=PUBLISHED&page=1&size=50')
    const meetings = transport.handle('/api/oac/meetings')
    const tasks = transport.handle('/api/oac/tasks?scope=mine')

    expect(overview.stats.pendingTodos).toBe(5)
    expect(overview.stats.unreadAnnouncements).toBe(
      announcements.items.filter(item => !item.isRead).length
    )
    expect(overview.stats.todayMeetings).toBeGreaterThan(0)
    expect(overview.meetings.length).toBeLessThanOrEqual(meetings.items.length)
    expect(tasks.items.some(item => item.id === 'tk_001')).toBe(true)
    expect(overview.stats.documents).toBe(12)
  })

  it('公告发布、已读回执与撤回形成完整生命周期', () => {
    const transport = setup()
    const created = transport.handle('/api/oac/announcements', {
      method: 'POST',
      body: {
        title: '关于协同办公试运行的通知',
        category: 'IT',
        priority: 'IMPORTANT',
        audience: '全体员工',
        content: '第一段\n第二段',
        publish: true
      }
    })

    expect(created.status).toBe('PUBLISHED')
    expect(created.body).toEqual(['第一段', '第二段'])
    expect(created.readCount).toBe(1)

    const listed = transport.handle('/api/oac/announcements?keyword=试运行')
    expect(listed.items[0].id).toBe(created.id)

    const before = transport.handle(`/api/oac/announcements/${created.id}`)
    const read = transport.handle(`/api/oac/announcements/${created.id}/read`, { method: 'POST' })
    expect(read.readCount).toBe(before.readCount)

    const withdrawn = transport.handle(`/api/oac/announcements/${created.id}/withdraw`, { method: 'POST' })
    expect(withdrawn.status).toBe('WITHDRAWN')
    expect(() => transport.handle(`/api/oac/announcements/${created.id}/withdraw`, { method: 'POST' }))
      .toThrow('只有已发布的公告可以撤回')
  })

  it('任务状态按状态机流转并支持评论', () => {
    const transport = setup()
    const started = transport.handle('/api/oac/tasks/tk_002/status', {
      method: 'PATCH',
      body: { action: 'start' }
    })
    expect(started.status).toBe('IN_PROGRESS')

    const submitted = transport.handle('/api/oac/tasks/tk_002/status', {
      method: 'PATCH',
      body: { action: 'submit' }
    })
    expect(submitted.status).toBe('REVIEW')
    expect(submitted.progress).toBeGreaterThanOrEqual(90)

    const commented = transport.handle('/api/oac/tasks/tk_002/comments', {
      method: 'POST',
      body: { content: '预算口径已与财务确认。' }
    })
    expect(commented.comments.at(-1).content).toBe('预算口径已与财务确认。')
    expect(commented.comments.at(-1).author).toBe('陈亦然')

    expect(() => transport.handle('/api/oac/tasks/tk_002/status', {
      method: 'PATCH',
      body: { action: 'start' }
    })).toThrow('无法执行')
  })

  it('会议预约校验时间冲突并保存纪要', () => {
    const transport = setup()
    const meeting = transport.handle('/api/oac/meetings', {
      method: 'POST',
      body: {
        title: '协同办公验收会',
        roomId: 'room_yunshu',
        roomName: '云枢厅',
        date: transport.state.meetings[0].startAt.slice(0, 10),
        startTime: '11:00',
        endTime: '12:00',
        participants: [{ id: 'u_lin', name: '林清越', department: '产品研发部' }],
        agenda: ['验收口径']
      }
    })
    expect(meeting.status).toBe('BOOKED')
    expect(meeting.participants[0].rsvp).toBe('INVITED')

    expect(() => transport.handle('/api/oac/meetings', {
      method: 'POST',
      body: {
        title: '冲突会议',
        roomId: 'room_yunshu',
        date: meeting.startAt.slice(0, 10),
        startTime: '11:30',
        endTime: '12:30',
        participants: [{ id: 'u_lin', name: '林清越', department: '产品研发部' }]
      }
    })).toThrow('请更换时间或会议室')

    const updated = transport.handle(`/api/oac/meetings/${meeting.id}/minutes`, {
      method: 'PUT',
      body: { minutes: '验收通过，遗留 2 项待办。' }
    })
    expect(updated.minutes).toBe('验收通过，遗留 2 项待办。')
    expect(updated.status).toBe('FINISHED')
  })

  it('文档新版本递增并置为当前版本', () => {
    const transport = setup()
    const before = transport.handle('/api/oac/documents/doc_001')
    const updated = transport.handle('/api/oac/documents/doc_001/versions', {
      method: 'POST',
      body: { note: '补充移动端截图', size: 2600000 }
    })

    expect(updated.version).toBe('v2.5')
    expect(updated.versions[0].current).toBe(true)
    expect(updated.versions.find(item => item.version === before.version).current).toBe(false)
    expect(updated.size).toBe(2600000)
  })
})

describe('档案管理演示数据服务', () => {
  it('案卷列表带保管期限与到期提醒，详情含卷内文件、版本与访问日志', () => {
    const transport = setup()
    const page = transport.handle('/api/oac/archive/volumes?page=1&size=100')

    expect(page.total).toBe(6)
    const expired = page.items.find(item => item.id === 'ar_002')
    const dueSoon = page.items.find(item => item.id === 'ar_003')
    expect(expired.retentionStatus).toBe('EXPIRED')
    expect(expired.daysToExpire).toBeLessThan(0)
    expect(dueSoon.retentionStatus).toBe('DUE_SOON')
    expect(dueSoon.daysToExpire).toBeGreaterThan(0)

    const detail = transport.handle('/api/oac/archive/volumes/ar_001')
    expect(detail.files).toHaveLength(4)
    expect(detail.retention).toBe('PERMANENT')

    const versions = transport.handle('/api/oac/archive/volumes/ar_001/versions')
    expect(versions[0].current).toBe(true)

    const logs = transport.handle('/api/oac/archive/volumes/ar_001/access-logs')
    expect(logs.some(item => item.user === '陈亦然')).toBe(true)
  })

  it('借阅申请、审批与归还形成完整生命周期', () => {
    const transport = setup()
    const created = transport.handle('/api/oac/archive/borrows', {
      method: 'POST',
      body: {
        volumeId: 'ar_003',
        fileId: 'af_022',
        borrowType: 'COPY',
        purpose: '核对保密与数据处理条款',
        days: 5
      }
    })
    expect(created.status).toBe('PENDING')

    expect(() => transport.handle('/api/oac/archive/borrows', {
      method: 'POST',
      body: { volumeId: 'ar_003', purpose: '重复申请', days: 3 }
    })).toThrow('进行中的借阅申请')

    const approved = transport.handle(`/api/oac/archive/borrows/${created.id}/approve`, {
      method: 'POST',
      body: { approved: true, comment: '同意复制' }
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.dueAt).toBeTruthy()
    expect(approved.approver).toBe('陈亦然')

    const returned = transport.handle(`/api/oac/archive/borrows/${created.id}/return`, {
      method: 'POST'
    })
    expect(returned.status).toBe('RETURNED')
    expect(returned.returnedAt).toBeTruthy()
  })

  it('借阅驳回需形成可追溯记录，非待审批记录不可重复审批', () => {
    const transport = setup()
    const rejected = transport.handle('/api/oac/archive/borrows/br_001/approve', {
      method: 'POST',
      body: { approved: false, comment: '请改为申请财务中心数据证明' }
    })
    expect(rejected.status).toBe('REJECTED')
    expect(rejected.comment).toBe('请改为申请财务中心数据证明')

    expect(() => transport.handle('/api/oac/archive/borrows/br_001/approve', {
      method: 'POST',
      body: { approved: true }
    })).toThrow('只有待审批的借阅申请可以审批')
  })
})

describe('知识库演示数据服务', () => {  it('按空间、状态与关键词检索文章并返回可见性标识', () => {
    const transport = setup()
    const all = transport.handle('/api/oac/knowledge/articles?page=1&size=100')
    expect(all.total).toBe(6)
    expect(all.items.find(item => item.id === 'ka_002').visibility).toBe('DEPARTMENT')

    const pending = transport.handle('/api/oac/knowledge/articles?status=PENDING')
    expect(pending.items.map(item => item.id)).toEqual(['ka_003'])

    const searched = transport.handle('/api/oac/knowledge/articles?keyword=等保三级')
    expect(searched.items.some(item => item.id === 'ka_002' || item.id === 'ka_005')).toBe(true)
  })

  it('新建文章经提交审核与审核通过后发布，版本与评论同步留痕', () => {
    const transport = setup()
    const created = transport.handle('/api/oac/knowledge/articles', {
      method: 'POST',
      body: {
        spaceId: 'ks_product',
        categoryId: 'kc_workbench',
        title: '档案借阅联调说明',
        summary: '联调口径',
        content: '第一段\n第二段',
        visibility: 'DEPARTMENT',
        tags: ['联调', '档案']
      }
    })
    expect(created.status).toBe('DRAFT')
    expect(created.content).toEqual(['第一段', '第二段'])

    const submitted = transport.handle(`/api/oac/knowledge/articles/${created.id}/submit`, {
      method: 'POST'
    })
    expect(submitted.status).toBe('PENDING')

    const published = transport.handle(`/api/oac/knowledge/articles/${created.id}/review`, {
      method: 'POST',
      body: { approved: true, comment: '同意发布' }
    })
    expect(published.status).toBe('PUBLISHED')
    expect(published.reviewer).toBe('陈亦然')

    const commented = transport.handle(`/api/oac/knowledge/articles/${created.id}/comments`, {
      method: 'POST',
      body: { content: '联调通过，补充归档路径。' }
    })
    expect(commented.comments.at(-1).content).toBe('联调通过，补充归档路径。')
  })

  it('编辑已发布文章生成新版本并回退为草稿，需重新提交审核', () => {
    const transport = setup()
    const updated = transport.handle('/api/oac/knowledge/articles/ka_001', {
      method: 'PUT',
      body: {
        title: '协同办公公告与已读回执操作指引',
        content: '更新后的第一段\n更新后的第二段',
        changeNote: '补充档案借阅章节'
      }
    })
    expect(updated.status).toBe('DRAFT')
    expect(updated.version).toBe('v1.4')
    expect(updated.versions[0].version).toBe('v1.4')
    expect(updated.versions[0].current).toBe(true)
    expect(updated.versions[1].current).toBe(false)

    expect(() => transport.handle('/api/oac/knowledge/articles/ka_001/review', {
      method: 'POST',
      body: { approved: true }
    })).toThrow('只有待审核的文章可以审核')
  })
})

describe('行政服务演示数据服务', () => {
  it('用车申请经派车与归还形成完整闭环', () => {
    const transport = setup()
    const created = transport.handle('/api/oac/vehicle-requests', {
      method: 'POST',
      body: {
        purpose: '客户拜访',
        destination: '望京 SOHO',
        passengerCount: 2,
        vehicleType: 'SEDAN',
        startTime: '2026-12-20T09:00:00',
        endTime: '2026-12-20T12:00:00'
      }
    })
    expect(created.status).toBe('PENDING')
    expect(created.applicant).toBe('陈亦然')

    const dispatched = transport.handle(`/api/oac/vehicle-requests/${created.id}/dispatch`, {
      method: 'POST',
      body: { vehicleId: 'veh_a8', note: '司机提前到位' }
    })
    expect(dispatched.status).toBe('DISPATCHED')
    expect(dispatched.vehicleName).toBe('丰麟 A8')
    expect(dispatched.driverName).toBe('周立')
    expect(transport.state.adminVehicles.find(item => item.id === 'veh_a8').status).toBe('DISPATCHED')

    const returned = transport.handle(`/api/oac/vehicle-requests/${created.id}/return`, {
      method: 'POST',
      body: { mileage: 36, returnAt: '2026-12-20T12:30:00' }
    })
    expect(returned.status).toBe('RETURNED')
    expect(returned.mileage).toBe(36)
    expect(transport.state.adminVehicles.find(item => item.id === 'veh_a8').status).toBe('AVAILABLE')
  })

  it('办公用品领用扣减库存，库存不足时拒绝发放', () => {
    const transport = setup()
    const created = transport.handle('/api/oac/supply-requests', {
      method: 'POST',
      body: { itemId: 'sup_002', quantity: 20, reason: '新人礼包' }
    })
    expect(created.status).toBe('PENDING')

    const issued = transport.handle(`/api/oac/supply-requests/${created.id}/issue`, {
      method: 'POST',
      body: { issuedQuantity: 20, note: '整盒发放' }
    })
    expect(issued.status).toBe('ISSUED')
    expect(issued.issuedQuantity).toBe(20)
    expect(transport.state.adminSupplyItems.find(item => item.id === 'sup_002').stock).toBe(160)

    expect(() => transport.handle('/api/oac/supply-requests/sup_req_002/issue', {
      method: 'POST',
      body: { issuedQuantity: 20 }
    })).toThrow('库存不足')
  })

  it('食堂订餐校验重复订餐并支持取消释放名额', () => {
    const transport = setup()
    const menu = transport.handle('/api/oac/meal-menus')[0]
    const ordered = transport.handle('/api/oac/meal-orders', {
      method: 'POST',
      body: { menuId: menu.id, date: menu.date, mealType: menu.mealType }
    })
    expect(ordered.status).toBe('RESERVED')

    expect(() => transport.handle('/api/oac/meal-orders', {
      method: 'POST',
      body: { menuId: menu.id, date: menu.date, mealType: menu.mealType }
    })).toThrow('无需重复提交')

    const cancelled = transport.handle(`/api/oac/meal-orders/${ordered.id}/cancel`, { method: 'POST' })
    expect(cancelled.status).toBe('CANCELLED')
  })

  it('宿舍分配占用床位，退宿后释放床位', () => {
    const transport = setup()
    const created = transport.handle('/api/oac/dorm-assignments', {
      method: 'POST',
      body: {
        roomId: 'dorm_a301',
        employeeName: '顾行舟',
        department: '数字化中心',
        checkInDate: '2026-12-20'
      }
    })
    expect(created.status).toBe('ACTIVE')
    expect(transport.state.adminDormRooms.find(item => item.id === 'dorm_a301').occupied).toBe(4)

    expect(() => transport.handle('/api/oac/dorm-assignments', {
      method: 'POST',
      body: { roomId: 'dorm_a301', employeeName: '江以宁', checkInDate: '2026-12-21' }
    })).toThrow('已满员')

    const checkedOut = transport.handle(`/api/oac/dorm-assignments/${created.id}/checkout`, {
      method: 'POST',
      body: { checkOutDate: '2026-12-28' }
    })
    expect(checkedOut.status).toBe('CHECKED_OUT')
    expect(transport.state.adminDormRooms.find(item => item.id === 'dorm_a301').occupied).toBe(3)
  })

  it('行政费用审批留痕，服务工单可指派并办结', () => {
    const transport = setup()
    const expense = transport.handle('/api/oac/admin-expenses/exp_001/approve', {
      method: 'POST',
      body: { approved: false, comment: '缺场地合同附件' }
    })
    expect(expense.status).toBe('REJECTED')
    expect(expense.approver).toBe('陈亦然')
    expect(expense.comment).toBe('缺场地合同附件')

    const assigned = transport.handle('/api/oac/service-tickets/tkt_001/assign', {
      method: 'POST',
      body: { assignee: '沈聿', note: '上午到场' }
    })
    expect(assigned.status).toBe('ASSIGNED')
    expect(assigned.assignee).toBe('沈聿')

    const resolved = transport.handle('/api/oac/service-tickets/tkt_001/resolve', {
      method: 'POST',
      body: { solution: '访客权限已开通并现场验证。' }
    })
    expect(resolved.status).toBe('RESOLVED')
    expect(resolved.solution).toBe('访客权限已开通并现场验证。')
  })
})
