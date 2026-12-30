<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import { MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { dateText, decimal, money, percentPoint, timeText, today } from '../../format'
import { useCostOptions } from './useCostOptions'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast, options, loadOptions } = useCostOptions()

const state = reactive({ loading: true, error: '', runs: [], wip: [] })
const filters = reactive({ period: today().slice(0, 7) })
const selectedRun = ref(null)
const selectedSettlement = ref(null)
const detail = reactive({ loading: false, error: '' })
const dialog = ref(false)
const saving = ref(false)
const formError = ref('')
const form = reactive({ period: today().slice(0, 7), plantId: '', remark: '' })
const orderRows = ref([])

const canRun = computed(() => props.permissionSet.has(MOM_PERMISSIONS.COST_RUN))
const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.COST_RUN]))

const summary = computed(() => {
  const run = selectedRun.value
  if (!run) {
    return { actual: 0, standard: 0, variance: 0, transferred: 0, closing: 0 }
  }
  return {
    actual: run.totalActual,
    standard: run.totalStandard,
    variance: run.totalVariance,
    transferred: run.totalTransferred,
    closing: run.totalClosingWip
  }
})

const settlements = computed(() => selectedRun.value?.settlements || [])

const selectedRows = computed(() => orderRows.value.filter(item => item.checked))

function elementRows(settlement) {
  if (!settlement) {
    return []
  }
  const total = value => value.opening + value.current + value.transferred + value.closing
  const rows = [
    { label: '期初在制', material: settlement.openingMaterial, labor: settlement.openingLabor,
      overhead: settlement.openingOverhead, total: settlement.openingWip },
    { label: '本期归集', material: settlement.actualMaterial, labor: settlement.actualLabor,
      overhead: settlement.actualOverhead, total: settlement.actualTotal },
    { label: '完工结转', material: settlement.transferredMaterial, labor: settlement.transferredLabor,
      overhead: settlement.transferredOverhead, total: settlement.transferredCost },
    { label: '期末在制', material: settlement.closingMaterial, labor: settlement.closingLabor,
      overhead: settlement.closingOverhead, total: settlement.closingWip }
  ]
  return rows.map(row => ({ ...row, check: total(row) }))
}

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [runPage, wipPage] = await Promise.all([
      client.value.costRuns({ period: filters.period }),
      client.value.wipBalances({ period: filters.period })
    ])
    state.runs = runPage.items || []
    state.wip = wipPage.items || []
    if (!state.runs.some(item => item.id === selectedRun.value?.id)) {
      selectedRun.value = null
      selectedSettlement.value = null
      if (state.runs.length) {
        await selectRun(state.runs[0])
      }
    } else if (selectedRun.value) {
      await selectRun(selectedRun.value)
    }
  } catch (error) {
    state.error = error.message || '成本结算加载失败'
    state.runs = []
    state.wip = []
  } finally {
    state.loading = false
  }
}

async function selectRun(run) {
  detail.loading = true
  detail.error = ''
  try {
    const data = await client.value.costRun(run.id)
    selectedRun.value = data
    selectedSettlement.value = data.settlements?.[0] || null
  } catch (error) {
    detail.error = error.message || '结算明细加载失败'
    selectedRun.value = run
    selectedSettlement.value = null
  } finally {
    detail.loading = false
  }
}

function openCreate() {
  form.period = filters.period || today().slice(0, 7)
  form.plantId = options.plants[0]?.id || ''
  form.remark = ''
  formError.value = ''
  orderRows.value = options.orders.map(item => ({
    ...item,
    checked: ['RELEASED', 'IN_PROGRESS'].includes(item.status),
    completedQty: Number(item.quantity || 0)
  }))
  dialog.value = true
}

async function submit() {
  formError.value = ''
  const rows = selectedRows.value
  if (!rows.length) {
    formError.value = '请选择参与结算的工单'
    return
  }
  if (rows.some(item => !(Number(item.completedQty) >= 0))) {
    formError.value = '完工数量不能为负数'
    return
  }
  saving.value = true
  try {
    const run = await client.value.runCostSettlement({
      period: form.period,
      plantId: form.plantId,
      remark: form.remark,
      orders: rows.map(item => ({ orderId: item.id, completedQty: Number(item.completedQty || 0) }))
    })
    dialog.value = false
    filters.period = form.period
    showToast(`${run.runNo} 结算完成，覆盖 ${run.orderCount} 张工单`)
    await load()
    await selectRun(run)
  } catch (error) {
    formError.value = error.message || '成本结算失败'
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
          <span>期间</span>
          <input v-model="filters.period" type="month" aria-label="结算期间" @change="load" />
        </label>
        <span class="mom-muted" style="font-size: 11.5px;">
          期初 + 本期归集 − 完工结转 = 期末在制；结算同时生成价差量差
        </span>
      </div>
      <div class="mom-toolbar-group">
        <button v-if="canRun" class="mom-btn small primary" type="button" @click="openCreate">
          执行期间结算
        </button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>本期实际成本</span>
        <strong>{{ money(summary.actual) }}</strong>
        <em>{{ selectedRun?.orderCount || 0 }} 张工单</em>
      </div>
      <div class="mom-metric">
        <span>标准成本</span>
        <strong>{{ money(summary.standard) }}</strong>
        <em>已发布标准 × 完工数量</em>
      </div>
      <div class="mom-metric">
        <span>成本差异</span>
        <strong :class="summary.variance < 0 ? 'is-ok' : 'is-warn'">{{ money(summary.variance) }}</strong>
        <em>{{ summary.variance < 0 ? '节约（有利）' : summary.variance > 0 ? '超支（不利）' : '无差异' }}</em>
      </div>
      <div class="mom-metric">
        <span>期末在制</span>
        <strong>{{ money(summary.closing) }}</strong>
        <em>已结转 {{ money(summary.transferred) }}</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载成本结算…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="成本结算加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.runs.length"
      state="empty"
      title="本期间尚未执行成本结算"
      :description="`选择工单与完工数量后执行 ${filters.period} 期间结算，将生成结算批次、在制余额与差异。`"
    >
      <template #action>
        <button v-if="canRun" class="mom-btn" type="button" @click="openCreate">执行期间结算</button>
      </template>
    </StatusState>

    <template v-else>
      <div class="mom-panel">
        <div class="mom-panel-head">
          <h3>结算批次</h3>
          <span class="mom-muted">{{ state.runs.length }} 个批次</span>
        </div>
        <div class="mom-table-wrap">
          <table class="mom-table mom-table-compact">
            <thead>
              <tr>
                <th>批次号</th>
                <th>期间</th>
                <th>状态</th>
                <th class="mom-num">工单数</th>
                <th class="mom-num">实际成本</th>
                <th class="mom-num">结转成本</th>
                <th class="mom-num">期末在制</th>
                <th class="mom-num">差异</th>
                <th>执行人 / 时间</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="run in state.runs"
                :key="run.id"
                class="mom-row-clickable"
                :class="{ 'is-selected': run.id === selectedRun?.id }"
                @click="selectRun(run)"
              >
                <td><code class="mom-cell-no">{{ run.runNo }}</code></td>
                <td class="mom-num">{{ run.period }}</td>
                <td><StatusBadge kind="costRun" :value="run.status" /></td>
                <td class="mom-num">{{ run.orderCount }}</td>
                <td class="mom-num">{{ money(run.totalActual) }}</td>
                <td class="mom-num">{{ money(run.totalTransferred) }}</td>
                <td class="mom-num">{{ money(run.totalClosingWip) }}</td>
                <td class="mom-num" :class="run.totalVariance < 0 ? 'mom-ok-text' : 'mom-danger-text'">
                  {{ money(run.totalVariance) }}
                </td>
                <td class="mom-cell-sub">{{ run.runBy }} · {{ timeText(run.runAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <StatusState v-if="detail.loading" title="正在加载结算明细…" />
      <StatusState
        v-else-if="detail.error"
        state="error"
        title="结算明细加载失败"
        :description="detail.error"
        @retry="selectRun(selectedRun)"
      />
      <div v-else-if="selectedRun" class="mom-panel">
        <div class="mom-panel-head">
          <h3>{{ selectedRun.runNo }} · 工单结算</h3>
          <span class="mom-muted">
            {{ selectedRun.period }} · 实际 {{ money(selectedRun.totalActual) }}
            · 标准 {{ money(selectedRun.totalStandard) }}
          </span>
        </div>
        <div class="mom-table-wrap">
          <table class="mom-table mom-table-compact">
            <thead>
              <tr>
                <th>工单 / 物料</th>
                <th class="mom-num">完工 / 订单</th>
                <th class="mom-num">期初在制</th>
                <th class="mom-num">本期实际</th>
                <th class="mom-num">标准成本</th>
                <th class="mom-num">完工结转</th>
                <th class="mom-num">期末在制</th>
                <th class="mom-num">单位成本</th>
                <th class="mom-num">差异</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="row in settlements"
                :key="row.id"
                class="mom-row-clickable"
                :class="{ 'is-selected': row.id === selectedSettlement?.id }"
                @click="selectedSettlement = row"
              >
                <td>
                  <div class="mom-cell-title">
                    <code class="mom-cell-no">{{ row.orderNo }}</code>
                    <span class="mom-cell-sub">{{ row.materialCode }}</span>
                  </div>
                </td>
                <td class="mom-num">{{ decimal(row.completedQty, 2) }} / {{ decimal(row.orderQty, 2) }}</td>
                <td class="mom-num">{{ money(row.openingWip) }}</td>
                <td class="mom-num">{{ money(row.actualTotal) }}</td>
                <td class="mom-num">{{ money(row.standardTotal) }}</td>
                <td class="mom-num">{{ money(row.transferredCost) }}</td>
                <td class="mom-num">{{ money(row.closingWip) }}</td>
                <td class="mom-num">{{ money(row.unitCost) }}</td>
                <td class="mom-num" :class="row.varianceTotal < 0 ? 'mom-ok-text' : 'mom-danger-text'">
                  {{ money(row.varianceTotal) }}
                </td>
                <td><StatusBadge kind="wip" :value="row.status" /></td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-if="selectedSettlement" class="mom-panel" style="margin-top: 16px;">
          <div class="mom-panel-head">
            <h3>{{ selectedSettlement.orderNo }} · 料工费结转</h3>
            <span class="mom-muted">
              单位成本 {{ money(selectedSettlement.unitCost) }} ·
              {{ percentPoint(selectedSettlement.orderQty ? selectedSettlement.completedQty / selectedSettlement.orderQty * 100 : 0) }} 完工
            </span>
          </div>
          <div class="mom-table-wrap">
            <table class="mom-table mom-table-compact">
              <thead>
                <tr>
                  <th>项目</th>
                  <th class="mom-num">材料</th>
                  <th class="mom-num">人工</th>
                  <th class="mom-num">制造费用</th>
                  <th class="mom-num">合计</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in elementRows(selectedSettlement)" :key="row.label">
                  <td>{{ row.label }}</td>
                  <td class="mom-num">{{ money(row.material) }}</td>
                  <td class="mom-num">{{ money(row.labor) }}</td>
                  <td class="mom-num">{{ money(row.overhead) }}</td>
                  <td class="mom-num">{{ money(row.total) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <div class="mom-panel">
        <div class="mom-panel-head">
          <h3>在制余额</h3>
          <span class="mom-muted">{{ filters.period }} · {{ state.wip.length }} 张工单</span>
        </div>
        <div v-if="state.wip.length" class="mom-table-wrap">
          <table class="mom-table mom-table-compact">
            <thead>
              <tr>
                <th>工单</th>
                <th class="mom-num">期初</th>
                <th class="mom-num">本期归集</th>
                <th class="mom-num">完工结转</th>
                <th class="mom-num">期末在制</th>
                <th>状态</th>
                <th>更新时间</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in state.wip" :key="row.id">
                <td>
                  <div class="mom-cell-title">
                    <code class="mom-cell-no">{{ row.orderNo }}</code>
                    <span class="mom-cell-sub">{{ row.materialCode }}</span>
                  </div>
                </td>
                <td class="mom-num">{{ money(row.openingWip) }}</td>
                <td class="mom-num">{{ money(row.currentTotal) }}</td>
                <td class="mom-num">{{ money(row.transferredCost) }}</td>
                <td class="mom-num">{{ money(row.closingWip) }}</td>
                <td><StatusBadge kind="wip" :value="row.status" /></td>
                <td class="mom-cell-sub">{{ dateText(row.updatedAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="mom-muted" style="padding: 12px;">本期间暂未生成在制余额。</p>
      </div>
    </template>

    <PermissionNote
      :notes="notes"
      title="期间结算入口已按权限收起"
      description="当前角色可查看结算与在制，执行结算需要以下授权："
    />

    <ModalShell
      v-if="dialog"
      title="执行期间成本结算"
      subtitle="按工单汇总本期归集，并根据完工比例结转到完工入库成本"
      width="720px"
      @close="dialog = false"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>期间</span>
          <input v-model="form.period" type="month" aria-label="结算期间" />
        </label>
        <label class="mom-field">
          <span>工厂</span>
          <select v-model="form.plantId" aria-label="结算工厂">
            <option v-for="item in options.plants" :key="item.id" :value="item.id">
              {{ item.code }} · {{ item.name }}
            </option>
          </select>
        </label>
        <label class="mom-field mom-field-full">
          <span>备注</span>
          <input v-model="form.remark" type="text" maxlength="120" placeholder="月结批次说明" />
        </label>
      </div>
      <div class="mom-panel" style="margin-top: 12px;">
        <div class="mom-panel-head">
          <h3>参与结算的工单</h3>
          <span class="mom-muted">已选 {{ selectedRows.length }} / {{ orderRows.length }}</span>
        </div>
        <div class="mom-table-wrap" style="max-height: 300px; overflow: auto;">
          <table class="mom-table mom-table-compact">
            <thead>
              <tr>
                <th>选择</th>
                <th>工单 / 物料</th>
                <th class="mom-num">订单数量</th>
                <th class="mom-num">完工数量</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in orderRows" :key="row.id">
                <td>
                  <input v-model="row.checked" type="checkbox" :aria-label="`选择 ${row.orderNo}`" />
                </td>
                <td>
                  <div class="mom-cell-title">
                    <code class="mom-cell-no">{{ row.orderNo }}</code>
                    <span class="mom-cell-sub">{{ row.materialCode }} · {{ row.status }}</span>
                  </div>
                </td>
                <td class="mom-num">{{ decimal(row.quantity, 2) }} {{ row.unit }}</td>
                <td class="mom-num">
                  <input
                    v-model.number="row.completedQty"
                    class="mom-inline-input"
                    type="number"
                    min="0"
                    step="0.01"
                    :disabled="!row.checked"
                    :aria-label="`${row.orderNo} 完工数量`"
                  />
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="dialog = false">取消</button>
        <button class="mom-btn primary" type="button" :disabled="saving" @click="submit">
          {{ saving ? '结算中…' : '执行结算' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
