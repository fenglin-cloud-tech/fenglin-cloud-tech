<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { CRITICALITIES, EQUIPMENT_STATUSES } from '../../constants'
import { dateText, integer, percent, timeText } from '../../format'

const { client } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, running: 0, idle: 0, maintenance: 0, fault: 0, critical: 0, avgOee: 0 })
const filters = reactive({ keyword: '', status: '', criticality: '' })
const selected = ref(null)
const repairs = reactive({ loading: false, error: '', items: [] })

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.equipmentAssets({
      keyword: filters.keyword.trim(),
      status: filters.status,
      criticality: filters.criticality
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '设备台账加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

async function open(row) {
  selected.value = row
  repairs.items = []
  repairs.error = ''
  repairs.loading = true
  try {
    const data = await client.value.repairOrders({ keyword: row.code, size: 20 })
    repairs.items = data.items || []
  } catch (error) {
    repairs.error = error.message || '维修记录加载失败'
  } finally {
    repairs.loading = false
  }
}

let searchTimer = null
function onKeywordInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}

function resetFilters() {
  filters.keyword = ''
  filters.status = ''
  filters.criticality = ''
  load()
}

const filteredLabel = computed(() => {
  if (!filters.status) {
    return '全部状态'
  }
  return (EQUIPMENT_STATUSES.find(item => item.value === filters.status) || {}).label || filters.status
})

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索设备</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索设备编号、名称、型号或厂商" @input="onKeywordInput" />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按设备状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in EQUIPMENT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>关键度</span>
          <select v-model="filters.criticality" aria-label="按关键度筛选" @change="load">
            <option value="">全部关键度</option>
            <option v-for="item in CRITICALITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>设备总数</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>A 类关键设备 {{ integer(summary.critical) }} 台</em>
      </div>
      <div class="mom-metric">
        <span>运行中</span>
        <strong class="is-ok">{{ integer(summary.running) }}</strong>
        <em>待机 {{ integer(summary.idle) }} · 保养 {{ integer(summary.maintenance) }}</em>
      </div>
      <div class="mom-metric">
        <span>故障设备</span>
        <strong :class="summary.fault ? 'is-danger' : ''">{{ integer(summary.fault) }}</strong>
        <em>需维修工单闭环</em>
      </div>
      <div class="mom-metric">
        <span>平均 OEE</span>
        <strong :class="summary.avgOee >= 0.8 ? 'is-ok' : 'is-warn'">{{ percent(summary.avgOee) }}</strong>
        <em>{{ filteredLabel }} · 当前筛选口径</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载设备台账…" />
    <StatusState v-else-if="state.error" state="error" title="设备台账加载失败" :description="state.error" @retry="load" />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的设备"
      description="调整筛选条件；设备台账由设备主数据同步。"
    >
      <template #action>
        <button class="mom-btn" type="button" @click="resetFilters">清空筛选</button>
      </template>
    </StatusState>

    <div v-else class="mom-card">
      <div class="mom-table-wrap">
        <table class="mom-table">
          <thead>
            <tr>
              <th>设备编号</th>
              <th>设备名称 / 型号</th>
              <th>类别</th>
              <th>工作中心</th>
              <th>关键度</th>
              <th>OEE</th>
              <th class="mom-hide-md">MTBF / MTTR</th>
              <th class="mom-hide-sm">投运日期</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id" class="mom-row-clickable" @click="open(row)">
              <td><code class="mom-cell-no">{{ row.code }}</code></td>
              <td>
                <div class="mom-cell-title">
                  <span>{{ row.name }}</span>
                  <span class="mom-cell-sub">{{ row.model }} · {{ row.vendor }}</span>
                </div>
              </td>
              <td class="mom-muted">{{ row.category }}</td>
              <td>{{ row.workCenterName }}</td>
              <td><StatusBadge kind="criticality" :value="row.criticality" /></td>
              <td>
                <div class="mom-progress-cell">
                  <div class="mom-progress">
                    <span :style="{ width: `${Math.min(100, Math.round(row.oee * 100))}%` }" :class="{ 'is-low': row.oee < 0.75 }"></span>
                  </div>
                  <span class="mom-progress-text">{{ percent(row.oee) }}</span>
                </div>
              </td>
              <td class="mom-hide-md mom-num">{{ integer(row.mtbfHours) }} h / {{ integer(row.mttrMinutes) }} min</td>
              <td class="mom-hide-sm mom-muted">{{ dateText(row.commissionedAt) }}</td>
              <td><StatusBadge kind="equipment" :value="row.status" /></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 台设备，OEE 低于 75% 以红色进度标识</span>
        <span class="mom-muted">点击行查看设备档案与维修历史</span>
      </div>
    </div>

    <div v-if="selected" class="mom-drawer-mask" @click.self="selected = null">
      <aside class="mom-drawer" style="width: min(760px, 94vw);" aria-label="设备档案">
        <header class="mom-drawer-head">
          <div class="mom-drawer-title">
            <span class="mom-kicker">{{ selected.category }} · 设备档案</span>
            <h2>{{ selected.code }} · {{ selected.name }}</h2>
            <div class="mom-inline-meta">
              <StatusBadge kind="equipment" :value="selected.status" />
              <StatusBadge kind="criticality" :value="selected.criticality" />
              <span class="mom-muted">{{ selected.workCenterName }}</span>
            </div>
          </div>
          <button class="mom-icon-btn" type="button" aria-label="关闭" @click="selected = null">×</button>
        </header>
        <div class="mom-drawer-body">
          <div class="mom-detail-grid">
            <div><span>型号</span><strong>{{ selected.model }}</strong><em>{{ selected.vendor }}</em></div>
            <div><span>安装位置</span><strong>{{ selected.location }}</strong><em>{{ selected.workCenterCode }}</em></div>
            <div><span>投运日期</span><strong>{{ dateText(selected.commissionedAt) }}</strong><em>{{ selected.owner }}</em></div>
            <div><span>MTBF</span><strong>{{ integer(selected.mtbfHours) }} h</strong><em>平均无故障时间</em></div>
            <div><span>MTTR</span><strong>{{ integer(selected.mttrMinutes) }} min</strong><em>平均修复时间</em></div>
            <div><span>当前 OEE</span><strong>{{ percent(selected.oee) }}</strong><em>可用率 × 性能 × 质量</em></div>
          </div>

          <section class="mom-detail-section">
            <div class="mom-section-head">
              <h3>维修历史</h3>
              <span class="mom-muted">按设备编号关联维修工单</span>
            </div>
            <StatusState v-if="repairs.loading" title="正在加载维修记录…" />
            <p v-else-if="repairs.error" class="mom-form-error">{{ repairs.error }}</p>
            <div v-else-if="!repairs.items.length" class="mom-inline-empty">暂无维修记录</div>
            <div v-else class="mom-card">
              <div class="mom-table-wrap">
                <table class="mom-table mom-table-compact">
                  <thead>
                    <tr>
                      <th>维修单</th>
                      <th>故障</th>
                      <th>报修时间</th>
                      <th>停机</th>
                      <th>状态</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="row in repairs.items" :key="row.id">
                      <td><code class="mom-cell-no">{{ row.repairNo }}</code></td>
                      <td>{{ row.faultType }} · {{ row.description }}</td>
                      <td class="mom-muted">{{ timeText(row.reportedAt) }}</td>
                      <td class="mom-num">{{ integer(row.downMinutes) }} min</td>
                      <td><StatusBadge kind="repair" :value="row.status" /></td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </section>
        </div>
      </aside>
    </div>
  </section>
</template>
