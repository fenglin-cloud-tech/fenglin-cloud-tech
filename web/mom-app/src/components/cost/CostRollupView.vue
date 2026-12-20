<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { decimal, money, percentPoint, today } from '../../format'
import { useCostOptions } from './useCostOptions'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast, options, loadOptions } = useCostOptions()

const form = reactive({
  materialId: '',
  plantId: '',
  period: today().slice(0, 7),
  laborRate: 45,
  overheadRate: 30,
  currency: 'CNY',
  description: ''
})
const tree = reactive({ loading: false, error: '', bom: null, rows: [] })
const result = ref(null)
const running = ref(false)
const error = ref('')

const canRun = computed(() => props.permissionSet.has(MOM_PERMISSIONS.COST_RUN))
const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.COST_RUN]))

const selectedMaterial = computed(() =>
  options.materials.find(item => item.id === form.materialId) || null)

const elementSummary = computed(() => {
  const lines = result.value?.lines || []
  const byElement = { MATERIAL: 0, LABOR: 0, OVERHEAD: 0 }
  lines.forEach(line => {
    byElement[line.element] = (byElement[line.element] || 0) + Number(line.amount || 0)
  })
  return byElement
})

function normalizeLine(line, depth = 1) {
  return {
    key: `t_${depth}_${line.id || line.seq || line.materialCode}`,
    depth,
    code: line.materialCode || line.componentMaterialCode || '',
    name: line.materialName || line.componentMaterialName || '',
    spec: line.spec || '',
    unit: line.unit || '',
    quantity: Number(line.quantity ?? line.qty ?? 0),
    lossRate: Number(line.lossRate ?? line.scrapRate ?? 0),
    children: line.children || []
  }
}

function flatten(nodes, depth = 1, rows = []) {
  nodes.forEach(node => {
    const row = normalizeLine(node, depth)
    rows.push(row)
    if (row.children.length) {
      flatten(row.children, depth + 1, rows)
    }
  })
  return rows
}

async function loadTree() {
  tree.error = ''
  tree.rows = []
  tree.bom = null
  if (!form.materialId) {
    return
  }
  tree.loading = true
  try {
    const data = await client.value.costBomTree(form.materialId)
    if (!data) {
      tree.error = '该物料未维护生效 BOM，无法按层卷积'
      return
    }
    tree.bom = data.bom
    tree.rows = flatten(data.lines || [])
  } catch (err) {
    tree.error = err.message || 'BOM 结构加载失败'
  } finally {
    tree.loading = false
  }
}

async function runRollup() {
  error.value = ''
  if (!form.materialId) {
    error.value = '请选择卷积物料'
    return
  }
  if (!form.plantId) {
    error.value = '请选择工厂'
    return
  }
  if (!(Number(form.laborRate) >= 0) || !(Number(form.overheadRate) >= 0)) {
    error.value = '人工费率与制造费用费率不能为负数'
    return
  }
  running.value = true
  try {
    result.value = await client.value.rollupCostStandard({
      materialId: form.materialId,
      plantId: form.plantId,
      period: form.period,
      laborRate: Number(form.laborRate || 0),
      overheadRate: Number(form.overheadRate || 0),
      currency: form.currency,
      description: form.description || `BOM 逐层卷积 ${form.period}`
    })
    showToast(`${result.value.standardNo} 已生成草稿，可在标准成本与版本中发布`)
  } catch (err) {
    error.value = err.message || '卷积失败'
    result.value = null
  } finally {
    running.value = false
  }
}

watch(() => form.materialId, loadTree)

onMounted(async () => {
  await loadOptions()
  form.plantId = options.plants[0]?.id || ''
  const preferred = options.materials.find(item => item.name?.includes('FLM-200'))
    || options.materials[0]
  form.materialId = preferred?.id || ''
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-card">
      <div class="mom-panel-head">
        <div>
          <h3>BOM 逐层卷积</h3>
          <span class="mom-muted">
            按生效 BOM 的直接组件逐层滚算，组件优先取已发布标准成本，无标准时按 BOM 递归或外购基价
          </span>
        </div>
        <span class="mom-muted">人工费率与制造费用费率按小时计</span>
      </div>
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>卷积物料</span>
          <select v-model="form.materialId" aria-label="卷积物料">
            <option value="">请选择物料</option>
            <option v-for="item in options.materials" :key="item.id" :value="item.id">
              {{ item.code }} · {{ item.name }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>工厂</span>
          <select v-model="form.plantId" aria-label="卷积工厂">
            <option v-for="item in options.plants" :key="item.id" :value="item.id">
              {{ item.code }} · {{ item.name }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>期间</span>
          <input v-model="form.period" type="month" aria-label="卷积期间" />
        </label>
        <label class="mom-field">
          <span>人工费率（元/小时）</span>
          <input v-model.number="form.laborRate" type="number" min="0" step="0.01" />
        </label>
        <label class="mom-field">
          <span>制造费用费率（元/小时）</span>
          <input v-model.number="form.overheadRate" type="number" min="0" step="0.01" />
        </label>
        <label class="mom-field">
          <span>币种</span>
          <select v-model="form.currency">
            <option value="CNY">CNY 人民币</option>
            <option value="USD">USD 美元</option>
          </select>
        </label>
        <label class="mom-field mom-field-full">
          <span>说明</span>
          <input v-model="form.description" type="text" maxlength="120" placeholder="费率调整、版本说明等" />
        </label>
      </div>
      <div class="mom-toolbar" style="margin-top: 8px;">
        <span class="mom-muted" style="font-size: 11.5px;">
          卷积结果为草稿标准成本，发布后参与实际成本结算、差异分析与成本还原。
        </span>
        <button v-if="canRun" class="mom-btn small primary" type="button" :disabled="running" @click="runRollup">
          {{ running ? '卷积中…' : '执行卷积' }}
        </button>
        <span v-else class="mom-muted" style="font-size: 11.5px;">当前角色仅可查看，卷积需 mom:cost:run</span>
      </div>
      <p v-if="error" class="mom-form-error">{{ error }}</p>
    </div>

    <div class="mom-cost-split">
      <div class="mom-panel">
        <div class="mom-panel-head">
          <h3>BOM 结构</h3>
          <span class="mom-muted">
            {{ tree.bom ? `${tree.bom.bomNo} · ${tree.bom.version}` : '选择物料后加载' }}
          </span>
        </div>
        <StatusState v-if="tree.loading" title="正在加载 BOM 结构…" />
        <StatusState
          v-else-if="tree.error"
          state="empty"
          :title="tree.error"
          description="可先在工艺与 BOM 中发布生效版本，或改选其他物料。"
        />
        <div v-else-if="tree.rows.length" class="mom-table-wrap">
          <table class="mom-table mom-table-compact">
            <thead>
              <tr>
                <th>物料 / 层级</th>
                <th class="mom-num">单位用量</th>
                <th class="mom-num">损耗率</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in tree.rows" :key="row.key">
                <td>
                  <div class="mom-cell-title" :style="`padding-left: ${(row.depth - 1) * 16}px`">
                    <span class="mom-muted">{{ '—'.repeat(Math.max(0, row.depth - 1)) }}</span>
                    <code class="mom-cell-no">{{ row.code }}</code>
                    <span class="mom-cell-sub">{{ row.name }}</span>
                  </div>
                </td>
                <td class="mom-num">{{ decimal(row.quantity, 4) }} {{ row.unit }}</td>
                <td class="mom-num">{{ decimal(row.lossRate, 2) }}%</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="mom-muted" style="padding: 12px;">暂无 BOM 结构。</p>
      </div>

      <div class="mom-panel">
        <div class="mom-panel-head">
          <h3>卷积结果</h3>
          <span class="mom-muted">
            {{ result ? `${result.standardNo} · V${result.version} · ${result.statusLabel}` : '尚未执行卷积' }}
          </span>
        </div>
        <StatusState
          v-if="!result"
          state="empty"
          title="尚未生成卷积结果"
          description="选择物料、工厂与期间后执行卷积，结果按料工费汇总。"
        />
        <template v-else>
          <div class="mom-metric-grid">
            <div class="mom-metric">
              <span>单件标准成本</span>
              <strong>{{ money(result.unitCost) }}</strong>
              <em>{{ selectedMaterial?.name || result.materialName }}</em>
            </div>
            <div class="mom-metric">
              <span>材料</span>
              <strong>{{ money(elementSummary.MATERIAL) }}</strong>
              <em>{{ percentPoint(result.totalCost ? elementSummary.MATERIAL / result.totalCost * 100 : 0) }}</em>
            </div>
            <div class="mom-metric">
              <span>人工</span>
              <strong>{{ money(elementSummary.LABOR) }}</strong>
              <em>{{ percentPoint(result.totalCost ? elementSummary.LABOR / result.totalCost * 100 : 0) }}</em>
            </div>
            <div class="mom-metric">
              <span>制造费用</span>
              <strong>{{ money(elementSummary.OVERHEAD) }}</strong>
              <em>{{ percentPoint(result.totalCost ? elementSummary.OVERHEAD / result.totalCost * 100 : 0) }}</em>
            </div>
          </div>
          <div class="mom-table-wrap" style="margin-top: 12px;">
            <table class="mom-table mom-table-compact">
              <thead>
                <tr>
                  <th>#</th>
                  <th>要素</th>
                  <th>组件 / 工序</th>
                  <th class="mom-num">数量</th>
                  <th class="mom-num">单价 / 费率</th>
                  <th class="mom-num">金额</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="line in result.lines" :key="line.id || line.lineNo">
                  <td class="mom-num">{{ line.lineNo }}</td>
                  <td><StatusBadge kind="costElement" :value="line.element" /></td>
                  <td>
                    <div class="mom-cell-title">
                      <code class="mom-cell-no">{{ line.componentMaterialCode || line.operationCode || '—' }}</code>
                      <span class="mom-cell-sub">{{ line.remark || '' }}</span>
                    </div>
                  </td>
                  <td class="mom-num">{{ decimal(line.quantity, 4) }} {{ line.unit }}</td>
                  <td class="mom-num">{{ decimal(line.rate, 4) }}</td>
                  <td class="mom-num">{{ money(line.amount) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </template>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="BOM 卷积入口已按权限收起"
      description="当前角色可查看 BOM 与成本口径，执行卷积需要以下授权："
    />
  </section>
</template>
