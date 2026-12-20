<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import { COST_COLLECT_SOURCES, COST_ELEMENTS, MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { decimal, money, timeText, today } from '../../format'
import { useCostOptions } from './useCostOptions'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast, options, loadOptions } = useCostOptions()

const state = reactive({ loading: true, error: '', items: [], summary: {} })
const filters = reactive({ orderId: '', period: today().slice(0, 7), keyword: '' })
const dialog = ref('')
const saving = ref(false)
const formError = ref('')
const form = reactive({
  orderId: '',
  period: today().slice(0, 7),
  element: 'MATERIAL',
  sourceType: 'MATERIAL_ISSUE',
  sourceRef: '',
  componentMaterialId: '',
  quantity: 1,
  unit: 'PCS',
  rate: 0,
  amount: 0,
  remark: ''
})

const canRun = computed(() => props.permissionSet.has(MOM_PERMISSIONS.COST_RUN))
const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.COST_RUN]))

const selectedOrder = computed(() =>
  options.orders.find(item => item.id === form.orderId) || null)

const visibleItems = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  if (!keyword) {
    return state.items
  }
  return state.items.filter(item => [item.collectNo, item.orderNo, item.materialCode,
    item.componentMaterialCode, item.sourceRef].some(value =>
    String(value || '').toLowerCase().includes(keyword)))
})

const summary = computed(() => {
  const rows = visibleItems.value
  const byElement = { MATERIAL: 0, LABOR: 0, OVERHEAD: 0 }
  rows.forEach(item => {
    byElement[item.element] = (byElement[item.element] || 0) + Number(item.amount || 0)
  })
  return {
    amount: rows.reduce((total, item) => total + Number(item.amount || 0), 0),
    ...byElement
  }
})

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.costCollections({
      orderId: filters.orderId,
      period: filters.period
    })
    state.items = data.items || []
    state.summary = data.summary || {}
  } catch (error) {
    state.error = error.message || '成本归集加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

function openCreate() {
  const order = selectedOrder.value || options.orders[0]
  form.orderId = order?.id || ''
  form.period = filters.period || today().slice(0, 7)
  form.element = 'MATERIAL'
  form.sourceType = 'MATERIAL_ISSUE'
  form.sourceRef = ''
  form.componentMaterialId = ''
  form.quantity = 1
  form.unit = order?.unit || 'PCS'
  form.rate = 0
  form.amount = 0
  form.remark = ''
  formError.value = ''
  dialog.value = 'create'
}

function applySourceType(value) {
  form.sourceType = value
  form.sourceRef = ''
  if (value === 'LABOR_REPORT') {
    form.element = 'LABOR'
    form.unit = 'HOUR'
  } else if (value === 'OVERHEAD_ALLOC') {
    form.element = 'OVERHEAD'
    form.unit = 'HOUR'
  } else if (value === 'MATERIAL_ISSUE') {
    form.element = 'MATERIAL'
    form.unit = 'PCS'
  }
}

function computeAmount() {
  form.amount = Number((Number(form.quantity || 0) * Number(form.rate || 0)).toFixed(2))
}

async function submit() {
  formError.value = ''
  if (!form.orderId) {
    formError.value = '请选择归集工单'
    return
  }
  if (!form.period) {
    formError.value = '请选择归集期间'
    return
  }
  const amount = Number(form.amount || 0) || Number(form.quantity || 0) * Number(form.rate || 0)
  if (!(amount > 0)) {
    formError.value = '归集金额必须大于 0'
    return
  }
  saving.value = true
  try {
    await client.value.collectCost({
      ...form,
      amount,
      sourceRef: form.sourceRef.trim(),
      componentMaterialId: form.element === 'MATERIAL' ? (form.componentMaterialId || null) : null
    })
    dialog.value = ''
    showToast('成本已归集到工单')
    await load()
  } catch (error) {
    formError.value = error.message || '归集失败'
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  await loadOptions()
  await load()
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field">
          <span>工单</span>
          <select v-model="filters.orderId" aria-label="按工单筛选归集" @change="load">
            <option value="">全部工单</option>
            <option v-for="item in options.orders" :key="item.id" :value="item.id">
              {{ item.orderNo }} · {{ item.materialCode }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>期间</span>
          <input v-model="filters.period" type="month" aria-label="归集期间" @change="load" />
        </label>
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索归集单</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索归集单、来源单号或组件" />
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="filters.keyword = ''; filters.orderId = ''; load()">
          重置
        </button>
        <button v-if="canRun" class="mom-btn small primary" type="button" @click="openCreate">
          + 归集成本
        </button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>归集金额</span>
        <strong>{{ money(summary.amount) }}</strong>
        <em>{{ visibleItems.length }} 笔 · {{ filters.period || '全部期间' }}</em>
      </div>
      <div class="mom-metric">
        <span>材料成本</span>
        <strong>{{ money(summary.MATERIAL) }}</strong>
        <em>领料与补料</em>
      </div>
      <div class="mom-metric">
        <span>人工成本</span>
        <strong>{{ money(summary.LABOR) }}</strong>
        <em>报工工时 × 工资率</em>
      </div>
      <div class="mom-metric">
        <span>制造费用</span>
        <strong>{{ money(summary.OVERHEAD) }}</strong>
        <em>费用分配入工单</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载成本归集…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="成本归集加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!visibleItems.length"
      state="empty"
      title="暂无成本归集记录"
      description="生产领料、工时报工与制造费用分配确认后会归集到工单；也可手工登记。"
    >
      <template #action>
        <button v-if="canRun" class="mom-btn" type="button" @click="openCreate">归集一笔成本</button>
      </template>
    </StatusState>

    <div v-else class="mom-card">
      <div class="mom-table-wrap">
        <table class="mom-table">
          <thead>
            <tr>
              <th>归集单号</th>
              <th>工单 / 物料</th>
              <th>要素</th>
              <th>来源</th>
              <th class="mom-num">数量</th>
              <th class="mom-num">单价 / 费率</th>
              <th class="mom-num">金额</th>
              <th class="mom-hide-sm">归集人</th>
              <th class="mom-hide-sm">归集时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in visibleItems" :key="item.id">
              <td>
                <code class="mom-cell-no">{{ item.collectNo }}</code>
                <span class="mom-cell-sub">{{ item.sourceRef }}</span>
              </td>
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ item.orderNo }}</code>
                  <span class="mom-cell-sub">{{ item.componentMaterialCode || item.materialCode }}</span>
                </div>
              </td>
              <td><StatusBadge kind="costElement" :value="item.element" /></td>
              <td class="mom-cell-sub">
                {{ COST_COLLECT_SOURCES.find(source => source.value === item.sourceType)?.label || item.sourceType }}
              </td>
              <td class="mom-num">{{ decimal(item.quantity, 4) }} {{ item.unit }}</td>
              <td class="mom-num">{{ decimal(item.rate, 4) }}</td>
              <td class="mom-num">{{ money(item.amount) }}</td>
              <td class="mom-hide-sm">{{ item.collectedBy || '—' }}</td>
              <td class="mom-hide-sm mom-cell-sub">{{ timeText(item.collectedAt) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>同一工单 + 成本要素 + 来源单据唯一，重复提交会被拒绝</span>
        <span class="mom-muted">归集需 <code>mom:cost:run</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="成本归集入口已按权限收起"
      description="当前角色可查看归集结果，登记料工费需要以下授权："
    />

    <ModalShell
      v-if="dialog === 'create'"
      title="归集工单成本"
      subtitle="材料按领料单、人工按报工工时、制造费用按分配单归集"
      width="700px"
      @close="dialog = ''"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>工单</span>
          <select v-model="form.orderId" aria-label="归集工单">
            <option value="">请选择工单</option>
            <option v-for="item in options.orders" :key="item.id" :value="item.id">
              {{ item.orderNo }} · {{ item.materialCode }} · {{ item.status }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>期间</span>
          <input v-model="form.period" type="month" aria-label="归集期间" />
        </label>
        <label class="mom-field">
          <span>来源类型</span>
          <select :value="form.sourceType" aria-label="来源类型" @change="applySourceType($event.target.value)">
            <option v-for="item in COST_COLLECT_SOURCES" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>成本要素</span>
          <select v-model="form.element" aria-label="成本要素">
            <option v-for="item in COST_ELEMENTS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label v-if="form.element === 'MATERIAL'" class="mom-field">
          <span>耗用组件</span>
          <select v-model="form.componentMaterialId" aria-label="耗用组件">
            <option value="">不指定（按工单物料）</option>
            <option v-for="item in options.materials" :key="item.id" :value="item.id">
              {{ item.code }} · {{ item.name }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>来源单据号</span>
          <input v-model="form.sourceRef" type="text" maxlength="64" placeholder="留空自动生成" />
        </label>
        <label class="mom-field">
          <span>数量</span>
          <input v-model.number="form.quantity" type="number" min="0" step="0.0001" @change="computeAmount" />
        </label>
        <label class="mom-field">
          <span>单位</span>
          <input v-model="form.unit" type="text" maxlength="16" />
        </label>
        <label class="mom-field">
          <span>单价 / 费率</span>
          <input v-model.number="form.rate" type="number" min="0" step="0.000001" @change="computeAmount" />
        </label>
        <label class="mom-field">
          <span>金额（元）</span>
          <input v-model.number="form.amount" type="number" min="0" step="0.01" />
        </label>
        <label class="mom-field mom-field-full">
          <span>备注</span>
          <input v-model="form.remark" type="text" maxlength="120" placeholder="领料批次、报工说明等" />
        </label>
      </div>
      <p class="mom-form-hint">
        {{ selectedOrder ? `${selectedOrder.orderNo} · ${selectedOrder.materialName}` : '请选择归集工单' }}
        · 金额留 0 时按「数量 × 单价」计算
      </p>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="dialog = ''">取消</button>
        <button class="mom-btn primary" type="button" :disabled="saving" @click="submit">
          {{ saving ? '归集中…' : '确认归集' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
