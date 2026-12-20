// 本地 mock 传输层：与 /api/pm/** 的 REST 约定同形，返回与真实适配层一致的视图模型
// 通过 VITE_PM_MOCK、?pmMock=、localStorage fl.pm.mock 或界面开关显式切换
import { createSeed } from './data'
import { round2 } from '../format'

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = String(path).split('?')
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

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 10000)}`
}

function nowText() {
  return new Date().toISOString().slice(0, 19)
}

function todayText() {
  return nowText().slice(0, 10)
}

function requireText(value, message) {
  if (!String(value || '').trim()) {
    throw fail(400, 'FL400400', message)
  }
  return String(value).trim()
}

function paginate(items, query, defaultSize = 10) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || defaultSize)
  const start = (page - 1) * size
  return {
    items: items.slice(start, start + size),
    total: items.length,
    page,
    size
  }
}

function includesKeyword(keyword, values) {
  if (!keyword) {
    return true
  }
  const text = String(keyword).trim().toLowerCase()
  return values.some(value => String(value || '').toLowerCase().includes(text))
}

const COST_TYPE_LABELS = { LABOR: '人工成本', EXPENSE: '费用成本', PROCUREMENT: '采购成本' }

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 80
  const state = clone(seed)

  function projectOf(id) {
    return state.projects.find(item => item.id === id)
  }

  function requireProject(id) {
    const project = projectOf(id)
    if (!project) {
      throw fail(404, 'FL404404', '项目不存在')
    }
    return project
  }

  function taskOf(id) {
    return state.tasks.find(item => item.id === id)
  }

  function budgetOf(projectId) {
    return state.budgets[projectId] || { labor: 0, expense: 0, procurement: 0, contingency: 0 }
  }

  function costsOf(projectId) {
    return state.costs.filter(item => item.projectId === projectId)
  }

  function revenuesOf(projectId) {
    return state.revenues.filter(item => item.projectId === projectId)
  }

  function billingOf(projectId) {
    return state.billingPlans.filter(item => item.projectId === projectId)
  }

  function costTotals(projectId) {
    const rows = costsOf(projectId)
    const byType = { LABOR: 0, EXPENSE: 0, PROCUREMENT: 0 }
    rows.forEach(item => {
      byType[item.type] = round2((byType[item.type] || 0) + Number(item.amount || 0))
    })
    return {
      byType,
      total: round2(byType.LABOR + byType.EXPENSE + byType.PROCUREMENT),
      pending: round2(rows.filter(item => item.status === 'PENDING')
        .reduce((total, item) => total + Number(item.amount || 0), 0))
    }
  }

  function recognizedRevenue(projectId) {
    return round2(revenuesOf(projectId)
      .filter(item => item.status === 'RECOGNIZED')
      .reduce((total, item) => total + Number(item.amount || 0), 0))
  }

  function projectView(project) {
    const tasks = state.tasks.filter(item => item.projectId === project.id)
    const issues = state.issues.filter(item => item.projectId === project.id)
    const costs = costTotals(project.id)
    const budget = budgetOf(project.id)
    const budgetTotal = round2(budget.labor + budget.expense + budget.procurement + budget.contingency)
    const revenue = recognizedRevenue(project.id)
    return {
      ...project,
      taskCount: tasks.length,
      doneTaskCount: tasks.filter(item => item.status === 'DONE').length,
      openIssueCount: issues.filter(item => ['OPEN', 'TRACKING'].includes(item.status)).length,
      highRiskCount: issues.filter(item => item.level === 'HIGH' && ['OPEN', 'TRACKING'].includes(item.status)).length,
      costTotal: costs.total,
      budgetTotal,
      budgetConsumed: budgetTotal > 0 ? costs.total / budgetTotal : 0,
      recognizedRevenue: revenue,
      grossProfit: round2(revenue - costs.total),
      grossMargin: revenue > 0 ? round2((revenue - costs.total) / revenue) : 0
    }
  }

  function projectSummary(rows) {
    return {
      total: rows.length,
      active: rows.filter(item => item.status === 'ACTIVE').length,
      pendingApproval: rows.filter(item => item.status === 'PENDING_APPROVAL').length,
      atRisk: rows.filter(item => item.health !== 'GREEN' && !['CLOSED'].includes(item.status)).length,
      contractAmount: round2(rows.reduce((total, item) => total + Number(item.contractAmount || 0), 0)),
      budgetAmount: round2(rows.reduce((total, item) => total + Number(item.budgetTotal || 0), 0)),
      avgProgress: rows.length
        ? Math.round(rows.reduce((total, item) => total + Number(item.progress || 0), 0) / rows.length)
        : 0
    }
  }

  function taskView(task) {
    return {
      ...task,
      projectName: projectOf(task.projectId)?.name || '',
      milestoneName: state.milestones.find(item => item.id === task.milestoneId)?.name || '',
      dependsOnText: (task.dependsOn || [])
        .map(id => taskOf(id)?.name)
        .filter(Boolean)
        .join('、')
    }
  }

  function timesheetView(entry) {
    return {
      ...entry,
      projectName: projectOf(entry.projectId)?.name || '',
      taskName: taskOf(entry.taskId)?.name || ''
    }
  }

  function issueView(issue) {
    return { ...issue, projectName: projectOf(issue.projectId)?.name || '' }
  }

  function changeView(change) {
    return { ...change, projectName: projectOf(change.projectId)?.name || '' }
  }

  function costView(cost) {
    return {
      ...cost,
      projectName: projectOf(cost.projectId)?.name || '',
      typeLabel: COST_TYPE_LABELS[cost.type] || cost.type
    }
  }

  function billingView(plan) {
    return {
      ...plan,
      projectName: projectOf(plan.projectId)?.name || '',
      milestoneName: state.milestones.find(item => item.id === plan.milestoneId)?.name || ''
    }
  }

  function financeSummary(projectId) {
    const project = requireProject(projectId)
    const costs = costTotals(projectId)
    const budget = budgetOf(projectId)
    const budgetTotal = round2(budget.labor + budget.expense + budget.procurement + budget.contingency)
    const revenue = recognizedRevenue(projectId)
    const contractAmount = Number(project.contractAmount || 0)
    const grossProfit = round2(revenue - costs.total)
    const plans = billingOf(projectId)
    const billTotals = {
      planned: round2(plans.filter(item => item.status === 'PLANNED')
        .reduce((total, item) => total + Number(item.amount || 0), 0)),
      invoiced: round2(plans.filter(item => ['INVOICED', 'RECEIVED', 'OVERDUE'].includes(item.status))
        .reduce((total, item) => total + Number(item.amount || 0), 0)),
      received: round2(plans.filter(item => item.status === 'RECEIVED')
        .reduce((total, item) => total + Number(item.amount || 0), 0)),
      overdue: round2(plans.filter(item => item.status === 'OVERDUE')
        .reduce((total, item) => total + Number(item.amount || 0), 0)),
      overdueCount: plans.filter(item => item.status === 'OVERDUE').length
    }
    const revenueRows = revenuesOf(projectId)
    const methodTotals = ['MILESTONE', 'PERCENTAGE'].map(method => {
      const rows = revenueRows.filter(item => item.method === method && item.status === 'RECOGNIZED')
      const total = round2(rows.reduce((sum, item) => sum + Number(item.amount || 0), 0))
      return {
        method,
        label: method === 'MILESTONE' ? '里程碑确认' : '完工百分比',
        amount: total,
        ratio: revenue > 0 ? total / revenue : 0
      }
    })
    const monthly = Array.from(new Set(costsOf(projectId).map(item => String(item.date).slice(0, 7))))
      .sort()
      .slice(-4)
      .map(period => {
        const rows = costsOf(projectId).filter(item => String(item.date).slice(0, 7) === period)
        const byType = { LABOR: 0, EXPENSE: 0, PROCUREMENT: 0 }
        rows.forEach(item => {
          byType[item.type] = round2((byType[item.type] || 0) + Number(item.amount || 0))
        })
        return {
          period,
          labor: byType.LABOR,
          expense: byType.EXPENSE,
          procurement: byType.PROCUREMENT,
          total: round2(byType.LABOR + byType.EXPENSE + byType.PROCUREMENT)
        }
      })
    return {
      projectId,
      projectName: project.name,
      contractAmount,
      budgetAmount: budgetTotal,
      budgetBreakdown: budget,
      recognizedRevenue: revenue,
      recognitionRate: contractAmount > 0 ? revenue / contractAmount : 0,
      totalCost: costs.total,
      pendingCost: costs.pending,
      costByType: ['LABOR', 'EXPENSE', 'PROCUREMENT'].map(type => ({
        type,
        label: COST_TYPE_LABELS[type],
        amount: costs.byType[type] || 0,
        ratio: costs.total > 0 ? (costs.byType[type] || 0) / costs.total : 0
      })),
      revenueByMethod: methodTotals,
      grossProfit,
      grossMargin: revenue > 0 ? round2(grossProfit / revenue) : 0,
      budgetConsumed: budgetTotal > 0 ? round2(costs.total / budgetTotal) : 0,
      billing: billTotals,
      monthly
    }
  }

  async function handle(path, { method = 'GET', body, actor = '' } = {}) {
    await delay(latency)
    const verb = String(method || 'GET').toUpperCase()
    const { pathname, query } = splitPath(path)
    const payload = body || {}
    const operator = actor || '当前用户'

    if (pathname === '/api/pm/meta' && verb === 'GET') {
      return clone(state.meta)
    }

    // ---------- 项目台账 ----------
    if (pathname === '/api/pm/projects' && verb === 'GET') {
      let rows = state.projects.map(projectView)
      if (query.keyword) {
        rows = rows.filter(item => includesKeyword(query.keyword, [
          item.no, item.code, item.name, item.customer, item.manager, item.department
        ]))
      }
      if (query.status && query.status !== 'ALL') {
        rows = rows.filter(item => item.status === query.status)
      }
      if (query.type && query.type !== 'ALL') {
        rows = rows.filter(item => item.type === query.type)
      }
      if (query.manager && query.manager !== 'ALL') {
        rows = rows.filter(item => item.manager === query.manager)
      }
      rows.sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)))
      const page = paginate(rows, query)
      return { ...page, summary: projectSummary(rows) }
    }

    if (pathname === '/api/pm/projects' && verb === 'POST') {
      const name = requireText(payload.name, '请填写项目名称')
      const project = {
        id: nextId('prj'),
        no: `PRJ-${new Date().getFullYear()}-${String(state.projects.length + 101).padStart(4, '0')}`,
        code: payload.code || `PM-${String(state.projects.length + 1).padStart(3, '0')}`,
        name,
        type: payload.type || 'IMPLEMENTATION',
        customer: payload.customer || '',
        manager: payload.manager || operator,
        department: payload.department || '交付中心',
        status: 'DRAFT',
        priority: payload.priority || 'MEDIUM',
        health: 'GREEN',
        startDate: payload.startDate || todayText(),
        endDate: payload.endDate || todayText(),
        progress: 0,
        contractAmount: Number(payload.contractAmount || 0),
        budgetAmount: Number(payload.budgetAmount || 0),
        description: payload.description || '',
        objective: payload.objective || '',
        scope: payload.scope || '',
        deliverables: payload.deliverables || [],
        acceptance: payload.acceptance || '',
        members: payload.members || [{ name: payload.manager || operator, role: '项目经理', allocation: 1 }],
        approver: '',
        approval: { at: '', comment: '' },
        tags: payload.tags || [],
        createdAt: nowText(),
        updatedAt: nowText()
      }
      state.projects.unshift(project)
      state.budgets[project.id] = {
        labor: round2(project.budgetAmount * 0.58),
        expense: round2(project.budgetAmount * 0.12),
        procurement: round2(project.budgetAmount * 0.24),
        contingency: round2(project.budgetAmount * 0.06)
      }
      return clone(projectView(project))
    }

    const projectMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)$/)
    if (projectMatch) {
      const project = requireProject(projectMatch[1])
      if (verb === 'GET') {
        return clone({
          ...projectView(project),
          tasks: state.tasks.filter(item => item.projectId === project.id)
            .sort((a, b) => String(a.wbs).localeCompare(String(b.wbs)))
            .map(taskView),
          milestones: state.milestones.filter(item => item.projectId === project.id),
          baselines: state.baselines.filter(item => item.projectId === project.id),
          resources: state.resources.filter(item => item.projectId === project.id),
          budget: budgetOf(project.id)
        })
      }
      if (verb === 'PUT') {
        const fields = ['name', 'code', 'customer', 'manager', 'department', 'priority', 'startDate',
          'endDate', 'description', 'objective', 'scope', 'acceptance', 'health']
        fields.forEach(field => {
          if (payload[field] !== undefined) {
            project[field] = payload[field]
          }
        })
        ;['contractAmount', 'budgetAmount', 'progress'].forEach(field => {
          if (payload[field] !== undefined) {
            project[field] = Number(payload[field] || 0)
          }
        })
        if (payload.deliverables !== undefined) {
          project.deliverables = payload.deliverables
        }
        if (payload.members !== undefined) {
          project.members = payload.members
        }
        if (payload.budget && typeof payload.budget === 'object') {
          state.budgets[project.id] = {
            labor: Number(payload.budget.labor || 0),
            expense: Number(payload.budget.expense || 0),
            procurement: Number(payload.budget.procurement || 0),
            contingency: Number(payload.budget.contingency || 0)
          }
        }
        project.updatedAt = nowText()
        return clone(projectView(project))
      }
    }

    const submitMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/submit$/)
    if (submitMatch && verb === 'POST') {
      const project = requireProject(submitMatch[1])
      if (!['DRAFT', 'REJECTED'].includes(project.status)) {
        throw fail(409, 'FL409409', '仅草稿或已驳回项目可提交立项审批')
      }
      project.status = 'PENDING_APPROVAL'
      project.updatedAt = nowText()
      return clone(projectView(project))
    }

    const approveMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/approve$/)
    if (approveMatch && verb === 'POST') {
      const project = requireProject(approveMatch[1])
      if (project.status !== 'PENDING_APPROVAL') {
        throw fail(409, 'FL409409', '仅待立项审批项目可执行审批')
      }
      const decision = String(payload.decision || 'APPROVE').toUpperCase().startsWith('REJECT')
        ? 'REJECTED' : 'APPROVED'
      project.status = decision
      project.approver = operator
      project.approval = { at: nowText(), comment: payload.comment || '' }
      project.updatedAt = nowText()
      return clone(projectView(project))
    }

    const charterMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/charter$/)
    if (charterMatch) {
      const project = requireProject(charterMatch[1])
      if (verb === 'GET') {
        return clone({
          projectId: project.id,
          objective: project.objective,
          scope: project.scope,
          deliverables: project.deliverables || [],
          acceptance: project.acceptance,
          customer: project.customer,
          manager: project.manager,
          members: project.members || [],
          updatedAt: project.updatedAt
        })
      }
      if (verb === 'PUT') {
        if (project.status === 'CLOSED') {
          throw fail(409, 'FL409409', '已结项项目章程只读')
        }
        ;['objective', 'scope', 'acceptance', 'customer', 'manager'].forEach(field => {
          if (payload[field] !== undefined) {
            project[field] = payload[field]
          }
        })
        if (payload.deliverables !== undefined) {
          project.deliverables = payload.deliverables
        }
        if (payload.members !== undefined) {
          project.members = payload.members
        }
        project.updatedAt = nowText()
        return clone({
          projectId: project.id,
          objective: project.objective,
          scope: project.scope,
          deliverables: project.deliverables || [],
          acceptance: project.acceptance,
          customer: project.customer,
          manager: project.manager,
          members: project.members || [],
          updatedAt: project.updatedAt
        })
      }
    }

    const tasksMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/tasks$/)
    if (tasksMatch) {
      const project = requireProject(tasksMatch[1])
      if (verb === 'GET') {
        let rows = state.tasks.filter(item => item.projectId === project.id)
        if (query.status && query.status !== 'ALL') {
          rows = rows.filter(item => item.status === query.status)
        }
        if (query.keyword) {
          rows = rows.filter(item => includesKeyword(query.keyword, [item.name, item.owner, item.wbs]))
        }
        return clone(rows
          .sort((a, b) => String(a.wbs).localeCompare(String(b.wbs)))
          .map(taskView))
      }
      if (verb === 'POST') {
        const name = requireText(payload.name, '请填写任务名称')
        const parent = payload.parentId ? taskOf(payload.parentId) : null
        if (payload.parentId && !parent) {
          throw fail(400, 'FL400400', '父任务不存在')
        }
        const siblings = state.tasks.filter(item => item.projectId === project.id)
        const wbs = payload.wbs || (parent
          ? `${parent.wbs}.${siblings.filter(item => item.parentId === parent.id).length + 1}`
          : String(siblings.filter(item => !item.parentId).length + 1))
        const task = {
          id: nextId('tsk'),
          projectId: project.id,
          parentId: payload.parentId || '',
          wbs,
          name,
          owner: payload.owner || operator,
          status: 'TODO',
          priority: payload.priority || 'MEDIUM',
          startDate: payload.startDate || todayText(),
          endDate: payload.endDate || payload.startDate || todayText(),
          progress: 0,
          estimateHours: Number(payload.estimateHours || 0),
          actualHours: 0,
          milestoneId: payload.milestoneId || '',
          dependsOn: payload.dependsOn || []
        }
        state.tasks.push(task)
        project.updatedAt = nowText()
        return clone(taskView(task))
      }
    }

    const taskMatch = pathname.match(/^\/api\/pm\/tasks\/([^/]+)$/)
    if (taskMatch) {
      const task = taskOf(taskMatch[1])
      if (!task) {
        throw fail(404, 'FL404404', '任务不存在')
      }
      if (verb === 'PUT') {
        ;['name', 'owner', 'status', 'startDate', 'endDate', 'milestoneId'].forEach(field => {
          if (payload[field] !== undefined) {
            task[field] = payload[field]
          }
        })
        ;['progress', 'estimateHours', 'actualHours'].forEach(field => {
          if (payload[field] !== undefined) {
            task[field] = Number(payload[field] || 0)
          }
        })
        if (payload.dependsOn !== undefined) {
          task.dependsOn = payload.dependsOn
        }
        if (task.status === 'DONE') {
          task.progress = 100
        }
        if (payload.progress !== undefined && Number(payload.progress) >= 100) {
          task.status = 'DONE'
          task.progress = 100
        }
        projectOf(task.projectId).updatedAt = nowText()
        return clone(taskView(task))
      }
    }

    const milestonesMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/milestones$/)
    if (milestonesMatch) {
      const project = requireProject(milestonesMatch[1])
      if (verb === 'GET') {
        return clone(state.milestones.filter(item => item.projectId === project.id))
      }
      if (verb === 'POST') {
        const milestone = {
          id: nextId('ms'),
          projectId: project.id,
          name: requireText(payload.name, '请填写里程碑名称'),
          dueDate: payload.dueDate || todayText(),
          status: 'PENDING',
          weight: Number(payload.weight || 0),
          amount: Number(payload.amount || 0),
          owner: payload.owner || operator
        }
        state.milestones.push(milestone)
        return clone(milestone)
      }
    }

    const milestoneReachMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/milestones\/([^/]+)\/reach$/)
    if (milestoneReachMatch && verb === 'POST') {
      const project = requireProject(milestoneReachMatch[1])
      const milestone = state.milestones.find(item => item.id === milestoneReachMatch[2]
        && item.projectId === project.id)
      if (!milestone) {
        throw fail(404, 'FL404404', '里程碑不存在')
      }
      if (milestone.status === 'DONE') {
        throw fail(409, 'FL409409', '里程碑已达成')
      }
      milestone.status = 'DONE'
      milestone.actualDate = payload.actualDate || todayText()
      milestone.owner = operator
      projectOf(project.id).updatedAt = nowText()
      return clone(milestone)
    }

    const baselineApproveMatch = pathname.match(/^\/api\/pm\/baselines\/([^/]+)\/approve$/)
    if (baselineApproveMatch && verb === 'POST') {
      const baseline = state.baselines.find(item => item.id === baselineApproveMatch[1])
      if (!baseline) {
        throw fail(404, 'FL404404', '基线不存在')
      }
      state.baselines
        .filter(item => item.projectId === baseline.projectId)
        .forEach(item => {
          item.status = item.id === baseline.id ? 'CURRENT' : 'HISTORY'
        })
      return clone(baseline)
    }

    const baselinesMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/baselines$/)
    if (baselinesMatch) {
      const project = requireProject(baselinesMatch[1])
      if (verb === 'GET') {
        return clone(state.baselines
          .filter(item => item.projectId === project.id)
          .sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt))))
      }
      if (verb === 'POST') {
        if (['DRAFT', 'CLOSED'].includes(project.status)) {
          throw fail(409, 'FL409409', '草稿或已结项项目不可冻结基线')
        }
        const existing = state.baselines.filter(item => item.projectId === project.id)
        const version = `V${(existing.length + 1)}.0`
        existing.forEach(item => {
          item.status = 'HISTORY'
        })
        const budget = budgetOf(project.id)
        const baseline = {
          id: nextId('bl'),
          projectId: project.id,
          version: payload.version || version,
          name: payload.name || `${project.name} 基线 ${version}`,
          status: 'CURRENT',
          createdAt: nowText(),
          createdBy: operator,
          startDate: project.startDate,
          endDate: project.endDate,
          budget: round2(budget.labor + budget.expense + budget.procurement + budget.contingency),
          scope: payload.scope || '按当前范围、进度与预算冻结。',
          changeCount: 0
        }
        state.baselines.push(baseline)
        return clone(baseline)
      }
    }

    const resourcesMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/resources$/)
    if (resourcesMatch) {
      const project = requireProject(resourcesMatch[1])
      if (verb === 'GET') {
        return clone(state.resources.filter(item => item.projectId === project.id))
      }
      if (verb === 'PUT') {
        const rows = Array.isArray(payload) ? payload : (payload.items || [])
        state.resources = [
          ...state.resources.filter(item => item.projectId !== project.id),
          ...rows.map((row, index) => ({
            id: row.id || nextId(`rs_${index}`),
            projectId: project.id,
            role: row.role || '',
            name: row.name || '',
            headcount: Number(row.headcount || 1),
            allocation: Number(row.allocation || 1),
            startDate: row.startDate || project.startDate,
            endDate: row.endDate || project.endDate,
            monthlyRate: Number(row.monthlyRate || 0),
            cost: Number(row.cost || 0)
          }))
        ]
        project.updatedAt = nowText()
        return clone(state.resources.filter(item => item.projectId === project.id))
      }
    }

    const budgetMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/budget$/)
    if (budgetMatch) {
      const project = requireProject(budgetMatch[1])
      if (verb === 'GET') {
        return clone(budgetOf(project.id))
      }
      if (verb === 'PUT') {
        state.budgets[project.id] = {
          labor: Number(payload.labor || 0),
          expense: Number(payload.expense || 0),
          procurement: Number(payload.procurement || 0),
          contingency: Number(payload.contingency || 0)
        }
        project.updatedAt = nowText()
        return clone(state.budgets[project.id])
      }
    }

    const financeMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/finance$/)
    if (financeMatch && verb === 'GET') {
      return clone(financeSummary(financeMatch[1]))
    }

    // ---------- 任务看板 ----------
    if (pathname === '/api/pm/tasks' && verb === 'GET') {
      let rows = state.tasks.map(taskView)
      if (query.projectId) {
        rows = rows.filter(item => item.projectId === query.projectId)
      }
      if (query.status && query.status !== 'ALL') {
        rows = rows.filter(item => item.status === query.status)
      }
      if (query.keyword) {
        rows = rows.filter(item => includesKeyword(query.keyword, [item.name, item.owner, item.wbs]))
      }
      return clone(rows.sort((a, b) => String(a.wbs).localeCompare(String(b.wbs))))
    }

    // ---------- 工时 ----------
    if (pathname === '/api/pm/timesheets' && verb === 'GET') {
      let rows = state.timesheets.map(timesheetView)
      if (query.projectId) {
        rows = rows.filter(item => item.projectId === query.projectId)
      }
      if (query.status && query.status !== 'ALL') {
        rows = rows.filter(item => item.status === query.status)
      }
      if (query.user) {
        rows = rows.filter(item => item.user === query.user)
      }
      if (query.from) {
        rows = rows.filter(item => item.date >= query.from)
      }
      if (query.to) {
        rows = rows.filter(item => item.date <= query.to)
      }
      rows.sort((a, b) => String(b.date).localeCompare(String(a.date)))
      return clone({ items: rows, total: rows.length })
    }

    if (pathname === '/api/pm/timesheets' && verb === 'POST') {
      const project = requireProject(payload.projectId)
      const task = taskOf(payload.taskId)
      if (!task || task.projectId !== project.id) {
        throw fail(400, 'FL400400', '请选择项目内的任务')
      }
      const hoursValue = Number(payload.hours || 0)
      if (!(hoursValue > 0 && hoursValue <= 24)) {
        throw fail(400, 'FL400400', '单日工时需大于 0 且不超过 24 小时')
      }
      const entry = {
        id: nextId('ts'),
        projectId: project.id,
        taskId: task.id,
        user: payload.user || operator,
        date: payload.date || todayText(),
        hours: hoursValue,
        workType: payload.workType || 'NORMAL',
        note: payload.note || '',
        status: payload.submit ? 'SUBMITTED' : 'DRAFT',
        approver: '',
        approvedAt: '',
        submittedAt: payload.submit ? nowText() : ''
      }
      state.timesheets.unshift(entry)
      return clone(timesheetView(entry))
    }

    const submitTimesheetMatch = pathname.match(/^\/api\/pm\/timesheets\/([^/]+)\/submit$/)
    if (submitTimesheetMatch && verb === 'POST') {
      const entry = state.timesheets.find(item => item.id === submitTimesheetMatch[1])
      if (!entry) {
        throw fail(404, 'FL404404', '工时单不存在')
      }
      if (!['DRAFT', 'REJECTED'].includes(entry.status)) {
        throw fail(409, 'FL409409', '仅草稿或已驳回工时单可提交')
      }
      entry.status = 'SUBMITTED'
      entry.submittedAt = nowText()
      return clone(timesheetView(entry))
    }

    const approveTimesheetMatch = pathname.match(/^\/api\/pm\/timesheets\/([^/]+)\/approve$/)
    if (approveTimesheetMatch && verb === 'POST') {
      const entry = state.timesheets.find(item => item.id === approveTimesheetMatch[1])
      if (!entry) {
        throw fail(404, 'FL404404', '工时单不存在')
      }
      if (entry.status !== 'SUBMITTED') {
        throw fail(409, 'FL409409', '仅待审批工时单可审批')
      }
      const rejected = String(payload.decision || 'APPROVE').toUpperCase().startsWith('REJECT')
      entry.status = rejected ? 'REJECTED' : 'APPROVED'
      entry.approver = operator
      entry.approvedAt = nowText()
      entry.approveComment = payload.comment || ''
      return clone(timesheetView(entry))
    }

    // ---------- 问题与风险 ----------
    const issuesMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/issues$/)
    if (issuesMatch) {
      const project = requireProject(issuesMatch[1])
      if (verb === 'GET') {
        return clone(state.issues
          .filter(item => item.projectId === project.id)
          .sort((a, b) => String(b.raisedAt).localeCompare(String(a.raisedAt)))
          .map(issueView))
      }
      if (verb === 'POST') {
        const issue = {
          id: nextId('iss'),
          projectId: project.id,
          no: `${payload.type === 'RISK' ? 'RISK' : 'ISS'}-${new Date().getFullYear()}-${String(state.issues.length + 21).padStart(3, '0')}`,
          type: payload.type === 'RISK' ? 'RISK' : 'ISSUE',
          title: requireText(payload.title, '请填写问题或风险标题'),
          level: payload.level || 'MEDIUM',
          status: 'OPEN',
          owner: payload.owner || operator,
          raisedAt: nowText(),
          dueDate: payload.dueDate || todayText(),
          impact: payload.impact || '',
          action: payload.action || ''
        }
        state.issues.unshift(issue)
        return clone(issueView(issue))
      }
    }

    const issueMatch = pathname.match(/^\/api\/pm\/issues\/([^/]+)$/)
    if (issueMatch && verb === 'PUT') {
      const issue = state.issues.find(item => item.id === issueMatch[1])
      if (!issue) {
        throw fail(404, 'FL404404', '问题不存在')
      }
      ;['status', 'level', 'owner', 'action', 'impact', 'dueDate'].forEach(field => {
        if (payload[field] !== undefined) {
          issue[field] = payload[field]
        }
      })
      return clone(issueView(issue))
    }

    // ---------- 变更请求 ----------
    const changesMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/changes$/)
    if (changesMatch) {
      const project = requireProject(changesMatch[1])
      if (verb === 'GET') {
        return clone(state.changes
          .filter(item => item.projectId === project.id)
          .sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
          .map(changeView))
      }
      if (verb === 'POST') {
        const change = {
          id: nextId('chg'),
          projectId: project.id,
          no: `CR-${new Date().getFullYear()}-${String(state.changes.length + 23).padStart(3, '0')}`,
          title: requireText(payload.title, '请填写变更标题'),
          reason: requireText(payload.reason, '请填写变更原因'),
          scopeImpact: payload.scopeImpact || '',
          budgetDelta: Number(payload.budgetDelta || 0),
          scheduleDeltaDays: Number(payload.scheduleDeltaDays || 0),
          status: 'PENDING',
          requester: payload.requester || operator,
          approver: '',
          createdAt: nowText(),
          decidedAt: '',
          comment: ''
        }
        state.changes.unshift(change)
        return clone(changeView(change))
      }
    }

    const changeApproveMatch = pathname.match(/^\/api\/pm\/changes\/([^/]+)\/approve$/)
    if (changeApproveMatch && verb === 'POST') {
      const change = state.changes.find(item => item.id === changeApproveMatch[1])
      if (!change) {
        throw fail(404, 'FL404404', '变更请求不存在')
      }
      if (change.status !== 'PENDING') {
        throw fail(409, 'FL409409', '仅待审批变更可执行审批')
      }
      const rejected = String(payload.decision || 'APPROVE').toUpperCase().startsWith('REJECT')
      change.status = rejected ? 'REJECTED' : 'APPROVED'
      change.approver = operator
      change.decidedAt = nowText()
      change.comment = payload.comment || ''
      return clone(changeView(change))
    }

    // ---------- 成本 / 收入 / 开票 ----------
    const costsMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/costs$/)
    if (costsMatch) {
      const project = requireProject(costsMatch[1])
      if (verb === 'GET') {
        return clone(state.costs
          .filter(item => item.projectId === project.id)
          .sort((a, b) => String(b.date).localeCompare(String(a.date)))
          .map(costView))
      }
      if (verb === 'POST') {
        const amountValue = Number(payload.amount || 0)
        if (!(amountValue > 0)) {
          throw fail(400, 'FL400400', '成本金额必须大于 0')
        }
        const cost = {
          id: nextId('cost'),
          projectId: project.id,
          no: `COST-${new Date().getFullYear()}-${String(state.costs.length + 1010).padStart(4, '0')}`,
          type: payload.type || 'EXPENSE',
          category: payload.category || '其他',
          description: payload.description || '',
          amount: amountValue,
          date: payload.date || todayText(),
          source: payload.source || '手工登记',
          status: payload.status || 'CONFIRMED'
        }
        state.costs.unshift(cost)
        return clone(costView(cost))
      }
    }

    const revenuesMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/revenues$/)
    if (revenuesMatch) {
      const project = requireProject(revenuesMatch[1])
      if (verb === 'GET') {
        return clone(state.revenues
          .filter(item => item.projectId === project.id)
          .sort((a, b) => String(b.recognizedAt).localeCompare(String(a.recognizedAt))))
      }
      if (verb === 'POST') {
        const method = payload.method === 'PERCENTAGE' ? 'PERCENTAGE' : 'MILESTONE'
        if (method === 'MILESTONE' && !payload.milestoneId) {
          throw fail(400, 'FL400400', '里程碑确认需选择里程碑')
        }
        const percentValue = Number(payload.percent || 0)
        const amountValue = Number(payload.amount || 0)
          || (percentValue > 0 ? round2(Number(project.contractAmount || 0) * percentValue) : 0)
        if (!(amountValue > 0)) {
          throw fail(400, 'FL400400', '确认金额必须大于 0')
        }
        const revenue = {
          id: nextId('rev'),
          projectId: project.id,
          no: `REV-${new Date().getFullYear()}-${String(state.revenues.length + 101).padStart(4, '0')}`,
          method,
          milestoneId: payload.milestoneId || '',
          period: payload.period || todayText().slice(0, 7),
          amount: amountValue,
          percent: percentValue || (Number(project.contractAmount || 0) > 0 ? amountValue / Number(project.contractAmount) : 0),
          recognizedAt: payload.recognizedAt || todayText(),
          status: payload.status || 'RECOGNIZED',
          note: payload.note || ''
        }
        state.revenues.unshift(revenue)
        return clone(revenue)
      }
    }

    const billingMatch = pathname.match(/^\/api\/pm\/projects\/([^/]+)\/billing-plans$/)
    if (billingMatch && verb === 'GET') {
      requireProject(billingMatch[1])
      return clone(state.billingPlans
        .filter(item => item.projectId === billingMatch[1])
        .sort((a, b) => String(a.plannedDate).localeCompare(String(b.plannedDate)))
        .map(billingView))
    }
    if (billingMatch && verb === 'POST') {
      const project = requireProject(billingMatch[1])
      const plan = {
        id: nextId('bill'),
        projectId: project.id,
        name: requireText(payload.name, '请填写开票节点名称'),
        milestoneId: payload.milestoneId || '',
        amount: Number(payload.amount || 0),
        plannedDate: payload.plannedDate || todayText(),
        invoicedDate: '',
        receivedDate: '',
        invoiceNo: '',
        status: 'PLANNED'
      }
      if (!(plan.amount > 0)) {
        throw fail(400, 'FL400400', '开票金额必须大于 0')
      }
      state.billingPlans.push(plan)
      return clone(billingView(plan))
    }

    const billingUpdateMatch = pathname.match(/^\/api\/pm\/billing-plans\/([^/]+)$/)
    if (billingUpdateMatch && verb === 'PUT') {
      const plan = state.billingPlans.find(item => item.id === billingUpdateMatch[1])
      if (!plan) {
        throw fail(404, 'FL404404', '开票计划不存在')
      }
      if (payload.status) {
        plan.status = payload.status
      }
      if (payload.status === 'INVOICED' && !plan.invoicedDate) {
        plan.invoicedDate = todayText()
        plan.invoiceNo = plan.invoiceNo
          || `INV-${new Date().getFullYear()}-${String(state.billingPlans.length + 701).padStart(4, '0')}`
      }
      if (payload.status === 'RECEIVED') {
        plan.invoicedDate = plan.invoicedDate || todayText()
        plan.receivedDate = todayText()
      }
      ;['invoiceNo', 'plannedDate', 'amount'].forEach(field => {
        if (payload[field] !== undefined) {
          plan[field] = payload[field]
        }
      })
      return clone(billingView(plan))
    }

    throw fail(404, 'FL404404', `接口不存在：${verb} ${pathname}`)
  }

  return {
    handles: path => String(path).startsWith('/api/pm/'),
    handle,
    state
  }
}
