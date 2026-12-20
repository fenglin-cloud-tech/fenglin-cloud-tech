<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import StatusState from '../components/StatusState.vue'
import {
  CONFIDENCES,
  GOAL_STATUSES,
  GOAL_TYPES,
  confidenceMeta,
  goalStatusMeta
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  cycleId: { type: String, default: '' },
  cycles: { type: Array, default: () => [] },
  scope: { type: String, default: 'PERSONAL' },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed', 'cycle-change'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const typeFilter = ref('ALL')
const editor = reactive({ open: false, mode: 'edit', target: null, values: null, error: '', busy: false })
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

async function load() {
  if (!props.cycleId) {
    data.items = []
    data.loading = false
    return
  }
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.perfGoals({
      cycleId: props.cycleId,
      scope: props.scope,
      type: typeFilter.value
    })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '目标与 OKR 加载失败'
  } finally {
    data.loading = false
  }
}

function blankGoal() {
  return {
    id: '',
    cycleId: props.cycleId,
    scope: 'INDIVIDUAL',
    type: 'OKR',
    objective: '',
    weight: 20,
    progress: 0,
    confidence: 'ON_TRACK',
    status: 'ACTIVE',
    keyResults: [
      { id: 'kr_new_1', title: '', target: 100, current: 0, unit: '%', weight: 100, progress: 0 }
    ]
  }
}

function openCreate() {
  editor.mode = 'create'
  editor.target = null
  editor.values = blankGoal()
  editor.error = ''
  editor.open = true
}

function openEdit(goal) {
  editor.mode = 'edit'
  editor.target = goal
  editor.values = JSON.parse(JSON.stringify(goal))
  editor.error = ''
  editor.open = true
}

function addKeyResult() {
  editor.values.keyResults.push({
    id: `kr_new_${editor.values.keyResults.length + 1}`,
    title: '',
    target: 100,
    current: 0,
    unit: '%',
    weight: 20,
    progress: 0
  })
}

function removeKeyResult(index) {
  editor.values.keyResults.splice(index, 1)
}

async function save() {
  editor.error = ''
  if (!editor.values.objective.trim()) {
    editor.error = '请填写目标或 OKR 标题'
    return
  }
  if (editor.values.keyResults.some(item => !item.title.trim())) {
    editor.error = '关键结果标题不能为空'
    return
  }
  editor.busy = true
  try {
    const payload = {
      ...editor.values,
      objective: editor.values.objective.trim(),
      weight: Number(editor.values.weight) || 0,
      progress: Number(editor.values.progress) || 0
    }
    if (editor.mode === 'create') {
      delete payload.id
      await props.client.createPerfGoal(payload)
      flash('目标已创建')
    } else {
      await props.client.updatePerfGoal(editor.values.id, payload)
      flash('目标与关键结果已保存')
    }
    editor.open = false
    await load()
    emit('changed', '目标已保存')
  } catch (e) {
    editor.error = e.message || '目标保存失败'
  } finally {
    editor.busy = false
  }
}

watch(() => [props.cycleId, props.scope], load)
watch(typeFilter, load)
onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-goals">
    <section class="hcm-card hcm-toolbar">
      <div class="hcm-goal-toolbar">
        <label class="hcm-field">
          <span>绩效周期</span>
          <select :value="cycleId" aria-label="选择绩效周期" @change="emit('cycle-change', $event.target.value)">
            <option v-for="item in cycles" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>目标类型</span>
          <select v-model="typeFilter" aria-label="按目标类型筛选">
            <option value="ALL">全部类型</option>
            <option v-for="item in GOAL_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="hcm-goal-toolbar-actions">
          <span class="hcm-badge tone-info">{{ scope === 'TEAM' ? '团队视图' : '个人视图' }}</span>
          <button class="hcm-btn primary" type="button" :disabled="!canWrite || !cycleId" :title="canWrite ? '' : '缺少 hcm:perf:write 权限'" @click="openCreate">
            新建目标 / OKR
          </button>
        </div>
      </div>
      <p v-if="!canWrite" class="hcm-perm-hint">目标编辑已禁用：缺少 <code>hcm:perf:write</code> 权限。</p>
    </section>

    <section class="hcm-kpi-row">
      <div class="hcm-kpi">
        <span>目标数量</span>
        <b>{{ data.summary.total || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>平均进度</span>
        <b>{{ data.summary.avgProgress || 0 }}%</b>
      </div>
      <div class="hcm-kpi">
        <span>进展顺利</span>
        <b>{{ data.summary.onTrack || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>存在风险</span>
        <b>{{ data.summary.atRisk || 0 }}</b>
      </div>
    </section>

    <StatusState v-if="data.loading" state="loading" title="正在加载目标与 OKR…" />
    <StatusState v-else-if="data.error" state="error" title="目标与 OKR 加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!cycleId" state="empty" title="暂无绩效周期" description="请先在绩效周期中创建或选择周期。" />
    <StatusState v-else-if="!hasItems" state="empty" title="当前周期暂无目标" description="可新建 OKR 或 KPI，开始目标过程跟踪。">
      <template #action>
        <button class="hcm-btn" type="button" :disabled="!canWrite" @click="openCreate">新建目标 / OKR</button>
      </template>
    </StatusState>

    <div v-else class="hcm-goal-grid">
      <article v-for="goal in data.items" :key="goal.id" class="hcm-card hcm-goal-card">
        <header class="hcm-goal-head">
          <div>
            <p class="hcm-muted hcm-cell-sub">
              {{ goal.ownerName }} · {{ goal.departmentName }} · {{ goal.type }} · 权重 {{ goal.weight }}%
            </p>
            <h4>{{ goal.objective }}</h4>
          </div>
          <span class="hcm-badge" :class="`tone-${goalStatusMeta(goal.status).tone}`">{{ goalStatusMeta(goal.status).label }}</span>
        </header>

        <div class="hcm-goal-meta">
          <span class="hcm-badge" :class="`tone-${confidenceMeta(goal.confidence).tone}`">{{ confidenceMeta(goal.confidence).label }}</span>
          <span class="hcm-badge tone-gray">{{ goal.scope === 'TEAM' ? '团队目标' : '个人目标' }}</span>
          <span class="hcm-muted">更新于 {{ goal.updatedAt }}</span>
        </div>

        <div class="hcm-goal-progress">
          <div class="hcm-progress">
            <span :style="{ width: `${goal.progress}%` }"></span>
          </div>
          <b>{{ goal.progress }}%</b>
        </div>

        <ol class="hcm-kr-list">
          <li v-for="kr in goal.keyResults" :key="kr.id">
            <div class="hcm-kr-head">
              <span>{{ kr.title }}</span>
              <span class="hcm-muted">{{ kr.current }}/{{ kr.target }}{{ kr.unit }}</span>
            </div>
            <div class="hcm-progress thin">
              <span :style="{ width: `${kr.progress}%` }"></span>
            </div>
          </li>
        </ol>

        <footer class="hcm-goal-actions">
          <button class="hcm-btn small ghost" type="button" :disabled="!canWrite" @click="openEdit(goal)">编辑目标与进度</button>
        </footer>
      </article>
    </div>

    <div v-if="editor.open" class="hcm-mask" @click.self="editor.open = false">
      <div class="hcm-modal wide" role="dialog" aria-modal="true" aria-label="编辑目标与 OKR">
        <div class="hcm-modal-head">
          <div>
            <h3>{{ editor.mode === 'create' ? '新建目标 / OKR' : '编辑目标 / OKR' }}</h3>
            <p class="hcm-modal-sub hcm-muted">{{ scope === 'TEAM' ? '团队视图' : '个人视图' }} · 目标进度与关键结果同步生效</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="editor.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-form-grid">
            <label class="hcm-field" style="grid-column: span 2;">
              <span>目标 / OKR 标题 *</span>
              <input v-model="editor.values.objective" type="text" placeholder="如：提升统一工作台首屏性能与稳定性" />
            </label>
            <label class="hcm-field">
              <span>目标类型</span>
              <select v-model="editor.values.type">
                <option v-for="item in GOAL_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>权重（%）</span>
              <input v-model.number="editor.values.weight" type="number" min="0" max="100" />
            </label>
            <label class="hcm-field">
              <span>整体进度（%）</span>
              <input v-model.number="editor.values.progress" type="number" min="0" max="100" />
            </label>
            <label class="hcm-field">
              <span>信心指数</span>
              <select v-model="editor.values.confidence">
                <option v-for="item in CONFIDENCES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>目标状态</span>
              <select v-model="editor.values.status">
                <option v-for="item in GOAL_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>目标范围</span>
              <select v-model="editor.values.scope">
                <option value="INDIVIDUAL">个人目标</option>
                <option value="TEAM">团队目标</option>
              </select>
            </label>
          </div>

          <div class="hcm-kr-editor">
            <div class="hcm-card-head">
              <h3>关键结果</h3>
              <button class="hcm-btn small ghost" type="button" @click="addKeyResult">新增关键结果</button>
            </div>
            <div v-for="(kr, index) in editor.values.keyResults" :key="kr.id" class="hcm-kr-editor-row">
              <label class="hcm-field" style="grid-column: span 3;">
                <span>关键结果 {{ index + 1 }}</span>
                <input v-model="kr.title" type="text" placeholder="如：首屏 LCP 降至 1.8s 以内" />
              </label>
              <label class="hcm-field">
                <span>目标值</span>
                <input v-model.number="kr.target" type="number" step="0.1" />
              </label>
              <label class="hcm-field">
                <span>当前值</span>
                <input v-model.number="kr.current" type="number" step="0.1" />
              </label>
              <label class="hcm-field">
                <span>单位</span>
                <input v-model="kr.unit" type="text" placeholder="% / s / 人" />
              </label>
              <label class="hcm-field">
                <span>权重</span>
                <input v-model.number="kr.weight" type="number" min="0" max="100" />
              </label>
              <label class="hcm-field">
                <span>进度（%）</span>
                <input v-model.number="kr.progress" type="number" min="0" max="100" />
              </label>
              <button class="hcm-btn small danger ghost" type="button" :disabled="editor.values.keyResults.length <= 1" @click="removeKeyResult(index)">
                删除
              </button>
            </div>
          </div>

          <p v-if="editor.error" class="hcm-form-error">{{ editor.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="editor.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="editor.busy" @click="save">
            {{ editor.busy ? '保存中…' : '保存目标' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
