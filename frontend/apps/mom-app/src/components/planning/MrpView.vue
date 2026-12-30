<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { LOT_POLICIES, MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, runActionState } from '../../permissions'
import { dateText, decimal, integer, timeText, today } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const loading = ref(true)
const error = ref('')
const running = ref(false)
const run = ref(null)
const tab = ref('gross')
const params = reactive({
  demandDate: today(),
  horizonDays: 30,
  lotPolicy: 'LOT_FOR_LOT',
  includeInventory: true,
  safetyStockMode: 'MATERIAL',
  planScope: 'CONFIRMED_MPS'
})

const runAction = computed(() => runActionState({
  permissionSet: props.permissionSet,
  permission: MOM_PERMISSIONS.PLAN_RUN,
  label: 'MRP 运算'
}))
const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.PLAN_RUN]))
const results = computed(() => run.value?.results || [])
const plannedOrders = computed(() => results.value.filter(item => item.plannedOrderQty > 0))

const tabs = [
  { key: 'gross', label: '毛需求' },
  { key: 'net', label: '净需求' },
  { key: 'orders', label: '计划订单' }
]

async function load() {
  loading.value = true
  error.value = ''
  try {
    run.value = await client.value.latestMrpRun()
    applyParams()
  } catch (err) {
    if (err.status === 404) {
      run.value = null
    } else {
      error.value = err.message || 'MRP 运行结果加载失败'
    }
  } finally {
    loading.value = false
  }
}

function applyParams() {
  if (!run.value?.params) {
    return
  }
  Object.assign(params, run.value.params)
}

async function execute() {
  if (!runAction.value.allowed || running.value) {
    return
  }
  running.value = true
  error.value = ''
  try {
    run.value = await client.value.runMrp({ ...params })
    showToast(`MRP 运算完成：${run.value.runNo}，生成 ${run.value.summary.plannedOrders} 个计划订单`)
  } catch (err) {
    error.value = err.message || 'MRP 运算失败'
  } finally {
    running.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-plan-layout">
      <div class="mom-card mom-param-card">
        <div class="mom-panel-head">
          <h3>MRP 运行参数</h3>
          <span class="mom-muted">按已确认 MPS 展开</span>
        </div>
        <div class="mom-form-grid">
          <label class="mom-field">
            <span>需求日期</span>
            <input v-model="params.demandDate" type="date" />
          </label>
          <label class="mom-field">
            <span>计划展望期（天）</span>
            <input v-model.number="params.horizonDays" type="number" min="1" max="180" />
          </label>
          <label class="mom-field">
            <span>批量策略</span>
            <select v-model="params.lotPolicy">
              <option v-for="item in LOT_POLICIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="mom-field">
            <span>安全库存口径</span>
            <select v-model="params.safetyStockMode">
              <option value="MATERIAL">按物料安全库存</option>
              <option value="NONE">不扣减安全库存</option>
            </select>
          </label>
          <label class="mom-field">
            <span>计划范围</span>
            <select v-model="params.planScope">
              <option value="CONFIRMED_MPS">已确认 MPS</option>
              <option value="ALL_MPS">全部 MPS（含草稿）</option>
            </select>
          </label>
          <label class="mom-check mom-field-full">
            <input v-model="params.includeInventory" type="checkbox" />
            <span>考虑现有库存与预计入库（净需求 = 毛需求 + 安全库存 − 库存 − 预计入库）</span>
          </label>
        </div>
        <div class="mom-param-actions">
          <button
            class="mom-btn primary"
            type="button"
            :disabled="!runAction.allowed || running"
            :title="runAction.allowed ? '执行 MRP 运算' : runAction.reason"
            @click="execute"
          >
            {{ running ? '运算中…' : '执行 MRP' }}
          </button>
          <button class="mom-btn" type="button" @click="load">刷新结果</button>
        </div>
        <p v-if="!runAction.allowed" class="mom-form-hint">{{ runAction.reason }}</p>
      </div>

      <div class="mom-card mom-run-card">
        <div class="mom-panel-head">
          <h3>最近一次运行</h3>
          <span class="mom-muted">{{ run ? timeText(run.createdAt) : '尚未运行' }}</span>
        </div>
        <div v-if="run" class="mom-run-meta">
          <div><span>运行编号</span><strong><code>{{ run.runNo }}</code></strong></div>
          <div><span>耗时</span><strong>{{ integer(run.durationMs) }} ms</strong></div>
          <div><span>需求日期</span><strong>{{ dateText(run.params?.demandDate) }}</strong></div>
          <div><span>批量策略</span><strong>{{ LOT_POLICIES.find(item => item.value === run.params?.lotPolicy)?.label || run.params?.lotPolicy }}</strong></div>
        </div>
        <div v-if="run" class="mom-run-summary">
          <div><b>{{ integer(run.summary.materialCount) }}</b><span>物料</span></div>
          <div><b>{{ integer(run.summary.netRequirement) }}</b><span>净需求</span></div>
          <div><b>{{ integer(run.summary.plannedOrders) }}</b><span>计划订单</span></div>
          <div :class="{ 'is-danger': run.summary.shortageItems > 0 }">
            <b>{{ integer(run.summary.shortageItems) }}</b><span>缺料预警</span>
          </div>
        </div>
        <p v-else class="mom-muted">尚无运行结果，设置参数后执行 MRP。</p>
      </div>
    </div>

    <StatusState v-if="loading" title="正在加载 MRP 运行结果…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="MRP 运算失败"
      :description="error"
      @retry="load"
    />
    <StatusState
      v-else-if="!run"
      state="empty"
      title="暂无 MRP 运行记录"
      description="确认 MPS 计划后执行 MRP，生成毛需求、净需求与计划订单。"
    />

    <div v-else class="mom-card">
      <div class="mom-tabs">
        <button
          v-for="item in tabs"
          :key="item.key"
          class="mom-tab"
          :class="{ active: tab === item.key }"
          type="button"
          @click="tab = item.key"
        >
          {{ item.label }}
          <em v-if="item.key === 'orders'">{{ plannedOrders.length }}</em>
        </button>
        <span class="mom-tabs-note">结果随参数变化，缺料项以红色标记</span>
      </div>

      <div class="mom-table-wrap">
        <table v-if="tab === 'gross'" class="mom-table">
          <thead>
            <tr>
              <th>物料</th>
              <th>需求日期</th>
              <th>毛需求</th>
              <th class="mom-hide-sm">来源 MPS / BOM</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in results" :key="item.id">
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ item.materialCode }}</code>
                  <span class="mom-cell-sub">{{ item.materialName }}</span>
                </div>
              </td>
              <td class="mom-num">{{ dateText(item.demandDate) }}</td>
              <td class="mom-num">{{ decimal(item.grossRequirement, 0) }} {{ item.unit }}</td>
              <td class="mom-hide-sm mom-muted">{{ item.source }}</td>
            </tr>
          </tbody>
        </table>

        <table v-else-if="tab === 'net'" class="mom-table">
          <thead>
            <tr>
              <th>物料</th>
              <th>毛需求</th>
              <th>现有库存</th>
              <th>预计入库</th>
              <th>安全库存</th>
              <th>净需求</th>
              <th>预警</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in results" :key="item.id">
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ item.materialCode }}</code>
                  <span class="mom-cell-sub">{{ item.materialName }}</span>
                </div>
              </td>
              <td class="mom-num">{{ decimal(item.grossRequirement, 0) }}</td>
              <td class="mom-num">{{ decimal(item.onHand, 0) }}</td>
              <td class="mom-num">{{ decimal(item.scheduledReceipts, 0) }}</td>
              <td class="mom-num">{{ decimal(item.safetyStock, 0) }}</td>
              <td class="mom-num mom-strong">{{ decimal(item.netRequirement, 0) }}</td>
              <td>
                <span v-if="item.shortage" class="mom-badge danger">缺料风险</span>
                <span v-else-if="item.netRequirement > 0" class="mom-badge warn">需补货</span>
                <span v-else class="mom-badge ok">可覆盖</span>
              </td>
            </tr>
          </tbody>
        </table>

        <table v-else class="mom-table">
          <thead>
            <tr>
              <th>类型</th>
              <th>物料</th>
              <th>计划订单量</th>
              <th>建议下单日期</th>
              <th>需求日期</th>
              <th>提前期</th>
              <th class="mom-hide-md">来源</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in plannedOrders" :key="item.id">
              <td><StatusBadge kind="mrpType" :value="item.orderType" /></td>
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ item.materialCode }}</code>
                  <span class="mom-cell-sub">{{ item.materialName }}</span>
                </div>
              </td>
              <td class="mom-num mom-strong">{{ decimal(item.plannedOrderQty, 0) }} {{ item.unit }}</td>
              <td class="mom-num" :class="{ 'mom-danger-text': item.shortage }">{{ dateText(item.orderDate) }}</td>
              <td class="mom-num">{{ dateText(item.demandDate) }}</td>
              <td class="mom-num">{{ item.leadTimeDays }} 天</td>
              <td class="mom-hide-md mom-muted">{{ item.source }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="tab === 'orders' && !plannedOrders.length" class="mom-inline-empty">
        当前参数下无需生成计划订单。
      </div>

      <div class="mom-table-foot">
        <span>{{ run.runNo }} · 物料 {{ results.length }} 项 · 计划订单 {{ plannedOrders.length }} 个</span>
        <span class="mom-muted">执行运算需 <code>mom:plan:run</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="MRP 运算入口已按权限收起"
      description="当前角色可查看运行结果；执行运算需要以下授权："
    />
  </section>
</template>
