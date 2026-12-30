// 使用带编译器的完整构建，便于以 template 字符串交付独立微应用
import { computed, createApp, onMounted, reactive } from 'vue/dist/vue.esm-bundler.js'
// 统一设计变量与全局组件：与其他 18 个产物共用 frontend/shared/design
import designStyles from '../../../shared/design/index.css?inline'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const STYLE_ID = 'fl-expense-app-style'
const DESIGN_STYLE_ID = 'fl-design-system'
let currentApp = null

const STYLES = `
.fl-exp { font-family: var(--fl-font-sans); color: var(--fl-color-text); font-size: var(--fl-font-sm); background: var(--fl-color-canvas); min-height: 100vh; min-height: 100dvh; }
.fl-exp-head { display:flex; justify-content:space-between; align-items:center; gap: var(--fl-space-3); margin-bottom: var(--fl-space-4); flex-wrap: wrap; }
.fl-exp-head h2 { margin:0; font-size: var(--fl-font-2xl); }
.fl-exp-tag { font-size: var(--fl-font-xs); color: var(--fl-color-brand-strong); background: var(--fl-color-brand-soft); padding: 3px var(--fl-space-2); border-radius: var(--fl-radius-pill); }
.fl-exp-stats { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap: var(--fl-space-3); margin-bottom: var(--fl-space-4); }
.fl-exp-stat { border:1px solid var(--fl-color-border); border-radius: var(--fl-radius-xl); padding: var(--fl-space-3) var(--fl-space-4); background: var(--fl-color-surface); }
.fl-exp-stat span { display:block; color: var(--fl-color-text-muted); font-size: var(--fl-font-xs); }
.fl-exp-stat strong { font-size: var(--fl-font-2xl); }
.fl-exp-org { border:1px solid var(--fl-color-brand-line); background: var(--fl-color-brand-soft); border-radius: var(--fl-radius-xl); padding: var(--fl-space-4); margin-bottom: var(--fl-space-4); }
.fl-exp-org-head { display:flex; justify-content:space-between; align-items:center; gap: var(--fl-space-3); margin-bottom: var(--fl-space-2); flex-wrap: wrap; }
.fl-exp-org-head strong { font-size: var(--fl-font-md); }
.fl-exp-org-head span { font-size: var(--fl-font-xs); color: var(--fl-color-brand-strong); }
.fl-exp-org-grid { display:grid; grid-template-columns:repeat(4,minmax(0,1fr)); gap: var(--fl-space-2) var(--fl-space-4); }
.fl-exp-org-item span { display:block; color: var(--fl-color-text-muted); font-size: var(--fl-font-xs); margin-bottom: 3px; }
.fl-exp-org-item b { font-weight: var(--fl-font-weight-semibold); font-size: var(--fl-font-sm); }
.fl-exp-blocked { border:1px solid var(--fl-color-danger-line); background: var(--fl-color-danger-soft); color: var(--fl-color-danger); border-radius: var(--fl-radius-lg); padding: var(--fl-space-3) var(--fl-space-4); font-size: var(--fl-font-sm); margin-bottom: var(--fl-space-4); }
.fl-exp-form { display:flex; gap: var(--fl-space-3); align-items:end; margin-bottom: var(--fl-space-4); flex-wrap:wrap; }
.fl-exp-field { display:flex; flex-direction:column; gap: var(--fl-space-1); font-size: var(--fl-font-xs); color: var(--fl-color-text-secondary); }
.fl-exp-field input, .fl-exp-field select { border:1px solid var(--fl-color-border); border-radius: var(--fl-radius-lg); padding: var(--fl-space-2) var(--fl-space-3); font-size: var(--fl-font-input); min-height: var(--fl-touch-target); outline:none; }
.fl-exp-field input:focus, .fl-exp-field select:focus { border-color: var(--fl-color-brand); box-shadow: var(--fl-shadow-focus); }
.fl-exp-btn { background: var(--fl-color-brand); color: var(--fl-color-brand-contrast); border:none; border-radius: var(--fl-radius-lg); padding: var(--fl-space-2) var(--fl-space-4); min-height: var(--fl-touch-target); cursor:pointer; font-size: var(--fl-font-md); }
.fl-exp-btn:disabled { opacity:.6; cursor:not-allowed; }
.fl-exp-table-wrap { overflow-x:auto; max-width:100%; border:1px solid var(--fl-color-border); border-radius: var(--fl-radius-xl); background: var(--fl-color-surface); }
.fl-exp table { width:100%; border-collapse:collapse; font-size: var(--fl-font-sm); }
.fl-exp th, .fl-exp td { text-align:left; padding: var(--fl-space-2) var(--fl-space-3); border-bottom:1px solid var(--fl-color-border-subtle); }
.fl-exp th { color: var(--fl-color-text-secondary); font-weight: var(--fl-font-weight-medium); background: var(--fl-color-surface-subtle); white-space: nowrap; }
.fl-exp .status { font-size: var(--fl-font-xs); padding:2px var(--fl-space-2); border-radius: var(--fl-radius-pill); background: var(--fl-color-neutral-100); color: var(--fl-color-text-secondary); }
.fl-exp .status.PENDING { background: var(--fl-color-warning-soft); color: var(--fl-color-warning); }
.fl-exp .status.APPROVED { background: var(--fl-color-success-soft); color: var(--fl-color-success); }
.fl-exp .status.REJECTED { background: var(--fl-color-danger-soft); color: var(--fl-color-danger); }
.fl-exp .err { color: var(--fl-color-danger); font-size: var(--fl-font-sm); margin-top: var(--fl-space-2); }
.fl-exp .ok { color: var(--fl-color-success); font-size: var(--fl-font-sm); margin-top: var(--fl-space-2); }
.fl-exp-empty { text-align:center; color: var(--fl-color-text-muted); padding: var(--fl-space-6) var(--fl-space-4); }
.fl-exp-pager { display:flex; justify-content:flex-end; align-items:center; gap: var(--fl-space-2); margin-top: var(--fl-space-3); font-size: var(--fl-font-sm); color: var(--fl-color-text-secondary); flex-wrap: wrap; }
.fl-exp-pager button { border:1px solid var(--fl-color-border); background: var(--fl-color-surface); border-radius: var(--fl-radius-lg); padding: var(--fl-space-1) var(--fl-space-3); min-height: var(--fl-touch-target); cursor:pointer; font-size: var(--fl-font-sm); }
.fl-exp-pager button:disabled { opacity:.5; cursor:not-allowed; }
@media (max-width: 767px) {
  .fl-exp-stats { grid-template-columns: 1fr; }
  .fl-exp-org-grid { grid-template-columns: repeat(2, minmax(0,1fr)); }
  .fl-exp { padding-bottom: calc(var(--fl-space-6) + var(--fl-safe-bottom)); }
}
@media (min-width: 768px) and (max-width: 1023px) {
  .fl-exp-org-grid { grid-template-columns: repeat(3, minmax(0,1fr)); }
}
`

function injectStyle() {
  if (!document.getElementById(DESIGN_STYLE_ID)) {
    const design = document.createElement('style')
    design.id = DESIGN_STYLE_ID
    design.textContent = designStyles
    document.head.appendChild(design)
  }
  if (document.getElementById(STYLE_ID)) {
    return
  }
  const style = document.createElement('style')
  style.id = STYLE_ID
  style.textContent = STYLES
  document.head.appendChild(style)
}

const statusText = {
  PENDING: '审批中',
  APPROVED: '已通过',
  REJECTED: '已驳回'
}

// 费用类型枚举 → 中文标签，与提交表单下拉保持一致，避免列表出现 MEAL/TRAVEL 等原始码值
const categoryText = {
  TRAVEL: '差旅',
  MEAL: '餐饮',
  EQUIPMENT: '设备',
  MEETING: '会议'
}

const approverSourceText = {
  MANAGER: '直属上级',
  TENANT_ADMIN: '租户管理员（回退）',
  HR_ADMIN: 'HR 管理员（回退）'
}

function money(value) {
  return Number(value || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

export function mount(el, props) {
  injectStyle()
  const state = reactive({
    reports: [],
    summary: { count: 0, pending: 0, totalAmount: 0 },
    employee: null,
    employeeLoading: true,
    employeeError: '',
    form: { amount: '', category: 'TRAVEL' },
    loading: false,
    submitting: false,
    authExpired: false,
    pager: { page: 1, size: 20, total: 0, pages: 1 },
    error: '',
    message: ''
  })

  const canSubmit = computed(() =>
    Boolean(state.employee && state.employee.canSubmit && !state.authExpired))

  async function request(path, options = {}) {
    const response = await fetch(`${props.apiBase}${withApiVersion(path)}`, {
      method: options.method || 'GET',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${props.token}`
      },
      body: options.body ? JSON.stringify(options.body) : undefined
    })
    const payload = await response.json().catch(() => null)
    if (!response.ok) {
      if (response.status === 401 || payload?.code === 'FL100401') {
        // 令牌过期/版本失效：收起提交入口并通知壳层清理会话
        state.authExpired = true
        state.employee = null
        props.onAuthError?.()
      }
      throw new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
    }
    return payload.data
  }

  async function loadEmployee() {
    state.employeeLoading = true
    state.employeeError = ''
    try {
      state.employee = await request('/api/expense/employee/me')
    } catch (e) {
      state.employee = null
      state.employeeError = e.message
    } finally {
      state.employeeLoading = false
    }
  }

  async function loadReports() {
    state.loading = true
    state.error = ''
    try {
      // 分页参数必传：服务端默认首页 20 条、上限 100，列表不再一次拉全表
      const [page, summary] = await Promise.all([
        request(`/api/expense/reports?page=${state.pager.page}&size=${state.pager.size}`),
        request('/api/expense/summary')
      ])
      state.reports = page.items || []
      state.pager.total = page.total || 0
      state.pager.pages = page.pages || 1
      state.pager.page = page.page || state.pager.page
      state.pager.size = page.size || state.pager.size
      state.summary = summary
    } catch (e) {
      state.error = e.message
    } finally {
      state.loading = false
    }
  }

  async function gotoPage(page) {
    if (page < 1 || page > state.pager.pages || page === state.pager.page) {
      return
    }
    state.pager.page = page
    await loadReports()
  }

  async function load() {
    await Promise.all([loadEmployee(), loadReports()])
  }

  async function submit() {
    state.message = ''
    state.error = ''
    if (!canSubmit.value) {
      state.error = state.employee?.blockedReason || '当前账号无法提交报销，请联系 HR 或管理员'
      return
    }
    if (!state.form.amount || Number(state.form.amount) <= 0) {
      state.error = '请输入大于 0 的金额'
      return
    }
    state.submitting = true
    try {
      await request('/api/expense/reports', {
        method: 'POST',
        body: {
          amount: Number(state.form.amount),
          currency: 'CNY',
          category: state.form.category
        }
      })
      state.form.amount = ''
      state.message = '报销单已提交，组织信息与审批人已自动带出'
      await load()
    } catch (e) {
      state.error = e.message
    } finally {
      state.submitting = false
    }
  }

  const App = {
    setup() {
      onMounted(load)
      return { state, submit, gotoPage, money, statusText, categoryText, approverSourceText, canSubmit, props }
    },
    template: `
      <div class="fl-exp">
        <div class="fl-exp-head">
          <h2>费用报销</h2>
          <span class="fl-exp-tag">{{ props.tenantName }}</span>
        </div>
        <div class="fl-exp-stats">
          <div class="fl-exp-stat"><span>单据总数</span><strong>{{ state.summary.count }}</strong></div>
          <div class="fl-exp-stat"><span>审批中</span><strong>{{ state.summary.pending }}</strong></div>
          <div class="fl-exp-stat"><span>累计金额（CNY）</span><strong>{{ money(state.summary.totalAmount) }}</strong></div>
        </div>

        <div class="fl-exp-org" v-if="state.employee">
          <div class="fl-exp-org-head">
            <strong>组织信息</strong>
            <span>来自丰麟云人力·组织人事，自动带出且不可手工修改</span>
          </div>
          <div class="fl-exp-org-grid">
            <div class="fl-exp-org-item"><span>申请人</span><b>{{ state.employee.name }}</b></div>
            <div class="fl-exp-org-item"><span>部门</span><b>{{ state.employee.departmentName || '—' }}</b></div>
            <div class="fl-exp-org-item"><span>成本中心</span><b>{{ state.employee.costCenter || '—' }}</b></div>
            <div class="fl-exp-org-item"><span>直属上级</span><b>{{ state.employee.managerName || '—' }}</b></div>
            <div class="fl-exp-org-item"><span>审批人</span><b>{{ state.employee.approverName || '未找到' }}</b></div>
            <div class="fl-exp-org-item"><span>审批路由</span><b>{{ approverSourceText[state.employee.approverSource] || '—' }}</b></div>
            <div class="fl-exp-org-item"><span>在职状态</span><b>{{ state.employee.status }}</b></div>
            <div class="fl-exp-org-item"><span>工号</span><b>{{ state.employee.employeeNo || '—' }}</b></div>
          </div>
        </div>
        <div class="fl-exp-blocked" v-if="state.authExpired">
          登录态已失效（令牌过期或版本失效），本地会话已清理，报销提交入口已收起，请返回工作台重新登录。
        </div>
        <div class="fl-exp-blocked" v-if="state.employee && !state.employee.canSubmit">
          {{ state.employee.blockedReason || '当前账号无法提交报销' }}
        </div>
        <div class="err" v-if="state.employeeError">组织信息加载失败：{{ state.employeeError }}</div>

        <div class="fl-exp-form" v-if="canSubmit">
          <div class="fl-exp-field">
            <label>金额</label>
            <input v-model="state.form.amount" type="number" min="0" step="0.01" placeholder="0.00" />
          </div>
          <div class="fl-exp-field">
            <label>费用类型</label>
            <select v-model="state.form.category">
              <option value="TRAVEL">差旅</option>
              <option value="MEAL">餐饮</option>
              <option value="EQUIPMENT">设备</option>
              <option value="MEETING">会议</option>
            </select>
          </div>
          <button class="fl-exp-btn" :disabled="state.submitting" @click="submit">
            {{ state.submitting ? '提交中…' : '提交报销' }}
          </button>
        </div>
        <div class="err" v-if="state.error">{{ state.error }}</div>
        <div class="ok" v-if="state.message">{{ state.message }}</div>
        <div class="fl-exp-table-wrap" style="margin-top:16px;">
          <table>
            <thead>
              <tr><th>单号</th><th>申请人</th><th>类型</th><th>金额</th><th>状态</th></tr>
            </thead>
            <tbody>
              <tr v-for="r in state.reports" :key="r.id">
                <td>{{ r.reportNo }}</td>
                <td>{{ r.applicant }}</td>
                <td>{{ categoryText[r.category] || r.category }}</td>
                <td>{{ money(r.amount) }} {{ r.currency }}</td>
                <td><span class="status" :class="r.status">{{ statusText[r.status] || r.status }}</span></td>
              </tr>
              <tr v-if="!state.reports.length">
                <td colspan="5" class="fl-exp-empty">
                  {{ state.loading ? '加载中…' : '当前租户暂无报销单' }}
                </td>
              </tr>
            </tbody>
          </table>
          <div class="fl-exp-pager">
            <span>共 {{ state.pager.total }} 条 · 第 {{ state.pager.page }}/{{ state.pager.pages }} 页</span>
            <button :disabled="state.pager.page <= 1" @click="gotoPage(state.pager.page - 1)">上一页</button>
            <button :disabled="state.pager.page >= state.pager.pages"
                    @click="gotoPage(state.pager.page + 1)">下一页</button>
          </div>
        </div>
      </div>
    `
  }

  const app = createApp(App)
  app.mount(el)
  currentApp = app
  return app
}

export function unmount() {
  if (currentApp) {
    currentApp.unmount()
    currentApp = null
  }
}
