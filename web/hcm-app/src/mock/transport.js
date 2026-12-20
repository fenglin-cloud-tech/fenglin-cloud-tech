// 本地 mock 传输层：与 /api/hcm/** 的请求/响应结构同形
// 通过 VITE_HCM_MOCK、?hcmMock=、localStorage fl.hcm.mock 或界面开关显式切换

import { buildEmployeeDetail, createSeed } from './data'

const ACTIVE_STATUSES = ['ACTIVE', 'PROBATION']

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    if (value !== '') {
      query[key] = value
    }
  })
  return { pathname: rawPath.replace(/\/+$/, ''), query }
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function descendants(departments, departmentId) {
  const ids = new Set([departmentId])
  let changed = true
  while (changed) {
    changed = false
    departments.forEach(item => {
      if (item.parentId && ids.has(item.parentId) && !ids.has(item.id)) {
        ids.add(item.id)
        changed = true
      }
    })
  }
  return ids
}

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 120
  const state = clone(seed)

  function departmentById(id) {
    return state.departments.find(item => item.id === id)
  }

  function positionById(id) {
    return state.positions.find(item => item.id === id)
  }

  function employeesOf(departmentId, includeChildren = false) {
    if (!departmentId) {
      return state.employees
    }
    const scope = includeChildren ? descendants(state.departments, departmentId) : new Set([departmentId])
    return state.employees.filter(item => scope.has(item.departmentId))
  }

  function headcountOf(departmentId) {
    return employeesOf(departmentId, true).filter(item => ACTIVE_STATUSES.includes(item.status)).length
  }

  function positionHeadcount(positionId) {
    return state.employees.filter(item => item.positionId === positionId && ACTIVE_STATUSES.includes(item.status)).length
  }

  function departmentPayload(department) {
    const headcount = headcountOf(department.id)
    return {
      ...department,
      headcount,
      vacancy: Math.max(0, department.establishment - headcount)
    }
  }

  function buildNode(department) {
    const children = state.departments
      .filter(item => item.parentId === department.id)
      .map(buildNode)
    const direct = employeesOf(department.id).filter(item => ACTIVE_STATUSES.includes(item.status)).length
    const headcount = direct + children.reduce((sum, item) => sum + item.headcount, 0)
    const establishment = department.establishment
    const positions = state.positions
      .filter(item => item.departmentId === department.id)
      .map(item => ({
        ...item,
        headcount: positionHeadcount(item.id),
        vacancy: Math.max(0, item.establishment - positionHeadcount(item.id))
      }))
    return {
      id: department.id,
      name: department.name,
      code: department.code,
      leader: department.leader,
      location: department.location,
      establishment,
      headcount,
      vacancy: Math.max(0, establishment - headcount),
      positions,
      children
    }
  }

  function treePayload() {
    const roots = state.departments.filter(item => !item.parentId).map(buildNode)
    const departmentCount = state.departments.length
    const headcount = roots.reduce((sum, item) => sum + item.headcount, 0)
    const establishment = roots.reduce((sum, item) => sum + item.establishment, 0)
    return {
      departments: roots,
      totals: {
        departmentCount,
        headcount,
        establishment,
        vacancy: Math.max(0, establishment - headcount),
        probation: state.employees.filter(item => item.status === 'PROBATION').length,
        pendingOnboard: state.employees.filter(item => item.status === 'PENDING_ONBOARD').length
      }
    }
  }

  function listEmployees(query) {
    const keyword = (query.keyword || '').trim().toLowerCase()
    let items = employeesOf(query.departmentId, true)
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    if (keyword) {
      items = items.filter(item => `${item.name} ${item.employeeNo} ${item.phone} ${item.email} ${item.positionName}`
        .toLowerCase()
        .includes(keyword))
    }
    items = items.sort((a, b) => a.employeeNo.localeCompare(b.employeeNo))
    const page = Math.max(1, Number(query.page) || 1)
    const size = Math.max(1, Number(query.size) || 10)
    const start = (page - 1) * size
    return {
      items: clone(items.slice(start, start + size)).map(item => ({
        ...item,
        departmentName: departmentById(item.departmentId)?.name || ''
      })),
      total: items.length,
      page,
      size
    }
  }

  function requireEmployee(id) {
    const employee = state.employees.find(item => item.id === id)
    if (!employee) {
      throw fail(404, 'FL100404', '员工不存在或已归档')
    }
    return employee
  }

  function detailOf(employee) {
    return clone(buildEmployeeDetail(employee, state.departments))
  }

  function applyMovement(employee, movement, timelineItem) {
    employee.extraMovements = employee.extraMovements || []
    employee.extraTimeline = employee.extraTimeline || []
    employee.extraMovements.push(movement)
    employee.extraTimeline.push(timelineItem)
  }

  function metaOptions() {
    return {
      employeeStatuses: [
        { value: 'ACTIVE', label: '在职' },
        { value: 'PROBATION', label: '试用期' },
        { value: 'PENDING_ONBOARD', label: '待入职' },
        { value: 'OFFBOARDED', label: '已离职' }
      ],
      contractTypes: ['固定期限', '无固定期限', '实习协议', '劳务派遣'],
      employmentTypes: ['全职', '实习', '外包', '劳务'],
      genders: ['男', '女'],
      regularizeResults: ['通过', '延长试用'],
      offboardTypes: ['主动离职', '协商解除', '辞退', '退休'],
      departments: state.departments.map(item => ({ id: item.id, name: item.name, parentId: item.parentId })),
      positions: state.positions.map(item => ({
        id: item.id,
        name: item.name,
        departmentId: item.departmentId,
        level: item.level
      }))
    }
  }

  function onboardEmployee(payload) {
    if (!(payload.name || '').trim()) {
      throw fail(400, 'FL100400', '请输入员工姓名')
    }
    if (!/^1[3-9]\d{9}$/.test(payload.phone || '')) {
      throw fail(400, 'FL100400', '请输入 11 位有效手机号')
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(payload.email || '')) {
      throw fail(400, 'FL100400', '请输入有效邮箱地址')
    }
    if (!payload.departmentId || !departmentById(payload.departmentId)) {
      throw fail(400, 'FL100400', '请选择所属部门')
    }
    const position = positionById(payload.positionId)
    if (!position) {
      throw fail(400, 'FL100400', '请选择任职岗位')
    }
    if (!payload.hireDate) {
      throw fail(400, 'FL100400', '请选择入职日期')
    }
    if (state.employees.some(item => item.phone === payload.phone)) {
      throw fail(409, 'FL100409', '该手机号已被其他员工使用')
    }
    const year = payload.hireDate.slice(0, 4)
    const seq = String(state.employees.length + 1).padStart(3, '0')
    const department = departmentById(payload.departmentId)
    const employee = {
      id: nextId('emp'),
      employeeNo: `FL${year}${seq}`,
      name: payload.name.trim(),
      gender: payload.gender || '男',
      phone: payload.phone,
      email: payload.email,
      departmentId: payload.departmentId,
      positionId: position.id,
      positionName: position.name,
      level: payload.level || position.level?.split('-')[0] || 'P4',
      status: 'PENDING_ONBOARD',
      hireDate: payload.hireDate,
      regularDate: '',
      managerName: payload.managerName || department?.leader || '',
      workLocation: payload.workLocation || department?.location || '',
      employmentType: payload.employmentType || '全职',
      contractNo: `HT-${year}-${String(state.employees.length + 140).padStart(4, '0')}`,
      contractType: payload.contractType || '固定期限',
      contractStart: payload.hireDate,
      contractEnd: payload.contractEnd || '',
      contractSignCount: 0
    }
    state.employees.unshift(employee)
    return clone(employee)
  }

  async function handle(path, { method = 'GET', body } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}

    if (latency) {
      await delay(latency)
    }

    if (pathname === '/api/hcm/meta/options' && verb === 'GET') {
      return metaOptions()
    }

    if (pathname === '/api/hcm/org/tree' && verb === 'GET') {
      return treePayload()
    }

    if (pathname === '/api/hcm/departments' && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      const items = state.departments
        .filter(item => !keyword || `${item.name} ${item.code} ${item.leader}`.toLowerCase().includes(keyword))
        .map(departmentPayload)
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/hcm/departments' && verb === 'POST') {
      if (!(payload.name || '').trim()) {
        throw fail(400, 'FL100400', '请输入部门名称')
      }
      if (!payload.code || state.departments.some(item => item.code === payload.code)) {
        throw fail(409, 'FL100409', '部门编码为空或已存在')
      }
      const department = {
        id: nextId('d'),
        name: payload.name.trim(),
        code: payload.code,
        parentId: payload.parentId || null,
        leader: payload.leader || '',
        establishment: Number(payload.establishment) || 0,
        location: payload.location || ''
      }
      state.departments.push(department)
      return clone(departmentPayload(department))
    }

    const deptMatch = pathname.match(/^\/api\/hcm\/departments\/([^/]+)$/)
    if (deptMatch && verb === 'PUT') {
      const department = departmentById(deptMatch[1])
      if (!department) {
        throw fail(404, 'FL100404', '部门不存在')
      }
      if (payload.name !== undefined) {
        if (!String(payload.name).trim()) {
          throw fail(400, 'FL100400', '请输入部门名称')
        }
        department.name = String(payload.name).trim()
      }
      ;['leader', 'location'].forEach(key => {
        if (payload[key] !== undefined) {
          department[key] = payload[key]
        }
      })
      if (payload.establishment !== undefined) {
        department.establishment = Number(payload.establishment) || 0
      }
      return clone(departmentPayload(department))
    }

    if (pathname === '/api/hcm/positions' && verb === 'GET') {
      const items = state.positions
        .filter(item => !query.departmentId || item.departmentId === query.departmentId)
        .map(item => ({
          ...item,
          headcount: positionHeadcount(item.id),
          vacancy: Math.max(0, item.establishment - positionHeadcount(item.id))
        }))
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/hcm/positions' && verb === 'POST') {
      if (!payload.departmentId || !departmentById(payload.departmentId)) {
        throw fail(400, 'FL100400', '请选择所属部门')
      }
      if (!(payload.name || '').trim()) {
        throw fail(400, 'FL100400', '请输入岗位名称')
      }
      const position = {
        id: nextId('p'),
        departmentId: payload.departmentId,
        name: payload.name.trim(),
        code: payload.code || `PS-${state.positions.length + 1}`,
        level: payload.level || 'P4-P6',
        establishment: Number(payload.establishment) || 1
      }
      state.positions.push(position)
      return clone(position)
    }

    const posMatch = pathname.match(/^\/api\/hcm\/positions\/([^/]+)$/)
    if (posMatch && verb === 'PUT') {
      const position = positionById(posMatch[1])
      if (!position) {
        throw fail(404, 'FL100404', '岗位不存在')
      }
      ;['name', 'code', 'level'].forEach(key => {
        if (payload[key] !== undefined) {
          position[key] = payload[key]
        }
      })
      if (payload.establishment !== undefined) {
        position.establishment = Number(payload.establishment) || 0
      }
      return clone(position)
    }

    if (pathname === '/api/hcm/employees' && verb === 'GET') {
      return listEmployees(query)
    }

    if (pathname === '/api/hcm/employees' && verb === 'POST') {
      return onboardEmployee(payload)
    }

    const detailMatch = pathname.match(/^\/api\/hcm\/employees\/([^/]+)$/)
    if (detailMatch && verb === 'GET') {
      return detailOf(requireEmployee(detailMatch[1]))
    }

    const timelineMatch = pathname.match(/^\/api\/hcm\/employees\/([^/]+)\/timeline$/)
    if (timelineMatch && verb === 'GET') {
      const employee = requireEmployee(timelineMatch[1])
      const detail = buildEmployeeDetail(employee, state.departments)
      return { items: clone(detail.timeline) }
    }

    const actionMatch = pathname.match(/^\/api\/hcm\/employees\/([^/]+)\/(regularize|transfer|offboard)$/)
    if (actionMatch && verb === 'POST') {
      const employee = requireEmployee(actionMatch[1])
      const action = actionMatch[2]
      const department = departmentById(employee.departmentId)
      const happenedAt = new Date().toISOString().slice(0, 10)

      if (action === 'regularize') {
        if (employee.status !== 'PROBATION') {
          throw fail(409, 'FL100409', '仅试用期员工可以办理转正')
        }
        if (!payload.effectiveDate) {
          throw fail(400, 'FL100400', '请选择转正生效日期')
        }
        if (!(payload.comment || '').trim()) {
          throw fail(400, 'FL100400', '请填写转正意见')
        }
        employee.status = 'ACTIVE'
        employee.regularDate = payload.effectiveDate
        applyMovement(employee, {
          id: nextId('mv'),
          type: 'REGULARIZE',
          effectiveDate: payload.effectiveDate,
          fromDepartment: department?.name || '',
          toDepartment: department?.name || '',
          fromPosition: employee.positionName,
          toPosition: employee.positionName,
          operator: '人力资源部',
          remark: payload.comment.trim()
        }, {
          id: nextId('tl'),
          at: happenedAt,
          type: 'REGULARIZE',
          title: `转正${payload.result === '延长试用' ? '（延长试用）' : ''}`,
          operator: '人力资源部',
          detail: payload.comment.trim()
        })
        return detailOf(employee)
      }

      if (action === 'transfer') {
        const toDepartment = departmentById(payload.toDepartmentId)
        const toPosition = positionById(payload.toPositionId)
        if (!toDepartment || !toPosition) {
          throw fail(400, 'FL100400', '请选择调入部门与岗位')
        }
        if (!payload.effectiveDate) {
          throw fail(400, 'FL100400', '请选择调岗生效日期')
        }
        if (!(payload.reason || '').trim()) {
          throw fail(400, 'FL100400', '请填写调岗原因')
        }
        const fromDepartmentName = department?.name || ''
        const fromPositionName = employee.positionName
        employee.departmentId = toDepartment.id
        employee.positionId = toPosition.id
        employee.positionName = toPosition.name
        if (payload.managerName) {
          employee.managerName = payload.managerName
        }
        if (payload.level) {
          employee.level = payload.level
        }
        applyMovement(employee, {
          id: nextId('mv'),
          type: 'TRANSFER',
          effectiveDate: payload.effectiveDate,
          fromDepartment: fromDepartmentName,
          toDepartment: toDepartment.name,
          fromPosition: fromPositionName,
          toPosition: toPosition.name,
          operator: '人力资源部',
          remark: payload.reason.trim()
        }, {
          id: nextId('tl'),
          at: happenedAt,
          type: 'TRANSFER',
          title: '岗位调动',
          operator: '人力资源部',
          detail: `${fromDepartmentName} · ${fromPositionName} → ${toDepartment.name} · ${toPosition.name}`
        })
        return detailOf(employee)
      }

      if (action === 'offboard') {
        if (employee.status === 'OFFBOARDED') {
          throw fail(409, 'FL100409', '该员工已完成离职办理')
        }
        if (!payload.leaveDate) {
          throw fail(400, 'FL100400', '请选择离职日期')
        }
        if (!(payload.reason || '').trim()) {
          throw fail(400, 'FL100400', '请填写离职原因')
        }
        if (!payload.handoverTo || !payload.handoverTo.trim()) {
          throw fail(400, 'FL100400', '请填写工作交接人')
        }
        const fromDepartmentName = department?.name || ''
        employee.status = 'OFFBOARDED'
        employee.leaveDate = payload.leaveDate
        applyMovement(employee, {
          id: nextId('mv'),
          type: 'OFFBOARD',
          effectiveDate: payload.leaveDate,
          fromDepartment: fromDepartmentName,
          toDepartment: '—',
          fromPosition: employee.positionName,
          toPosition: '—',
          operator: '人力资源部',
          remark: `${payload.type || '主动离职'}：${payload.reason.trim()}`
        }, {
          id: nextId('tl'),
          at: happenedAt,
          type: 'OFFBOARD',
          title: '离职办理',
          operator: '人力资源部',
          detail: `${payload.type || '主动离职'}，交接人 ${payload.handoverTo.trim()}`
        })
        return detailOf(employee)
      }
    }

    throw fail(404, 'FL100404', `mock 未实现该接口：${verb} ${pathname}`)
  }

  return { handle, state }
}

export const mockTransport = createMockTransport()
