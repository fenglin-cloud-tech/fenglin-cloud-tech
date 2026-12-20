<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { session, logout } from '../store'

const router = useRouter()
const tenants = ref([])
const auditPage = ref({ items: [], total: 0 })
const filters = ref({ keyword: '', action: '', result: '', from: '', to: '' })
const searching = ref(false)
const summary = ref({ total: 0, failures: 0 })
const error = ref('')
const loading = ref(true)
const entry = ref({ entries: [], roles: [] })
const consoleLinks = {
  users: { label: '用户与授权', path: '/console/users', role: 'SYSTEM_ADMIN' },
  security: { label: '密钥与策略', path: '/console/security', role: 'SECURITY_ADMIN' },
  audit: { label: '审计查询', path: '/console/audit', role: 'SECURITY_AUDITOR' }
}
const workbenchUrl = `${location.protocol}//${location.hostname}:5173`

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [tenantList, page, summaryData] = await Promise.all([
      api.tenants(session.token),
      api.auditSearch(session.token, { size: 30 }),
      api.auditSummary(session.token)
    ])
    tenants.value = tenantList
    auditPage.value = page
    summary.value = summaryData
    try {
      entry.value = await api.consoleEntry(session.token)
    } catch {
      entry.value = { entries: [], roles: [] }
    }
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function searchAudit() {
  searching.value = true
  error.value = ''
  try {
    auditPage.value = await api.auditSearch(session.token, { ...filters.value, size: 100 })
  } catch (e) {
    error.value = e.message
  } finally {
    searching.value = false
  }
}

async function exportAudit() {
  error.value = ''
  try {
    const blob = await api.auditExport(session.token, filters.value)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `audit-export-${new Date().toISOString().slice(0, 19).replace(/[:T]/g, '-')}.csv`
    link.click()
    URL.revokeObjectURL(url)
  } catch (e) {
    error.value = e.message
  }
}

function signOut() {
  logout()
  router.push('/login')
}

onMounted(load)
</script>

<template>
  <div>
    <header class="topbar">
      <div class="brand">丰麟云枢 · 运营管理端</div>
      <div class="who">
        <span>{{ session.user?.displayName }}</span>
        <a :href="workbenchUrl" style="color: #9fc3dd; font-size: 13px;">用户端</a>
        <button class="btn ghost" @click="signOut">退出</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1 style="font-size: 22px;">平台运营概览</h1>
          <p class="muted" style="margin-top: 8px; font-size: 13px;">
            数据来自租户中心与审计中心，经管理端网关（8090）访问，用户端网关不暴露 /api/admin。
          </p>
        </div>
        <span class="pill">只读演示</span>
      </div>

      <div class="error" style="margin-bottom: 10px;">{{ error }}</div>

      <div class="stats">
        <div class="stat"><span class="muted" style="font-size: 12px;">租户数</span><div class="num">{{ tenants.length }}</div></div>
        <div class="stat"><span class="muted" style="font-size: 12px;">审计事件</span><div class="num">{{ summary.total }}</div></div>
        <div class="stat"><span class="muted" style="font-size: 12px;">失败事件</span><div class="num">{{ summary.failures }}</div></div>
      </div>

      <div class="card">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px;">
          <h2 style="font-size: 16px;">三员控制台入口</h2>
          <span class="pill">职责分离</span>
        </div>
        <p class="muted" style="font-size: 12px; margin-bottom: 12px;">
          当前角色：{{ (entry.roles || []).join('、') || '—' }}。入口按权限点返回，三个控制台互不越权；
          同一账号若同时具备授权变更与审计权限，登录阶段即被拒绝。
        </p>
        <div style="display: flex; gap: 10px; flex-wrap: wrap;">
          <router-link
            v-for="key in entry.entries"
            :key="key"
            :to="consoleLinks[key].path"
            class="btn ghost"
            style="text-decoration: none;">
            {{ consoleLinks[key].label }}（{{ consoleLinks[key].role }}）
          </router-link>
          <span v-if="!(entry.entries || []).length" class="muted" style="font-size: 12px;">
            当前账号没有三员控制台入口；如需操作请由系统管理员授予对应角色。
          </span>
        </div>
      </div>

      <div class="card">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px;">
          <h2 style="font-size: 16px;">订阅计费控制台</h2>
          <span class="pill">fl-mid-billing · 8100</span>
        </div>
        <p class="muted" style="font-size: 12px; margin-bottom: 12px;">
          套餐版本、订阅生命周期、用量配额、账单收款、订阅发票与开通编排统一入口；
          后台未就绪时可通过 <code>?mock=1</code> 使用本地演示数据。
        </p>
        <div style="display: flex; gap: 10px; flex-wrap: wrap;">
          <router-link to="/billing/plans" class="btn" style="text-decoration: none;">套餐与版本</router-link>
          <router-link to="/billing/subscriptions" class="btn" style="text-decoration: none;">订阅管理</router-link>
          <router-link to="/billing/usage" class="btn" style="text-decoration: none;">用量与配额</router-link>
          <router-link to="/billing/bills" class="btn" style="text-decoration: none;">账单与收款</router-link>
          <router-link to="/billing/invoices" class="btn" style="text-decoration: none;">发票</router-link>
          <router-link to="/billing/provisioning" class="btn" style="text-decoration: none;">开通审批队列</router-link>
        </div>
      </div>

      <div class="card">
        <h2 style="font-size: 16px; margin-bottom: 14px;">租户清单</h2>
        <table>
          <thead>
            <tr><th>租户编码</th><th>租户名称</th><th>套餐</th><th>隔离等级</th><th>席位数</th><th>状态</th></tr>
          </thead>
          <tbody>
            <tr v-for="t in tenants" :key="t.tenantId">
              <td>{{ t.tenantCode }}</td>
              <td>{{ t.tenantName }}</td>
              <td>{{ t.planCode }}</td>
              <td>L{{ t.isolationLevel }}</td>
              <td>{{ t.seatQuota }}</td>
              <td><span class="pill">{{ t.status }}</span></td>
            </tr>
            <tr v-if="!tenants.length && !loading">
              <td colspan="6" class="muted" style="text-align: center; padding: 22px;">暂无数据</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="card">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px;">
          <h2 style="font-size: 16px;">审计检索与导出</h2>
          <div style="display: flex; gap: 8px;">
            <button class="btn ghost" :disabled="searching" @click="searchAudit">
              {{ searching ? '检索中…' : '检索' }}
            </button>
            <button class="btn ghost" @click="exportAudit">导出 CSV</button>
          </div>
        </div>
        <div style="display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 10px; margin-bottom: 14px;">
          <input v-model="filters.keyword" placeholder="关键字（详情/对象/请求号）" />
          <input v-model="filters.action" placeholder="动作，如 OAC_ANNOUNCEMENT_PUBLISH" />
          <select v-model="filters.result">
            <option value="">全部结果</option>
            <option value="SUCCESS">SUCCESS</option>
            <option value="FAILURE">FAILURE</option>
          </select>
          <input v-model="filters.from" placeholder="起始（ISO8601）" />
          <input v-model="filters.to" placeholder="结束（ISO8601）" />
        </div>
        <p class="muted" style="font-size: 12px; margin-bottom: 10px;">
          共 {{ auditPage.total }} 条；当前展示 {{ auditPage.items.length }} 条。导出含前序哈希与记录哈希列，可直接作为审计证据。
        </p>
        <table>
          <thead>
            <tr><th>时间</th><th>操作人</th><th>动作</th><th>对象</th><th>结果</th><th>租户</th><th>requestId</th></tr>
          </thead>
          <tbody>
            <tr v-for="e in auditPage.items" :key="e.id">
              <td>{{ e.occurredAt?.replace('T', ' ').slice(0, 19) }}</td>
              <td>{{ e.actorName || '—' }}</td>
              <td>{{ e.action }}</td>
              <td>{{ e.objectType }} {{ e.objectId || '' }}</td>
              <td>
                <span class="pill" :class="{ red: e.result !== 'SUCCESS', gray: e.result === 'SUCCESS' }">
                  {{ e.result }}
                </span>
              </td>
              <td>{{ e.tenantId || '—' }}</td>
              <td class="muted" style="font-size: 11px;">{{ e.requestId?.slice(0, 12) }}</td>
            </tr>
            <tr v-if="!auditPage.items.length && !loading">
              <td colspan="7" class="muted" style="text-align: center; padding: 22px;">暂无审计事件</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>
