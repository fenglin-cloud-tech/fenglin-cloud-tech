<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { STOCKTAKE_STATUSES } from '../../constants'
import { currency, dateText, quantity } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  selected: { type: Object, default: null },
  selectedLoading: { type: Boolean, default: false },
  selectedError: { type: String, default: '' },
  warehouses: { type: Array, default: () => [] },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits([
  'search', 'page-change', 'open', 'create', 'count', 'close-stocktake', 'back', 'retry', 'retry-detail'
])

const filters = reactive({ status: 'ALL', warehouseId: 'ALL' })
const createOpen = ref(false)
const countOpen = ref(false)
const error = ref('')
const busy = ref(false)

const createForm = reactive({ warehouseId: props.warehouses[0]?.id || '', plannedAt: '', owner: '', remark: '' })
const countLines = reactive([])

const canCount = computed(() => props.permissionSet?.has('scm:inventory:adjust'))

function search() {
  emit('search', { ...filters })
}

function openCreate() {
  error.value = ''
  createForm.warehouseId = props.warehouses[0]?.id || ''
  createForm.plannedAt = ''
  createForm.owner = ''
  createForm.remark = ''
  createOpen.value = true
}

function submitCreate() {
  error.value = ''
  if (!createForm.warehouseId) {
    error.value = '请选择盘点仓库'
    return
  }
  busy.value = true
  emit('create', { ...createForm })
  busy.value = false
  createOpen.value = false
}

function openCount() {
  if (!props.selected) {
    return
  }
  countLines.splice(0, countLines.length)
  ;(props.selected.lines || []).forEach(line => {
    countLines.push({
      lineId: line.id,
      materialId: line.materialId,
      materialCode: line.materialCode,
      materialName: line.materialName,
      unit: line.unit,
      bookQty: line.bookQty,
      cost: line.cost,
      countedQty: Number(line.countedQty || 0)
    })
  })
  error.value = ''
  countOpen.value = true
}

function submitCount() {
  error.value = ''
  if (countLines.some(line => !Number.isFinite(Number(line.countedQty)) || Number(line.countedQty) < 0)) {
    error.value = '盘点数量需为不小于 0 的数字'
    return
  }
  busy.value = true
  emit('count', props.selected.id, countLines.map(line => ({ lineId: line.lineId, countedQty: Number(line.countedQty) })))
  busy.value = false
  countOpen.value = false
}

const diffPreview = computed(() => countLines.reduce((sum, line) =>
  sum + (Number(line.countedQty) - Number(line.bookQty)) * Number(line.cost || 0), 0))

defineExpose({ submitCreate, submitCount })
</script>

<template>
  <section>
    <template v-if="selected || selectedLoading || selectedError">
      <div class="scm-back-line">
        <button class="scm-btn small ghost" type="button" @click="emit('back')">← 返回盘点列表</button>
        <span v-if="selected">盘点单 / {{ selected.no }}</span>
      </div>

      <StatusState v-if="selectedLoading" state="loading" title="正在加载盘点明细…" />
      <StatusState v-else-if="selectedError" state="error" title="盘点明细加载失败" :description="selectedError" @retry="emit('retry-detail')" />
      <template v-else-if="selected">
        <div class="scm-detail-hero">
          <div>
            <div class="scm-detail-title">
              <h2>{{ selected.warehouseName }} · 库存盘点</h2>
              <StatusBadge kind="stocktake" :value="selected.status" />
            </div>
            <div class="scm-hero-meta">
              <span class="scm-cell-no">{{ selected.no }}</span>
              <span>计划 {{ dateText(selected.plannedAt) }}</span>
              <span>盘点人 {{ selected.owner }}</span>
              <span>差异 {{ selected.diffCount }} 行</span>
            </div>
          </div>
          <div class="scm-hero-amount">
            <span>差异金额</span>
            <strong>{{ currency(selected.diffAmount) }}</strong>
            <em>{{ selected.lines.length }} 行明细</em>
          </div>
        </div>

        <div class="scm-detail-toolbar">
          <button
            class="scm-btn primary"
            type="button"
            :disabled="!canCount || selected.status === 'CLOSED'"
            :title="!canCount ? '缺少权限 scm:inventory:adjust' : selected.status === 'CLOSED' ? '盘点单已关闭' : ''"
            @click="openCount"
          >
            录入盘点数量
          </button>
          <button
            class="scm-btn"
            type="button"
            :disabled="!canCount || selected.status === 'CLOSED' || selected.status === 'DRAFT'"
            title="按盘点结果调整库存并关闭盘点单"
            @click="emit('close-stocktake', selected)"
          >
            差异调整并关闭
          </button>
          <span class="scm-toolbar-note">{{ selected.remark }}</span>
        </div>

        <div class="scm-table-wrap">
          <table class="scm-table">
            <thead>
              <tr>
                <th>物料</th>
                <th class="scm-cell-amount">账面数量</th>
                <th class="scm-cell-amount">实盘数量</th>
                <th class="scm-cell-amount">差异</th>
                <th class="scm-cell-amount">差异金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in selected.lines" :key="line.id">
                <td>
                  <div class="scm-cell-main">
                    <strong>{{ line.materialName }}</strong>
                    <span class="scm-cell-sub scm-cell-no">{{ line.materialCode }}</span>
                  </div>
                </td>
                <td class="scm-cell-amount scm-num">{{ quantity(line.bookQty) }} {{ line.unit }}</td>
                <td class="scm-cell-amount scm-num">{{ quantity(line.countedQty) }} {{ line.unit }}</td>
                <td class="scm-cell-amount scm-num" :class="line.diffQty > 0 ? 'scm-ok-text' : line.diffQty < 0 ? 'scm-danger-text' : ''">
                  {{ line.diffQty > 0 ? '+' : '' }}{{ quantity(line.diffQty) }}
                </td>
                <td class="scm-cell-amount scm-num">{{ currency(line.diffAmount) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p class="scm-list-foot scm-muted">
          关闭盘点将生成盘盈亏调整流水，并按移动加权平均成本调整库存金额。
        </p>
      </template>
    </template>

    <template v-else>
      <PermissionNote
        :notes="permissionNotes"
        title="盘点操作已按权限收起"
        description="当前角色可查看盘点单，以下操作已隐藏或禁用："
      />

      <div class="scm-toolbar">
        <div class="scm-filters">
          <label class="scm-field">
            <span class="scm-field-label">状态</span>
            <select v-model="filters.status" class="scm-select">
              <option value="ALL">全部状态</option>
              <option v-for="item in STOCKTAKE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="scm-field">
            <span class="scm-field-label">仓库</span>
            <select v-model="filters.warehouseId" class="scm-select">
              <option value="ALL">全部仓库</option>
              <option v-for="item in warehouses" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <button class="scm-btn primary" type="button" @click="search">查询</button>
        </div>
        <div class="scm-toolbar-right">
          <button
            class="scm-btn primary"
            type="button"
            :disabled="!canCount"
            :title="canCount ? '' : '缺少权限 scm:inventory:adjust'"
            @click="openCreate"
          >
            新建盘点
          </button>
          <button class="scm-btn" type="button" @click="emit('search', { ...filters })">刷新</button>
        </div>
      </div>

      <StatusState v-if="loading" state="loading" title="正在加载盘点单…" />
      <StatusState v-else-if="error" state="error" title="盘点单加载失败" :description="error" @retry="emit('retry')" />
      <StatusState v-else-if="!items.length" state="empty" title="暂无盘点单" description="新建盘点后录入实盘数量。" />
      <template v-else>
        <div class="scm-table-wrap">
          <table class="scm-table">
            <thead>
              <tr>
                <th>盘点单</th>
                <th>仓库</th>
                <th>计划日期</th>
                <th>盘点人</th>
                <th class="scm-cell-amount">差异行</th>
                <th class="scm-cell-amount">差异金额</th>
                <th>状态</th>
                <th class="scm-actions-cell">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in items" :key="item.id" class="is-clickable" @click="emit('open', item.id)">
                <td>
                  <div class="scm-cell-main">
                    <strong class="scm-cell-no">{{ item.no }}</strong>
                    <span class="scm-cell-sub">{{ item.lines?.length ? `${item.lines.length} 行` : '明细见详情' }} · {{ item.remark }}</span>
                  </div>
                </td>
                <td>{{ item.warehouseName }}</td>
                <td class="scm-cell-date">{{ dateText(item.plannedAt) }}</td>
                <td>{{ item.owner }}</td>
                <td class="scm-cell-amount scm-num" :class="item.diffCount ? 'scm-danger-text' : ''">{{ item.diffCount }}</td>
                <td class="scm-cell-amount scm-num">{{ currency(item.diffAmount) }}</td>
                <td><StatusBadge kind="stocktake" :value="item.status" /></td>
                <td class="scm-actions-cell" @click.stop>
                  <button class="scm-btn small" type="button" @click="emit('open', item.id)">盘点明细</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager :total="total" :page="page" :size="size" @change="page => emit('page-change', page)" />
      </template>
    </template>

    <div v-if="createOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="新建盘点">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>新建库存盘点</h2><p>按仓库当前在库明细生成盘点表，录入实盘数量后调整差异。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="createOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <div class="scm-form-grid">
            <label class="scm-field">
              <span class="scm-field-label scm-required">盘点仓库</span>
              <select v-model="createForm.warehouseId" class="scm-select">
                <option v-for="item in warehouses" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="scm-field"><span class="scm-field-label">计划日期</span><input v-model="createForm.plannedAt" class="scm-input" type="date" /></label>
            <label class="scm-field"><span class="scm-field-label">盘点人</span><input v-model="createForm.owner" class="scm-input" placeholder="默认当前用户" /></label>
            <label class="scm-field"><span class="scm-field-label">备注</span><input v-model="createForm.remark" class="scm-input" /></label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">盘点单创建后可录入实盘数量。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="createOpen = false">取消</button>
            <button class="scm-btn primary" type="button" @click="submitCreate">创建盘点</button>
          </div>
        </footer>
      </div>
    </div>

    <div v-if="countOpen && selected" class="scm-overlay" role="dialog" aria-modal="true" aria-label="录入盘点数量">
      <div class="scm-dialog wide">
        <header class="scm-dialog-head">
          <div><h2>录入盘点数量 · {{ selected.no }}</h2><p>差异将实时计算，关闭盘点后生成盘盈亏调整。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="countOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <div class="scm-table-wrap">
            <table class="scm-mini-table">
              <thead>
                <tr>
                  <th>物料</th>
                  <th class="scm-cell-amount">账面</th>
                  <th class="scm-cell-amount">实盘</th>
                  <th class="scm-cell-amount">差异</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="line in countLines" :key="line.lineId">
                  <td>
                    <div class="scm-cell-main">
                      <strong>{{ line.materialName }}</strong>
                      <span class="scm-cell-sub scm-cell-no">{{ line.materialCode }}</span>
                    </div>
                  </td>
                  <td class="scm-cell-amount scm-num">{{ quantity(line.bookQty) }} {{ line.unit }}</td>
                  <td class="scm-cell-amount">
                    <input v-model.number="line.countedQty" class="scm-input scm-input-sm" type="number" min="0" :aria-label="`${line.materialName}实盘数量`" />
                  </td>
                  <td class="scm-cell-amount scm-num" :class="Number(line.countedQty) - Number(line.bookQty) < 0 ? 'scm-danger-text' : 'scm-ok-text'">
                    {{ Number(line.countedQty) - Number(line.bookQty) > 0 ? '+' : '' }}{{ quantity(Number(line.countedQty) - Number(line.bookQty)) }}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="scm-line-total">
            <span>预计差异金额</span>
            <strong class="scm-num">{{ currency(diffPreview) }}</strong>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">盘点数量以实盘为准，保存后状态为「盘点中 / 有差异」。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="countOpen = false">取消</button>
            <button class="scm-btn primary" type="button" @click="submitCount">保存盘点结果</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
