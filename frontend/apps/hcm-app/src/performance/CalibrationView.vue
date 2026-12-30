<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import StatusState from '../components/StatusState.vue'
import { RESULT_GRADES, gradeMeta, resultStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  cycleId: { type: String, default: '' },
  cycles: { type: Array, default: () => [] },
  scope: { type: String, default: 'TEAM' },
  canWrite: { type: Boolean, default: false },
  canClose: { type: Boolean, default: false }
})

const emit = defineEmits(['changed', 'cycle-change'])

const data = reactive({ items: [], loading: true, error: '', distribution: [], summary: {} })
const editor = reactive({ open: false, row: null, grade: '', remark: '', error: '', busy: false })
const busy = ref('')
const toast = ref('')
let toastTimer = null

const currentCycle = computed(() => props.cycles.find(item => item.id === props.cycleId) || null)
const maxRatio = computed(() => Math.max(1, ...data.distribution.map(item => item.ratio || 0)))
const canPublish = computed(() =>
  props.canClose && currentCycle.value && currentCycle.value.status !== 'CLOSED')
// 契约要求周期先进入 CALIBRATION 才能校准与关闭
const canStartCalibration = computed(() =>
  props.canWrite && currentCycle.value?.status === 'ACTIVE')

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
    const result = await props.client.perfCalibration({
      cycleId: props.cycleId,
      scope: props.scope
    })
    data.items = result?.items || []
    data.distribution = result?.distribution || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '校准结果加载失败'
  } finally {
    data.loading = false
  }
}

function openEditor(row) {
  editor.row = row
  editor.grade = row.calibratedGrade || row.grade || 'B'
  editor.remark = row.remark || ''
  editor.error = ''
  editor.open = true
}

async function save() {
  if (!editor.grade) {
    editor.error = '请选择校准等级'
    return
  }
  if (!editor.remark.trim()) {
    editor.error = '请填写校准说明'
    return
  }
  editor.busy = true
  try {
    await props.client.calibrateEmployee(editor.row.employeeId, {
      grade: editor.grade,
      remark: editor.remark.trim()
    })
    flash(`已校准「${editor.row.employeeName}」为 ${editor.grade}`)
    editor.open = false
    await load()
    emit('changed', '校准结果已保存')
  } catch (e) {
    editor.error = e.message || '校准保存失败'
  } finally {
    editor.busy = false
  }
}

async function startCalibration() {
  if (!canStartCalibration.value || busy.value) {
    return
  }
  busy.value = 'start'
  try {
    await props.client.startPerfCalibration(props.cycleId, { comment: '目标与评价完成，进入校准阶段' })
    flash('已进入校准阶段')
    await load()
    emit('changed', '已进入校准阶段')
  } catch (e) {
    flash(e.message || '进入校准阶段失败')
  } finally {
    busy.value = ''
  }
}

async function publish() {  if (!canPublish.value || busy.value) {
    return
  }
  busy.value = 'publish'
  try {
    await props.client.closePerfCycle(props.cycleId, { comment: '校准完成，发布绩效结果' })
    flash('绩效结果已发布，周期已关闭')
    await load()
    emit('changed', '绩效结果已发布')
  } catch (e) {
    flash(e.message || '结果发布失败')
  } finally {
    busy.value = ''
  }
}

watch(() => [props.cycleId, props.scope], load)
onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-calibration">
    <section class="hcm-card hcm-toolbar">
      <div class="hcm-goal-toolbar">
        <label class="hcm-field">
          <span>绩效周期</span>
          <select :value="cycleId" aria-label="选择绩效周期" @change="emit('cycle-change', $event.target.value)">
            <option v-for="item in cycles" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
        <div class="hcm-goal-toolbar-actions">
          <span class="hcm-badge tone-info">{{ scope === 'TEAM' ? '团队视图' : '个人视图' }}</span>
          <button
            v-if="canStartCalibration"
            class="hcm-btn"
            type="button"
            :disabled="Boolean(busy)"
            @click="startCalibration"
          >
            {{ busy === 'start' ? '提交中…' : '进入校准阶段' }}
          </button>
          <button
            class="hcm-btn primary"
            type="button"
            :disabled="!canPublish || Boolean(busy)"
            :title="canClose ? '' : '缺少 hcm:perf:close 权限'"
            @click="publish"
          >
            {{ busy === 'publish' ? '发布中…' : '发布结果并关闭周期' }}
          </button>
        </div>
      </div>
      <p v-if="!canClose" class="hcm-perm-hint">结果发布与周期关闭已禁用：缺少 <code>hcm:perf:close</code> 权限。</p>
      <p v-else-if="currentCycle?.status === 'CLOSED'" class="hcm-muted hcm-cell-sub">当前周期已关闭，结果已发布。</p>
    </section>

    <section class="hcm-kpi-row">
      <div class="hcm-kpi">
        <span>参与人数</span>
        <b>{{ data.summary.total || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>待校准</span>
        <b>{{ data.summary.pending || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已校准</span>
        <b>{{ data.summary.calibrated || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已发布</span>
        <b>{{ data.summary.published || 0 }}</b>
      </div>
    </section>

    <StatusState v-if="data.loading" state="loading" title="正在加载校准结果…" />
    <StatusState v-else-if="data.error" state="error" title="校准结果加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!data.items.length" state="empty" title="暂无校准结果" description="当前周期尚未生成校准名单。" />

    <template v-else>
      <section class="hcm-card hcm-distribution-card">
        <div class="hcm-card-head">
          <h3>团队结果分布</h3>
          <span class="hcm-muted">按校准等级统计，校准需符合组织比例要求</span>
        </div>
        <div class="hcm-distribution">
          <div v-for="item in data.distribution" :key="item.grade" class="hcm-distribution-row">
            <span class="hcm-distribution-label">{{ item.label }}</span>
            <div class="hcm-distribution-bar">
              <span :style="{ width: `${Math.max(4, (item.ratio / maxRatio) * 100)}%` }"></span>
            </div>
            <span class="hcm-muted">{{ item.count }} 人 · {{ item.ratio }}%</span>
          </div>
        </div>
      </section>

      <section class="hcm-card hcm-list-card">
        <div class="hcm-card-head">
          <h3>校准名单</h3>
          <span class="hcm-muted">终评为自评、上级评与互评的综合结果，校准可调整最终等级</span>
        </div>
        <div class="hcm-table-wrap">
          <table class="hcm-table">
            <thead>
              <tr>
                <th>员工</th>
                <th>部门 / 岗位</th>
                <th>自评</th>
                <th>上级评</th>
                <th>互评</th>
                <th>终评</th>
                <th>系统等级</th>
                <th>校准等级</th>
                <th>状态</th>
                <th>校准说明</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in data.items" :key="row.id">
                <td>{{ row.employeeName }}</td>
                <td>
                  <span class="hcm-cell-main">{{ row.departmentName }}</span>
                  <span class="hcm-cell-sub hcm-muted">{{ row.positionName }}</span>
                </td>
                <td>{{ row.selfScore || '—' }}</td>
                <td>{{ row.managerScore || '—' }}</td>
                <td>{{ row.peerScore || '—' }}</td>
                <td><b>{{ row.finalScore }}</b></td>
                <td>
                  <span class="hcm-badge" :class="`tone-${gradeMeta(row.grade).tone}`">{{ gradeMeta(row.grade).label }}</span>
                </td>
                <td>
                  <span v-if="row.calibratedGrade" class="hcm-badge" :class="`tone-${gradeMeta(row.calibratedGrade).tone}`">{{ gradeMeta(row.calibratedGrade).label }}</span>
                  <span v-else class="hcm-muted">—</span>
                </td>
                <td>
                  <span class="hcm-badge" :class="`tone-${resultStatusMeta(row.status).tone}`">{{ resultStatusMeta(row.status).label }}</span>
                </td>
                <td class="hcm-cell-sub">{{ row.remark || '—' }}</td>
                <td class="right">
                  <button
                    class="hcm-btn small ghost"
                    type="button"
                    :disabled="!canWrite || row.status === 'PUBLISHED'"
                    :title="canWrite ? '' : '缺少 hcm:perf:write 权限'"
                    @click="openEditor(row)"
                  >
                    校准
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-if="!canWrite" class="hcm-perm-hint">校准调整已禁用：缺少 <code>hcm:perf:write</code> 权限。</p>
      </section>
    </template>

    <div v-if="editor.open" class="hcm-mask" @click.self="editor.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="绩效校准">
        <div class="hcm-modal-head">
          <div>
            <h3>校准 · {{ editor.row?.employeeName }}</h3>
            <p class="hcm-modal-sub hcm-muted">
              系统终评 {{ editor.row?.finalScore }} · 系统等级 {{ gradeMeta(editor.row?.grade).label }}
            </p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="editor.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <label class="hcm-field">
            <span>校准等级</span>
            <select v-model="editor.grade">
              <option v-for="item in RESULT_GRADES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="hcm-field" style="margin-top: 12px;">
            <span>校准说明 *</span>
            <textarea v-model="editor.remark" rows="3" placeholder="说明校准依据，如团队分布、关键贡献或绩效改进要求"></textarea>
          </label>
          <p v-if="editor.error" class="hcm-form-error">{{ editor.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="editor.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="editor.busy" @click="save">
            {{ editor.busy ? '保存中…' : '保存校准' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
