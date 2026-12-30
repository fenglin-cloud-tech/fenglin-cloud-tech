<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { ABC_CLASSES, POLICY_TYPES, SERVICE_LEVELS } from '../../constants'
import { percent, quantity, timeText } from '../../format'

const props = defineProps({
  policies: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, filters: {} }) },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'update', 'retry'])

const filters = reactive({
  keyword: props.policies.filters?.keyword || '',
  abcClass: props.policies.filters?.abcClass || 'ALL'
})

const editOpen = ref(false)
const formError = ref('')
const current = ref(null)

const form = reactive({
  policy: 'MIN_MAX',
  safetyStock: 0,
  serviceLevel: 0.95,
  leadDays: 0,
  maxStock: 0,
  reviewCycleDays: 7
})

const canWrite = computed(() => Boolean(props.permissionSet?.has('scm:replenish:write')))
const summary = computed(() => props.policies.summary || {})
const policyLabel = value => POLICY_TYPES.find(item => item.value === value)?.label || value

const riskMeta = {
  CRITICAL: { label: '低于安全库存', tone: 'danger' },
  HIGH: { label: '低于再订货点', tone: 'warn' },
  MEDIUM: { label: '覆盖不足 14 天', tone: 'info' },
  NORMAL: { label: '正常', tone: 'ok' }
}

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.abcClass = 'ALL'
  emit('search', { ...filters })
}

function openEdit(policy) {
  formError.value = ''
  current.value = policy
  Object.assign(form, {
    policy: policy.policy,
    safetyStock: Number(policy.safetyStock || 0),
    serviceLevel: Number(policy.serviceLevel || 0.95),
    leadDays: Number(policy.leadDays || 0),
    maxStock: Number(policy.maxStock || 0),
    reviewCycleDays: Number(policy.reviewCycleDays || 7)
  })
  editOpen.value = true
}

function submitEdit() {
  formError.value = ''
  if (!(Number(form.safetyStock) >= 0)) {
    formError.value = '安全库存不能为负'
    return
  }
  if (!(Number(form.serviceLevel) > 0 && Number(form.serviceLevel) < 1)) {
    formError.value = '服务水平需在 0 与 1 之间'
    return
  }
  emit('update', current.value, { ...form })
  editOpen.value = false
}

defineExpose({ submitEdit })
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">策略条目</span>
        <strong class="scm-stat-value">{{ summary.total || 0 }}</strong>
        <div class="scm-stat-foot"><span>覆盖 A / B / C 类物料</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">低于安全库存</span>
        <strong class="scm-stat-value scm-danger-text">{{ summary.critical || 0 }}</strong>
        <div class="scm-stat-foot"><span>需立即补货</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">低于再订货点</span>
        <strong class="scm-stat-value scm-warn-text">{{ summary.high || 0 }}</strong>
        <div class="scm-stat-foot"><span>建议纳入下批补货</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">平均服务水平</span>
        <strong class="scm-stat-value">{{ percent(summary.avgServiceLevel) }}</strong>
        <div class="scm-stat-foot"><span>按物料策略加权平均</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">安全库存合计</span>
        <strong class="scm-stat-value">{{ quantity(summary.safetyStockValue) }}</strong>
        <div class="scm-stat-foot"><span>按计量单位混合汇总</span><span class="scm-muted">仅参考</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="安全库存与服务水平维护已按权限收起"
      description="当前角色可查看库存策略与风险，以下操作入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="物料编码 / 名称 / 仓库" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">ABC 分类</span>
          <select v-model="filters.abcClass" class="scm-select">
            <option value="ALL">全部</option>
            <option v-for="item in ABC_CLASSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
        <button class="scm-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="scm-toolbar-right">
        <span class="scm-muted" style="font-size: 11.5px;">再订货点 = 日均需求 × 提前期 + 安全库存</span>
        <button class="scm-btn" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>

    <StatusState v-if="policies.loading" state="loading" title="正在加载库存策略…" />
    <StatusState v-else-if="policies.error" state="error" title="库存策略加载失败" :description="policies.error" @retry="emit('retry')" />
    <StatusState v-else-if="!policies.items.length" state="empty" title="暂无库存策略" description="为物料配置安全库存与服务水平后，系统才能给出补货建议。" />

    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>物料</th>
              <th>仓库</th>
              <th>ABC</th>
              <th>补货策略</th>
              <th class="scm-cell-amount">安全库存</th>
              <th class="scm-cell-amount">服务水平</th>
              <th class="scm-cell-amount">提前期</th>
              <th class="scm-cell-amount">再订货点</th>
              <th class="scm-cell-amount">可用 / 缺口</th>
              <th class="scm-cell-amount">可覆盖</th>
              <th>风险</th>
              <th class="scm-actions-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in policies.items" :key="item.id">
              <td>
                <div class="scm-cell-main">
                  <strong>{{ item.materialName }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }}</span>
                </div>
              </td>
              <td>{{ item.warehouseName }}</td>
              <td>{{ item.abcClass }}</td>
              <td><StatusBadge kind="policy" :value="item.policy" /></td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.safetyStock) }} {{ item.unit }}</td>
              <td class="scm-cell-amount scm-num">{{ percent(item.serviceLevel) }}</td>
              <td class="scm-cell-amount scm-num">{{ item.leadDays }} 天</td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.reorderPoint) }}</td>
              <td class="scm-cell-amount">
                <div class="scm-cell-main">
                  <span class="scm-num">{{ quantity(item.available) }}</span>
                  <span class="scm-cell-sub scm-num" :class="{ 'scm-danger-text': Number(item.gap) < 0 }">缺口 {{ quantity(item.gap) }}</span>
                </div>
              </td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.coverageDays) }} 天</td>
              <td><span class="scm-badge" :class="riskMeta[item.risk]?.tone || 'gray'">{{ riskMeta[item.risk]?.label || item.risk }}</span></td>
              <td class="scm-actions-cell">
                <button
                  class="scm-btn small"
                  type="button"
                  :disabled="!canWrite"
                  :title="canWrite ? '' : '缺少权限 scm:replenish:write'"
                  @click="openEdit(item)"
                >
                  调整策略
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :total="policies.total"
        :page="policies.page"
        :size="policies.size"
        @change="page => emit('page-change', page)"
        @size-change="size => emit('size-change', size)"
      />
    </template>

    <div v-if="editOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="调整库存策略">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div>
            <h2>调整库存策略 · {{ current?.materialName }}</h2>
            <p>{{ current?.warehouseName }} · 最近更新 {{ timeText(current?.updatedAt) }} · {{ current?.updatedBy }}</p>
          </div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="editOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="formError" class="scm-dialog-error" role="alert">{{ formError }}</p>
          <div class="scm-form-grid">
            <label class="scm-field">
              <span class="scm-field-label">补货策略</span>
              <select v-model="form.policy" class="scm-select">
                <option v-for="item in POLICY_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label">服务水平</span>
              <select v-model.number="form.serviceLevel" class="scm-select">
                <option v-for="item in SERVICE_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label">安全库存 ({{ current?.unit }})</span>
              <input v-model.number="form.safetyStock" class="scm-input" type="number" min="0" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">提前期 (天)</span>
              <input v-model.number="form.leadDays" class="scm-input" type="number" min="0" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">最大库存 ({{ current?.unit }})</span>
              <input v-model.number="form.maxStock" class="scm-input" type="number" min="0" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">检查周期 (天)</span>
              <input v-model.number="form.reviewCycleDays" class="scm-input" type="number" min="1" />
            </label>
          </div>
          <p class="scm-inline-note">
            建议安全库存 {{ quantity(current?.suggestedSafetyStock) }} {{ current?.unit }}（按服务水平、提前期与需求波动测算），
            当前再订货点 {{ quantity(current?.reorderPoint) }}，更新后按新参数重算。
          </p>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">保存后立即影响后续补货建议测算。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="editOpen = false">取消</button>
            <button class="scm-btn primary" type="button" @click="submitEdit">保存策略</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
