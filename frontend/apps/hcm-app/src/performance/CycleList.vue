<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import CycleDetail from './CycleDetail.vue'
import { CYCLE_STATUSES, cycleStatusMeta, cycleTypeLabel } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canClose: { type: Boolean, default: false }
})

const emit = defineEmits(['select-cycle', 'changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const statusFilter = ref('ALL')
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')
const selectedId = ref('')
const busy = ref('')
const toast = ref('')
let toastTimer = null

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.perfCycles({ status: statusFilter.value })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '绩效周期加载失败'
  } finally {
    data.loading = false
  }
}

async function openDetail(id) {
  selectedId.value = id
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await props.client.perfCycle(id)
  } catch (e) {
    detail.value = null
    detailError.value = e.message || '绩效周期详情加载失败'
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  selectedId.value = ''
  detail.value = null
}

async function closeCycle(cycle) {
  if (!props.canClose || busy.value) {
    return
  }
  busy.value = cycle.id
  try {
    await props.client.closePerfCycle(cycle.id, { comment: '校准完成，关闭周期并发布结果' })
    flash(`「${cycle.name}」已关闭并发布结果`)
    await load()
    if (selectedId.value === cycle.id) {
      await openDetail(cycle.id)
    }
    emit('changed', `「${cycle.name}」已关闭并发布结果`)
  } catch (e) {
    flash(e.message || '周期关闭失败')
  } finally {
    busy.value = ''
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-cycles">
    <section class="hcm-kpi-row">
      <div class="hcm-kpi">
        <span>进行中周期</span>
        <b>{{ data.summary.active || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>校准中</span>
        <b>{{ data.summary.calibration || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已关闭</span>
        <b>{{ data.summary.closed || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>周期总数</span>
        <b>{{ data.items.length }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>周期状态</span>
          <select v-model="statusFilter" aria-label="按周期状态筛选" @change="load">
            <option value="ALL">全部状态</option>
            <option v-for="item in CYCLE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <p v-if="!canClose" class="hcm-perm-hint">周期关闭与结果发布已禁用：缺少 <code>hcm:perf:close</code> 权限。</p>
    </section>

    <StatusState v-if="data.loading" state="loading" title="正在加载绩效周期…" />
    <StatusState v-else-if="data.error" state="error" title="绩效周期加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!data.items.length" state="empty" title="暂无绩效周期" description="等待 HR 创建并发布绩效周期。" />

    <div v-else class="hcm-cycle-grid">
      <article v-for="cycle in data.items" :key="cycle.id" class="hcm-card hcm-cycle-card">
        <header class="hcm-cycle-head">
          <div>
            <p class="hcm-muted">{{ cycle.code }} · {{ cycleTypeLabel(cycle.type) }}</p>
            <h4>{{ cycle.name }}</h4>
          </div>
          <span class="hcm-badge" :class="`tone-${cycleStatusMeta(cycle.status).tone}`">{{ cycleStatusMeta(cycle.status).label }}</span>
        </header>
        <p class="hcm-muted hcm-cycle-period">{{ cycle.periodStart }} 至 {{ cycle.periodEnd }} · 负责人 {{ cycle.owner }}</p>
        <p class="hcm-detail-text">{{ cycle.description }}</p>

        <div class="hcm-cycle-stats">
          <div>
            <span>参与人数</span>
            <b>{{ cycle.participants }}</b>
          </div>
          <div>
            <span>目标平均进度</span>
            <b>{{ cycle.stats?.avgProgress || 0 }}%</b>
          </div>
          <div>
            <span>评价提交</span>
            <b>{{ cycle.stats?.reviewSubmitted || 0 }}/{{ cycle.stats?.reviewTotal || 0 }}</b>
          </div>
          <div>
            <span>结果校准</span>
            <b>{{ cycle.stats?.calibrated || 0 }}/{{ cycle.stats?.resultTotal || 0 }}</b>
          </div>
        </div>

        <div class="hcm-progress" role="progressbar" :aria-valuenow="cycle.stats?.avgProgress || 0" aria-valuemin="0" aria-valuemax="100">
          <span :style="{ width: `${cycle.stats?.avgProgress || 0}%` }"></span>
        </div>

        <footer class="hcm-cycle-actions">
          <button class="hcm-btn small" type="button" @click="openDetail(cycle.id)">周期详情</button>
          <button class="hcm-btn small ghost" type="button" @click="emit('select-cycle', cycle.id)">查看目标</button>
          <button
            v-if="cycle.status !== 'CLOSED'"
            class="hcm-btn small"
            type="button"
            :disabled="!canClose || busy === cycle.id"
            :title="canClose ? '' : '缺少 hcm:perf:close 权限'"
            @click="closeCycle(cycle)"
          >
            关闭周期并发布
          </button>
          <span v-else class="hcm-badge tone-gray">结果已发布</span>
        </footer>
      </article>
    </div>

    <CycleDetail
      v-if="selectedId"
      :detail="detail"
      :loading="detailLoading"
      :error="detailError"
      :can-close="canClose"
      @close="closeDetail"
      @retry="openDetail(selectedId)"
      @close-cycle="closeCycle($event)"
      @select-cycle="emit('select-cycle', $event)"
    />

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
