<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { CARRIER_LEVELS, TRANSPORT_MODES } from '../../constants'
import { compactCurrency, percent, quantity } from '../../format'

const props = defineProps({
  carriers: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, filters: {} }) },
  lanes: { type: Object, default: () => ({ items: [], loading: false, error: '', carrierId: '' }) },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'select', 'create-lane', 'toggle-status', 'retry', 'retry-lanes'])

const filters = reactive({
  keyword: props.carriers.filters?.keyword || '',
  status: props.carriers.filters?.status || 'ALL',
  mode: props.carriers.filters?.mode || 'ALL'
})

const selectedId = ref('')
const laneOpen = ref(false)
const formError = ref('')
const busy = ref(false)

const laneForm = reactive({
  code: '',
  from: '',
  to: '',
  mode: 'FTL',
  distanceKm: 0,
  transitHours: 0,
  basePrice: 0,
  pricePerKg: 0,
  minCharge: 0,
  capacityTon: 0
})

const canWrite = computed(() => Boolean(props.permissionSet?.has('scm:logistics:write')))
const summary = computed(() => props.carriers.summary || {})
const selected = computed(() => props.carriers.items.find(item => item.id === selectedId.value) || props.carriers.items[0] || null)
const selectedLanes = computed(() => (props.lanes.carrierId === selected.value?.id ? props.lanes.items : []))
const modeLabel = value => TRANSPORT_MODES.find(item => item.value === value)?.label || value
const levelLabel = value => CARRIER_LEVELS.find(item => item.value === value)?.label || value

watch(() => props.carriers.items, items => {
  if (!items.length) {
    selectedId.value = ''
    return
  }
  if (!items.some(item => item.id === selectedId.value)) {
    selectedId.value = items[0].id
    emit('select', items[0].id)
  }
}, { immediate: true })

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  filters.mode = 'ALL'
  emit('search', { ...filters })
}

function pick(item) {
  if (item.id === selectedId.value) {
    return
  }
  selectedId.value = item.id
  emit('select', item.id)
}

function openLane() {
  if (!selected.value) {
    return
  }
  formError.value = ''
  Object.assign(laneForm, {
    code: '',
    from: '',
    to: '',
    mode: 'FTL',
    distanceKm: 0,
    transitHours: 0,
    basePrice: 0,
    pricePerKg: 0,
    minCharge: 0,
    capacityTon: 0
  })
  laneOpen.value = true
}

function submitLane() {
  formError.value = ''
  if (!laneForm.code.trim() || !laneForm.from.trim() || !laneForm.to.trim()) {
    formError.value = '请填写线路编码、起运地与目的地'
    return
  }
  busy.value = true
  emit('create-lane', selected.value.id, { ...laneForm })
  busy.value = false
  laneOpen.value = false
}

defineExpose({ submitLane })
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">合作承运商</span>
        <strong class="scm-stat-value">{{ summary.active || 0 }}</strong>
        <div class="scm-stat-foot"><span>试运行 {{ summary.trial || 0 }}</span><span class="scm-muted">共 {{ summary.total || 0 }} 家</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">在营线路</span>
        <strong class="scm-stat-value">{{ summary.laneCount || 0 }}</strong>
        <div class="scm-stat-foot"><span>整车 / 零担 / 多式联运</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">平均准时率</span>
        <strong class="scm-stat-value">{{ percent(summary.avgOnTimeRate) }}</strong>
        <div class="scm-stat-foot"><span>近 30 天签收口径</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">本月运费</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.monthAmount) }}</strong>
        <div class="scm-stat-foot"><span>含税待对账</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">覆盖区域</span>
        <strong class="scm-stat-value">华东 · 华南</strong>
        <div class="scm-stat-foot"><span>华北铁路班列</span><span class="scm-muted">多式联运</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="承运商与线路维护已按权限收起"
      description="当前角色可查看承运商与线路，以下操作入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="承运商 / 编码 / 联系人" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">合作状态</span>
          <select v-model="filters.status" class="scm-select">
            <option value="ALL">全部</option>
            <option value="ACTIVE">合作中</option>
            <option value="TRIAL">试运行</option>
            <option value="SUSPENDED">已停用</option>
          </select>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">运输方式</span>
          <select v-model="filters.mode" class="scm-select">
            <option value="ALL">全部</option>
            <option v-for="item in TRANSPORT_MODES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
        <button class="scm-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="scm-toolbar-right">
        <button
          class="scm-btn primary"
          type="button"
          :disabled="!canWrite || !selected"
          :title="!canWrite ? '缺少权限 scm:logistics:write' : !selected ? '请先选择承运商' : ''"
          @click="openLane"
        >
          新增线路
        </button>
        <button class="scm-btn" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>

    <StatusState v-if="carriers.loading" state="loading" title="正在加载承运商与线路…" />
    <StatusState v-else-if="carriers.error" state="error" title="承运商加载失败" :description="carriers.error" @retry="emit('retry')" />
    <StatusState v-else-if="!carriers.items.length" state="empty" title="暂无承运商" description="调整筛选条件，或联系管理员维护承运商档案与线路。" />

    <div v-else class="scm-rfq-layout">
      <div class="scm-rfq-list">
        <button
          v-for="item in carriers.items"
          :key="item.id"
          class="scm-rfq-card"
          :class="{ 'is-active': selected?.id === item.id }"
          type="button"
          @click="pick(item)"
        >
          <div class="scm-rfq-card-head">
            <div>
              <strong>{{ item.name }}</strong>
              <span class="scm-cell-sub scm-cell-no">{{ item.code }} · {{ levelLabel(item.level) }}</span>
            </div>
            <StatusBadge kind="carrier" :value="item.status" />
          </div>
          <div class="scm-rfq-meta">
            <span v-for="mode in item.modes" :key="mode" class="scm-tag">{{ modeLabel(mode) }}</span>
            <span class="scm-muted">{{ item.laneCount }} 条线路</span>
          </div>
          <div class="scm-progress-row">
            <div class="scm-progress"><i :style="{ width: `${Math.min(100, Number(item.onTimeRate || 0) * 100)}%` }"></i></div>
            <span class="scm-num">{{ percent(item.onTimeRate) }}</span>
          </div>
          <div class="scm-rfq-meta">
            <span class="scm-muted">破损率 {{ percent(item.damageRate, 2) }}</span>
            <span class="scm-num">{{ compactCurrency(item.monthAmount) }} / 月</span>
          </div>
        </button>
        <Pager
          :total="carriers.total"
          :page="carriers.page"
          :size="carriers.size"
          @change="page => emit('page-change', page)"
          @size-change="size => emit('size-change', size)"
        />
      </div>

      <div v-if="selected" class="scm-rfq-detail">
        <div class="scm-card">
          <div class="scm-card-head">
            <div>
              <h3>{{ selected.name }}</h3>
              <span class="scm-head-note">{{ selected.code }} · {{ selected.contact }} · {{ selected.phone }}</span>
            </div>
            <div class="scm-rfq-actions">
              <StatusBadge kind="carrier" :value="selected.status" />
              <button
                class="scm-btn small"
                type="button"
                :disabled="!canWrite"
                :title="canWrite ? '' : '缺少权限 scm:logistics:write'"
                @click="emit('toggle-status', selected)"
              >
                {{ selected.status === 'ACTIVE' ? '停用承运商' : '启用承运商' }}
              </button>
            </div>
          </div>
          <div class="scm-card-body">
            <dl class="scm-kv">
              <div class="scm-kv-item"><dt class="scm-kv-label">合作等级</dt><dd class="scm-kv-value">{{ levelLabel(selected.level) }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">服务标准</dt><dd class="scm-kv-value">{{ selected.serviceLevel || '—' }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">结算账期</dt><dd class="scm-kv-value">{{ selected.paymentTerm }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">合作起始</dt><dd class="scm-kv-value">{{ selected.cooperationSince || '—' }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">准时率 / 破损率</dt><dd class="scm-kv-value scm-num">{{ percent(selected.onTimeRate) }} / {{ percent(selected.damageRate, 2) }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">综合评分</dt><dd class="scm-kv-value scm-num">{{ selected.rating }} / 5.0</dd></div>
              <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">备注</dt><dd class="scm-kv-value">{{ selected.remark || '—' }}</dd></div>
            </dl>
          </div>
        </div>

        <div class="scm-card" style="margin-top: 14px;">
          <div class="scm-card-head">
            <h3>线路与运价</h3>
            <span class="scm-head-note">{{ selectedLanes.length }} 条线路 · 含最低收费与计费重</span>
          </div>
          <div class="scm-card-body" style="padding: 0;">
            <StatusState v-if="lanes.loading" state="loading" title="正在加载线路…" />
            <StatusState v-else-if="lanes.error" state="error" title="线路加载失败" :description="lanes.error" @retry="emit('retry-lanes')" />
            <div v-else-if="!selectedLanes.length" class="scm-empty-inline">该承运商暂无线路，请新增线路后使用。</div>
            <table v-else class="scm-mini-table">
              <thead>
                <tr>
                  <th>线路</th>
                  <th>起运 → 目的</th>
                  <th>方式</th>
                  <th class="scm-cell-amount">里程 / 时效</th>
                  <th class="scm-cell-amount">起步价</th>
                  <th class="scm-cell-amount">计费重</th>
                  <th class="scm-cell-amount">最低收费</th>
                  <th class="scm-cell-amount">载重</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="lane in selectedLanes" :key="lane.id">
                  <td class="scm-cell-no">{{ lane.code }}</td>
                  <td>{{ lane.from }} → {{ lane.to }}</td>
                  <td>{{ modeLabel(lane.mode) }}</td>
                  <td class="scm-cell-amount scm-num">{{ lane.distanceKm }} km / {{ lane.transitHours }} h</td>
                  <td class="scm-cell-amount scm-num">{{ lane.basePrice }}</td>
                  <td class="scm-cell-amount scm-num">{{ lane.pricePerKg }} 元/kg</td>
                  <td class="scm-cell-amount scm-num">{{ lane.minCharge }}</td>
                  <td class="scm-cell-amount scm-num">{{ quantity(lane.capacityTon) }} 吨</td>
                  <td><span class="scm-badge" :class="lane.status === 'ACTIVE' ? 'ok' : 'gray'">{{ lane.status === 'ACTIVE' ? '可用' : '停用' }}</span></td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>

    <div v-if="laneOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="新增线路">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>新增线路</h2><p>为 {{ selected?.name }} 增加运输线路与运价，线路编码在承运商内唯一。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="laneOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="formError" class="scm-dialog-error" role="alert">{{ formError }}</p>
          <div class="scm-form-grid">
            <label class="scm-field"><span class="scm-field-label scm-required">线路编码</span><input v-model="laneForm.code" class="scm-input" placeholder="SH-SZ-02" /></label>
            <label class="scm-field">
              <span class="scm-field-label">运输方式</span>
              <select v-model="laneForm.mode" class="scm-select">
                <option v-for="item in TRANSPORT_MODES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="scm-field"><span class="scm-field-label scm-required">起运地</span><input v-model="laneForm.from" class="scm-input" placeholder="上海" /></label>
            <label class="scm-field"><span class="scm-field-label scm-required">目的地</span><input v-model="laneForm.to" class="scm-input" placeholder="苏州" /></label>
            <label class="scm-field"><span class="scm-field-label">里程 (km)</span><input v-model.number="laneForm.distanceKm" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field"><span class="scm-field-label">时效 (小时)</span><input v-model.number="laneForm.transitHours" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field"><span class="scm-field-label">起步价 (元)</span><input v-model.number="laneForm.basePrice" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field"><span class="scm-field-label">计费重 (元/kg)</span><input v-model.number="laneForm.pricePerKg" class="scm-input" type="number" min="0" step="0.01" /></label>
            <label class="scm-field"><span class="scm-field-label">最低收费 (元)</span><input v-model.number="laneForm.minCharge" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field"><span class="scm-field-label">载重 (吨)</span><input v-model.number="laneForm.capacityTon" class="scm-input" type="number" min="0" /></label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">新增线路状态为可用，可继续维护运输计划。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="laneOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="busy" @click="submitLane">保存线路</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
