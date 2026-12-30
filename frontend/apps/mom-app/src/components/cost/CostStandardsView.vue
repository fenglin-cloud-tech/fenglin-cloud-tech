<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import { COST_SOURCES, COST_STANDARD_STATUSES, MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { dateText, money, decimal, percentPoint } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [] })
const filters = reactive({ keyword: '', period: '', status: '' })
const detail = ref(null)
const versions = reactive({ loading: false, items: [] })
const releasing = ref(false)

const canRun = computed(() => props.permissionSet.has(MOM_PERMISSIONS.COST_RUN))
const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.COST_RUN]))

const periods = computed(() => [...new Set(state.items.map(item => item.period))].sort().reverse())

const visibleItems = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return state.items.filter(item =>
    (!filters.period || item.period === filters.period)
    && (!filters.status || item.status === filters.status)
    && (!keyword || [item.standardNo, item.materialCode, item.materialName]
      .some(value => String(value || '').toLowerCase().includes(keyword))))
})

const summary = computed(() => {
  const rows = visibleItems.value
  return {
    total: rows.length,
    released: rows.filter(item => item.status === 'RELEASED').length,
    draft: rows.filter(item => item.status === 'DRAFT').length,
    obsolete: rows.filter(item => item.status === 'OBSOLETE').length,
    avgUnitCost: rows.length
      ? rows.reduce((total, item) => total + Number(item.unitCost || 0), 0) / rows.length
      : 0
  }
})

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.costStandardList({})
    state.items = data.items || []
  } catch (error) {
    state.error = error.message || '标准成本加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

async function openDetail(row) {
  detail.value = row
  versions.loading = true
  versions.items = []
  try {
    const data = await client.value.costStandardVersions(row.materialId, row.plantId, row.period)
    versions.items = data.items || []
  } catch {
    versions.items = []
  } finally {
    versions.loading = false
  }
}

async function release(row) {
  if (!canRun.value) {
    showToast('缺少标准成本维护权限 mom:cost:run')
    return
  }
  if (row.status === 'RELEASED') {
    showToast('该版本已发布')
    return
  }
  releasing.value = true
  try {
    const updated = await client.value.releaseCostStandard(row.id)
    showToast(`${updated.standardNo} 已发布，旧版本自动废止`)
    if (detail.value?.id === row.id) {
      detail.value = updated
      await openDetail(updated)
    }
    await load()
  } catch (error) {
    showToast(error.message || '发布失败')
  } finally {
    releasing.value = false
  }
}

function lineSummary(item) {
  return [
    `料 ${money(item.materialCost)}`,
    `工 ${money(item.laborCost)}`,
    `费 ${money(item.overheadCost)}`
  ].join(' · ')
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索标准成本</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索标准编号、物料编码或名称" />
        </label>
        <label class="mom-field">
          <span>期间</span>
          <select v-model="filters.period" aria-label="按期间筛选标准成本">
            <option value="">全部期间</option>
            <option v-for="period in periods" :key="period" :value="period">{{ period }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按状态筛选标准成本">
            <option value="">全部状态</option>
            <option v-for="item in COST_STANDARD_STATUSES" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="filters.keyword = ''; filters.period = ''; filters.status = ''">
          重置
        </button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>标准成本版本</span>
        <strong>{{ summary.total }}</strong>
        <em>覆盖 {{ periods.length }} 个期间</em>
      </div>
      <div class="mom-metric">
        <span>已发布</span>
        <strong class="is-ok">{{ summary.released }}</strong>
        <em>参与实际成本结算与还原</em>
      </div>
      <div class="mom-metric">
        <span>草稿 / 废止</span>
        <strong>{{ summary.draft }} / {{ summary.obsolete }}</strong>
        <em>卷积生成后需发布生效</em>
      </div>
      <div class="mom-metric">
        <span>平均单件成本</span>
        <strong>{{ money(summary.avgUnitCost) }}</strong>
        <em>当前筛选范围</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载标准成本…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="标准成本加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!visibleItems.length"
      state="empty"
      title="没有匹配的标准成本"
      description="标准成本可由 BOM 逐层卷积生成，也可在真实接口中按成本行手工维护。"
    />

    <div v-else class="mom-card">
      <div class="mom-table-wrap">
        <table class="mom-table">
          <thead>
            <tr>
              <th>标准编号</th>
              <th>物料</th>
              <th>期间 / 版本</th>
              <th>状态</th>
              <th>来源</th>
              <th class="mom-num">单位成本</th>
              <th class="mom-hide-sm">料工费构成</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in visibleItems" :key="row.id">
              <td><code class="mom-cell-no">{{ row.standardNo }}</code></td>
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ row.materialCode }}</code>
                  <span class="mom-cell-sub">{{ row.materialName }}</span>
                </div>
              </td>
              <td class="mom-num">{{ row.period }} · V{{ row.version }}</td>
              <td><StatusBadge kind="costStandard" :value="row.status" /></td>
              <td class="mom-cell-sub">{{ COST_SOURCES.find(item => item.value === row.source)?.label || row.source }}</td>
              <td class="mom-num">{{ money(row.unitCost) }}</td>
              <td class="mom-hide-sm mom-cell-sub">{{ lineSummary(row) }}</td>
              <td class="mom-col-actions">
                <button class="mom-link" type="button" @click="openDetail(row)">明细</button>
                <button
                  v-if="row.status === 'DRAFT' && canRun"
                  class="mom-link"
                  type="button"
                  :disabled="releasing"
                  @click="release(row)"
                >
                  发布
                </button>
                <span v-if="row.status !== 'DRAFT' && !canRun" class="mom-muted">只读</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>标准成本按「物料 + 工厂 + 期间 + 版本」唯一，发布新版本时旧版本自动废止</span>
        <span class="mom-muted">维护需 <code>mom:cost:run</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="标准成本维护入口已按权限收起"
      description="当前角色可查看成本，发布与卷积需要以下授权："
    />

    <ModalShell
      v-if="detail"
      :title="`${detail.standardNo} · ${detail.materialName}`"
      :subtitle="`${detail.materialCode} · ${detail.period} · V${detail.version} · ${detail.plantId}`"
      width="820px"
      @close="detail = null"
    >
      <div class="mom-metric-grid">
        <div class="mom-metric">
          <span>单件标准成本</span>
          <strong>{{ money(detail.unitCost) }}</strong>
          <em>基准数量 {{ decimal(detail.baseQty, 2) }}</em>
        </div>
        <div class="mom-metric">
          <span>材料成本</span>
          <strong>{{ money(detail.materialCost) }}</strong>
          <em>{{ percentPoint(detail.totalCost ? detail.materialCost / detail.totalCost * 100 : 0) }} 占比</em>
        </div>
        <div class="mom-metric">
          <span>人工成本</span>
          <strong>{{ money(detail.laborCost) }}</strong>
          <em>{{ percentPoint(detail.totalCost ? detail.laborCost / detail.totalCost * 100 : 0) }} 占比</em>
        </div>
        <div class="mom-metric">
          <span>制造费用</span>
          <strong>{{ money(detail.overheadCost) }}</strong>
          <em>{{ percentPoint(detail.totalCost ? detail.overheadCost / detail.totalCost * 100 : 0) }} 占比</em>
        </div>
      </div>

      <div class="mom-panel" style="margin-top: 16px;">
        <div class="mom-panel-head">
          <h3>成本行</h3>
          <span class="mom-muted">{{ detail.lines?.length || 0 }} 行 · 材料 / 人工 / 制造费用</span>
        </div>
        <div class="mom-table-wrap">
          <table class="mom-table mom-table-compact">
            <thead>
              <tr>
                <th>#</th>
                <th>要素</th>
                <th>成本对象</th>
                <th class="mom-num">数量</th>
                <th class="mom-num">费率</th>
                <th class="mom-num">金额</th>
                <th>备注</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in detail.lines" :key="line.id || line.lineNo">
                <td class="mom-num">{{ line.lineNo }}</td>
                <td><StatusBadge kind="costElement" :value="line.element" /></td>
                <td class="mom-cell-sub">
                  {{ line.componentMaterialCode || line.operationCode || '—' }}
                  <span v-if="line.workCenterId" class="mom-cell-sub"> · {{ line.workCenterId }}</span>
                </td>
                <td class="mom-num">{{ decimal(line.quantity, 4) }} {{ line.unit }}</td>
                <td class="mom-num">{{ decimal(line.rate, 4) }}</td>
                <td class="mom-num">{{ money(line.amount) }}</td>
                <td class="mom-cell-sub">{{ line.remark || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="mom-panel" style="margin-top: 16px;">
        <div class="mom-panel-head">
          <h3>版本记录</h3>
          <span class="mom-muted">{{ detail.materialCode }} · {{ detail.period }}</span>
        </div>
        <StatusState v-if="versions.loading" title="正在加载版本…" />
        <div v-else-if="versions.items.length" class="mom-table-wrap">
          <table class="mom-table mom-table-compact">
            <thead>
              <tr>
                <th>版本</th>
                <th>状态</th>
                <th class="mom-num">单件成本</th>
                <th>发布人</th>
                <th>发布时间</th>
                <th>说明</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in versions.items" :key="item.id">
                <td>V{{ item.version }}</td>
                <td><StatusBadge kind="costStandard" :value="item.status" /></td>
                <td class="mom-num">{{ money(item.unitCost) }}</td>
                <td>{{ item.releasedBy || '—' }}</td>
                <td class="mom-cell-sub">{{ dateText(item.releasedAt) }}</td>
                <td class="mom-cell-sub">{{ item.description || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="mom-muted" style="padding: 12px;">暂无同期间版本记录。</p>
      </div>
    </ModalShell>
  </section>
</template>
