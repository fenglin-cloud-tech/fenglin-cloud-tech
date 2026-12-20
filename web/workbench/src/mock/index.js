import { createSeed } from './fixtures'
import { createSearchSeed } from './search-fixtures'

const MOCK_QUERY_KEY = 'mock'

export function isMockEnabled() {
  if (import.meta.env.VITE_USE_MOCK === '1') {
    return true
  }
  if (typeof window === 'undefined') {
    return false
  }
  try {
    const flag = new URLSearchParams(window.location.search).get(MOCK_QUERY_KEY)
    if (flag === '1' || flag === 'true') {
      window.localStorage.setItem('fl.workbench.mock', '1')
      return true
    }
    return window.localStorage.getItem('fl.workbench.mock') === '1'
  } catch {
    return false
  }
}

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
  return { pathname: rawPath, query }
}

function paginate(items, query) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || 20)
  const start = (page - 1) * size
  return { items: items.slice(start, start + size), total: items.length, page, size }
}

function todoCounts(todos) {
  return {
    total: todos.length,
    pending: todos.filter(item => item.status === 'PENDING').length,
    unread: todos.filter(item => item.unread).length,
    approved: todos.filter(item => item.status === 'APPROVED').length,
    rejected: todos.filter(item => item.status === 'REJECTED').length,
    byType: {
      EXPENSE_APPROVAL: todos.filter(item => item.type === 'EXPENSE_APPROVAL' && item.status === 'PENDING').length,
      SYSTEM_TASK: todos.filter(item => item.type === 'SYSTEM_TASK' && item.status === 'PENDING').length
    }
  }
}

function messageCounts(messages) {
  const byCategory = {}
  messages.forEach(message => {
    byCategory[message.category] = (byCategory[message.category] || 0) + 1
  })
  return {
    total: messages.length,
    unread: messages.filter(message => !message.read).length,
    byCategory
  }
}

function buildSummary(state) {
  const todo = todoCounts(state.todos)
  const message = messageCounts(state.messages)
  return {
    tenantId: state.tenantId,
    tenantName: state.tenantName,
    pendingTodoCount: todo.pending,
    unreadTodoCount: todo.unread,
    unreadMessageCount: message.unread,
    subscribedAppCount: state.apps.filter(app => app.subscription === 'SUBSCRIBED').length,
    availableAppCount: state.apps.filter(app => app.subscription === 'NOT_SUBSCRIBED').length,
    todoByType: todo.byType,
    messageByCategory: message.byCategory
  }
}

/**
 * 本地 mock 传输层：与真实网关接口同形，供无后端演示、截图与自动化测试使用。
 * 进入方式：VITE_USE_MOCK=1、URL 追加 ?mock=1，或 localStorage 写入 fl.workbench.mock=1。
 */
export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 120
  const state = JSON.parse(JSON.stringify(seed))
  state.tenantId = ''
  state.tenantName = ''
  state.searchDocs = createSearchSeed()
  state.messagePreferences = {
    channels: { IN_APP: true, EMAIL: true, SMS: false, DINGTALK: false },
    categories: { APPROVAL: true, SYSTEM: true, ANNOUNCEMENT: true, BILLING: true },
    quietHours: { enabled: false, start: '22:00', end: '08:00' }
  }

  // 刷新页面后 mock 进程状态会重置，从持久化 token 还原当前租户，避免订阅/账单 404
  function hydrateTenant(headers = {}) {
    if (state.tenantId) {
      return
    }
    const authorization = headers.Authorization || headers.authorization || ''
    const tenant = state.tenants.find(item => authorization.endsWith(`-${item.tenantId}`))
    if (tenant) {
      state.tenantId = tenant.tenantId
      state.tenantName = tenant.tenantName
    }
  }

  async function handle(path, { method = 'GET', body, headers = {} } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}

    hydrateTenant(headers)

    if (latency) {
      await delay(latency)
    }

    if (pathname === '/api/auth/login' && verb === 'POST') {
      if (!payload.username || !payload.password) {
        throw fail(400, 'FL100400', '请输入账号与密码')
      }
      if (String(payload.password).length < 6) {
        throw fail(401, 'FL100401', '账号或密码错误')
      }
      return {
        token: `mock-token-${payload.username}`,
        expiresIn: 1800,
        user: { ...state.user, username: payload.username },
        tenants: state.tenants
      }
    }

    if (pathname === '/api/auth/switch-tenant' && verb === 'POST') {
      const tenant = state.tenants.find(item => item.tenantId === payload.tenantId)
      if (!tenant) {
        throw fail(403, 'FL100403', '无权进入该租户')
      }
      state.tenantId = tenant.tenantId
      state.tenantName = tenant.tenantName
      return {
        token: `mock-token-${state.user.username}-${tenant.tenantId}`,
        expiresIn: 1800,
        tenantId: tenant.tenantId,
        roles: tenant.roles,
        // 演示账号授予完整组织人事与财务会计权限，应用内可切换角色视角
        permissions: [
          'expense.report.read',
          'expense.report.submit',
          'workbench.todo.read',
          'workbench.message.read',
          'hcm:read',
          'hcm:employee:write',
          'hcm:org:write',
          'hcm:employee:offboard',
          'hcm:training:read',
          'hcm:training:write',
          'hcm:training:approve',
          'hcm:training:manage',
          'att:read',
          'att:clock',
          'att:schedule:write',
          'att:leave:approve',
          'att:summary:close',
          'fin:read',
          'fin:voucher:write',
          'fin:voucher:review',
          'fin:voucher:post',
          'fin:period:close',
          'fin:report:read',
          'fin:ar:read',
          'fin:ar:write',
          'fin:ar:issue',
          'fin:ar:receipt',
          'fin:ap:read',
          'fin:ap:write',
          'fin:ap:register',
          'fin:ap:payment',
          'fin:budget:read',
          'fin:budget:write',
          'fin:budget:approve',
          'fin:tax:read',
          'fin:tax:write',
          'fin:tax:file',
          'eam:read',
          'eam:asset:write',
          'eam:asset:dispose',
          'eam:depreciation:run',
          'eam:inventory:write',
          'eam:facility:read',
          'eam:facility:write',
          'eam:visitor:read',
          'eam:visitor:write',
          'eam:visitor:approve',
          'grc:read',
          'grc:contract:write',
          'grc:contract:approve',
          'grc:contract:sign',
          'grc:contract:archive',
          'grc:legal:read',
          'grc:legal:write',
          'grc:audit:read',
          'grc:audit:write',
          'pay:read',
          'pay:salary:write',
          'pay:payroll:run',
          'pay:payroll:approve',
          'pay:payslip:read',
          'pay:tax:read',
          'scm:supplier:read',
          'scm:supplier:write',
          'scm:supplier:approve',
          'scm:purchase:read',
          'scm:purchase:write',
          'scm:purchase:approve',
          'scm:inventory:read',
          'scm:inventory:write',
          'scm:inventory:adjust',
          'scm:logistics:read',
          'scm:logistics:write',
          'scm:logistics:settle',
          'scm:logistics:claim',
          'scm:replenish:read',
          'scm:replenish:write',
          'scm:replenish:approve',
          'ai:forecast:read',
          'ai:forecast:run',
          'ai:risk:read',
          'ai:audit:read',
          'ai:audit:review',
          'ai:assistant:ask'
        ]
      }
    }

    if (pathname === '/api/auth/me') {
      return {
        user: state.user,
        tenantId: state.tenantId || null,
        clientId: 'fl-work',
        roles: state.tenants.find(item => item.tenantId === state.tenantId)?.roles || [],
        permissions: []
      }
    }

    if (pathname === '/api/tenants/current') {
      return { tenantId: state.tenantId, tenantName: state.tenantName }
    }

    // 权益快照（04 §2.1.4）：units 驱动应用中心裁剪与行业首页 KPI。
    // P6 合并：订阅态租户优先用计费快照（含席位/套餐），其余租户回退到套件单元演示数据。
    if (pathname === '/api/tenants/current/entitlements') {
      const tenant = state.tenants.find(item => item.tenantId === state.tenantId)
      const snapshot = state.billing?.entitlements?.[state.tenantId]
      if (snapshot) {
        return {
          ...snapshot,
          units: snapshot.units?.length ? snapshot.units : tenant?.unitCodes || [],
          features: snapshot.features || { 'mom.mrp.enabled': true },
          routes: snapshot.routes || {}
        }
      }
      if (!tenant) {
        throw fail(404, 'FL110501', '租户不存在')
      }
      return {
        tenantId: tenant.tenantId,
        version: 42,
        tenantStatus: 'ACTIVE',
        planCode: tenant.planCode || 'PRO',
        subscriptionStatus: 'ACTIVE',
        seatQuota: 500,
        seatUsed: 137,
        units: tenant.unitCodes || [],
        features: { 'mom.mrp.enabled': true },
        routes: {},
        expireAt: '2027-12-19T16:00:00Z'
      }
    }

    // 自助账单：/api/billing/**（计费域用户端）
    if (pathname === '/api/billing/subscription') {
      const subscription = state.billing?.subscriptions?.[state.tenantId]
      if (!subscription) {
        throw fail(404, 'FL120501', '当前租户暂无有效订阅')
      }
      return subscription
    }

    if (pathname === '/api/billing/bills' && verb === 'GET') {
      const tenantBills = state.billing?.bills?.[state.tenantId] || []
      const items = query.status
        ? tenantBills.filter(bill => bill.status === query.status)
        : tenantBills
      return paginate(items, query)
    }

    if (pathname === '/api/billing/invoices' && verb === 'GET') {
      const tenantInvoices = state.billing?.invoices?.[state.tenantId] || []
      const items = query.status
        ? tenantInvoices.filter(invoice => invoice.status === query.status)
        : tenantInvoices
      return paginate(items, query)
    }

    if (pathname === '/api/workbench/summary') {
      return buildSummary(state)
    }

    // ---- 统一搜索（fl-mid-search 同形实现：关键词 + 类型/应用过滤 + 聚合 + 联想）----
    if (pathname === '/api/search' && verb === 'GET') {
      const keyword = String(query.q || '').trim().toLowerCase()
      if (!keyword) {
        throw fail(400, 'FL150101', 'q 必填')
      }
      const types = String(query.types || '').split(',').map(item => item.trim()).filter(Boolean)
      const appId = String(query.appId || '').trim()
      const matched = state.searchDocs.filter(doc => {
        if (types.length && !types.includes(doc.type)) return false
        if (appId && doc.appId !== appId) return false
        const haystack = `${doc.title} ${doc.summary} ${doc.body} ${(doc.keywords || []).join(' ')}`
          .toLowerCase()
        return haystack.includes(keyword)
      })
      const page = Math.max(1, Number(query.page) || 1)
      const size = Math.min(50, Math.max(1, Number(query.size) || 20))
      const items = matched.slice((page - 1) * size, (page - 1) * size + size).map(doc => {
        const index = doc.title.toLowerCase().indexOf(keyword)
        const titleHighlight = index >= 0
          ? `${doc.title.slice(0, index)}<em>${doc.title.slice(index, index + keyword.length)}</em>${doc.title.slice(index + keyword.length)}`
          : doc.title
        return {
          type: doc.type,
          docId: doc.docId,
          title: doc.title,
          titleHighlight,
          summary: doc.summary,
          highlights: [doc.summary],
          appId: doc.appId,
          appName: doc.appName,
          ownerId: doc.ownerId,
          orgId: doc.orgId,
          status: doc.status,
          updatedAt: doc.updatedAt,
          score: 1,
          url: doc.url,
          badges: doc.badges || []
        }
      })
      return {
        total: matched.length,
        partial: false,
        took: 9,
        items,
        page: { page, size, total: matched.length },
        failedTypes: []
      }
    }

    if (pathname === '/api/search/suggest' && verb === 'GET') {
      const keyword = String(query.q || '').trim().toLowerCase()
      if (!keyword) {
        return { items: [] }
      }
      const limit = Math.min(10, Math.max(1, Number(query.limit) || 8))
      const counters = new Map()
      state.searchDocs.forEach(doc => {
        const candidates = [doc.title, ...(doc.keywords || [])]
        candidates.forEach(text => {
          if (!String(text).toLowerCase().includes(keyword)) return
          const key = `${doc.type}::${text}`
          const existing = counters.get(key)
          counters.set(key, {
            text,
            type: doc.type,
            count: (existing?.count || 0) + 1
          })
        })
      })
      const items = [...counters.values()]
        .sort((a, b) => {
          const aPrefix = a.text.toLowerCase().startsWith(keyword) ? 0 : 1
          const bPrefix = b.text.toLowerCase().startsWith(keyword) ? 0 : 1
          return aPrefix - bPrefix || b.count - a.count
        })
        .slice(0, limit)
      return { items }
    }

    if (pathname === '/api/search/facets' && verb === 'GET') {
      const keyword = String(query.q || '').trim().toLowerCase()
      const types = String(query.types || '').split(',').map(item => item.trim()).filter(Boolean)
      const matched = state.searchDocs.filter(doc => {
        if (types.length && !types.includes(doc.type)) return false
        return `${doc.title} ${doc.summary} ${doc.body} ${(doc.keywords || []).join(' ')}`
          .toLowerCase()
          .includes(keyword)
      })
      const countBy = field => {
        const map = new Map()
        matched.forEach(doc => {
          const key = doc[field]
          map.set(key, (map.get(key) || 0) + 1)
        })
        return [...map.entries()].map(([value, count]) => ({ value, count }))
      }
      return { total: matched.length, facets: { type: countBy('type'), appId: countBy('appId') } }
    }

    // ---- 统一待办统计 / 批量已读 / 通用动作（P7 状态机接口）----
    if (pathname === '/api/workbench/todos/stats' && verb === 'GET') {
      const now = Date.now()
      const pending = state.todos.filter(todo => todo.status === 'PENDING')
      const byAppMap = new Map()
      pending.forEach(todo => {
        const key = todo.sourceApp?.appId || 'unknown'
        const current = byAppMap.get(key) || {
          appId: key,
          appName: todo.sourceApp?.name || '未归属应用',
          count: 0
        }
        current.count += 1
        byAppMap.set(key, current)
      })
      return {
        pending: pending.length,
        claimed: pending.filter(todo => todo.claimedBy).length,
        overdue: pending.filter(todo => todo.dueAt && new Date(todo.dueAt).getTime() < now).length,
        unread: state.todos.filter(todo => todo.unread).length,
        byApp: [...byAppMap.values()]
      }
    }

    if (pathname === '/api/workbench/todos/read' && verb === 'POST') {
      const ids = Array.isArray(payload.todoIds) ? payload.todoIds : []
      let updated = 0
      state.todos.forEach(todo => {
        if (ids.includes(todo.id) && todo.unread) {
          todo.unread = false
          updated += 1
        }
      })
      return { updated }
    }

    const todoActionMatch = pathname.match(/^\/api\/workbench\/todos\/([^/]+)\/actions$/)
    if (todoActionMatch && verb === 'POST') {
      const todo = state.todos.find(item => item.id === todoActionMatch[1])
      if (!todo) {
        throw fail(404, 'FL100404', '待办不存在或已被撤回')
      }
      const action = String(payload.action || '').toUpperCase()
      if (action === 'CLAIM') {
        todo.claimedBy = state.user.displayName
        todo.claimedAt = new Date().toISOString()
      } else if (action === 'COMPLETE') {
        todo.status = 'APPROVED'
        todo.resolvedAt = new Date().toISOString()
      } else if (action === 'CANCEL') {
        todo.status = 'CANCELLED'
        todo.resolvedAt = new Date().toISOString()
      } else if (!['RELEASE', 'TRANSFER', 'URGE'].includes(action)) {
        throw fail(400, 'FL100400', `不支持的待办动作：${action}`)
      }
      return { ...todo, todoId: todo.id, actions: todo.actions || ['CLAIM', 'COMPLETE'] }
    }

    if (pathname === '/api/workbench/todos' && verb === 'GET') {
      const { type, status, priority, keyword } = query
      const keywordText = (keyword || '').trim().toLowerCase()
      let items = state.todos.filter(todo => {
        if (type && type !== 'ALL' && todo.type !== type) {
          return false
        }
        if (status && status !== 'ALL' && todo.status !== status) {
          return false
        }
        if (priority && priority !== 'ALL' && todo.priority !== priority) {
          return false
        }
        if (keywordText) {
          const haystack = `${todo.title} ${todo.summary} ${todo.applicant} ${todo.sourceApp.name}`.toLowerCase()
          if (!haystack.includes(keywordText)) {
            return false
          }
        }
        return true
      })
      items = items.sort((a, b) => new Date(b.submittedAt) - new Date(a.submittedAt))
      const page = paginate(items, query)
      return { ...page, counts: todoCounts(state.todos) }
    }

    const todoMatch = pathname.match(/^\/api\/workbench\/todos\/([^/]+)(?:\/(approve|reject|read))?$/)
    if (todoMatch) {
      const todo = state.todos.find(item => item.id === todoMatch[1])
      if (!todo) {
        throw fail(404, 'FL100404', '待办不存在或已被撤回')
      }
      const action = todoMatch[2]
      if (!action && verb === 'GET') {
        return todo
      }
      if (action === 'read') {
        if (verb !== 'POST') {
          throw fail(405, 'FL100405', '请求方法不被允许')
        }
        todo.unread = false
        return { ...todo, unreadCount: todoCounts(state.todos).unread }
      }
      if (action) {
        if (verb !== 'POST') {
          throw fail(405, 'FL100405', '请求方法不被允许')
        }
        if (todo.status !== 'PENDING') {
          throw fail(409, 'FL100409', '该待办已处理，请刷新后重试')
        }
        if (action === 'reject' && !(payload.reason || '').trim()) {
          throw fail(400, 'FL100400', '驳回原因不能为空')
        }
        const resolvedAt = new Date().toISOString()
        todo.status = action === 'approve' ? 'APPROVED' : 'REJECTED'
        todo.unread = false
        todo.resolvedAt = resolvedAt
        todo.resolution = {
          action: action === 'approve' ? 'APPROVED' : 'REJECTED',
          operator: state.user.displayName,
          comment: action === 'approve' ? (payload.comment || '').trim() : payload.reason.trim(),
          resolvedAt
        }
        state.activities.unshift({
          id: `act_${Date.now()}`,
          appId: todo.sourceApp.appId,
          appName: todo.sourceApp.name,
          actor: state.user.displayName,
          action: `${action === 'approve' ? '通过' : '驳回'}待办 ${todo.title}`,
          objectId: todo.id,
          occurredAt: resolvedAt
        })
        return todo
      }
    }

    if (pathname === '/api/workbench/messages' && verb === 'GET') {
      const { category, status, keyword } = query
      const keywordText = (keyword || '').trim().toLowerCase()
      const items = state.messages
        .filter(message => {
          if (category && category !== 'ALL' && message.category !== category) {
            return false
          }
          if (status === 'UNREAD' && message.read) {
            return false
          }
          if (status === 'READ' && !message.read) {
            return false
          }
          if (keywordText && !`${message.title} ${message.body}`.toLowerCase().includes(keywordText)) {
            return false
          }
          return true
        })
        .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
      return { ...paginate(items, query), counts: messageCounts(state.messages) }
    }

    const readMatch = pathname.match(/^\/api\/workbench\/messages\/([^/]+)\/read$/)
    if (readMatch && verb === 'POST') {
      const message = state.messages.find(item => item.id === readMatch[1])
      if (!message) {
        throw fail(404, 'FL100404', '消息不存在')
      }
      message.read = true
      return { id: message.id, read: true, unreadCount: messageCounts(state.messages).unread }
    }

    if (pathname === '/api/workbench/messages/read-all' && verb === 'POST') {
      state.messages.forEach(message => {
        if (!payload.category || payload.category === 'ALL' || message.category === payload.category) {
          message.read = true
        }
      })
      return { unreadCount: messageCounts(state.messages).unread }
    }

    if (pathname === '/api/workbench/messages/preferences' && verb === 'GET') {
      return JSON.parse(JSON.stringify(state.messagePreferences))
    }

    if (pathname === '/api/workbench/messages/preferences' && verb === 'PUT') {
      state.messagePreferences = { ...state.messagePreferences, ...payload }
      return JSON.parse(JSON.stringify(state.messagePreferences))
    }

    const archiveMatch = pathname.match(/^\/api\/workbench\/messages\/([^/]+)\/archive$/)
    if (archiveMatch && (verb === 'POST' || verb === 'DELETE')) {
      const message = state.messages.find(item => item.id === archiveMatch[1])
      if (!message) {
        throw fail(404, 'FL100404', '消息不存在')
      }
      message.archived = verb === 'POST'
      return message
    }

    const messageDetailMatch = pathname.match(/^\/api\/workbench\/messages\/([^/]+)$/)
    if (messageDetailMatch && verb === 'GET') {
      const message = state.messages.find(item => item.id === messageDetailMatch[1])
      if (!message) {
        throw fail(404, 'FL100404', '消息不存在')
      }
      message.read = true
      message.readAt = message.readAt || new Date().toISOString()
      return message
    }

    if (pathname === '/api/workbench/apps' && verb === 'GET') {
      const keywordText = (query.keyword || '').trim().toLowerCase()
      const match = app =>
        !keywordText ||
        `${app.name} ${app.brand} ${app.description} ${app.domain}`.toLowerCase().includes(keywordText)
      const subscribed = state.apps.filter(app => app.subscription === 'SUBSCRIBED' && match(app))
      const available = state.apps.filter(app => app.subscription !== 'SUBSCRIBED' && match(app))
      const recent = state.apps
        .filter(app => app.lastUsedAt && app.subscription === 'SUBSCRIBED')
        .sort((a, b) => new Date(b.lastUsedAt) - new Date(a.lastUsedAt))
        .slice(0, 3)
      return {
        items: [...subscribed, ...available],
        subscribed,
        available,
        recent,
        subscribedCount: subscribed.length,
        availableCount: available.length
      }
    }

    const appMatch = pathname.match(/^\/api\/workbench\/apps\/([^/]+)\/(subscribe|launch)$/)
    if (appMatch && verb === 'POST') {
      const app = state.apps.find(item => item.appId === appMatch[1])
      if (!app) {
        throw fail(404, 'FL100404', '应用不存在')
      }
      if (appMatch[2] === 'subscribe') {
        if (app.subscription === 'SUBSCRIBED') {
          throw fail(409, 'FL100409', '该应用已订阅')
        }
        app.subscription = 'SUBSCRIBED'
        app.availability = 'PLANNED'
        return app
      }
      if (app.subscription !== 'SUBSCRIBED') {
        throw fail(403, 'FL100403', '应用尚未订阅，请先订阅')
      }
      app.lastUsedAt = new Date().toISOString()
      return { appId: app.appId, entryPath: app.entryPath }
    }

    if (pathname === '/api/workbench/activities' && verb === 'GET') {
      return { items: state.activities.slice(0, Number(query.limit) || 6) }
    }

    if (pathname === '/api/expense/meta') {
      return {
        appId: 'fl-exp',
        name: '丰麟云财务·费用报销',
        brand: '丰麟云财务',
        domain: 'EXP',
        version: '0.1.2',
        tenantId: state.tenantId
      }
    }

    if (pathname === '/api/expense/reports' && verb === 'GET') {
      return state.expenseReports
    }

    if (pathname === '/api/expense/reports' && verb === 'POST') {
      if (!payload.amount || Number(payload.amount) <= 0) {
        throw fail(400, 'FL100400', '报销金额必须大于 0')
      }
      const report = {
        id: `er_${Date.now()}`,
        reportNo: `EXP${Date.now()}`,
        applicant: state.user.displayName,
        amount: Number(payload.amount),
        currency: payload.currency || 'CNY',
        category: payload.category || 'MEAL',
        status: 'PENDING',
        submittedAt: new Date().toISOString()
      }
      state.expenseReports.unshift(report)
      return report
    }

    if (pathname === '/api/expense/summary') {
      const totalAmount = state.expenseReports.reduce((sum, item) => sum + item.amount, 0)
      return {
        count: state.expenseReports.length,
        pending: state.expenseReports.filter(item => item.status === 'PENDING').length,
        totalAmount
      }
    }

    throw fail(404, 'FL100404', `mock 未实现该接口：${verb} ${pathname}`)
  }

  return { handle, state }
}

export const mockTransport = createMockTransport()
