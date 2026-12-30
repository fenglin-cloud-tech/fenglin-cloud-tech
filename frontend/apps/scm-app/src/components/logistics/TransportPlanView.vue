<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { TRANSPORT_MODES } from '../../constants'
import { amount, compactCurrency, dateText, percent, quantity, timeText } from '../../format'

const props = defineProps({
  plans: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, filters: {}, selected: null }) },
  carriers: { type: Array, default: () => [] },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'open', 'create', 'dispatch', 'back', 'retry', 'retry-detail'])

const filters = reactive({
  keyword: props.plans.filters?.keyword || '',
  status: props.plans.filters?.status || 'ALL',
  carrierId: props.plans.filters?.carrierId || 'ALL'
})

const createOpen = ref(false)
const formError = ref('')
const busy = ref(false)

const form = reactive({
  carrierId: '',
  laneCode: '',
  planDate: '',
  departAt: '',
  arriveAt: '',
  vehicleNo: '',
  driver: '',
  driverPhone: '',
  remark: ''
})

const canWrite = computed(() => Boolean(props.permissionSet?.has('scm:logistics:write')))
const summary = computed(() => props.plans.summary || {})
const selected = computed(() => props.plans.selected)
const modeLabel = value => TRANSPORT_MODES.find(item => item.value === value)?.label || value

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  filters.carrierId = 'ALL'
  emit('search', { ...filters })
}

function openCreate() {
  formError.value = ''
  const carrier = props.carriers[0]
  Object.assign(form, {
    carrierId: carrier?.id || '',
    laneCode: carrier?.lanes?.[0]?.code || '',
    planDate: '',
    departAt: '',
    arriveAt: '',
    vehicleNo: '',
    driver: '',
    driverPhone: '',
    remark: ''
  })
  createOpen.value = true
}

const formCarrier = computed(() => props.carriers.find(item => item.id === form.carrierId) || null)

function submitCreate() {
  formError.value = ''
  if (!form.carrierId) {
    formError.value = '请选择承运商'
    return
  }
  if (!form.laneCode.trim()) {
    formError.value = '请填写线路编码'
    return
  }
  if (!form.planDate) {
    formError.value = '请选择计划日期'
    return
  }
  busy.value = true
  emit('create', { ...form })
  busy.value = false
  createOpen.value = false
}

defineExpose({ submitCreate })
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">运输计划</span>
        <strong class="scm-stat-value">{{ summary.total || 0 }}</strong>
        <div class="scm-stat-foot"><span>待配载 {{ summary.pending || 0 }}</span><span class="scm-muted">在途 {{ summary.inTransit || 0 }}</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">平均装载率</span>
        <strong class="scm-stat-value">{{ percent(summary.loadRate) }}</strong>
        <div class="scm-stat-foot"><span>取重量 / 体积较高值</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">已送达</span>
        <strong class="scm-stat-value">{{ summary.delivered || 0 }}</strong>
        <div class="scm-stat-foot"><span>含签收与回单</span><span class="scm-muted">待关账</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">计划运费</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.freight) }}</strong>
        <div class="scm-stat-foot"><span>未含税</span><span class="scm-muted">CNY</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">配载策略</span>
        <strong class="scm-stat-value">重货优先</strong>
        <div class="scm-stat-foot"><span>体积重校验</span><span class="scm-muted">危险品隔离</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="运输计划操作已按权限收起"
      description="当前角色可查看运输计划与配载明细，以下操作入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="计划号 / 车牌 / 司机" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">计划状态</span>
          <select v-model="filters.status" class="scm-select">
            <option value="ALL">全部</option>
            <option value="DRAFT">待配载</option>
            <option value="LOADING">配载中</option>
            <option value="DISPATCHED">已发运</option>
            <option value="IN_TRANSIT">在途</option>
            <option value="DELIVERED">已送达</option>
            <option value="CLOSED">已关闭</option>
          </select>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">承运商</span>
          <select v-model="filters.carrierId" class="scm-select">
            <option value="ALL">全部</option>
            <option v-for="item in carriers" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
        <button class="scm-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="scm-toolbar-right">
        <button
          class="scm-btn primary"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少权限 scm:logistics:write'"
          @click="openCreate"
        >
          新建运输计划
        </button>
        <button class="scm-btn" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>

    <template v-if="selected">
      <div class="scm-back-line">
        <button class="scm-btn small" type="button" @click="emit('back')">← 返回计划列表</button>
        <span class="scm-muted">{{ selected.no }} · {{ selected.from }} → {{ selected.to }}</span>
      </div>

      <div class="scm-detail-hero">
        <div>
          <span class="scm-kicker">TRANSPORT PLAN</span>
          <div class="scm-detail-title">{{ selected.no }}</div>
          <div class="scm-hero-meta">
            <span>{{ selected.carrierName }}</span>
            <span>{{ modeLabel(selected.mode) }} · {{ selected.laneCode }}</span>
            <span>{{ dateText(selected.planDate) }}</span>
          </div>
        </div>
        <div style="text-align: right;">
          <StatusBadge kind="plan" :value="selected.status" />
          <div class="scm-hero-amount">{{ amount(selected.freight) }}</div>
          <div class="scm-hero-meta"><span>计划运费</span></div>
        </div>
      </div>

      <div class="scm-card">
        <div class="scm-card-head">
          <h3>运输与配载信息</h3>
          <div class="scm-rfq-actions">
            <button
              class="scm-btn primary small"
              type="button"
              :disabled="!canWrite || !['DRAFT', 'LOADING'].includes(selected.status)"
              :title="!canWrite ? '缺少权限 scm:logistics:write' : !['DRAFT', 'LOADING'].includes(selected.status) ? '仅待配载或配载中的计划可发运' : ''"
              @click="emit('dispatch', selected)"
            >
              发运计划
            </button>
            <button class="scm-btn small" type="button" @click="emit('retry-detail')">刷新明细</button>
          </div>
        </div>
        <div class="scm-card-body">
          <dl class="scm-kv">
            <div class="scm-kv-item"><dt class="scm-kv-label">承运商 / 线路</dt><dd class="scm-kv-value">{{ selected.carrierName }} · {{ selected.laneCode }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">车辆 / 司机</dt><dd class="scm-kv-value">{{ selected.vehicleNo || '待安排' }} · {{ selected.driver || '—' }} {{ selected.driverPhone }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">计划发车</dt><dd class="scm-kv-value">{{ timeText(selected.departAt) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">预计到达</dt><dd class="scm-kv-value">{{ timeText(selected.arriveAt) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">重量装载</dt><dd class="scm-kv-value scm-num">{{ quantity(selected.loadedWeight) }} / {{ quantity(selected.capacityTon) }} 吨 · {{ percent(selected.weightRate) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">体积装载</dt><dd class="scm-kv-value scm-num">{{ quantity(selected.loadedVolume) }} / {{ quantity(selected.capacityVolume) }} m³ · {{ percent(selected.volumeRate) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">件数 / 运单</dt><dd class="scm-kv-value">{{ selected.packages }} 件 · {{ selected.waybillCount }} 张运单</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">综合装载率</dt><dd class="scm-kv-value scm-num">{{ percent(selected.loadRate) }}</dd></div>
            <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">备注</dt><dd class="scm-kv-value">{{ selected.remark || '—' }}</dd></div>
          </dl>
        </div>
      </div>

      <div class="scm-card" style="margin-top: 14px;">
        <div class="scm-card-head">
          <h3>配载明细</h3>
          <span class="scm-head-note">{{ selected.lineCount }} 行 · 按来源单据装载</span>
        </div>
        <div class="scm-card-body" style="padding: 0;">
          <StatusState v-if="plans.selectedLoading" state="loading" title="正在加载配载明细…" />
          <StatusState v-else-if="plans.selectedError" state="error" title="配载明细加载失败" :description="plans.selectedError" @retry="emit('retry-detail')" />
          <div v-else-if="!selected.lines.length" class="scm-empty-inline">该计划尚未配载货物，请补充装载明细后发运。</div>
          <table v-else class="scm-mini-table">
            <thead>
              <tr>
                <th>来源单据</th>
                <th>物料</th>
                <th class="scm-cell-amount">数量</th>
                <th class="scm-cell-amount">重量 (kg)</th>
                <th class="scm-cell-amount">体积 (m³)</th>
                <th>目的仓</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in selected.lines" :key="line.id">
                <td class="scm-cell-no">{{ line.sourceNo }}</td>
                <td>
                  <div class="scm-cell-main">
                    <strong>{{ line.materialName }}</strong>
                    <span class="scm-cell-sub scm-cell-no">{{ line.materialCode }}</span>
                  </div>
                </td>
                <td class="scm-cell-amount scm-num">{{ quantity(line.quantity) }} {{ line.unit }}</td>
                <td class="scm-cell-amount scm-num">{{ quantity(line.weight) }}</td>
                <td class="scm-cell-amount scm-num">{{ quantity(line.volume) }}</td>
                <td>{{ line.toWarehouse }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>

    <template v-else>
      <StatusState v-if="plans.loading" state="loading" title="正在加载运输计划…" />
      <StatusState v-else-if="plans.error" state="error" title="运输计划加载失败" :description="plans.error" @retry="emit('retry')" />
      <StatusState v-else-if="!plans.items.length" state="empty" title="暂无运输计划" description="新建运输计划并完成配载后即可发运，运单会自动生成。" />

      <template v-else>
        <div class="scm-table-wrap">
          <table class="scm-table">
            <thead>
              <tr>
                <th>计划号</th>
                <th>承运商 / 线路</th>
                <th>起运 → 目的</th>
                <th>车辆 / 司机</th>
                <th class="scm-cell-amount">装载率</th>
                <th class="scm-cell-amount">运费</th>
                <th>计划日期</th>
                <th>状态</th>
                <th class="scm-actions-cell">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in plans.items" :key="item.id">
                <td class="scm-cell-no">{{ item.no }}</td>
                <td>
                  <div class="scm-cell-main">
                    <strong>{{ item.carrierName }}</strong>
                    <span class="scm-cell-sub">{{ modeLabel(item.mode) }} · {{ item.laneCode }}</span>
                  </div>
                </td>
                <td>{{ item.from }} → {{ item.to }}</td>
                <td>
                  <div class="scm-cell-main">
                    <span>{{ item.vehicleNo || '待安排' }}</span>
                    <span class="scm-cell-sub">{{ item.driver || '—' }}</span>
                  </div>
                </td>
                <td class="scm-cell-amount">
                  <div class="scm-progress-row">
                    <div class="scm-progress"><i :style="{ width: `${Math.min(100, Number(item.loadRate || 0) * 100)}%` }"></i></div>
                    <span class="scm-num">{{ percent(item.loadRate) }}</span>
                  </div>
                </td>
                <td class="scm-cell-amount scm-num">{{ amount(item.freight) }}</td>
                <td class="scm-cell-date">{{ dateText(item.planDate) }}</td>
                <td><StatusBadge kind="plan" :value="item.status" /></td>
                <td class="scm-actions-cell">
                  <button class="scm-btn small" type="button" @click="emit('open', item.id)">查看</button>
                  <button
                    class="scm-btn small primary"
                    type="button"
                    :disabled="!canWrite || !['DRAFT', 'LOADING'].includes(item.status)"
                    :title="!canWrite ? '缺少权限 scm:logistics:write' : !['DRAFT', 'LOADING'].includes(item.status) ? '仅待配载或配载中的计划可发运' : ''"
                    @click="emit('dispatch', item)"
                  >
                    发运
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          :total="plans.total"
          :page="plans.page"
          :size="plans.size"
          @change="page => emit('page-change', page)"
          @size-change="size => emit('size-change', size)"
        />
      </template>
    </template>

    <div v-if="createOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="新建运输计划">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>新建运输计划</h2><p>选择承运商与线路，创建后处于待配载状态。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="createOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="formError" class="scm-dialog-error" role="alert">{{ formError }}</p>
          <div class="scm-form-grid">
            <label class="scm-field">
              <span class="scm-field-label scm-required">承运商</span>
              <select v-model="form.carrierId" class="scm-select">
                <option value="">选择承运商</option>
                <option v-for="item in carriers" :key="item.id" :value="item.id">{{ item.name }}（{{ item.code }}）</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label scm-required">线路编码</span>
              <input v-model="form.laneCode" class="scm-input" :placeholder="formCarrier?.lanes?.[0]?.code || 'SH-SZ'" />
            </label>
            <label class="scm-field"><span class="scm-field-label scm-required">计划日期</span><input v-model="form.planDate" class="scm-input" type="date" /></label>
            <label class="scm-field"><span class="scm-field-label">计划发车</span><input v-model="form.departAt" class="scm-input" type="datetime-local" /></label>
            <label class="scm-field"><span class="scm-field-label">预计到达</span><input v-model="form.arriveAt" class="scm-input" type="datetime-local" /></label>
            <label class="scm-field"><span class="scm-field-label">车牌号</span><input v-model="form.vehicleNo" class="scm-input" placeholder="沪B·8F221" /></label>
            <label class="scm-field"><span class="scm-field-label">司机</span><input v-model="form.driver" class="scm-input" /></label>
            <label class="scm-field"><span class="scm-field-label">司机电话</span><input v-model="form.driverPhone" class="scm-input" /></label>
            <label class="scm-field span-2"><span class="scm-field-label">备注</span><input v-model="form.remark" class="scm-input" /></label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">可用线路：{{ (formCarrier?.lanes || []).map(lane => lane.code).join('、') || '—' }}</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="createOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="busy" @click="submitCreate">创建计划</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
