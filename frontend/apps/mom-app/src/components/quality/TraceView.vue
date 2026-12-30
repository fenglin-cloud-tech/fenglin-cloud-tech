<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { dateText, integer, timeText } from '../../format'

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', data: null })
const suggestions = ref([])
const keyword = ref('')
const searched = ref('')

const operationCount = computed(() => state.data?.operations?.length || 0)
const materialCount = computed(() => state.data?.materials?.length || 0)
const latestInspection = computed(() => (state.data?.inspections || [])[0] || null)

async function loadSuggestions() {
  try {
    suggestions.value = await client.value.traceBatches()
  } catch {
    suggestions.value = []
  }
}

async function load(batchNo = '') {
  state.loading = true
  state.error = ''
  try {
    state.data = await client.value.batchTrace(batchNo)
    keyword.value = state.data?.batchNo || ''
    searched.value = keyword.value
  } catch (error) {
    state.error = error.message || '批次追溯加载失败'
    state.data = null
  } finally {
    state.loading = false
  }
}

function search() {
  const value = keyword.value.trim()
  if (!value) {
    showToast('请输入批次号、物料编码或工单号')
    return
  }
  searched.value = value
  load(value)
}

function pick(item) {
  keyword.value = item.batchNo
  searched.value = item.batchNo
  load(item.batchNo)
}

onMounted(() => {
  load()
  loadSuggestions()
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="sr-only mom-sr-only">批次追溯</span>
          <input v-model="keyword" type="search" placeholder="输入批次号、物料编码或工单号" @keyup.enter="search" />
        </label>
        <button class="mom-btn small primary" type="button" @click="search">追溯</button>
        <button class="mom-btn small" type="button" @click="load()">重置</button>
      </div>
      <div class="mom-toolbar-group mom-trace-chips">
        <span class="mom-muted" style="font-size: 10.5px;">最近批次</span>
        <button
          v-for="item in suggestions.slice(0, 3)"
          :key="item.batchNo"
          class="mom-chip"
          :class="{ active: searched === item.batchNo }"
          type="button"
          @click="pick(item)"
        >
          {{ item.batchNo }}
        </button>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在追溯批次链路…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="批次追溯失败"
      :description="state.error"
      @retry="load(searched)"
    />
    <StatusState
      v-else-if="!state.data"
      state="empty"
      title="请输入批次号开始追溯"
      description="支持按成品批次、物料批次或工单号正向 / 反向追溯。"
    />

    <template v-else>
      <div class="mom-trace-head mom-card">
        <div>
          <span class="mom-kicker">BATCH TRACEABILITY</span>
          <h2>{{ state.data.batchNo }}</h2>
          <p class="mom-muted">
            {{ state.data.materialCode }} · {{ state.data.materialName }} ·
            {{ integer(state.data.qty) }} {{ state.data.unit }}
            <span v-if="state.data.orderNo"> · 工单 {{ state.data.orderNo }}</span>
          </p>
        </div>
        <div class="mom-trace-head-meta">
          <div><span>批次状态</span><strong>{{ state.data.status || '—' }}</strong></div>
          <div><span>工作中心</span><strong>{{ state.data.workCenter || '—' }}</strong></div>
          <div><span>供应商</span><strong>{{ state.data.supplier || '自制' }}</strong></div>
          <div><span>接收时间</span><strong>{{ timeText(state.data.receivedAt) }}</strong></div>
        </div>
      </div>

      <div class="mom-metric-grid">
        <div class="mom-metric">
          <span>经过工序</span>
          <strong>{{ integer(operationCount) }}</strong>
          <em>按工艺路线顺序</em>
        </div>
        <div class="mom-metric">
          <span>投入物料</span>
          <strong>{{ integer(materialCount) }}</strong>
          <em>含关键件批次</em>
        </div>
        <div class="mom-metric">
          <span>关联检验</span>
          <strong>{{ integer(state.data.inspections?.length || 0) }}</strong>
          <em v-if="latestInspection">{{ latestInspection.inspectionNo }} · {{ latestInspection.result }}</em>
          <em v-else>暂无检验记录</em>
        </div>
        <div class="mom-metric">
          <span>出货记录</span>
          <strong>{{ integer(state.data.shipments?.length || 0) }}</strong>
          <em v-if="state.data.shipments?.length">{{ state.data.shipments[0].customer }}</em>
          <em v-else>尚未出货</em>
        </div>
      </div>

      <div class="mom-card">
        <div class="mom-panel-head">
          <h3>工序链路</h3>
          <span class="mom-muted" style="font-size: 10.5px;">正向追溯：原料 → 工序 → 检验 → 出货</span>
        </div>
        <div v-if="!state.data.operations.length" class="mom-inline-empty">该批次尚未产生工序记录（如来料批次）</div>
        <div v-else class="mom-trace-flow">
          <div v-for="(operation, index) in state.data.operations" :key="`${operation.seq}-${index}`" class="mom-trace-node">
            <div class="mom-trace-marker">
              <span>{{ operation.seq }}</span>
            </div>
            <div class="mom-trace-node-body">
              <div class="mom-trace-node-head">
                <strong>{{ operation.name }}</strong>
                <span class="mom-badge info">{{ operation.workCenter }}</span>
              </div>
              <div class="mom-trace-node-meta">
                <span>操作工 {{ operation.operator || '—' }}</span>
                <span>{{ timeText(operation.start) }} → {{ timeText(operation.end) }}</span>
                <span v-if="operation.equipment">设备 {{ operation.equipment }}</span>
              </div>
              <div class="mom-trace-qty">
                <span>良品 <b>{{ integer(operation.goodQty) }}</b></span>
                <span>不良 <b :class="operation.defectQty ? 'mom-danger-text' : ''">{{ integer(operation.defectQty) }}</b></span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div class="mom-board-layout">
        <div class="mom-card">
          <div class="mom-panel-head">
            <h3>投入物料批次</h3>
            <span class="mom-muted" style="font-size: 10.5px;">反向追溯至供应商</span>
          </div>
          <div v-if="!state.data.materials.length" class="mom-inline-empty">该批次为外购来料，无下级物料</div>
          <div v-else class="mom-table-wrap">
            <table class="mom-table mom-table-compact">
              <thead>
                <tr>
                  <th>物料</th>
                  <th>批次</th>
                  <th>供应商</th>
                  <th>数量</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in state.data.materials" :key="`${item.materialCode}-${item.batchNo}`">
                  <td>
                    <div class="mom-cell-title">
                      <code class="mom-cell-no">{{ item.materialCode }}</code>
                      <span class="mom-cell-sub">{{ item.materialName }}</span>
                    </div>
                  </td>
                  <td><code class="mom-cell-no">{{ item.batchNo }}</code></td>
                  <td class="mom-muted">{{ item.supplier }}</td>
                  <td class="mom-num">{{ integer(item.qty) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <div class="mom-card">
          <div class="mom-panel-head">
            <h3>检验与出货</h3>
          </div>
          <div class="mom-trace-side">
            <div v-for="item in state.data.inspections" :key="item.inspectionNo" class="mom-trace-side-row">
              <div>
                <code class="mom-cell-no">{{ item.inspectionNo }}</code>
                <span class="mom-muted"> · {{ item.type }} · {{ item.inspector }}</span>
              </div>
              <StatusBadge kind="inspection" :value="item.result" />
            </div>
            <div v-if="!state.data.inspections.length" class="mom-inline-empty">暂无检验记录</div>
            <div v-for="item in state.data.shipments" :key="item.shipmentNo" class="mom-trace-side-row">
              <div>
                <code class="mom-cell-no">{{ item.shipmentNo }}</code>
                <span class="mom-muted"> · {{ item.customer }} · {{ dateText(item.date) }}</span>
              </div>
              <span class="mom-badge gray">{{ item.status }}</span>
            </div>
            <div v-if="!state.data.shipments.length" class="mom-inline-empty">尚未出货</div>
          </div>
        </div>
      </div>
    </template>
  </section>
</template>
