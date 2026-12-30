<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import {
  SUPPLY_CATEGORIES,
  SUPPLY_CATEGORY_LABELS,
  SUPPLY_REQUEST_STATUSES,
  SUPPLY_REQUEST_STATUS_MAP
} from '../../constants'
import { todayISO } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  requests: { type: Array, default: () => [] },
  filters: { type: Object, default: () => ({ status: 'ALL', category: 'ALL', keyword: '' }) },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canApply: { type: Boolean, default: false },
  canIssue: { type: Boolean, default: false },
  canManage: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false }
})

const emit = defineEmits(['search', 'retry', 'apply', 'issue', 'restock'])

const keyword = ref(props.filters.keyword || '')
const applyOpen = ref(false)
const issueTarget = ref(null)
const restockTarget = ref(null)
const formError = ref('')

const applyForm = reactive({ itemId: '', quantity: 1, reason: '', neededBy: todayISO() })
const issueForm = reactive({ issuedQuantity: 1, note: '' })
const restockForm = reactive({ quantity: 10, note: '' })

watch(() => props.filters, value => {
  keyword.value = value.keyword || ''
}, { deep: true })

const stats = computed(() => ({
  pending: props.requests.filter(item => item.status === 'PENDING').length,
  issued: props.requests.filter(item => item.status === 'ISSUED').length,
  low: props.items.filter(item => item.stock > 0 && item.stock <= item.safetyStock).length,
  out: props.items.filter(item => item.stock <= 0).length
}))

function stockState(item) {
  if (item.stock <= 0) {
    return { label: '缺货', tone: 'danger' }
  }
  if (item.stock <= item.safetyStock) {
    return { label: '低于安全库存', tone: 'warn' }
  }
  return { label: '库存充足', tone: 'ok' }
}

function statusOf(item) {
  return SUPPLY_REQUEST_STATUS_MAP[item.status] || SUPPLY_REQUEST_STATUS_MAP.PENDING
}

function categoryLabel(value) {
  return SUPPLY_CATEGORY_LABELS[value] || value || '其他'
}

function submitSearch() {
  emit('search', { ...props.filters, keyword: keyword.value.trim() })
}

function changeStatus(event) {
  emit('search', { ...props.filters, status: event.target.value })
}

function changeCategory(event) {
  emit('search', { ...props.filters, category: event.target.value })
}

function openApply() {
  const first = props.items.find(item => item.stock > 0) || props.items[0]
  Object.assign(applyForm, {
    itemId: first?.id || '',
    quantity: 1,
    reason: '',
    neededBy: todayISO()
  })
  formError.value = ''
  applyOpen.value = true
}

const applyItem = computed(() =>
  props.items.find(item => item.id === applyForm.itemId) || null)

function submitApply() {
  if (!applyForm.itemId) {
    formError.value = '请选择领用用品'
    return
  }
  if (!Number(applyForm.quantity) || Number(applyForm.quantity) <= 0) {
    formError.value = '领用数量需大于 0'
    return
  }
  formError.value = ''
  emit('apply', {
    itemId: applyForm.itemId,
    quantity: Number(applyForm.quantity),
    reason: applyForm.reason.trim(),
    neededBy: applyForm.neededBy
  })
  applyOpen.value = false
}

function openIssue(request) {
  issueTarget.value = request
  issueForm.issuedQuantity = request.quantity
  issueForm.note = ''
  formError.value = ''
}

function submitIssue() {
  const quantity = Number(issueForm.issuedQuantity)
  if (!Number.isFinite(quantity) || quantity <= 0) {
    formError.value = '发放数量需大于 0'
    return
  }
  formError.value = ''
  emit('issue', {
    id: issueTarget.value.id,
    issuedQuantity: quantity,
    note: issueForm.note.trim()
  })
  issueTarget.value = null
}

function openRestock(item) {
  restockTarget.value = item
  restockForm.quantity = Math.max(10, item.safetyStock * 2)
  restockForm.note = ''
  formError.value = ''
}

function submitRestock() {
  const quantity = Number(restockForm.quantity)
  if (!Number.isFinite(quantity) || quantity <= 0) {
    formError.value = '补货数量需大于 0'
    return
  }
  formError.value = ''
  emit('restock', {
    id: restockTarget.value.id,
    quantity,
    note: restockForm.note.trim()
  })
  restockTarget.value = null
}
</script>

<template>
  <section class="oac-card oac-admin-panel" aria-label="办公用品领用与库存">
    <header class="oac-admin-toolbar">
      <div class="oac-filters">
        <label class="oac-field">
          <span class="oac-field-label">类别</span>
          <select class="oac-select" :value="filters.category" aria-label="用品类别筛选" @change="changeCategory">
            <option v-for="item in SUPPLY_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="oac-field">
          <span class="oac-field-label">领用状态</span>
          <select class="oac-select" :value="filters.status" aria-label="领用状态筛选" @change="changeStatus">
            <option v-for="item in SUPPLY_REQUEST_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="oac-field">
          <span class="oac-field-label">检索</span>
          <input
            v-model="keyword"
            class="oac-input"
            type="search"
            placeholder="用品名称、编码或申请人"
            aria-label="检索办公用品"
            @keyup.enter="submitSearch"
          />
        </label>
        <button class="oac-btn" type="button" @click="submitSearch">查询</button>
      </div>
      <div class="oac-toolbar-right">
        <button v-if="canApply" class="oac-btn primary" type="button" @click="openApply">申请领用</button>
        <span v-else class="oac-readonly-chip" title="缺少 oac:admin:write 权限">仅可查看，缺少 oac:admin:write</span>
      </div>
    </header>

    <div class="oac-admin-stats">
      <div class="oac-admin-stat is-warn">
        <span>待发放</span>
        <strong class="oac-num">{{ stats.pending }}</strong>
      </div>
      <div class="oac-admin-stat is-ok">
        <span>已发放</span>
        <strong class="oac-num">{{ stats.issued }}</strong>
      </div>
      <div class="oac-admin-stat is-brass">
        <span>低于安全库存</span>
        <strong class="oac-num">{{ stats.low }}</strong>
      </div>
      <div class="oac-admin-stat is-danger">
        <span>缺货用品</span>
        <strong class="oac-num">{{ stats.out }}</strong>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载办公用品与领用记录…" compact />
    <StatusState
      v-else-if="error"
      state="error"
      title="办公用品数据加载失败"
      :description="error"
      compact
      @retry="emit('retry')"
    />
    <div v-else class="oac-admin-split">
      <section class="oac-admin-subpanel" aria-label="用品库存">
        <header class="oac-admin-subhead">
          <div>
            <span class="oac-kicker">INVENTORY</span>
            <h3>用品库存</h3>
          </div>
          <span class="oac-muted">{{ items.length }} 种用品</span>
        </header>
        <StatusState
          v-if="!items.length"
          state="empty"
          title="没有匹配的用品"
          description="调整类别或关键词后再试。"
          compact
        />
        <div v-else class="oac-admin-table-wrap">
          <table class="oac-table oac-admin-table">
            <thead>
              <tr>
                <th>用品</th>
                <th>类别</th>
                <th>库存</th>
                <th>安全库存</th>
                <th>状态</th>
                <th class="is-actions">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in items" :key="item.id">
                <td>
                  <strong>{{ item.name }}</strong>
                  <div class="oac-muted oac-num">{{ item.code }}</div>
                </td>
                <td>{{ categoryLabel(item.category) }}</td>
                <td class="oac-num">{{ item.stock }} {{ item.unit }}</td>
                <td class="oac-num">{{ item.safetyStock }} {{ item.unit }}</td>
                <td><StatusBadge :label="stockState(item).label" :tone="stockState(item).tone" /></td>
                <td class="is-actions">
                  <button
                    class="oac-btn small ghost"
                    type="button"
                    :disabled="!canManage || actionLoading"
                    :title="canManage ? '补货入库' : '缺少 oac:admin:write 权限'"
                    @click="openRestock(item)"
                  >
                    补货
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="oac-admin-subpanel" aria-label="领用申请">
        <header class="oac-admin-subhead">
          <div>
            <span class="oac-kicker">REQUISITIONS</span>
            <h3>领用申请</h3>
          </div>
          <span class="oac-muted">{{ requests.length }} 条记录</span>
        </header>
        <StatusState
          v-if="!requests.length"
          state="empty"
          title="没有匹配的领用申请"
          description="调整状态或关键词筛选，或提交新的领用申请。"
          compact
        />
        <div v-else class="oac-admin-table-wrap">
          <table class="oac-table oac-admin-table">
            <thead>
              <tr>
                <th>申请单</th>
                <th>用品 / 数量</th>
                <th>申请人</th>
                <th>状态</th>
                <th class="is-actions">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="request in requests" :key="request.id">
                <td>
                  <strong class="oac-num">{{ request.code }}</strong>
                  <div class="oac-muted">{{ request.reason || '—' }}</div>
                </td>
                <td>
                  {{ request.itemName }}
                  <div class="oac-muted oac-num">{{ request.quantity }} {{ request.unit }}</div>
                </td>
                <td>
                  {{ request.applicant }}
                  <div class="oac-muted">{{ request.department }}</div>
                </td>
                <td>
                  <StatusBadge :label="statusOf(request).label" :tone="statusOf(request).tone" />
                  <div v-if="request.status === 'ISSUED'" class="oac-muted oac-num">
                    实发 {{ request.issuedQuantity }} {{ request.unit }}
                  </div>
                </td>
                <td class="is-actions">
                  <button
                    v-if="request.status === 'PENDING'"
                    class="oac-btn small primary"
                    type="button"
                    :disabled="!canIssue || actionLoading"
                    :title="canIssue ? '核实发放' : '缺少 oac:admin:approve 权限'"
                    @click="openIssue(request)"
                  >
                    发放
                  </button>
                  <span v-else class="oac-muted">已办结</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>

    <p v-if="!canManage" class="oac-hint">
      当前账号缺少 <code>oac:admin:write</code>，库存补货按钮为禁用状态；发放需 <code>oac:admin:approve</code>。
    </p>
  </section>

  <div v-if="applyOpen" class="oac-modal-backdrop" role="presentation" @click.self="applyOpen = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="申请办公用品">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">SUPPLY REQUEST</span>
          <h2>申请领用</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="applyOpen = false">×</button>
      </header>
      <div class="oac-modal-body">
        <label class="oac-field full">
          <span class="oac-field-label">领用用品 *</span>
          <select v-model="applyForm.itemId" class="oac-select" aria-label="领用用品">
            <option v-for="item in items" :key="item.id" :value="item.id">
              {{ item.name }}（库存 {{ item.stock }} {{ item.unit }}）
            </option>
          </select>
        </label>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">数量 *</span>
            <input v-model="applyForm.quantity" class="oac-input" type="number" min="1" aria-label="领用数量" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">需求日期</span>
            <input v-model="applyForm.neededBy" class="oac-input" type="date" aria-label="需求日期" />
          </label>
          <label class="oac-field full">
            <span class="oac-field-label">用途说明</span>
            <textarea v-model="applyForm.reason" class="oac-textarea" rows="2" placeholder="部门、项目或使用场景" aria-label="用途说明"></textarea>
          </label>
        </div>
        <p v-if="applyItem" class="oac-hint">
          {{ applyItem.name }} 当前库存 {{ applyItem.stock }} {{ applyItem.unit }}，
          安全库存 {{ applyItem.safetyStock }} {{ applyItem.unit }}。
        </p>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="applyOpen = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitApply">提交申请</button>
      </footer>
    </section>
  </div>

  <div v-if="issueTarget" class="oac-modal-backdrop" role="presentation" @click.self="issueTarget = null">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="发放办公用品">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">ISSUE SUPPLY</span>
          <h2>核实发放</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="issueTarget = null">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted">
          {{ issueTarget.code }} · {{ issueTarget.itemName }} · 申请 {{ issueTarget.quantity }} {{ issueTarget.unit }}
        </p>
        <label class="oac-field full">
          <span class="oac-field-label">实发数量</span>
          <input v-model="issueForm.issuedQuantity" class="oac-input" type="number" min="1" aria-label="实发数量" />
        </label>
        <label class="oac-field full">
          <span class="oac-field-label">发放备注</span>
          <textarea v-model="issueForm.note" class="oac-textarea" rows="2" placeholder="领用人签收、拆零发放等" aria-label="发放备注"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="issueTarget = null">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitIssue">确认发放</button>
      </footer>
    </section>
  </div>

  <div v-if="restockTarget" class="oac-modal-backdrop" role="presentation" @click.self="restockTarget = null">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="库存补货">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">RESTOCK</span>
          <h2>库存补货</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="restockTarget = null">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted">
          {{ restockTarget.name }} · 现有 {{ restockTarget.stock }} {{ restockTarget.unit }} ·
          安全库存 {{ restockTarget.safetyStock }} {{ restockTarget.unit }}
        </p>
        <label class="oac-field full">
          <span class="oac-field-label">入库数量 *</span>
          <input v-model="restockForm.quantity" class="oac-input" type="number" min="1" aria-label="入库数量" />
        </label>
        <label class="oac-field full">
          <span class="oac-field-label">补货说明</span>
          <textarea v-model="restockForm.note" class="oac-textarea" rows="2" placeholder="供应商、采购单号等" aria-label="补货说明"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="restockTarget = null">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitRestock">确认入库</button>
      </footer>
    </section>
  </div>
</template>
