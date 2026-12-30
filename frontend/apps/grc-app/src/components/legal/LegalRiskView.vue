<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import RecordDialog from '../RecordDialog.vue'
import PermissionNote from '../PermissionNote.vue'
import { GRC_PERMISSIONS, LEGAL_RISK_STATUSES, RISK_LEVELS } from '../../constants'
import { legalCreateState, missingPermissionNotes } from '../../permissions'
import { dateText, integer } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast, userName } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', level: 'ALL', status: 'ALL' })
const creating = ref(false)

const createState = computed(() => legalCreateState({ permissionSet: props.permissionSet, label: '法律风险' }))
const writeNote = computed(() => missingPermissionNotes(props.permissionSet, [GRC_PERMISSIONS.LEGAL_WRITE]))

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.level !== 'ALL' && item.level !== filters.level) return false
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (!keyword) return true
    return `${item.riskNo} ${item.title} ${item.category} ${item.department} ${item.owner} ${item.mitigation}`
      .toLowerCase()
      .includes(keyword)
  })
})

const stats = computed(() => ({
  total: list.items.length,
  critical: list.items.filter(item => item.level === 'CRITICAL').length,
  high: list.items.filter(item => item.level === 'HIGH').length,
  open: list.items.filter(item => item.status === 'OPEN').length,
  mitigated: list.items.filter(item => ['MITIGATED', 'CLOSED'].includes(item.status)).length
}))

const categories = ['合同履约', '劳动用工', '知识产权', '数据合规', '外部资源', '商业合规']
const departments = ['法务部', '智能制造事业部', '信息技术中心', '采购中心', '人力资源部', '品牌市场部', '供应链管理部']
const scaleOptions = [1, 2, 3, 4, 5].map(value => ({ value, label: `${value} 级` }))

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.legalRisks()
  } catch (e) {
    list.error = e.message || '法律风险台账加载失败'
  } finally {
    list.loading = false
  }
}

async function submitCreate(payload) {
  await client.createLegalRisk({
    ...payload,
    probability: Number(payload.probability),
    impact: Number(payload.impact),
    owner: payload.owner || userName || '王敏'
  })
  creating.value = false
  showToast('法律风险已登记，请按期跟踪缓释措施')
  await load()
}

function levelTone(level) {
  return level === 'CRITICAL' ? 'danger' : RISK_LEVELS.find(item => item.value === level)?.tone || 'gray'
}

function statusTone(status) {
  return LEGAL_RISK_STATUSES.find(item => item.value === status)?.tone || 'gray'
}

function trendText(trend) {
  return trend === 'UP' ? '↑ 上升' : trend === 'DOWN' ? '↓ 下降' : '→ 持平'
}

onMounted(load)
</script>

<template>
  <div>
    <PermissionNote :notes="writeNote" suffix="风险登记入口已禁用，风险台账仍可查看。" />

    <div class="grc-stat-grid five">
      <div class="grc-stat"><span class="grc-stat-label">风险总数</span><div class="grc-stat-value">{{ integer(stats.total) }}</div><div class="grc-stat-foot"><span>含已关闭</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">重大风险</span><div class="grc-stat-value">{{ integer(stats.critical) }}</div><div class="grc-stat-foot"><span class="grc-danger-text">需管理层关注</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">高风险</span><div class="grc-stat-value">{{ integer(stats.high) }}</div><div class="grc-stat-foot"><span>法务牵头缓释</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">待处置</span><div class="grc-stat-value">{{ integer(stats.open) }}</div><div class="grc-stat-foot"><span>未启动缓释</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已缓释 / 关闭</span><div class="grc-stat-value">{{ integer(stats.mitigated) }}</div><div class="grc-stat-foot"><span>措施已验证</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="编号、风险、部门、责任人或缓释措施" aria-label="法律风险关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">风险等级</span>
          <select v-model="filters.level" class="grc-select" aria-label="法律风险等级">
            <option value="ALL">全部等级</option>
            <option v-for="item in RISK_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">处置状态</span>
          <select v-model="filters.status" class="grc-select" aria-label="法律风险状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in LEGAL_RISK_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button
          class="grc-btn primary"
          type="button"
          :disabled="!createState.visible || !createState.allowed"
          :title="createState.reason"
          @click="creating = true"
        >
          登记法律风险
        </button>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 项</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载法律风险台账…" />
    <StatusState v-else-if="list.error" state="error" title="法律风险台账加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的法律风险" description="调整等级、状态或关键词筛选后重试。" />
    <div v-else class="grc-table-wrap">
      <table class="grc-table is-wider" aria-label="法律风险台账">
        <thead>
          <tr>
            <th>风险事项</th>
            <th style="width: 90px;">类别</th>
            <th style="width: 110px;">责任部门</th>
            <th style="width: 88px;">可能性 × 影响</th>
            <th style="width: 82px;">等级</th>
            <th style="width: 82px;">状态</th>
            <th style="width: 72px;">责任人</th>
            <th style="width: 96px;">计划完成</th>
            <th style="width: 66px;">趋势</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="item.id">
            <td>
              <div class="grc-cell-main">
                <strong>{{ item.title }}</strong>
                <span class="grc-cell-sub">{{ item.riskNo }} · {{ item.source }}<template v-if="item.linkedCaseNo"> · 关联 {{ item.linkedCaseNo }}</template></span>
                <span class="grc-cell-sub">缓释措施：{{ item.mitigation || '待补充' }}</span>
              </div>
            </td>
            <td>{{ item.category }}</td>
            <td>{{ item.department }}</td>
            <td class="grc-num">{{ item.probability }} × {{ item.impact }} = {{ item.score }}</td>
            <td><StatusBadge :label="item.levelLabel" :tone="levelTone(item.level)" /></td>
            <td><StatusBadge :label="item.statusLabel" :tone="statusTone(item.status)" /></td>
            <td>{{ item.owner }}</td>
            <td>{{ dateText(item.dueDate) }}</td>
            <td :class="item.trend === 'UP' ? 'grc-trend-up' : item.trend === 'DOWN' ? 'grc-trend-down' : 'grc-muted'">{{ trendText(item.trend) }}</td>
          </tr>
        </tbody>
      </table>
    </div>

    <RecordDialog
      v-if="creating"
      title="登记法律风险"
      description="按可能性与影响评估风险等级，登记后纳入法务季度跟踪。"
      :fields="[
        { key: 'title', label: '风险标题', required: true, wide: true, placeholder: '描述风险事件与可能后果' },
        { key: 'category', label: '风险类别', type: 'select', options: categories.map(item => ({ value: item, label: item })) },
        { key: 'department', label: '责任部门', type: 'select', options: departments.map(item => ({ value: item, label: item })) },
        { key: 'owner', label: '责任人', value: userName || '王敏' },
        { key: 'probability', label: '发生可能性', type: 'select', value: 3, options: scaleOptions },
        { key: 'impact', label: '影响程度', type: 'select', value: 3, options: scaleOptions },
        { key: 'dueDate', label: '计划完成日期', type: 'date' },
        { key: 'mitigation', label: '缓释措施', type: 'textarea', placeholder: '明确措施、责任人与验证方式' }
      ]"
      submit-text="登记风险"
      :submit-handler="submitCreate"
      @close="creating = false"
      @submitted="creating = false"
    />
  </div>
</template>
