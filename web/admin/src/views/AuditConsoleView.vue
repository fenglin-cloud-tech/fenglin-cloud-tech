<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { session, logout } from '../store'

const router = useRouter()
const anchors = ref([])
const reports = ref([])
const page = ref({ items: [], total: 0 })
const filters = ref({ keyword: '', action: '', result: '' })
const anchorDate = ref('')
const error = ref('')
const notice = ref('')

async function load() {
  error.value = ''
  try {
    const [anchorList, pageData] = await Promise.all([
      api.auditAnchors(session.token),
      api.consoleAuditSearch(session.token, { size: 30 })
    ])
    anchors.value = anchorList
    page.value = pageData
  } catch (e) {
    error.value = e.message
  }
}

async function search() {
  error.value = ''
  try {
    page.value = await api.consoleAuditSearch(session.token, { ...filters.value, size: 100 })
  } catch (e) {
    error.value = e.message
  }
}

async function verify() {
  error.value = ''
  notice.value = ''
  try {
    reports.value = await api.verifyAnchors(session.token)
    const failed = reports.value.filter(r => !r.anchorMatched)
    notice.value = failed.length
      ? `发现 ${failed.length} 条锚定比对失败，请立即排查篡改风险`
      : `共校验 ${reports.value.length} 条锚定，全部通过`
  } catch (e) {
    error.value = e.message
  }
}

async function runAnchor() {
  error.value = ''
  notice.value = ''
  try {
    const created = await api.runAnchor(session.token, anchorDate.value || undefined)
    notice.value = `已生成 ${created.length} 条锚定记录`
    await load()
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
      <div class="brand">丰麟云枢 · 审计查询控制台</div>
      <div class="who">
        <span>{{ session.user?.displayName }}</span>
        <router-link to="/dashboard" style="color: #9fc3dd; font-size: 13px;">返回概览</router-link>
        <button class="btn ghost" @click="signOut">退出</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1 style="font-size: 22px;">审计查询</h1>
          <p class="muted" style="font-size: 13px; margin-top: 8px;">
            仅审计管理员（SECURITY_AUDITOR）可访问。可检索、导出与校验锚定；无任何业务写权限，也不能变更授权或策略。
          </p>
        </div>
        <span class="pill">SECURITY_AUDITOR</span>
      </div>

      <div class="error">{{ error }}</div>
      <div v-if="notice" class="pill" style="margin-bottom: 12px;">{{ notice }}</div>

      <div class="card">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px;">
          <h2 style="font-size: 16px;">日终锚定</h2>
          <div style="display: flex; gap: 8px;">
            <input v-model="anchorDate" placeholder="锚定日期 YYYY-MM-DD（留空=今天）" />
            <button class="btn ghost" @click="runAnchor">补采锚定</button>
            <button class="btn primary" @click="verify">校验全部锚定</button>
          </div>
        </div>
        <table>
          <thead><tr><th>作用域</th><th>区间</th><th>链尾哈希</th><th>算法</th><th>日期</th></tr></thead>
          <tbody>
            <tr v-for="a in anchors" :key="a.id">
              <td>{{ a.scope }}</td>
              <td>{{ a.fromSeq }} – {{ a.toSeq }}</td>
              <td class="muted" style="font-size: 11px;">{{ a.lastHash?.slice(0, 24) }}…</td>
              <td>{{ a.algorithm }}</td>
              <td>{{ a.anchorDate }}</td>
            </tr>
            <tr v-if="!anchors.length">
              <td colspan="5" class="muted" style="text-align: center; padding: 20px;">暂无锚定记录</td>
            </tr>
          </tbody>
        </table>
        <ul v-if="reports.length" style="margin-top: 12px; font-size: 12px;" class="muted">
          <li v-for="r in reports" :key="r.anchorId">
            {{ r.scope }} 区间 {{ r.fromSeq }}–{{ r.toSeq }}：
            {{ r.anchorMatched ? '通过' : '失败（' + r.reason + '）' }}
          </li>
        </ul>
      </div>

      <div class="card">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px;">
          <h2 style="font-size: 16px;">审计检索</h2>
          <button class="btn ghost" @click="search">检索</button>
        </div>
        <div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; margin-bottom: 12px;">
          <input v-model="filters.keyword" placeholder="关键字（详情/对象/请求号）" />
          <input v-model="filters.action" placeholder="动作，如 PAY_PAYSLIP_ISSUE" />
          <select v-model="filters.result">
            <option value="">全部结果</option>
            <option value="SUCCESS">SUCCESS</option>
            <option value="FAILURE">FAILURE</option>
          </select>
        </div>
        <p class="muted" style="font-size: 12px; margin-bottom: 10px;">共 {{ page.total }} 条</p>
        <table>
          <thead><tr><th>时间</th><th>操作人</th><th>动作</th><th>对象</th><th>结果</th><th>租户</th></tr></thead>
          <tbody>
            <tr v-for="e in page.items" :key="e.id">
              <td>{{ e.occurredAt?.replace('T', ' ').slice(0, 19) }}</td>
              <td>{{ e.actorName || '—' }}</td>
              <td>{{ e.action }}</td>
              <td>{{ e.objectType }} {{ e.objectId || '' }}</td>
              <td><span class="pill" :class="{ red: e.result !== 'SUCCESS', gray: e.result === 'SUCCESS' }">{{ e.result }}</span></td>
              <td>{{ e.tenantId || '—' }}</td>
            </tr>
            <tr v-if="!page.items.length">
              <td colspan="6" class="muted" style="text-align: center; padding: 20px;">暂无审计事件</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>
