<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import {
  PIPELINE_STAGES,
  stageMeta,
  nextStage,
  offerStatusMeta
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed', 'open-candidate'])

const board = reactive({ items: [], loading: true, error: '', stageCounts: {}, summary: {} })
const filters = reactive({ keyword: '', requisitionId: '', includeRejected: false })
const requisitions = ref([])
const draggedId = ref('')
const dragOverStage = ref('')
const busyId = ref('')
const toast = ref('')
let toastTimer = null

const columns = computed(() =>
  PIPELINE_STAGES.map(stage => ({
    ...stage,
    cards: board.items.filter(item => item.stage === stage.key)
  })))

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

async function load() {
  board.loading = true
  board.error = ''
  try {
    const [data, reqs] = await Promise.all([
      props.client.candidates({
        keyword: filters.keyword,
        requisitionId: filters.requisitionId,
        includeRejected: filters.includeRejected ? '1' : '0',
        size: 100
      }),
      requisitions.value.length ? Promise.resolve(null) : props.client.requisitions({ size: 100 })
    ])
    board.items = data?.items || []
    board.stageCounts = data?.stageCounts || {}
    board.summary = data?.summary || {}
    if (reqs) {
      requisitions.value = reqs?.items || []
    }
  } catch (e) {
    board.error = e.message || '候选人管道加载失败'
  } finally {
    board.loading = false
  }
}

async function move(candidate, stage) {
  if (!props.canWrite || busyId.value) {
    return
  }
  if (candidate.stage === stage) {
    return
  }
  busyId.value = candidate.id
  try {
    await props.client.moveCandidateStage(candidate.id, stage)
    showToast(`候选人「${candidate.name}」已流转到「${stageMeta(stage).label}」`)
    await load()
    emit('changed')
  } catch (e) {
    showToast(e.message || '候选人阶段流转失败')
  } finally {
    busyId.value = ''
    draggedId.value = ''
    dragOverStage.value = ''
  }
}

function onDragStart(candidate, event) {
  if (!props.canWrite) {
    event.preventDefault()
    return
  }
  draggedId.value = candidate.id
  event.dataTransfer.effectAllowed = 'move'
  event.dataTransfer.setData('text/plain', candidate.id)
}

function onDrop(stage) {
  const candidate = board.items.find(item => item.id === draggedId.value)
  if (candidate) {
    move(candidate, stage)
  }
}

function advance(candidate, event) {
  event.stopPropagation()
  const target = nextStage(candidate.stage)
  if (!target) {
    showToast('候选人已处于最后阶段，请通过「转员工」完成入职')
    return
  }
  move(candidate, target)
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-pipeline">
    <StatusState v-if="board.loading" state="loading" title="正在加载候选人管道…" />
    <StatusState v-else-if="board.error" state="error" title="候选人管道加载失败" :description="board.error" @retry="load" />

    <template v-else>
      <section class="hcm-card hcm-toolbar">
        <div class="hcm-filter-grid recruit-filter">
          <label class="hcm-field">
            <span>搜索候选人</span>
            <input v-model="filters.keyword" type="search" placeholder="姓名 / 手机 / 岗位" aria-label="搜索候选人" @keyup.enter="load" />
          </label>
          <label class="hcm-field">
            <span>招聘需求</span>
            <select v-model="filters.requisitionId" aria-label="按招聘需求筛选">
              <option value="">全部需求</option>
              <option v-for="item in requisitions" :key="item.id" :value="item.id">{{ item.code }} · {{ item.title }}</option>
            </select>
          </label>
          <label class="hcm-checkbox" style="margin-top: 18px;">
            <input v-model="filters.includeRejected" type="checkbox" @change="load" />
            显示已淘汰
          </label>
          <div class="hcm-filter-actions">
            <button class="hcm-btn" type="button" @click="load">查询</button>
          </div>
        </div>
        <div class="hcm-pipeline-summary">
          <span>在途 <b>{{ board.summary.total || 0 }}</b> 人</span>
          <span>面试中 <b>{{ board.summary.interview || 0 }}</b> 人</span>
          <span>Offer 阶段 <b>{{ board.summary.offer || 0 }}</b> 人</span>
          <span>待入职 <b>{{ board.summary.onboard || 0 }}</b> 人</span>
        </div>
        <p v-if="!canWrite" class="hcm-perm-hint">看板拖拽与阶段推进已禁用：缺少 <code>hcm:recruit:write</code> 权限。</p>
      </section>

      <section class="hcm-kanban" aria-label="候选人管道看板">
        <div
          v-for="column in columns"
          :key="column.key"
          class="hcm-kanban-col"
          :class="{ 'is-over': dragOverStage === column.key }"
          @dragover.prevent="dragOverStage = column.key"
          @dragleave="dragOverStage = ''"
          @drop.prevent="onDrop(column.key)"
        >
          <header class="hcm-kanban-head">
            <span class="hcm-kanban-title">
              <i class="hcm-stage-dot" :class="`tone-${column.tone}`" aria-hidden="true"></i>
              {{ column.label }}
            </span>
            <b>{{ column.cards.length }}</b>
          </header>
          <p class="hcm-kanban-hint">{{ column.hint }}</p>

          <div class="hcm-kanban-body">
            <article
              v-for="candidate in column.cards"
              :key="candidate.id"
              class="hcm-kanban-card"
              :class="{ 'is-dragging': draggedId === candidate.id, 'is-rejected': candidate.status === 'REJECTED' }"
              :draggable="canWrite"
              tabindex="0"
              @dragstart="onDragStart(candidate, $event)"
              @click="emit('open-candidate', candidate.id)"
              @keyup.enter="emit('open-candidate', candidate.id)"
            >
              <div class="hcm-kanban-card-head">
                <span class="hcm-kanban-name">{{ candidate.name }}</span>
                <span v-if="candidate.status === 'REJECTED'" class="hcm-badge tone-gray">已淘汰</span>
                <span v-else-if="candidate.offer" class="hcm-badge" :class="`tone-${offerStatusMeta(candidate.offer.status).tone}`">
                  {{ offerStatusMeta(candidate.offer.status).label }}
                </span>
                <span v-else class="hcm-kanban-rating">{{ candidate.rating || '—' }}</span>
              </div>
              <p class="hcm-kanban-job">{{ candidate.requisitionTitle }}</p>
              <p class="hcm-kanban-meta">
                {{ candidate.source }} · {{ candidate.years }} 年 · {{ candidate.expectedSalary || '薪资面议' }}
              </p>
              <p v-if="candidate.nextInterviewAt" class="hcm-kanban-interview">下次面试：{{ candidate.nextInterviewAt }}</p>
              <div class="hcm-kanban-foot">
                <span class="hcm-muted">{{ candidate.owner }}</span>
                <button
                  v-if="canWrite && candidate.status !== 'REJECTED' && nextStage(candidate.stage)"
                  class="hcm-btn small ghost"
                  type="button"
                  :disabled="busyId === candidate.id"
                  @click="advance(candidate, $event)"
                >
                  推进至{{ stageMeta(nextStage(candidate.stage)).label }}
                </button>
              </div>
            </article>
            <p v-if="!column.cards.length" class="hcm-kanban-empty">暂无候选人</p>
          </div>
        </div>
      </section>

      <p class="hcm-muted hcm-kanban-tip">
        提示：可直接拖拽候选人卡片到目标阶段；待入职阶段请在候选人详情中点击「转员工」完成入职建档。
      </p>
    </template>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
