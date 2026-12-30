import { createSeed } from './billing-fixtures'

const MOCK_KEY = 'fl.admin.mock'

function isMockEnabled() {
  if (import.meta.env.VITE_USE_MOCK === '1') {
    return true
  }
  if (typeof window === 'undefined') {
    return false
  }
  try {
    const flag = new URLSearchParams(window.location.search).get('mock')
    if (flag === '1' || flag === 'true') {
      window.localStorage.setItem(MOCK_KEY, '1')
      return true
    }
    return window.localStorage.getItem(MOCK_KEY) === '1'
  } catch {
    return false
  }
}

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message, details = null) {
  const error = new Error(message)
  error.status = status
  error.code = code
  error.details = details
  return error
}

function clone(value) {
  return value === undefined ? value : JSON.parse(JSON.stringify(value))
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    if (value !== '') {
      query[key] = value
    }
  })
  return { pathname: rawPath, query }
}

function paginate(items, query = {}) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || 20)
  const start = (page - 1) * size
  return {
    items: items.slice(start, start + size),
    total: items.length,
    page,
    size,
    pages: Math.max(1, Math.ceil(items.length / size))
  }
}

function scaled(value) {
  return Math.round(Number(value || 0) * 10000)
}

function money(value) {
  return (value / 10000).toFixed(4)
}

function addCycle(startIso, cycle) {
  const date = new Date(startIso)
  if (cycle === 'YEAR') {
    date.setUTCFullYear(date.getUTCFullYear() + 1)
  } else {
    date.setUTCMonth(date.getUTCMonth() + 1)
  }
  return date.toISOString()
}

function shortDate(iso) {
  return (iso || '').slice(0, 10)
}

function nowIso() {
  return new Date().toISOString()
}

function planSummary(plan) {
  return {
    planCode: plan.planCode,
    productCode: plan.productCode,
    planName: plan.planName,
    edition: plan.edition,
    status: plan.status,
    latestVersion: plan.latestVersion,
    description: plan.description
  }
}

function findPlan(state, planCode) {
  return state.planDetails.find(plan => plan.planCode === planCode)
}

function findVersion(plan, version) {
  return plan?.versions.find(item => item.version === Number(version))
}

function tenantById(state, tenantId) {
  return state.tenants.find(tenant => tenant.tenantId === tenantId)
}

function ensureTenant(state, tenantId) {
  const tenant = tenantById(state, tenantId)
  if (!tenant) {
    throw fail(404, 'FL120501', '租户不存在或已删除')
  }
  return tenant
}

function ensureSubscription(state, subscriptionId) {
  const subscription = Object.values(state.subscriptions).find(
    item => item.subscriptionId === subscriptionId
  )
  if (!subscription) {
    throw fail(404, 'FL120501', '订阅不存在')
  }
  return subscription
}

function nextBillNo(state, tenant, date = new Date()) {
  const month = `${date.getUTCFullYear()}${String(date.getUTCMonth() + 1).padStart(2, '0')}`
  const prefix = `BILL-${month}-${tenant.tenantCode}-`
  const sequence =
    state.bills.filter(bill => bill.billNo.startsWith(prefix)).length + 1
  return `${prefix}${String(sequence).padStart(4, '0')}`
}

function billLines({ planCode, basePrice, seats, minSeats, seatPrice, taxRate = 0.06 }) {
  const extraSeats = Math.max(0, Number(seats) - Number(minSeats || 0))
  const base = scaled(basePrice)
  const seatAmount = scaled(seatPrice) * extraSeats
  const subtotal = base + seatAmount
  const tax = Math.round(subtotal * taxRate)
  return {
    subtotal: money(subtotal),
    taxAmount: money(tax),
    totalAmount: money(subtotal + tax),
    lines: [
      {
        lineId: `bl_plan_${Date.now()}`,
        lineType: 'PLAN',
        itemCode: planCode,
        description: `${planCode} 套餐基础价`,
        quantity: '1.000000',
        unitPrice: money(base),
        amount: money(base),
        taxRate: taxRate.toFixed(4),
        taxAmount: money(Math.round(base * taxRate)),
        sortOrder: 1
      },
      {
        lineId: `bl_seat_${Date.now()}`,
        lineType: 'SEAT',
        itemCode: 'SEAT',
        description: `超出席位 ${extraSeats} 席 × ${money(scaled(seatPrice))}`,
        quantity: `${extraSeats}.000000`,
        unitPrice: money(scaled(seatPrice)),
        amount: money(seatAmount),
        taxRate: taxRate.toFixed(4),
        taxAmount: money(Math.round(seatAmount * taxRate)),
        sortOrder: 2
      },
      {
        lineId: `bl_tax_${Date.now()}`,
        lineType: 'TAX',
        itemCode: 'VAT6',
        description: '增值税 6%',
        quantity: '1.000000',
        unitPrice: money(tax),
        amount: money(tax),
        taxRate: taxRate.toFixed(4),
        taxAmount: money(tax),
        sortOrder: 9
      }
    ]
  }
}

function createBillForSubscription(state, subscription) {
  const tenant = tenantById(state, subscription.tenantId)
  const plan = findPlan(state, subscription.planCode)
  const version = findVersion(plan, subscription.planVersion)
  if (!tenant || !version) {
    return null
  }
  const seatMeter = version.meters.find(meter => meter.meterCode === 'seat_active')
  const totals = billLines({
    planCode: plan.planCode,
    basePrice: version.basePrice,
    seats: subscription.seats,
    minSeats: version.minSeats,
    seatPrice: seatMeter?.overagePrice || '0.0000'
  })
  const issued = subscription.status === 'ACTIVE'
  const bill = {
    billId: `bill_${Date.now()}`,
    tenantId: tenant.tenantId,
    subscriptionId: subscription.subscriptionId,
    billNo: nextBillNo(state, tenant),
    periodStart: subscription.currentPeriodStart,
    periodEnd: subscription.currentPeriodEnd,
    currency: version.currency || 'CNY',
    subtotal: totals.subtotal,
    discount: '0.0000',
    taxRate: '0.0600',
    taxAmount: totals.taxAmount,
    totalAmount: totals.totalAmount,
    paidAmount: '0.0000',
    status: 'DRAFT',
    dueDate: shortDate(subscription.currentPeriodEnd),
    issuedAt: issued ? nowIso() : null,
    paidAt: null,
    usageIncomplete: false,
    remark: '',
    createdBy: state.user.username,
    lines: totals.lines
  }
  state.bills.unshift(bill)
  return bill
}

function subscriptionPayload(state, subscription) {
  return clone(subscription)
}

function validateSubscriptionStatus(subscription, allowed, action) {
  if (!allowed.includes(subscription.status)) {
    throw fail(409, 'FL120201', `当前订阅状态 ${subscription.status} 不允许执行${action}`, {
      currentStatus: subscription.status,
      allowedStatuses: allowed
    })
  }
}

function publicInvoice(invoice) {
  return clone(invoice)
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 120
  const state = JSON.parse(JSON.stringify(seed))
  const idempotency = new Map()

  async function dispatch(path, { method = 'GET', body } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}

    if (pathname === '/api/auth/login' && verb === 'POST') {
      if (!payload.username || !payload.password) {
        throw fail(400, 'FL100400', '请输入账号与密码')
      }
      return {
        token: `mock-admin-token-${payload.username}`,
        expiresIn: 1800,
        user: { ...state.user, username: payload.username }
      }
    }

    if (pathname === '/api/admin/tenants' && verb === 'GET') {
      return clone(state.tenants)
    }

    const provisioningMatch = pathname.match(
      /^\/api\/admin\/tenants\/([^/]+)\/provisioning(?:\/(retry))?$/
    )
    if (provisioningMatch) {
      const [, tenantId, action] = provisioningMatch
      ensureTenant(state, tenantId)
      const record = state.provisioning[tenantId]
      if (!record) {
        throw fail(404, 'FL110501', '该租户暂无开通编排记录')
      }
      if (action === 'retry') {
        if (verb !== 'POST') {
          throw fail(405, 'FL100405', '请求方法不被允许')
        }
        if (record.status !== 'PROVISION_FAILED') {
          throw fail(409, 'FL110203', '仅开通失败的编排可重试', {
            currentStatus: record.status
          })
        }
        record.status = 'PROVISIONING'
        record.lastError = null
        record.startedAt = nowIso()
        record.finishedAt = null
        const failed = record.steps.find(item => item.status === 'FAILED')
        if (failed) {
          failed.status = 'PENDING'
          failed.error = null
          failed.attempts += 1
        }
        const tenant = tenantById(state, tenantId)
        if (tenant) {
          tenant.status = 'PROVISIONING'
        }
        return clone(record)
      }
      if (verb !== 'GET') {
        throw fail(405, 'FL100405', '请求方法不被允许')
      }
      return clone(record)
    }

    if (pathname === '/api/audit/search' || pathname === '/api/admin/console/audit/search') {
      return { items: [], total: 0, page: 1, size: Number(query.size) || 20, pages: 0 }
    }
    if (pathname === '/api/audit/summary') {
      return { total: 0, failures: 0 }
    }
    if (pathname === '/api/admin/console/entry') {
      return { entries: [], roles: [] }
    }

    // 套餐目录
    if (pathname === '/api/admin/billing/plans' && verb === 'GET') {
      const items = state.planDetails.map(planSummary)
      const keyword = (query.keyword || '').toLowerCase()
      const filtered = keyword
        ? items.filter(item =>
            `${item.planCode} ${item.planName} ${item.description}`.toLowerCase().includes(keyword)
          )
        : items
      return paginate(filtered, query)
    }

    if (pathname === '/api/admin/billing/plans' && verb === 'POST') {
      const { planCode, productCode, planName, edition, description } = payload
      if (!planCode || !productCode || !planName || !edition) {
        throw fail(400, 'FL120101', '套餐编码、产品、名称与版本类型必填')
      }
      if (findPlan(state, planCode)) {
        throw fail(409, 'FL120101', '套餐编码已存在')
      }
      if (!['BASIC', 'PRO', 'ULTIMATE', 'INTERNAL'].includes(edition)) {
        throw fail(400, 'FL120101', '套餐版本类型非法')
      }
      const plan = {
        planCode,
        productCode,
        planName,
        edition,
        status: 'DRAFT',
        latestVersion: 0,
        description: description || '',
        versions: []
      }
      state.planDetails.push(plan)
      return planSummary(plan)
    }

    const planMatch = pathname.match(
      /^\/api\/admin\/billing\/plans\/([^/]+)(?:\/versions(?:\/([^/]+)(?:\/(publish))?)?)?$/
    )
    if (planMatch) {
      const [, planCode, versionNo, action] = planMatch
      const plan = findPlan(state, planCode)
      if (!plan) {
        throw fail(404, 'FL120501', '套餐不存在')
      }
      if (!versionNo && verb === 'GET') {
        return clone(plan)
      }
      if (pathname.endsWith('/versions') && verb === 'POST') {
        const { billingCycle = 'MONTH', currency = 'CNY', basePrice, minSeats, maxSeats, quota = {}, meters = [], units = [] } = payload
        if (!['MONTH', 'YEAR'].includes(billingCycle)) {
          throw fail(400, 'FL120101', '计费周期仅支持 MONTH/YEAR')
        }
        if (basePrice === undefined || Number(basePrice) < 0) {
          throw fail(400, 'FL120101', '基础价必须为非负金额字符串')
        }
        if (Number(minSeats) < 0 || Number(maxSeats) < Number(minSeats)) {
          throw fail(400, 'FL120101', '席位区间非法：maxSeats 必须不小于 minSeats')
        }
        const nextVersion = plan.versions.reduce((max, item) => Math.max(max, item.version), 0) + 1
        const created = {
          version: nextVersion,
          billingCycle,
          currency,
          basePrice: String(basePrice),
          minSeats: Number(minSeats),
          maxSeats: Number(maxSeats),
          quota,
          effectiveFrom: payload.effectiveFrom || shortDate(nowIso()),
          effectiveTo: payload.effectiveTo || null,
          status: 'DRAFT',
          checksum: `sha256:draft-${planCode}-${nextVersion}`,
          meters,
          units
        }
        plan.versions.push(created)
        return clone(created)
      }
      if (action === 'publish' && verb === 'POST') {
        const target = findVersion(plan, versionNo)
        if (!target) {
          throw fail(404, 'FL120501', '套餐版本不存在')
        }
        if (target.status === 'PUBLISHED') {
          throw fail(409, 'FL120201', '该版本已发布，改价请创建新版本')
        }
        plan.versions.forEach(item => {
          if (item.status === 'PUBLISHED') {
            item.status = 'DEPRECATED'
            item.effectiveTo = target.effectiveFrom
          }
        })
        target.status = 'PUBLISHED'
        plan.status = 'PUBLISHED'
        plan.latestVersion = target.version
        return clone(target)
      }
      if (!versionNo && verb === 'GET') {
        return clone(plan)
      }
      throw fail(405, 'FL100405', '请求方法不被允许')
    }

    // 订阅
    const subscriptionMatch = pathname.match(
      /^\/api\/admin\/billing\/tenants\/([^/]+)\/subscription$/
    )
    if (subscriptionMatch && verb === 'GET') {
      const [, tenantId] = subscriptionMatch
      ensureTenant(state, tenantId)
      const subscription = state.subscriptions[tenantId]
      if (!subscription) {
        throw fail(404, 'FL120501', '该租户暂无有效订阅')
      }
      return subscriptionPayload(state, subscription)
    }

    if (pathname === '/api/admin/billing/subscriptions' && verb === 'POST') {
      const {
        tenantId,
        planCode,
        planVersion,
        trialDays = 0,
        seats,
        billingCycle,
        autoRenew = true,
        source = 'ADMIN'
      } = payload
      const tenant = ensureTenant(state, tenantId)
      if (!planCode) {
        throw fail(400, 'FL120101', '套餐编码必填')
      }
      const plan = findPlan(state, planCode)
      if (!plan) {
        throw fail(404, 'FL120501', '套餐不存在')
      }
      const targetVersion = planVersion
        ? findVersion(plan, planVersion)
        : findVersion(plan, plan.latestVersion)
      if (!targetVersion) {
        throw fail(404, 'FL120501', '套餐版本不存在')
      }
      if (!Number.isInteger(Number(seats)) || Number(seats) < 1) {
        throw fail(400, 'FL120101', '购买席位必须为正整数')
      }
      if (Number(trialDays) < 0 || Number(trialDays) > 30) {
        throw fail(400, 'FL120101', '试用天数必须在 0–30 之间')
      }
      if (state.subscriptions[tenantId]) {
        throw fail(409, 'FL120201', '该租户已存在有效订阅，请使用变更/续费', {
          currentStatus: state.subscriptions[tenantId].status
        })
      }
      if (targetVersion.maxSeats !== null && Number(seats) > targetVersion.maxSeats) {
        throw fail(409, 'FL120601', `席位超过套餐上限（${targetVersion.maxSeats}），请选择更高套餐`, {
          current: Number(seats),
          limit: targetVersion.maxSeats,
          suggestAction: 'CHANGE_PLAN'
        })
      }
      const cycle = billingCycle || targetVersion.billingCycle
      const startAt = nowIso()
      const subscription = {
        subscriptionId: `sub_${tenantId}_${planCode.toLowerCase()}_${Date.now()}`,
        tenantId,
        productCode: plan.productCode,
        planCode,
        planVersion: targetVersion.version,
        status: Number(trialDays) > 0 ? 'TRIAL' : 'ACTIVE',
        billingCycle: cycle,
        startAt,
        currentPeriodStart: startAt,
        currentPeriodEnd: addCycle(startAt, cycle),
        trialEndAt:
          Number(trialDays) > 0
            ? new Date(Date.now() + Number(trialDays) * 24 * 60 * 60 * 1000).toISOString()
            : null,
        cancelAtPeriodEnd: false,
        seats: Number(seats),
        autoRenew: Boolean(autoRenew),
        source,
        revision: 1,
        createdAt: startAt,
        updatedAt: startAt,
        units: targetVersion.units.filter(unit => unit.included).map(unit => unit.unitCode),
        planSnapshot: {
          planCode,
          planVersion: targetVersion.version,
          edition: plan.edition,
          seats: Number(seats),
          quota: targetVersion.quota,
          units: targetVersion.units.filter(unit => unit.included).map(unit => unit.unitCode)
        }
      }
      state.subscriptions[tenantId] = subscription
      tenant.planCode = planCode
      tenant.seatQuota = Number(seats)
      if (subscription.status === 'ACTIVE') {
        createBillForSubscription(state, subscription)
      }
      return subscriptionPayload(state, subscription)
    }

    const actionMatch = pathname.match(
      /^\/api\/admin\/billing\/subscriptions\/([^/]+)\/(activate|change|seats|items|renew|suspend|resume|cancel)$/
    )
    if (actionMatch && verb === 'POST') {
      const [, subscriptionId, action] = actionMatch
      const subscription = ensureSubscription(state, subscriptionId)
      const plan = findPlan(state, subscription.planCode)
      const currentVersion = findVersion(plan, subscription.planVersion)

      if (action === 'activate') {
        validateSubscriptionStatus(subscription, ['TRIAL'], '试用转正')
        const start = nowIso()
        subscription.status = 'ACTIVE'
        subscription.currentPeriodStart = start
        subscription.currentPeriodEnd = addCycle(start, subscription.billingCycle)
        subscription.trialEndAt = null
        subscription.revision += 1
        subscription.updatedAt = nowIso()
        createBillForSubscription(state, subscription)
        return subscriptionPayload(state, subscription)
      }

      if (action === 'change') {
        validateSubscriptionStatus(subscription, ['TRIAL', 'ACTIVE'], '套餐变更')
        const { targetPlanCode, targetPlanVersion, effectiveMode = 'IMMEDIATE', seats, reason } = payload
        if (!targetPlanCode) {
          throw fail(400, 'FL120101', '目标套餐编码必填')
        }
        const targetPlan = findPlan(state, targetPlanCode)
        if (!targetPlan) {
          throw fail(404, 'FL120501', '目标套餐不存在')
        }
        const targetVersion = targetPlanVersion
          ? findVersion(targetPlan, targetPlanVersion)
          : findVersion(targetPlan, targetPlan.latestVersion)
        if (!targetVersion) {
          throw fail(404, 'FL120501', '目标套餐版本不存在')
        }
        const targetSeats = seats === undefined || seats === null ? subscription.seats : Number(seats)
        if (targetVersion.maxSeats !== null && targetSeats > targetVersion.maxSeats) {
          throw fail(409, 'FL120601', `席位超过目标套餐上限（${targetVersion.maxSeats}）`, {
            current: targetSeats,
            limit: targetVersion.maxSeats,
            suggestAction: 'ADD_SEATS'
          })
        }
        const rank = { BASIC: 1, PRO: 2, ULTIMATE: 3, INTERNAL: 4 }
        const downgrade = (rank[targetPlan.edition] || 0) < (rank[plan.edition] || 0)
        if (downgrade || effectiveMode === 'NEXT_PERIOD') {
          if (reason !== undefined && !String(reason || '').trim()) {
            throw fail(400, 'FL120101', '变更原因不能为空')
          }
          subscription.revision += 1
          subscription.updatedAt = nowIso()
          return subscriptionPayload(state, subscription)
        }
        subscription.planCode = targetPlanCode
        subscription.planVersion = targetVersion.version
        subscription.seats = targetSeats
        subscription.units = targetVersion.units
          .filter(unit => unit.included)
          .map(unit => unit.unitCode)
        subscription.planSnapshot = {
          planCode: targetPlanCode,
          planVersion: targetVersion.version,
          edition: targetPlan.edition,
          seats: targetSeats,
          quota: targetVersion.quota,
          units: [...subscription.units]
        }
        subscription.revision += 1
        subscription.updatedAt = nowIso()
        return subscriptionPayload(state, subscription)
      }

      if (action === 'seats') {
        validateSubscriptionStatus(subscription, ['TRIAL', 'ACTIVE'], '席位调整')
        const targetSeats = Number(payload.seats)
        if (!Number.isInteger(targetSeats) || targetSeats < 1) {
          throw fail(400, 'FL120101', '席位必须为正整数')
        }
        const usageRow = state.usage.find(
          row => row.tenantId === subscription.tenantId && row.meterCode === 'seat_active'
        )
        const activeSeats = Number(usageRow?.quantity || 0)
        if (targetSeats < activeSeats) {
          throw fail(409, 'FL120601', `席位不能低于当前活跃席位（${activeSeats}）`, {
            current: targetSeats,
            limit: activeSeats,
            suggestAction: 'KEEP_SEATS'
          })
        }
        // 存量合同允许 grandfathered：已超过 maxSeats 的订阅不因维持/下调席位数被拦截
        if (
          currentVersion?.maxSeats !== null &&
          targetSeats > currentVersion.maxSeats &&
          targetSeats > subscription.seats
        ) {
          throw fail(409, 'FL120601', `席位超过套餐上限（${currentVersion.maxSeats}）`, {
            current: targetSeats,
            limit: currentVersion.maxSeats,
            suggestAction: 'CHANGE_PLAN'
          })
        }
        subscription.seats = targetSeats
        subscription.revision += 1
        subscription.updatedAt = nowIso()
        return subscriptionPayload(state, subscription)
      }

      if (action === 'items') {
        validateSubscriptionStatus(subscription, ['ACTIVE'], '单元加购/移除')
        const { itemType = 'UNIT', itemCode, quantity = 1, action: itemAction = 'ADD' } = payload
        if (itemType !== 'UNIT' || !itemCode) {
          throw fail(400, 'FL120101', '仅支持 UNIT 类型的单元加购/移除')
        }
        const planUnit = currentVersion?.units.find(unit => unit.unitCode === itemCode)
        if (!planUnit) {
          throw fail(404, 'FL120501', '套餐未定义该单元')
        }
        if (itemAction === 'ADD') {
          if (planUnit.included) {
            throw fail(409, 'FL120602', '该单元已包含在套餐内，无需加购')
          }
          if (Number(planUnit.addonPrice) <= 0) {
            throw fail(409, 'FL120602', '该单元不可加购')
          }
          if (subscription.units.includes(itemCode)) {
            throw fail(409, 'FL120602', '该单元已加购')
          }
          subscription.units.push(itemCode)
        } else if (itemAction === 'REMOVE') {
          if (planUnit.included) {
            throw fail(409, 'FL120602', '套餐必选/包含单元不可移除')
          }
          if (!subscription.units.includes(itemCode)) {
            throw fail(409, 'FL120602', '该单元未加购')
          }
          subscription.units = subscription.units.filter(code => code !== itemCode)
        } else {
          throw fail(400, 'FL120101', '单元动作仅支持 ADD/REMOVE')
        }
        subscription.revision += 1
        subscription.updatedAt = nowIso()
        return subscriptionPayload(state, subscription)
      }

      if (action === 'renew') {
        validateSubscriptionStatus(subscription, ['ACTIVE', 'PAST_DUE'], '续费')
        const start = subscription.currentPeriodEnd
        subscription.currentPeriodStart = start
        subscription.currentPeriodEnd = addCycle(start, subscription.billingCycle)
        subscription.status = 'ACTIVE'
        subscription.cancelAtPeriodEnd = false
        subscription.revision += 1
        subscription.updatedAt = nowIso()
        createBillForSubscription(state, subscription)
        return subscriptionPayload(state, subscription)
      }

      if (action === 'suspend') {
        validateSubscriptionStatus(subscription, ['TRIAL', 'ACTIVE', 'PAST_DUE'], '停用')
        if (!String(payload.reason || '').trim()) {
          throw fail(400, 'FL120101', '停用原因必填')
        }
        subscription.status = 'SUSPENDED'
        subscription.revision += 1
        subscription.updatedAt = nowIso()
        return subscriptionPayload(state, subscription)
      }

      if (action === 'resume') {
        validateSubscriptionStatus(subscription, ['SUSPENDED'], '恢复')
        subscription.status = 'ACTIVE'
        subscription.revision += 1
        subscription.updatedAt = nowIso()
        return subscriptionPayload(state, subscription)
      }

      if (action === 'cancel') {
        validateSubscriptionStatus(subscription, ['TRIAL', 'ACTIVE', 'PAST_DUE'], '取消')
        subscription.status = 'CANCELLED'
        subscription.cancelAtPeriodEnd = true
        subscription.autoRenew = false
        subscription.revision += 1
        subscription.updatedAt = nowIso()
        return subscriptionPayload(state, subscription)
      }

      throw fail(405, 'FL100405', '请求方法不被允许')
    }

    // 用量
    const usageMatch = pathname.match(/^\/api\/admin\/billing\/tenants\/([^/]+)\/usage$/)
    if (usageMatch && verb === 'GET') {
      const [, tenantId] = usageMatch
      ensureTenant(state, tenantId)
      const rows = state.usage.filter(row => row.tenantId === tenantId)
      const filterMeter = query.meterCode
      const filtered = filterMeter ? rows.filter(row => row.meterCode === filterMeter) : rows
      return paginate(filtered, { ...query, size: query.size || 50 })
    }

    // 账单
    const billsMatch = pathname.match(/^\/api\/admin\/billing\/tenants\/([^/]+)\/bills$/)
    if (billsMatch && verb === 'GET') {
      const [, tenantId] = billsMatch
      ensureTenant(state, tenantId)
      let rows = state.bills.filter(bill => bill.tenantId === tenantId)
      if (query.status) {
        rows = rows.filter(bill => bill.status === query.status)
      }
      rows = [...rows].sort((a, b) => new Date(b.periodStart) - new Date(a.periodStart))
      const page = paginate(rows, query)
      return {
        ...page,
        items: page.items.map(item => {
          const { lines, ...summary } = item
          return clone(summary)
        })
      }
    }

    const billMatch = pathname.match(/^\/api\/admin\/billing\/bills\/([^/]+)(?:\/(issue|void|payments|invoices))?$/)
    if (billMatch) {
      const [, billId, action] = billMatch
      const bill = state.bills.find(item => item.billId === billId)
      if (!bill) {
        throw fail(404, 'FL120501', '账单不存在')
      }
      if (!action && verb === 'GET') {
        return clone({
          ...bill,
          invoices: state.invoices.filter(invoice => invoice.billId === billId),
          payments: state.payments.filter(payment => payment.billId === billId)
        })
      }

      if (action === 'issue' && verb === 'POST') {
        if (bill.status !== 'DRAFT') {
          throw fail(409, 'FL120202', '账单已出账，不可重复出具', { currentStatus: bill.status })
        }
        bill.status = 'ISSUED'
        bill.issuedAt = nowIso()
        return clone(bill)
      }

      if (action === 'void' && verb === 'POST') {
        if (Number(bill.paidAmount) > 0) {
          throw fail(409, 'FL120202', '账单已有收款，不可作废', {
            currentStatus: bill.status,
            paidAmount: bill.paidAmount
          })
        }
        if (!['DRAFT', 'ISSUED', 'OVERDUE'].includes(bill.status)) {
          throw fail(409, 'FL120202', '当前账单状态不可作废', { currentStatus: bill.status })
        }
        bill.status = 'VOID'
        return clone(bill)
      }

      if (action === 'payments' && verb === 'POST') {
        const { amount, currency = bill.currency, method, referenceNo, paidAt, remark = '', attachmentRef = null } = payload
        if (!amount || Number(amount) <= 0) {
          throw fail(400, 'FL120101', '收款金额必须大于 0')
        }
        if (!method || !referenceNo || !paidAt) {
          throw fail(400, 'FL120101', '收款方式、回单号与收款时间必填')
        }
        const duplicated = state.payments.find(
          payment =>
            payment.tenantId === bill.tenantId &&
            payment.referenceNo === referenceNo &&
            payment.status !== 'REVERSED'
        )
        if (duplicated) {
          throw fail(409, 'FL120801', '收款回单号已登记，请勿重复提交', {
            paymentId: duplicated.paymentId,
            referenceNo
          })
        }
        const payment = {
          paymentId: `pay_${Date.now()}`,
          billId,
          tenantId: bill.tenantId,
          amount: String(amount),
          currency,
          method,
          referenceNo,
          paidAt,
          status: 'CONFIRMED',
          idempotencyKey: payload.idempotencyKey || null,
          remark,
          attachmentRef
        }
        state.payments.unshift(payment)
        const paid = scaled(bill.paidAmount) + scaled(amount)
        bill.paidAmount = money(paid)
        bill.status = paid >= scaled(bill.totalAmount) ? 'PAID' : 'PARTIALLY_PAID'
        bill.paidAt = bill.status === 'PAID' ? nowIso() : bill.paidAt
        return clone({ ...payment, billStatus: bill.status, paidAmount: bill.paidAmount })
      }

      if (action === 'invoices' && verb === 'POST') {
        const { invoiceType, title, taxNo, amount, taxAmount, remark = '' } = payload
        if (!invoiceType || !title || !taxNo) {
          throw fail(400, 'FL120203', '发票类型、抬头与税号必填')
        }
        if (!amount || Number(amount) <= 0) {
          throw fail(422, 'FL120203', '开票金额必须大于 0')
        }
        const invoiced = state.invoices
          .filter(invoice => invoice.billId === billId && invoice.status !== 'VOID')
          .reduce((sum, invoice) => sum + scaled(invoice.totalAmount), 0)
        const requested = scaled(amount) + scaled(taxAmount || 0)
        if (invoiced + requested > scaled(bill.totalAmount)) {
          throw fail(422, 'FL120203', '累计开票金额超过账单未开票金额', {
            invoiced: money(invoiced),
            requested: money(requested),
            billTotal: bill.totalAmount
          })
        }
        const invoice = {
          invoiceId: `inv_${Date.now()}`,
          tenantId: bill.tenantId,
          billId,
          invoiceNo: null,
          invoiceType,
          title,
          taxNo,
          amount: String(amount),
          taxAmount: String(taxAmount || '0.0000'),
          totalAmount: money(requested),
          status: 'APPLIED',
          appliedAt: nowIso(),
          issuedAt: null,
          sentAt: null,
          fileRef: null,
          remark
        }
        state.invoices.unshift(invoice)
        return publicInvoice(invoice)
      }

      throw fail(405, 'FL100405', '请求方法不被允许')
    }

    const invoiceMatch = pathname.match(/^\/api\/admin\/billing\/invoices\/([^/]+)\/(issue|void)$/)
    if (invoiceMatch && verb === 'POST') {
      const [, invoiceId, action] = invoiceMatch
      const invoice = state.invoices.find(item => item.invoiceId === invoiceId)
      if (!invoice) {
        throw fail(404, 'FL120501', '发票不存在')
      }
      if (action === 'issue') {
        if (invoice.status !== 'APPLIED') {
          throw fail(422, 'FL120203', '仅已申请状态的发票可开具', {
            currentStatus: invoice.status
          })
        }
        const { invoiceNo, issuedAt, fileRef } = payload
        if (!invoiceNo || !issuedAt) {
          throw fail(400, 'FL120203', '发票号与开具时间必填')
        }
        const duplicated = state.invoices.find(
          item => item.tenantId === invoice.tenantId && item.invoiceNo === invoiceNo
        )
        if (duplicated) {
          throw fail(422, 'FL120203', '发票号已存在', { invoiceNo })
        }
        invoice.invoiceNo = invoiceNo
        invoice.issuedAt = issuedAt
        invoice.fileRef = fileRef || null
        invoice.status = 'ISSUED'
        return publicInvoice(invoice)
      }
      if (invoice.status === 'VOID') {
        throw fail(422, 'FL120203', '发票已作废')
      }
      invoice.status = 'VOID'
      invoice.remark = payload.reason ? `${invoice.remark || ''} 作废原因：${payload.reason}`.trim() : invoice.remark
      return publicInvoice(invoice)
    }

    throw fail(404, 'FL100404', `mock 未实现该接口：${verb} ${pathname}`)
  }

  async function handle(path, { method = 'GET', body, headers = {} } = {}) {
    const verb = method.toUpperCase()
    const payload = body || {}
    const idempotencyKey =
      headers['Idempotency-Key'] || headers['idempotency-key'] || payload.idempotencyKey
    const requestHash = JSON.stringify(payload)

    if (latency) {
      await delay(latency)
    }

    if (verb !== 'GET' && idempotencyKey) {
      const existing = idempotency.get(idempotencyKey)
      if (existing) {
        if (existing.requestHash !== requestHash) {
          throw fail(409, 'FL120801', '同一幂等键对应了不同请求', {
            idempotencyKey
          })
        }
        return clone(existing.response)
      }
    }

    const result = await dispatch(path, { method, body })

    if (verb !== 'GET' && idempotencyKey) {
      idempotency.set(idempotencyKey, {
        requestHash,
        response: clone(result)
      })
    }

    return clone(result)
  }

  return { handle, state }
}

export const billingTransport = createMockTransport()
