<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { currency, compactCurrency, dateText, quantity } from '../../format'

const props = defineProps({
  reservations: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '' }) },
  alerts: { type: Object, default: () => ({ items: [], summary: null }) },
  valuation: { type: Object, default: () => ({ items: [], summary: null }) },
  materials: { type: Array, default: () => [] },
  warehouses: { type: Array, default: () => [] },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'create', 'release', 'retry'])

const filters = reactive({ status: 'ALL', keyword: '' })
const dialogOpen = ref(false)
const error = ref('')
const busy = ref(false)

const form = reactive({
  materialId: '',
  warehouseId: '',
  quantity: 1,
  sourceType: '生产工单',
  sourceNo: '',
  requiredAt: '',
  requester: ''
})

const canReserve = computed(() => props.permissionSet?.has('scm:inventory:write'))

function search() {
  emit('search', { ...filters })
}

function openCreate() {
  error.value = ''
  const material = props.materials[0]
  form.materialId = material?.id || ''
  form.warehouseId = material?.defaultWarehouseId || props.warehouses[0]?.id || ''
  form.quantity = 1
  form.sourceType = '生产工单'
  form.sourceNo = ''
  form.requiredAt = ''
  form.requester = ''
  dialogOpen.value = true
}

function submitCreate() {
  error.value = ''
  if (!form.materialId || !form.warehouseId) {
    error.value = '请选择物料与仓库'
    return
  }
  if (!(Number(form.quantity) > 0)) {
    error.value = '预留数量必须大于 0'
    return
  }
  busy.value = true
  emit('create', { ...form, quantity: Number(form.quantity) })
  busy.value = false
  dialogOpen.value = false
}

const alertSummary = computed(() => props.alerts.summary || {})
const valuationSummary = computed(() => props.valuation.summary || {})

defineExpose({ submitCreate })
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-4">
      <div class="scm-stat">
        <span class="scm-stat-label">安全库存预警</span>
        <strong class="scm-stat-value scm-danger-text">{{ alertSummary.total || 0 }}</strong>
        <div class="scm-stat-foot"><span>缺口金额</span><span class="scm-num">{{ compactCurrency(alertSummary.shortageValue) }}</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">缺料紧急</span>
        <strong class="scm-stat-value">{{ alertSummary.critical || 0 }}</strong>
        <div class="scm-stat-foot"><span>高风险 {{ alertSummary.high || 0 }}</span><span class="scm-warn-text">建议立即补货</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">预留占用</span>
        <strong class="scm-stat-value">{{ reservations.items.filter(item => item.status === 'ACTIVE').length }}</strong>
        <div class="scm-stat-foot"><span>占用中明细</span><span class="scm-muted">按来源单追溯</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">库存总价值</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(valuationSummary.totalValue) }}</strong>
        <div class="scm-stat-foot"><span>移动加权平均</span><span class="scm-muted">{{ valuationSummary.materialCount || 0 }} 种物料</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="预留与预警操作已按权限收起"
      description="当前角色可查看预留与预警，以下操作已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="预留单号 / 物料 / 来源单" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">状态</span>
          <select v-model="filters.status" class="scm-select">
            <option value="ALL">全部</option>
            <option value="ACTIVE">占用中</option>
            <option value="FULFILLED">已履行</option>
            <option value="RELEASED">已释放</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
      </div>
      <div class="scm-toolbar-right">
        <button
          class="scm-btn primary"
          type="button"
          :disabled="!canReserve"
          :title="canReserve ? '' : '缺少权限 scm:inventory:write'"
          @click="openCreate"
        >
          新建预留
        </button>
        <button class="scm-btn" type="button" @click="emit('search', { ...filters })">刷新</button>
      </div>
    </div>

    <StatusState v-if="reservations.loading" state="loading" title="正在加载预留…" />
    <StatusState v-else-if="reservations.error" state="error" title="预留加载失败" :description="reservations.error" @retry="emit('retry')" />
    <StatusState v-else-if="!reservations.items.length" state="empty" title="暂无预留记录" description="新建预留占用可用库存，避免被其他单据挪用。" />
    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>预留单</th>
              <th>物料</th>
              <th>仓库</th>
              <th class="scm-cell-amount">预留数量</th>
              <th>来源</th>
              <th>需求日期</th>
              <th>状态</th>
              <th>申请人</th>
              <th class="scm-actions-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in reservations.items" :key="item.id">
              <td class="scm-cell-no">{{ item.no }}</td>
              <td>
                <div class="scm-cell-main">
                  <strong>{{ item.materialName }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }}</span>
                </div>
              </td>
              <td>{{ item.warehouseName }}</td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.quantity) }}</td>
              <td>
                <div class="scm-cell-main">
                  <span>{{ item.sourceType }}</span>
                  <span class="scm-cell-sub">{{ item.sourceNo }}</span>
                </div>
              </td>
              <td class="scm-cell-date">{{ dateText(item.requiredAt) }}</td>
              <td><StatusBadge kind="reservation" :value="item.status" /></td>
              <td>{{ item.requester }}</td>
              <td class="scm-actions-cell">
                <button
                  class="scm-btn small"
                  type="button"
                  :disabled="!canReserve || item.status !== 'ACTIVE'"
                  :title="!canReserve ? '缺少权限 scm:inventory:write' : item.status !== 'ACTIVE' ? '仅占用中的预留可释放' : ''"
                  @click="emit('release', item)"
                >
                  释放
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager :total="reservations.total" :page="reservations.page" :size="reservations.size" @change="page => emit('page-change', page)" />
    </template>

    <div class="scm-inventory-split">
      <section class="scm-card">
        <div class="scm-card-head">
          <h3>安全库存预警</h3>
          <span class="scm-head-note">可用库存低于安全库存</span>
        </div>
        <div class="scm-card-body" style="padding: 0;">
          <div v-if="!(alerts.items || []).length" class="scm-empty-inline">所有物料可用库存均高于安全库存。</div>
          <table v-else class="scm-mini-table">
            <thead>
              <tr>
                <th>物料</th>
                <th>仓库</th>
                <th class="scm-cell-amount">可用 / 安全</th>
                <th class="scm-cell-amount">缺口</th>
                <th>级别</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in alerts.items" :key="item.id">
                <td>
                  <div class="scm-cell-main">
                    <strong>{{ item.materialName }}</strong>
                    <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }}</span>
                  </div>
                </td>
                <td>{{ item.warehouseName }}</td>
                <td class="scm-cell-amount scm-num">{{ quantity(item.available) }} / {{ quantity(item.safetyStock) }}</td>
                <td class="scm-cell-amount scm-num scm-danger-text">{{ quantity(item.shortage) }}</td>
                <td>
                  <span class="scm-badge" :class="item.level === 'CRITICAL' ? 'danger' : item.level === 'HIGH' ? 'warn' : 'info'">
                    {{ item.level === 'CRITICAL' ? '紧急' : item.level === 'HIGH' ? '高' : '中' }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="scm-card">
        <div class="scm-card-head">
          <h3>移动加权平均成本</h3>
          <span class="scm-head-note">按物料汇总各仓库存</span>
        </div>
        <div class="scm-card-body" style="padding: 0;">
          <table class="scm-mini-table">
            <thead>
              <tr>
                <th>物料</th>
                <th class="scm-cell-amount">数量</th>
                <th class="scm-cell-amount">移动平均</th>
                <th class="scm-cell-amount">最近入库价</th>
                <th class="scm-cell-amount">库存金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in valuation.items" :key="item.materialId">
                <td>
                  <div class="scm-cell-main">
                    <strong>{{ item.materialName }}</strong>
                    <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }}</span>
                  </div>
                </td>
                <td class="scm-cell-amount scm-num">{{ quantity(item.quantity) }} {{ item.unit }}</td>
                <td class="scm-cell-amount"><strong class="scm-num">{{ currency(item.movingAvgCost) }}</strong></td>
                <td class="scm-cell-amount scm-num">{{ currency(item.lastInCost) }}</td>
                <td class="scm-cell-amount scm-num">{{ currency(item.stockValue) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>

    <div v-if="dialogOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="新建库存预留">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>新建库存预留</h2><p>预留将占用可用库存，出库时优先扣减预留数量。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="dialogOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <div class="scm-form-grid">
            <label class="scm-field span-2">
              <span class="scm-field-label scm-required">物料</span>
              <select v-model="form.materialId" class="scm-select">
                <option value="">选择物料</option>
                <option v-for="item in materials" :key="item.id" :value="item.id">{{ item.code }} · {{ item.name }}（可用 {{ quantity(item.available) }}）</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label scm-required">仓库</span>
              <select v-model="form.warehouseId" class="scm-select">
                <option v-for="item in warehouses" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label scm-required">预留数量</span>
              <input v-model.number="form.quantity" class="scm-input" type="number" min="0" step="1" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">来源类型</span>
              <select v-model="form.sourceType" class="scm-select">
                <option value="生产工单">生产工单</option>
                <option value="销售订单">销售订单</option>
                <option value="部门领用">部门领用</option>
                <option value="补货计划">补货计划</option>
              </select>
            </label>
            <label class="scm-field"><span class="scm-field-label">来源单号</span><input v-model="form.sourceNo" class="scm-input" /></label>
            <label class="scm-field"><span class="scm-field-label">需求日期</span><input v-model="form.requiredAt" class="scm-input" type="date" /></label>
            <label class="scm-field"><span class="scm-field-label">申请人</span><input v-model="form.requester" class="scm-input" placeholder="默认当前用户" /></label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">预留数量不得超过当前可用库存。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="dialogOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="busy" @click="submitCreate">确认预留</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
