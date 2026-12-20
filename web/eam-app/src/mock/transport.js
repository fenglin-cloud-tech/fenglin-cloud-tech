// 本地 mock 传输层：与 /api/eam/** 的请求/响应结构同形
// 通过 VITE_EAM_MOCK、?eamMock=、localStorage fl.eam.mock 或界面开关显式切换
import { buildAssetRecord, createSeed } from './data'
import { createFacilitySeed } from './facility'
import { findBookingConflicts, workOrderOverdue } from '../facility'
import { WORK_ORDER_SLA_HOURS } from '../constants'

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

function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

function sum(items, pick) {
  return round2(items.reduce((total, item) => total + (Number(pick(item)) || 0), 0))
}

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`
}

function todayText() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}

function nowText() {
  return new Date().toISOString().slice(0, 19)
}

function nowLocalText() {
  const now = new Date()
  return `${todayText()} ${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(
    2,
    '0'
  )}:${String(now.getSeconds()).padStart(2, '0')}`
}

function currentPeriod() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 120
  const state = clone(seed)

  function requireAsset(id) {
    const asset = state.assets.find(item => item.id === id)
    if (!asset) {
      throw fail(404, 'FL300404', '资产不存在或已删除')
    }
    return asset
  }

  function requireCategory(id) {
    const category = state.categories.find(item => item.id === id)
    if (!category) {
      throw fail(404, 'FL300404', '资产分类不存在')
    }
    return category
  }

  function requireLocation(id) {
    const location = state.locations.find(item => item.id === id)
    if (!location) {
      throw fail(404, 'FL300404', '存放地点不存在')
    }
    return location
  }

  function appendTimeline(asset, entry) {
    asset.timeline = [
      {
        id: nextId('tl'),
        at: entry.at || nowText(),
        type: entry.type,
        title: entry.title,
        operator: entry.operator || '资产管理员',
        detail: entry.detail || ''
      },
      ...(asset.timeline || [])
    ]
  }

  function attachNames(asset) {
    const category = state.categories.find(item => item.id === asset.categoryId)
    const location = state.locations.find(item => item.id === asset.locationId)
    const department = state.departments.find(item => item.id === asset.departmentId)
    asset.categoryName = category?.name || asset.categoryName || ''
    asset.locationName = location?.name || asset.locationName || ''
    asset.company = location?.company || asset.company || ''
    asset.departmentName = department?.name || asset.departmentName || ''
    return asset
  }

  function overview(period) {
    const active = state.assets.filter(item => item.status !== 'DISPOSED')
    const categoryTotal = sum(active, item => item.originalValue)
    const byCategory = state.categories.map(category => {
      const items = active.filter(item => item.categoryId === category.id)
      const originalValue = sum(items, item => item.originalValue)
      return {
        categoryId: category.id,
        name: category.name,
        count: items.length,
        originalValue,
        netValue: sum(items, item => item.netValue),
        ratio: categoryTotal ? originalValue / categoryTotal : 0
      }
    }).filter(item => item.count > 0)

    const byDepartment = state.departments.map(department => {
      const items = active.filter(item => item.departmentId === department.id)
      return {
        departmentId: department.id,
        name: department.name,
        count: items.length,
        netValue: sum(items, item => item.netValue),
        originalValue: sum(items, item => item.originalValue)
      }
    }).filter(item => item.count > 0)

    const byStatus = state.meta.statuses.map(status => {
      const items = state.assets.filter(item => item.status === status.value)
      return {
        status: status.value,
        name: status.label,
        count: items.length,
        ratio: state.assets.length ? items.length / state.assets.length : 0
      }
    })

    const movements = []
    state.assets.forEach(asset => {
      ;(asset.timeline || []).forEach(item => {
        movements.push({
          id: item.id,
          assetId: asset.id,
          assetNo: asset.assetNo,
          assetName: asset.name,
          at: item.at,
          type: item.type,
          title: item.title,
          operator: item.operator,
          detail: item.detail
        })
      })
    })
    movements.sort((a, b) => String(b.at).localeCompare(String(a.at)))

    return {
      period: period || state.currentPeriod || currentPeriod(),
      totals: {
        count: active.length,
        originalValue: sum(active, item => item.originalValue),
        netValue: sum(active, item => item.netValue),
        accumulatedDepreciation: sum(active, item => item.accumulatedDepreciation),
        monthlyDepreciation: sum(active, item => item.monthlyDepreciation),
        idleCount: state.assets.filter(item => item.status === 'IDLE').length,
        repairingCount: state.assets.filter(item => item.status === 'REPAIRING').length,
        borrowedCount: state.assets.filter(item => item.status === 'BORROWED').length,
        lostCount: state.assets.filter(item => item.status === 'LOST').length,
        disposedCount: state.assets.filter(item => item.status === 'DISPOSED').length
      },
      byCategory,
      byDepartment,
      byStatus,
      recentMovements: movements.slice(0, 8),
      depreciation: {
        posted: state.depreciationRuns.some(run => run.period === (period || state.currentPeriod))
      },
      inventory: {
        activePlanCount: state.inventoryPlans.filter(plan => plan.status !== 'COMPLETED').length,
        pendingTaskCount: state.inventoryPlans.reduce(
          (total, plan) => total + plan.tasks.filter(task => task.result === 'PENDING').length,
          0
        )
      }
    }
  }

  function listAssets(query) {
    const keyword = (query.keyword || '').trim().toLowerCase()
    let items = state.assets.slice()
    if (query.categoryId) {
      items = items.filter(item => item.categoryId === query.categoryId)
    }
    if (query.departmentId) {
      items = items.filter(item => item.departmentId === query.departmentId)
    }
    if (query.locationId) {
      items = items.filter(item => item.locationId === query.locationId)
    }
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    if (keyword) {
      items = items.filter(item =>
        [item.assetNo, item.name, item.spec, item.brand, item.userName, item.keeperName, item.supplier]
          .join(' ')
          .toLowerCase()
          .includes(keyword)
      )
    }
    items.sort((a, b) => String(a.assetNo).localeCompare(String(b.assetNo)))
    const page = Math.max(1, Number(query.page) || 1)
    const size = Math.max(1, Number(query.size) || 10)
    const start = (page - 1) * size
    return {
      items: clone(items.slice(start, start + size)),
      total: items.length,
      page,
      size,
      summary: {
        originalValue: sum(items, item => item.originalValue),
        netValue: sum(items, item => item.netValue),
        count: items.length
      }
    }
  }

  function requireText(value, message) {
    if (!String(value || '').trim()) {
      throw fail(400, 'FL300400', message)
    }
    return String(value).trim()
  }

  function createAsset(payload) {
    const category = requireCategory(payload.categoryId)
    const location = requireLocation(payload.locationId)
    const department = state.departments.find(item => item.id === payload.departmentId)
    if (!department) {
      throw fail(400, 'FL300400', '请选择使用部门')
    }
    const originalValue = Number(payload.originalValue)
    if (!Number.isFinite(originalValue) || originalValue <= 0) {
      throw fail(400, 'FL300400', '请输入有效的购置原值')
    }
    if (!payload.purchaseDate || !payload.startDate) {
      throw fail(400, 'FL300400', '请选择购置日期与启用日期')
    }
    const year = String(payload.purchaseDate).slice(0, 4)
    const seq = String(state.assets.length + 1).padStart(4, '0')
    const raw = {
      id: nextId('ast'),
      assetNo: payload.assetNo || `FA-${year}-${seq}`,
      name: requireText(payload.name, '请输入资产名称'),
      categoryId: category.id,
      departmentId: department.id,
      locationId: location.id,
      status: payload.status === 'IDLE' ? 'IDLE' : 'IN_USE',
      spec: payload.spec || '',
      brand: payload.brand || '',
      unit: payload.unit || '台',
      quantity: Number(payload.quantity) || 1,
      originalValue,
      purchaseDate: payload.purchaseDate,
      startDate: payload.startDate,
      supplier: payload.supplier || '',
      keeperName: payload.keeperName || '',
      userName: payload.userName || '',
      userEmployeeNo: payload.userEmployeeNo || '',
      warrantyEnd: payload.warrantyEnd || '',
      remark: payload.remark || ''
    }
    const asset = buildAssetRecord(raw, {
      categories: state.categories,
      locations: state.locations,
      departments: state.departments,
      currentPeriod: state.currentPeriod || currentPeriod()
    })
    asset.timeline = [
      {
        id: nextId('tl'),
        at: `${payload.purchaseDate}T10:00:00`,
        type: 'PURCHASE',
        title: '资产购置入账',
        operator: payload.operator || '资产管理员',
        detail: `采购金额 ${originalValue} 元，供应商 ${raw.supplier || '—'}`
      },
      ...asset.timeline
    ]
    state.assets.unshift(asset)
    return clone(asset)
  }

  const ACTION_STATUS = {
    issue: 'IN_USE',
    return: 'IDLE',
    transfer: null,
    borrow: 'BORROWED',
    'give-back': 'IN_USE',
    repair: 'REPAIRING',
    dispose: 'DISPOSED'
  }

  function runAssetAction(id, action, payload) {
    const asset = requireAsset(id)
    if (!(action in ACTION_STATUS)) {
      throw fail(404, 'FL300404', `未实现的资产动作：${action}`)
    }
    if (asset.status === 'DISPOSED') {
      throw fail(409, 'FL300409', '资产已报废，不可再办理业务')
    }
    if (action === 'issue') {
      if (asset.status !== 'IDLE') {
        throw fail(409, 'FL300409', '仅在库资产可领用')
      }
      const department = state.departments.find(item => item.id === payload.departmentId)
      if (!department) {
        throw fail(400, 'FL300400', '请选择使用部门')
      }
      const custodianName = payload.custodianName || payload.userName
      requireText(custodianName, '请填写使用人')
      asset.departmentId = department.id
      asset.departmentName = department.name
      asset.userName = String(custodianName).trim()
      asset.userEmployeeNo = payload.custodianId || payload.userEmployeeNo || ''
      if (payload.locationId) {
        asset.locationId = payload.locationId
        attachNames(asset)
      }
      asset.status = 'IN_USE'
      appendTimeline(asset, {
        at: `${payload.date || todayText()}T09:30:00`,
        type: 'REQUISITION',
        title: `领用至${department.name}`,
        detail: `使用人 ${asset.userName}${payload.remark ? `；${payload.remark}` : ''}`
      })
    } else if (action === 'return') {
      if (asset.status !== 'IN_USE') {
        throw fail(409, 'FL300409', '仅使用中的资产可退库')
      }
      if (payload.locationId) {
        const location = requireLocation(payload.locationId)
        asset.locationId = location.id
        asset.locationName = location.name
        asset.company = location.company || ''
      }
      asset.status = 'IDLE'
      asset.userName = ''
      asset.userEmployeeNo = ''
      appendTimeline(asset, {
        at: `${payload.date || todayText()}T09:30:00`,
        type: 'RETURN',
        title: `退库至${asset.locationName}`,
        detail: payload.remark || '使用人归还资产，转为闲置'
      })
    } else if (action === 'transfer') {
      if (!['IN_USE', 'IDLE'].includes(asset.status)) {
        throw fail(409, 'FL300409', '借出或维修中的资产不可调拨')
      }
      const department = state.departments.find(item => item.id === payload.departmentId)
      const location = requireLocation(payload.locationId)
      if (!department) {
        throw fail(400, 'FL300400', '请选择调入部门')
      }
      const fromDepartment = asset.departmentName
      const fromLocation = asset.locationName
      asset.departmentId = department.id
      asset.departmentName = department.name
      asset.locationId = location.id
      asset.locationName = location.name
      asset.company = location.company || ''
      appendTimeline(asset, {
        at: `${payload.date || todayText()}T10:00:00`,
        type: 'TRANSFER',
        title: '资产调拨',
        detail: `${fromDepartment} · ${fromLocation} → ${department.name} · ${location.name}${
          payload.remark ? `；${payload.remark}` : ''
        }`
      })
    } else if (action === 'borrow') {
      if (!['IN_USE', 'IDLE'].includes(asset.status)) {
        throw fail(409, 'FL300409', '仅在用或在库资产可借用')
      }
      const borrower = payload.borrower || payload.borrowedBy
      requireText(borrower, '请填写借用方')
      asset.status = 'BORROWED'
      asset.borrowedBy = String(borrower).trim()
      asset.borrowDate = payload.date || todayText()
      appendTimeline(asset, {
        at: `${asset.borrowDate}T14:00:00`,
        type: 'BORROW',
        title: `借出至${asset.borrowedBy}`,
        detail: payload.remark || '资产借出'
      })
    } else if (action === 'give-back') {
      if (asset.status !== 'BORROWED') {
        throw fail(409, 'FL300409', '当前资产不在借出状态')
      }
      if (payload.locationId) {
        const location = requireLocation(payload.locationId)
        asset.locationId = location.id
        asset.locationName = location.name
        asset.company = location.company || ''
      }
      asset.status = 'IN_USE'
      appendTimeline(asset, {
        at: `${payload.date || todayText()}T15:00:00`,
        type: 'BORROW_RETURN',
        title: '借用归还',
        detail: `${asset.borrowedBy || '借用方'} 已归还${payload.remark ? `；${payload.remark}` : ''}`
      })
      asset.borrowedBy = ''
      asset.borrowDate = ''
      asset.borrowDueDate = ''
    } else if (action === 'repair') {
      if (asset.status === 'REPAIRING') {
        throw fail(409, 'FL300409', '资产已在维修中')
      }
      const vendor = payload.vendor || payload.repairVendor
      const reason = payload.remark || payload.repairReason
      requireText(vendor, '请填写维修服务商')
      requireText(reason, '请填写维修原因')
      asset.previousStatus = asset.status
      asset.status = 'REPAIRING'
      asset.repairVendor = String(vendor).trim()
      asset.repairReason = String(reason).trim()
      appendTimeline(asset, {
        at: `${payload.date || todayText()}T11:00:00`,
        type: 'REPAIR_START',
        title: '送修登记',
        detail: `${asset.repairVendor}：${asset.repairReason}`
      })
    } else if (action === 'dispose') {
      const reason = payload.reason || payload.scrapReason
      requireText(reason, '请填写报废原因')
      asset.status = 'DISPOSED'
      asset.disposeType = payload.disposeType || 'SCRAP'
      asset.scrapReason = String(reason).trim()
      asset.scrapDate = payload.disposeDate || payload.scrapDate || ''
      appendTimeline(asset, {
        at: `${asset.scrapDate || todayText()}T16:00:00`,
        type: 'DISPOSE',
        title: '报废处置完成',
        detail: `${asset.scrapReason}，处置收入 ${payload.income || 0}`
      })
    }
    return clone(asset)
  }

  function depreciationPreview(period) {
    const target = period || state.currentPeriod || currentPeriod()
    const run = state.depreciationRuns.find(item => item.period === target)
    const items = []
    state.assets.forEach(asset => {
      if (asset.status === 'DISPOSED') {
        return
      }
      const remaining = round2(asset.originalValue - asset.accumulatedDepreciation - asset.residualValue)
      if (asset.method === 'NO_DEPRECIATION') {
        items.push({
          assetId: asset.id,
          assetNo: asset.assetNo,
          name: asset.name,
          categoryName: asset.categoryName,
          method: asset.method,
          amount: 0,
          accumulatedBefore: asset.accumulatedDepreciation,
          accumulatedAfter: asset.accumulatedDepreciation,
          netValueAfter: asset.netValue,
          status: 'SKIPPED',
          reason: '该分类不计提折旧'
        })
        return
      }
      if (remaining <= 0) {
        items.push({
          assetId: asset.id,
          assetNo: asset.assetNo,
          name: asset.name,
          categoryName: asset.categoryName,
          method: asset.method,
          amount: 0,
          accumulatedBefore: asset.accumulatedDepreciation,
          accumulatedAfter: asset.accumulatedDepreciation,
          netValueAfter: asset.netValue,
          status: 'SKIPPED',
          reason: '已达预计净残值'
        })
        return
      }
      const amount = Math.min(asset.monthlyDepreciation, remaining)
      items.push({
        assetId: asset.id,
        assetNo: asset.assetNo,
        name: asset.name,
        categoryName: asset.categoryName,
        method: asset.method,
        amount: round2(amount),
        accumulatedBefore: asset.accumulatedDepreciation,
        accumulatedAfter: round2(asset.accumulatedDepreciation + amount),
        netValueAfter: round2(asset.netValue - amount),
        status: 'NORMAL',
        reason: ''
      })
    })
    const normal = items.filter(item => item.status === 'NORMAL')
    return {
      period: target,
      alreadyRun: Boolean(run),
      assetCount: normal.length,
      skippedCount: items.length - normal.length,
      amount: sum(normal, item => item.amount),
      items,
      run: run ? clone(run) : null
    }
  }

  function runDepreciation(payload) {
    const period = payload.period || state.currentPeriod || currentPeriod()
    if (state.depreciationRuns.some(item => item.period === period)) {
      throw fail(409, 'FL300409', '本期已完成计提，请勿重复执行')
    }
    const preview = depreciationPreview(period)
    if (!preview.assetCount) {
      throw fail(409, 'FL300409', '本期没有需要计提折旧的资产')
    }
    preview.items.filter(item => item.status === 'FOUND').forEach(item => {
      const asset = requireAsset(item.assetId)
      asset.accumulatedDepreciation = item.accumulatedAfter
      asset.netValue = item.netValueAfter
      asset.usedMonths = (asset.usedMonths || 0) + 1
      asset.remainingMonths = Math.max(0, asset.usefulLifeMonths - asset.usedMonths)
      asset.depreciationSchedule = (asset.depreciationSchedule || []).map(row =>
        row.period === period ? { ...row, amount: item.amount, accumulated: item.accumulatedAfter, netValue: item.netValueAfter, status: 'POSTED' } : row
      )
      if (!asset.depreciationSchedule.some(row => row.period === period)) {
        asset.depreciationSchedule.push({
          period,
          amount: item.amount,
          accumulated: item.accumulatedAfter,
          netValue: item.netValueAfter,
          status: 'POSTED'
        })
      }
      appendTimeline(asset, {
        at: `${period}-28T20:30:00`,
        type: 'DEPRECIATION',
        title: `${period} 计提折旧`,
        operator: payload.operator || '财务共享中心',
        detail: `本月计提 ${item.amount} 元，累计折旧 ${item.accumulatedAfter} 元`
      })
    })
    const run = {
      id: nextId('dep_run'),
      period,
      runAt: nowText(),
      operator: payload.operator || '财务共享中心 · 王会计',
      assetCount: preview.assetCount,
      amount: preview.amount,
      status: 'POSTED',
      items: preview.items.filter(item => item.status === 'FOUND')
    }
    state.depreciationRuns.unshift(run)
    return clone(run)
  }

  function planSummary(plan) {
    const tasks = plan.tasks || []
    return {
      ...plan,
      taskCount: tasks.length,
      checkedCount: tasks.filter(item => item.result !== 'PENDING').length,
      surplusCount: tasks.filter(item => item.result === 'SURPLUS').length,
      deficitCount: tasks.filter(item => item.result === 'MISSING').length,
      pendingHandleCount: tasks.filter(item => item.result !== 'PENDING' && item.result !== 'FOUND' && !item.handled).length,
      tasks: undefined
    }
  }

  function requirePlan(id) {
    const plan = state.inventoryPlans.find(item => item.id === id)
    if (!plan) {
      throw fail(404, 'FL300404', '盘点计划不存在')
    }
    return plan
  }

  function refreshPlanStatus(plan) {
    const tasks = plan.tasks || []
    if (!tasks.length) {
      return
    }
    if (tasks.every(item => item.handled) && tasks.every(item => item.result !== 'PENDING')) {
      plan.status = 'COMPLETED'
    } else if (tasks.some(item => item.result !== 'PENDING')) {
      plan.status = 'IN_PROGRESS'
    }
  }

  function checkInventoryTask(planId, taskId, payload) {
    const plan = requirePlan(planId)
    const task = (plan.tasks || []).find(item => item.id === taskId)
    if (!task) {
      throw fail(404, 'FL300404', '盘点任务不存在')
    }
    if (plan.status === 'COMPLETED') {
      throw fail(409, 'FL300409', '盘点计划已完成，不可继续录入')
    }
    const result = payload.result || 'FOUND'
    if (!['PENDING', 'FOUND', 'SURPLUS', 'MISSING', 'FOUND'].includes(result)) {
      throw fail(400, 'FL300400', '盘点结果不合法')
    }
    const location = payload.actualLocationId ? requireLocation(payload.actualLocationId) : null
    task.result = result
    task.actualLocationId = location?.id || task.expectedLocationId
    task.actualLocationName = location?.name || task.expectedLocationName
    task.remark = payload.remark || task.remark || ''
    task.checkedBy = payload.checkedBy || '盘点小组'
    task.checkedAt = result === 'PENDING' ? '' : nowText()
    task.handled = result === 'FOUND'
    if (result === 'PENDING') {
      task.checkedBy = ''
      task.checkedAt = ''
    }
    if (plan.status === 'DRAFT') {
      plan.status = 'IN_PROGRESS'
    }
    refreshPlanStatus(plan)
    return clone(task)
  }

  function handleInventoryDifference(planId, taskId, payload) {
    const plan = requirePlan(planId)
    const task = (plan.tasks || []).find(item => item.id === taskId)
    if (!task) {
      throw fail(404, 'FL300404', '盘点任务不存在')
    }
    if (task.result === 'FOUND' || task.result === 'PENDING') {
      throw fail(409, 'FL300409', '该盘点任务无差异需要处理')
    }
    if (task.handled) {
      throw fail(409, 'FL300409', '差异已处理，请勿重复提交')
    }
    if (task.result === 'MISSING') {
      const asset = requireAsset(task.assetId)
      asset.status = 'LOST'
      asset.scrapReason = payload.remark || '盘点盘亏，待核实处置'
      appendTimeline(asset, {
        type: 'INVENTORY',
        title: '盘点盘亏登记',
        detail: asset.scrapReason
      })
    } else if (task.result === 'SURPLUS') {
      const category = requireCategory(
        payload.surplusCategoryId || payload.categoryId || task.surplusCategoryId || state.categories[0]?.id
      )
      const locationId = payload.actualLocationId || payload.locationId
        || task.actualLocationId || task.expectedLocationId
      const location = requireLocation(locationId)
      const department = state.departments.find(item => item.id === payload.departmentId) || state.departments[0]
      const year = todayText().slice(0, 4)
      const seq = String(state.assets.length + 1).padStart(4, '0')
      const raw = {
        id: nextId('ast'),
        assetNo: `FA-${year}-${seq}`,
        name: payload.surplusName || payload.name || task.surplusName || `${task.name}（盘盈补录）`,
        categoryId: category.id,
        departmentId: department?.id || '',
        locationId: location.id,
        status: 'IDLE',
        spec: payload.surplusSpec || payload.spec || '盘点盘盈补录',
        brand: '',
        unit: '台',
        quantity: 1,
        originalValue: Number(payload.surplusOriginalCost ?? payload.originalValue) || 5000,
        purchaseDate: todayText(),
        startDate: todayText(),
        supplier: '',
        keeperName: payload.operator || '盘点小组',
        userName: '',
        userEmployeeNo: '',
        warrantyEnd: '',
        remark: payload.remark || '盘盈补录'
      }
      const asset = buildAssetRecord(raw, {
        categories: state.categories,
        locations: state.locations,
        departments: state.departments,
        currentPeriod: state.currentPeriod || currentPeriod()
      })
      asset.timeline = [
        {
          id: nextId('tl'),
          at: nowText(),
          type: 'INVENTORY',
          title: '盘盈资产补录',
          operator: payload.operator || '盘点小组',
          detail: payload.remark || `盘点计划 ${plan.code} 发现账外资产`
        },
        ...asset.timeline
      ]
      state.assets.unshift(asset)
      task.assetId = asset.id
      task.assetNo = asset.assetNo
      task.name = asset.name
    }
    task.handled = true
    task.handleRemark = payload.remark || '按盘点差异调整'
    task.handledAt = nowText()
    refreshPlanStatus(plan)
    return clone(task)
  }

  function registerSurplusTask(planId, payload) {
    const plan = requirePlan(planId)
    if (plan.status !== 'IN_PROGRESS') {
      throw fail(409, 'FL300409', '盘点计划未开始或已结束，不能登记盘盈')
    }
    const name = requireText(payload.surplusName || payload.name, '请填写盘盈资产名称')
    const cost = Number(payload.surplusOriginalCost ?? payload.originalValue)
    if (!(cost > 0)) {
      throw fail(400, 'FL300400', '盘盈资产原值必须大于 0')
    }
    const location = payload.actualLocationId ? requireLocation(payload.actualLocationId) : null
    const category = payload.surplusCategoryId ? requireCategory(payload.surplusCategoryId) : null
    const task = {
      id: nextId('inv_t'),
      assetId: '',
      assetNo: '',
      name,
      categoryId: category?.id || '',
      categoryName: category?.name || '',
      departmentName: '',
      expectedLocationId: '',
      expectedLocationName: '',
      actualLocationId: location?.id || '',
      actualLocationName: location?.name || '',
      result: 'SURPLUS',
      handled: false,
      remark: payload.remark || '',
      surplusName: name,
      surplusSpec: payload.surplusSpec || '',
      surplusCategoryId: category?.id || '',
      surplusOriginalCost: cost,
      checkedBy: '盘点小组',
      checkedAt: nowText()
    }
    plan.tasks = [...(plan.tasks || []), task]
    refreshPlanStatus(plan)
    return clone(task)
  }

  function createInventoryPlan(payload) {
    const name = requireText(payload.name, '请填写盘点计划名称')
    const scope = payload.scope || '全公司'
    let candidates = state.assets.filter(item => item.status !== 'DISPOSED')
    if (payload.categoryId) {
      candidates = candidates.filter(item => item.categoryId === payload.categoryId)
    }
    if (payload.locationId) {
      candidates = candidates.filter(item => item.locationId === payload.locationId)
    }
    if (payload.departmentId) {
      candidates = candidates.filter(item => item.departmentId === payload.departmentId)
    }
    if (!candidates.length) {
      throw fail(409, 'FL300409', '所选范围内没有可盘点的资产')
    }
    const year = (payload.plannedDate || todayText()).slice(0, 4)
    const month = (payload.plannedDate || todayText()).slice(5, 7)
    const plan = {
      id: nextId('inv'),
      code: `INV-${year}-${month}${String(state.inventoryPlans.length + 1).padStart(2, '0')}`,
      name,
      scope,
      categoryId: payload.categoryId || '',
      locationId: payload.locationId || '',
      departmentId: payload.departmentId || '',
      owner: payload.owner || '资产管理员',
      plannedDate: payload.plannedDate || todayText(),
      status: 'DRAFT',
      remark: payload.remark || '',
      tasks: candidates.map(asset => ({
        id: nextId('inv_t'),
        assetId: asset.id,
        assetNo: asset.assetNo,
        name: asset.name,
        categoryId: asset.categoryId,
        categoryName: asset.categoryName,
        departmentName: asset.departmentName,
        expectedLocationId: asset.locationId,
        expectedLocationName: asset.locationName,
        actualLocationId: '',
        actualLocationName: '',
        result: 'PENDING',
        handled: false,
        remark: '',
        checkedBy: '',
        checkedAt: ''
      }))
    }
    state.inventoryPlans.unshift(plan)
    return clone(planSummary(plan))
  }

  function facilityState() {
    if (!state.facility) {
      state.facility = createFacilitySeed()
    }
    return state.facility
  }

  function recountRooms() {
    const facility = facilityState()
    facility.buildings.forEach(building => {
      building.floors.forEach(floor => {
        floor.rooms.forEach(room => {
          const seats = facility.seats.filter(seat => seat.roomId === room.id)
          room.seatTotal = seats.length
          room.seatOccupied = seats.filter(seat => seat.status === 'OCCUPIED').length
          room.seatVacant = seats.filter(seat => seat.status === 'VACANT').length
          room.seatReserved = seats.filter(seat => seat.status === 'RESERVED').length
          room.seatMaintenance = seats.filter(seat => seat.status === 'MAINTENANCE').length
        })
      })
    })
  }

  function requireSeat(id) {
    const seat = facilityState().seats.find(item => item.id === id)
    if (!seat) {
      throw fail(404, 'FL300404', '工位不存在或已删除')
    }
    return seat
  }

  function requireBooking(id) {
    const booking = facilityState().bookings.find(item => item.id === id)
    if (!booking) {
      throw fail(404, 'FL300404', '会议室预约不存在')
    }
    return booking
  }

  function requireVisitor(id) {
    const visitor = facilityState().visitors.find(item => item.id === id)
    if (!visitor) {
      throw fail(404, 'FL300404', '访客预约不存在')
    }
    return visitor
  }

  function requireMeter(id) {
    const meter = facilityState().meters.find(item => item.id === id)
    if (!meter) {
      throw fail(404, 'FL300404', '能耗表计不存在')
    }
    return meter
  }

  function requireWorkOrder(id) {
    const order = facilityState().workOrders.find(item => item.id === id)
    if (!order) {
      throw fail(404, 'FL300404', '物业工单不存在')
    }
    return order
  }

  function facilityOverview() {
    const facility = facilityState()
    const seats = facility.seats
    const today = todayText()
    const seatCount = status => seats.filter(seat => seat.status === status).length
    const todayBookings = facility.bookings.filter(
      item => item.date === today && item.status !== 'CANCELLED'
    )
    const conflicts = findBookingConflicts(todayBookings)
    const visitors = facility.visitors
    const openOrders = facility.workOrders.filter(item => item.status !== 'COMPLETED')
    const period = facility.energyPeriod || currentPeriod()
    const allocations = facility.allocations.filter(item => item.period === period)
    return {
      updatedAt: nowLocalText(),
      buildings: facility.buildings.length,
      floors: facility.buildings.reduce((sum, item) => sum + item.floors.length, 0),
      rooms: facility.buildings.reduce(
        (sum, item) => sum + item.floors.reduce((floorSum, floor) => floorSum + floor.rooms.length, 0),
        0
      ),
      seats: {
        total: seats.length,
        occupied: seatCount('OCCUPIED'),
        vacant: seatCount('VACANT'),
        reserved: seatCount('RESERVED'),
        maintenance: seatCount('MAINTENANCE'),
        occupancyRate: seats.length ? seatCount('OCCUPIED') / seats.length : 0
      },
      meeting: {
        roomCount: facility.rooms.length,
        todayBookingCount: todayBookings.length,
        conflictCount: conflicts.length
      },
      access: {
        permissionCount: facility.accessPermissions.filter(item => item.status === 'ACTIVE').length,
        todayRecordCount: facility.accessRecords.length,
        deniedCount: facility.accessRecords.filter(item => item.result === 'DENIED').length
      },
      visitors: {
        total: visitors.length,
        pending: visitors.filter(item => item.status === 'PENDING').length,
        approved: visitors.filter(item => item.status === 'APPROVED').length,
        onSite: visitors.filter(item => item.status === 'CHECKED_IN').length,
        finished: visitors.filter(item => item.status === 'CHECKED_OUT').length
      },
      energy: {
        period,
        meterCount: facility.meters.length,
        pendingMeterCount: facility.meters.filter(item => item.status === 'PENDING').length,
        usage: sum(facility.meters, item => item.periodUsage),
        amount: sum(allocations, item => item.amount)
      },
      workOrders: {
        total: facility.workOrders.length,
        pending: facility.workOrders.filter(item => item.status === 'PENDING').length,
        active: openOrders.length,
        completed: facility.workOrders.filter(item => item.status === 'COMPLETED').length,
        overdue: openOrders.filter(item => workOrderOverdue(item)).length
      }
    }
  }

  function listSeats(query) {
    const facility = facilityState()
    const keyword = (query.keyword || '').trim().toLowerCase()
    let items = facility.seats.slice()
    if (query.buildingId) {
      items = items.filter(item => item.buildingId === query.buildingId)
    }
    if (query.floorId) {
      items = items.filter(item => item.floorId === query.floorId)
    }
    if (query.roomId) {
      items = items.filter(item => item.roomId === query.roomId)
    }
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    if (keyword) {
      items = items.filter(item =>
        [item.code, item.roomName, item.assignee, item.employeeNo, item.department]
          .join(' ')
          .toLowerCase()
          .includes(keyword)
      )
    }
    return {
      items: clone(items),
      total: items.length,
      summary: {
        total: items.length,
        occupied: items.filter(item => item.status === 'OCCUPIED').length,
        vacant: items.filter(item => item.status === 'VACANT').length
      }
    }
  }

  function assignSeat(id, payload) {
    const seat = requireSeat(id)
    if (seat.status === 'MAINTENANCE') {
      throw fail(409, 'FL300409', '工位维修停用中，暂不可分配')
    }
    if (seat.status === 'OCCUPIED') {
      throw fail(409, 'FL300409', '工位已分配，请先释放后再分配')
    }
    const assignee = requireText(payload.assignee, '请填写使用人')
    seat.status = 'OCCUPIED'
    seat.assignee = assignee
    seat.employeeNo = payload.employeeNo || ''
    seat.department = payload.department || ''
    seat.assignedAt = payload.assignedAt || todayText()
    seat.remark = payload.remark || ''
    recountRooms()
    return clone(seat)
  }

  function releaseSeat(id, payload) {
    const seat = requireSeat(id)
    if (seat.status !== 'OCCUPIED') {
      throw fail(409, 'FL300409', '仅已分配工位可释放')
    }
    seat.status = 'VACANT'
    seat.assignee = ''
    seat.employeeNo = ''
    seat.department = ''
    seat.assignedAt = ''
    seat.remark = payload.remark || '工位释放，转为空闲'
    recountRooms()
    return clone(seat)
  }

  function listBookings(query) {
    const facility = facilityState()
    const date = query.date || todayText()
    let items = facility.bookings.filter(item => item.date === date)
    if (query.roomId) {
      items = items.filter(item => item.roomId === query.roomId)
    }
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    items.sort((a, b) => String(a.startTime).localeCompare(String(b.startTime)))
    return { items: clone(items), total: items.length, date }
  }

  function createBooking(payload) {
    const facility = facilityState()
    const room = facility.rooms.find(item => item.id === payload.roomId)
    if (!room) {
      throw fail(400, 'FL300400', '请选择会议室')
    }
    const title = requireText(payload.title, '请填写会议主题')
    const date = requireText(payload.date, '请选择预约日期')
    const startTime = requireText(payload.startTime, '请选择开始时间')
    const endTime = requireText(payload.endTime, '请选择结束时间')
    if (endTime <= startTime) {
      throw fail(400, 'FL300400', '结束时间需晚于开始时间')
    }
    if (startTime < '08:00' || endTime > '20:00') {
      throw fail(400, 'FL300400', '会议室开放时间为 08:00–20:00')
    }
    const conflict = facility.bookings.find(
      item =>
        item.roomId === room.id &&
        item.date === date &&
        ['CONFIRMED', 'PENDING'].includes(item.status) &&
        startTime < item.endTime &&
        item.startTime < endTime
    )
    if (conflict) {
      throw fail(
        409,
        'FL300409',
        `该时段与「${conflict.title}」（${conflict.startTime}-${conflict.endTime}）冲突`
      )
    }
    const booking = {
      id: nextId('booking'),
      roomId: room.id,
      roomName: room.name,
      buildingId: room.buildingId,
      buildingName: room.buildingName,
      floorName: room.floorName,
      date,
      startTime,
      endTime,
      title,
      organizer: payload.organizer || '当前用户',
      department: payload.department || '',
      attendees: Number(payload.attendees) || 1,
      status: 'CONFIRMED',
      remark: payload.remark || '',
      createdAt: nowLocalText()
    }
    facility.bookings.push(booking)
    return clone(booking)
  }

  function cancelBooking(id, payload) {
    const booking = requireBooking(id)
    if (booking.status === 'CANCELLED') {
      throw fail(409, 'FL300409', '预约已取消')
    }
    booking.status = 'CANCELLED'
    booking.remark = payload.remark || booking.remark || '已取消预约'
    return clone(booking)
  }

  function listVisitors(query) {
    const facility = facilityState()
    const keyword = (query.keyword || '').trim().toLowerCase()
    let items = facility.visitors.slice()
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    if (query.date) {
      items = items.filter(item => item.visitDate === query.date)
    }
    if (keyword) {
      items = items.filter(item =>
        [item.name, item.company, item.host, item.phone, item.badgeNo]
          .join(' ')
          .toLowerCase()
          .includes(keyword)
      )
    }
    items.sort((a, b) => String(a.visitTime).localeCompare(String(b.visitTime)))
    return { items: clone(items), total: items.length }
  }

  function createVisitor(payload) {
    const facility = facilityState()
    const name = requireText(payload.name, '请填写访客姓名')
    const company = requireText(payload.company, '请填写访客单位')
    const host = requireText(payload.host, '请填写接待人')
    const visitDate = requireText(payload.visitDate, '请选择来访日期')
    const visitTime = requireText(payload.visitTime, '请选择来访时间')
    const visitor = {
      id: nextId('visitor'),
      name,
      company,
      phone: payload.phone || '',
      host,
      hostDept: payload.hostDept || '',
      purpose: payload.purpose || '业务来访',
      visitDate,
      visitTime,
      gate: payload.gate || '1F 访客通道',
      badgeNo: '',
      companions: Number(payload.companions) || 0,
      status: 'PENDING',
      registeredBy: payload.operator || '前台',
      registeredAt: nowLocalText(),
      approvedBy: '',
      approvedAt: '',
      checkInAt: '',
      checkOutAt: '',
      remark: payload.remark || ''
    }
    facility.visitors.unshift(visitor)
    return clone(visitor)
  }

  function visitorAction(id, action, payload) {
    const facility = facilityState()
    const visitor = requireVisitor(id)
    const today = todayText()
    if (action === 'approve') {
      if (visitor.status !== 'PENDING') {
        throw fail(409, 'FL300409', '仅待审批访客可通过')
      }
      const seq = facility.visitors.filter(item => item.visitDate === today).length
      visitor.status = 'APPROVED'
      visitor.badgeNo =
        visitor.badgeNo || `V-${today.replace(/-/g, '')}-${String(seq).padStart(2, '0')}`
      visitor.approvedBy = payload.approvedBy || '访客审批人'
      visitor.approvedAt = nowLocalText()
    } else if (action === 'reject') {
      if (visitor.status !== 'PENDING') {
        throw fail(409, 'FL300409', '仅待审批访客可驳回')
      }
      visitor.status = 'REJECTED'
      visitor.remark = payload.remark || '审批未通过'
      visitor.approvedBy = payload.approvedBy || '访客审批人'
      visitor.approvedAt = nowLocalText()
    } else if (action === 'check-in') {
      if (visitor.status !== 'APPROVED') {
        throw fail(409, 'FL300409', '仅已通过访客可放行入场')
      }
      visitor.status = 'CHECKED_IN'
      visitor.checkInAt = nowLocalText()
    } else if (action === 'check-out') {
      if (visitor.status !== 'CHECKED_IN') {
        throw fail(409, 'FL300409', '仅在场访客可登记离场')
      }
      visitor.status = 'CHECKED_OUT'
      visitor.checkOutAt = nowLocalText()
    } else if (action === 'cancel') {
      if (!['PENDING', 'APPROVED'].includes(visitor.status)) {
        throw fail(409, 'FL300409', '当前状态不可取消')
      }
      visitor.status = 'CANCELLED'
      visitor.remark = payload.remark || '预约已取消'
    } else {
      throw fail(404, 'FL300404', `未实现的访客动作：${action}`)
    }
    return clone(visitor)
  }

  function listAllocations(period) {
    const facility = facilityState()
    const target = period || facility.energyPeriod || currentPeriod()
    const items = facility.allocations.filter(item => item.period === target)
    return {
      period: target,
      items: clone(items),
      totalAmount: sum(items, item => item.amount),
      totalUsage: sum(items, item => item.usage)
    }
  }

  function runAllocation(payload) {
    const facility = facilityState()
    const period = payload.period || facility.energyPeriod || currentPeriod()
    let items = facility.allocations.filter(item => item.period === period)
    if (!items.length) {
      const template = facility.allocations.filter(
        item => item.period === (facility.energyPeriod || currentPeriod())
      )
      items = template.map((item, index) => ({
        ...item,
        id: `alloc_${period.replace('-', '')}_${index + 1}`,
        period
      }))
      facility.allocations.push(...items)
    }
    const total = payload.totalAmount !== undefined ? Number(payload.totalAmount) : sum(items, item => item.amount)
    items.forEach(item => {
      item.amount = round2(total * (Number(item.ratio) || 0))
      item.method = payload.method || item.method || '按面积 + 人数'
      item.status = 'POSTED'
    })
    return {
      period,
      items: clone(items),
      totalAmount: sum(items, item => item.amount),
      totalUsage: sum(items, item => item.usage),
      allocatedAt: nowLocalText()
    }
  }

  function recordMeterReading(payload) {
    const meter = requireMeter(payload.meterId)
    const reading = Number(payload.reading)
    if (!Number.isFinite(reading) || reading < meter.lastReading) {
      throw fail(400, 'FL300400', '本次抄表读数需大于等于上次读数')
    }
    meter.previousReading = meter.lastReading
    meter.lastReading = reading
    meter.lastReadAt = payload.readAt || nowLocalText()
    meter.periodUsage = round2((reading - meter.previousReading) * (Number(meter.multiplier) || 1))
    meter.status = 'NORMAL'
    return clone(meter)
  }

  function listWorkOrders(query) {
    const facility = facilityState()
    const keyword = (query.keyword || '').trim().toLowerCase()
    let items = facility.workOrders.slice()
    if (query.type && query.type !== 'ALL') {
      items = items.filter(item => item.type === query.type)
    }
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    if (query.buildingId) {
      items = items.filter(item => item.buildingId === query.buildingId)
    }
    if (keyword) {
      items = items.filter(item =>
        [item.no, item.title, item.location, item.reporter, item.assignee]
          .join(' ')
          .toLowerCase()
          .includes(keyword)
      )
    }
    return {
      items: clone(items.map(item => ({ ...item, overdue: workOrderOverdue(item) }))),
      total: items.length
    }
  }

  function createWorkOrder(payload) {
    const facility = facilityState()
    const type = ['REPAIR', 'CLEANING', 'SECURITY'].includes(payload.type) ? payload.type : 'REPAIR'
    const title = requireText(payload.title, '请填写工单标题')
    const location = requireText(payload.location, '请填写位置')
    const building = facility.buildings.find(item => item.id === payload.buildingId)
    const priority = ['HIGH', 'MEDIUM', 'LOW'].includes(payload.priority) ? payload.priority : 'MEDIUM'
    const order = {
      id: nextId('wo'),
      no: `WO-${todayText().slice(0, 4)}-${String(facility.workOrders.length + 1).padStart(4, '0')}`,
      type,
      title,
      buildingId: building?.id || payload.buildingId || '',
      buildingName: building?.name || payload.buildingName || '',
      location,
      priority,
      status: 'PENDING',
      reporter: payload.reporter || '当前用户',
      reporterDept: payload.reporterDept || '',
      assignee: '',
      createdAt: nowLocalText(),
      slaHours: WORK_ORDER_SLA_HOURS[priority] || 24,
      description: payload.description || ''
    }
    facility.workOrders.unshift(order)
    return clone({ ...order, overdue: workOrderOverdue(order) })
  }

  function workOrderAction(id, action, payload) {
    const order = requireWorkOrder(id)
    if (action === 'accept') {
      if (order.status !== 'PENDING') {
        throw fail(409, 'FL300409', '仅待接单工单可接单')
      }
      order.status = 'ACCEPTED'
      order.assignee = payload.assignee || '物业班组'
      order.acceptedAt = nowLocalText()
    } else if (action === 'complete') {
      if (!['ACCEPTED', 'PROCESSING'].includes(order.status)) {
        throw fail(409, 'FL300409', '仅已接单或处理中的工单可完成')
      }
      order.status = 'COMPLETED'
      order.completedAt = nowLocalText()
      order.result = payload.remark || '处理完成'
    } else {
      throw fail(404, 'FL300404', `未实现的工单动作：${action}`)
    }
    return clone({ ...order, overdue: workOrderOverdue(order) })
  }

  function saveCategory(payload, id) {
    const name = requireText(payload.name, '请填写分类名称')
    const code = requireText(payload.code, '请填写分类编码')
    if (state.categories.some(item => item.code === code && item.id !== id)) {
      throw fail(409, 'FL300409', '分类编码已存在')
    }
    const life = Number(payload.usefulLifeMonths)
    if (!Number.isFinite(life) || life <= 0) {
      throw fail(400, 'FL300400', '折旧年限需为正整数')
    }
    if (id) {
      const category = requireCategory(id)
      Object.assign(category, {
        name,
        code,
        method: payload.method || category.method,
        usefulLifeMonths: life,
        residualRate: Number(payload.residualRate) || 0,
        description: payload.description || ''
      })
      state.assets.forEach(asset => {
        if (asset.categoryId === id) {
          asset.categoryName = name
        }
      })
      return clone(category)
    }
    const category = {
      id: nextId('cat'),
      code,
      name,
      method: payload.method || 'STRAIGHT_LINE',
      usefulLifeMonths: life,
      residualRate: Number(payload.residualRate) || 0,
      description: payload.description || ''
    }
    state.categories.push(category)
    return clone(category)
  }

  function saveLocation(payload, id) {
    const name = requireText(payload.name, '请填写地点名称')
    const code = requireText(payload.code, '请填写地点编码')
    if (state.locations.some(item => item.code === code && item.id !== id)) {
      throw fail(409, 'FL300409', '地点编码已存在')
    }
    if (id) {
      const location = requireLocation(id)
      Object.assign(location, {
        name,
        code,
        company: payload.company || location.company,
        address: payload.address || ''
      })
      state.assets.forEach(asset => {
        if (asset.locationId === id) {
          asset.locationName = name
          asset.company = location.company
        }
      })
      return clone(location)
    }
    const location = {
      id: nextId('loc'),
      code,
      name,
      company: payload.company || '',
      address: payload.address || ''
    }
    state.locations.push(location)
    return clone(location)
  }

  async function handle(path, { method = 'GET', body } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}

    if (latency) {
      await delay(latency)
    }

    if (pathname === '/api/eam/meta/options' && verb === 'GET') {
      return {
        currentPeriod: state.currentPeriod || currentPeriod(),
        statuses: state.meta.statuses,
        methods: state.meta.methods,
        categories: clone(state.categories),
        locations: clone(state.locations),
        departments: clone(state.departments),
        counts: {
          categories: state.categories.length,
          locations: state.locations.length,
          assets: state.assets.length
        }
      }
    }

    if (pathname === '/api/eam/overview' && verb === 'GET') {
      return overview(query.period)
    }

    if (pathname === '/api/eam/assets' && verb === 'GET') {
      return listAssets(query)
    }

    if (pathname === '/api/eam/assets' && verb === 'POST') {
      return createAsset(payload)
    }

    const assetMatch = pathname.match(/^\/api\/eam\/assets\/([^/]+)$/)
    if (assetMatch && verb === 'GET') {
      const asset = clone(requireAsset(assetMatch[1]))
      return { asset, timeline: asset.timeline || [] }
    }

    const actionMatch = pathname.match(/^\/api\/eam\/assets\/([^/]+)\/([a-z-]+)$/)
    if (actionMatch && verb === 'POST') {
      return runAssetAction(actionMatch[1], actionMatch[2], payload)
    }

    if (pathname === '/api/eam/depreciation/preview' && verb === 'GET') {
      return depreciationPreview(query.period)
    }

    if (pathname === '/api/eam/depreciation/runs' && verb === 'GET') {
      const period = query.period
      const items = state.depreciationRuns
        .filter(run => !period || run.period === period)
        .map(run => ({
          id: run.id,
          period: run.period,
          runAt: run.runAt,
          operator: run.operator,
          assetCount: run.assetCount,
          totalAmount: run.amount,
          status: run.status
        }))
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/eam/depreciation/runs' && verb === 'POST') {
      return runDepreciation(payload)
    }

    if (pathname === '/api/eam/depreciation/details' && verb === 'GET') {
      const items = state.depreciationRuns
        .filter(run => !query.period || run.period === query.period)
        .flatMap(run => (run.items || []).map(item => ({
          assetId: item.assetId,
          assetNo: item.assetNo,
          assetName: item.name,
          period: run.period,
          amount: item.amount,
          accumulatedAfter: item.accumulatedAfter,
          netAfter: item.netValueAfter
        })))
        .filter(item => !query.assetId || item.assetId === query.assetId)
      return { items: clone(items), total: items.length }
    }

    const runMatch = pathname.match(/^\/api\/eam\/depreciation\/runs\/([^/]+)$/)
    if (runMatch && verb === 'GET') {
      const run = state.depreciationRuns.find(item => item.id === runMatch[1] || item.period === runMatch[1])
      if (!run) {
        throw fail(404, 'FL300404', '折旧计提记录不存在')
      }
      return { ...clone(run), totalAmount: run.amount }
    }

    if (pathname === '/api/eam/inventory/plans' && verb === 'GET') {
      const items = state.inventoryPlans.map(planSummary)
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/eam/inventory/plans' && verb === 'POST') {
      const plan = createInventoryPlan(payload)
      return { plan, tasks: clone(requirePlan(plan.id).tasks || []) }
    }

    const planMatch = pathname.match(/^\/api\/eam\/inventory\/plans\/([^/]+)$/)
    if (planMatch && verb === 'GET') {
      const plan = requirePlan(planMatch[1])
      return { plan: planSummary(plan), tasks: clone(plan.tasks || []) }
    }

    const startMatch = pathname.match(/^\/api\/eam\/inventory\/plans\/([^/]+)\/start$/)
    if (startMatch && verb === 'POST') {
      const plan = requirePlan(startMatch[1])
      if (plan.status !== 'DRAFT') {
        throw fail(409, 'FL300409', '只有草稿状态的盘点计划可以开始')
      }
      plan.status = 'IN_PROGRESS'
      return { plan: planSummary(plan), tasks: clone(plan.tasks || []) }
    }

    const closeMatch = pathname.match(/^\/api\/eam\/inventory\/plans\/([^/]+)\/close$/)
    if (closeMatch && verb === 'POST') {
      const plan = requirePlan(closeMatch[1])
      if (plan.status !== 'IN_PROGRESS') {
        throw fail(409, 'FL300409', '只有盘点中的计划可以结束')
      }
      const pending = (plan.tasks || []).filter(item => item.result === 'PENDING')
      if (pending.length) {
        throw fail(422, 'FL300422', `还有 ${pending.length} 项资产未录入盘点结果`)
      }
      const unhandled = (plan.tasks || []).filter(item => !item.handled)
      if (unhandled.length) {
        throw fail(422, 'FL300422', `还有 ${unhandled.length} 项盘点差异未处理`)
      }
      plan.status = 'COMPLETED'
      plan.closedAt = nowText()
      return { plan: planSummary(plan), tasks: clone(plan.tasks || []) }
    }

    const checkMatch = pathname.match(/^\/api\/eam\/inventory\/tasks\/([^/]+)\/check$/)
    if (checkMatch && verb === 'POST') {
      const owner = state.inventoryPlans.find(plan =>
        (plan.tasks || []).some(item => item.id === checkMatch[1])
      )
      if (!owner) {
        throw fail(404, 'FL300404', '盘点任务不存在')
      }
      return checkInventoryTask(owner.id, checkMatch[1], payload)
    }

    const surplusMatch = pathname.match(/^\/api\/eam\/inventory\/plans\/([^/]+)\/surplus$/)
    if (surplusMatch && verb === 'POST') {
      return registerSurplusTask(surplusMatch[1], payload)
    }

    const differencesMatch = pathname.match(/^\/api\/eam\/inventory\/plans\/([^/]+)\/differences$/)
    if (differencesMatch && verb === 'POST') {
      const items = payload.items || []
      if (!items.length) {
        throw fail(400, 'FL300400', '差异处理明细不能为空')
      }
      let handledCount = 0
      let gainCount = 0
      let lossCount = 0
      const assetIds = []
      items.forEach(item => {
        const task = (requirePlan(differencesMatch[1]).tasks || []).find(row => row.id === item.taskId)
        if (!task) {
          throw fail(404, 'FL300404', '盘点任务不存在')
        }
        const expected = task.result === 'MISSING' ? 'CONFIRM_LOSS' : 'CONFIRM_GAIN'
        if (item.action !== expected) {
          throw fail(422, 'FL300422', '盘点差异处理动作与盘点结果不匹配')
        }
        const updated = handleInventoryDifference(differencesMatch[1], item.taskId, item)
        assetIds.push(updated.assetId)
        handledCount += 1
        if (task.result === 'MISSING') {
          lossCount += 1
        } else {
          gainCount += 1
        }
      })
      return { planId: differencesMatch[1], handledCount, gainCount, lossCount, assetIds }
    }

    if (pathname === '/api/eam/categories' && verb === 'GET') {
      const items = state.categories.map(category => ({
        ...category,
        assetCount: state.assets.filter(asset => asset.categoryId === category.id && asset.status !== 'DISPOSED').length
      }))
      return clone(items)
    }

    if (pathname === '/api/eam/categories' && verb === 'POST') {
      return saveCategory(payload)
    }

    const categoryMatch = pathname.match(/^\/api\/eam\/categories\/([^/]+)$/)
    if (categoryMatch && verb === 'PUT') {
      return saveCategory(payload, categoryMatch[1])
    }

    if (pathname === '/api/eam/locations' && verb === 'GET') {
      const items = state.locations.map(location => ({
        ...location,
        assetCount: state.assets.filter(asset => asset.locationId === location.id && asset.status !== 'DISPOSED').length
      }))
      return clone(items)
    }

    if (pathname === '/api/eam/locations' && verb === 'POST') {
      return saveLocation(payload)
    }

    const locationMatch = pathname.match(/^\/api\/eam\/locations\/([^/]+)$/)
    if (locationMatch && verb === 'PUT') {
      return saveLocation(payload, locationMatch[1])
    }

    /* ---------- 设施与空间 ---------- */

    if (pathname === '/api/eam/facility/overview' && verb === 'GET') {
      return facilityOverview()
    }

    if (pathname === '/api/eam/facility/buildings' && verb === 'GET') {
      const items = facilityState().buildings
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/eam/facility/seats' && verb === 'GET') {
      return listSeats(query)
    }

    const seatActionMatch = pathname.match(/^\/api\/eam\/facility\/seats\/([^/]+)\/(assign|release)$/)
    if (seatActionMatch && verb === 'POST') {
      return seatActionMatch[2] === 'assign'
        ? assignSeat(seatActionMatch[1], payload)
        : releaseSeat(seatActionMatch[1], payload)
    }

    if (pathname === '/api/eam/facility/meeting-rooms' && verb === 'GET') {
      const items = facilityState().rooms
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/eam/facility/meeting-bookings' && verb === 'GET') {
      return listBookings(query)
    }

    if (pathname === '/api/eam/facility/meeting-bookings' && verb === 'POST') {
      return createBooking(payload)
    }

    const cancelBookingMatch = pathname.match(/^\/api\/eam\/facility\/meeting-bookings\/([^/]+)\/cancel$/)
    if (cancelBookingMatch && verb === 'POST') {
      return cancelBooking(cancelBookingMatch[1], payload)
    }

    if (pathname === '/api/eam/facility/access/permissions' && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = facilityState().accessPermissions.slice()
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.buildingId) {
        items = items.filter(item => item.buildingId === query.buildingId)
      }
      if (keyword) {
        items = items.filter(item =>
          [item.subject, item.department, item.scope, item.doorGroups]
            .join(' ')
            .toLowerCase()
            .includes(keyword)
        )
      }
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/eam/facility/access/records' && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = facilityState().accessRecords.slice()
      if (query.result && query.result !== 'ALL') {
        items = items.filter(item => item.result === query.result)
      }
      if (keyword) {
        items = items.filter(item =>
          [item.person, item.door, item.buildingName, item.credential]
            .join(' ')
            .toLowerCase()
            .includes(keyword)
        )
      }
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/eam/visitor/appointments' && verb === 'GET') {
      return listVisitors(query)
    }

    if (pathname === '/api/eam/visitor/appointments' && verb === 'POST') {
      return createVisitor(payload)
    }

    const visitorActionMatch = pathname.match(
      /^\/api\/eam\/visitor\/appointments\/([^/]+)\/(approve|reject|check-in|check-out|cancel)$/
    )
    if (visitorActionMatch && verb === 'POST') {
      return visitorAction(visitorActionMatch[1], visitorActionMatch[2], payload)
    }

    if (pathname === '/api/eam/facility/energy/meters' && verb === 'GET') {
      let items = facilityState().meters.slice()
      if (query.buildingId) {
        items = items.filter(item => item.buildingId === query.buildingId)
      }
      if (query.type && query.type !== 'ALL') {
        items = items.filter(item => item.type === query.type)
      }
      return { items: clone(items), total: items.length }
    }

    if (pathname === '/api/eam/facility/energy/allocations' && verb === 'GET') {
      return listAllocations(query.period)
    }

    if (pathname === '/api/eam/facility/energy/allocations' && verb === 'POST') {
      return runAllocation(payload)
    }

    if (pathname === '/api/eam/facility/energy/readings' && verb === 'POST') {
      return recordMeterReading(payload)
    }

    if (pathname === '/api/eam/facility/work-orders' && verb === 'GET') {
      return listWorkOrders(query)
    }

    if (pathname === '/api/eam/facility/work-orders' && verb === 'POST') {
      return createWorkOrder(payload)
    }

    const workOrderActionMatch = pathname.match(/^\/api\/eam\/facility\/work-orders\/([^/]+)\/(accept|complete)$/)
    if (workOrderActionMatch && verb === 'POST') {
      return workOrderAction(workOrderActionMatch[1], workOrderActionMatch[2], payload)
    }

    throw fail(404, 'FL300404', `mock 未实现该接口：${verb} ${pathname}`)
  }

  return { handle, state }
}

export const mockTransport = createMockTransport()
