<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import { ECN_STATUSES, ECN_TYPES, MOM_PERMISSIONS } from '../../constants'
import { ecnActionStates, missingPermissionNotes } from '../../permissions'
import { addDays, dateText, integer, timeText, today } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true },
  seedBomId: { type: String, default: '' }
})

const { client, showToast } = inject('mom')
const emit = defineEmits(['seed-consumed'])

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, pending: 0, approved: 0, rejected: 0, draft: 0 })
const filters = reactive({ keyword: '', status: '', type: '' })
const boms = ref([])
const expandedId = ref('')
const createOpen = ref(false)
const submitting = ref(false)
const formError = ref('')
const decision = ref(null)
const deciding = ref(false)
const decisionComment = ref('')
const form = reactive({
  bomId: '',
  type: 'BOM',
  title: '',
  reason: '',
  effectDate: addDays(today(), 7),
  impactLines: 1
})

const canWrite = computed(() => props.permissionSet.has(MOM_PERMISSIONS.BOM_WRITE))
const notes = computed(() => missingPermissionNotes(
  props.permissionSet,
  [MOM_PERMISSIONS.BOM_WRITE, MOM_PERMISSIONS.BOM_RELEASE]
))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.ecns({
      keyword: filters.keyword.trim(),
      status: filters.status,
      type: filters.type,
      page: 1,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || 'ECN 列表加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

async function loadBoms() {
  try {
    const data = await client.value.boms({ page: 1, size: 100 })
    boms.value = data.items || []
  } catch {
    boms.value = []
  }
}

function resetForm(bomId = '') {
  form.bomId = bomId || boms.value[0]?.id || ''
  form.type = 'BOM'
  form.title = ''
  form.reason = ''
  form.effectDate = addDays(today(), 7)
  form.impactLines = 1
  formError.value = ''
}

function openCreate(bomId = '') {
  if (!canWrite.value) {
    showToast('缺少 BOM 维护权限 mom:bom:write，无法发起 ECN')
    return
  }
  resetForm(bomId)
  createOpen.value = true
}

async function submitCreate() {
  if (!form.bomId) {
    formError.value = '请选择关联 BOM'
    return
  }
  if (!form.title.trim()) {
    formError.value = '请填写变更标题'
    return
  }
  if (!form.reason.trim()) {
    formError.value = '请填写变更原因'
    return
  }
  submitting.value = true
  formError.value = ''
  try {
    const created = await client.value.createEcn({
      bomId: form.bomId,
      type: form.type,
      title: form.title.trim(),
      reason: form.reason.trim(),
      effectDate: form.effectDate,
      impactLines: Number(form.impactLines || 0)
    })
    createOpen.value = false
    showToast(`${created.ecnNo} 已发起，等待审批`)
    await load()
  } catch (error) {
    formError.value = error.message || 'ECN 发起失败'
  } finally {
    submitting.value = false
  }
}

async function submitDraft(item) {
  const action = ecnActionStates(item, { permissionSet: props.permissionSet }).submit
  if (!action.allowed) {
    showToast(action.reason || '当前状态不可提交')
    return
  }
  try {
    await client.value.submitEcn(item.id)
    showToast(`${item.ecnNo} 已提交审批`)
    await load()
  } catch (error) {
    showToast(error.message || '提交失败')
  }
}

function openDecision(item, type) {
  decision.value = { item, type }
  decisionComment.value = ''
}

async function submitDecision() {
  if (!decision.value || deciding.value) {
    return
  }
  const { item, type } = decision.value
  if (type === 'REJECT' && !decisionComment.value.trim()) {
    showToast('驳回时请填写驳回原因')
    return
  }
  deciding.value = true
  try {
    await client.value.decideEcn(item.id, {
      decision: type,
      comment: decisionComment.value.trim()
    })
    showToast(`${item.ecnNo} 已${type === 'APPROVE' ? '通过' : '驳回'}`)
    decision.value = null
    await load()
  } catch (error) {
    showToast(error.message || '审批失败')
  } finally {
    deciding.value = false
  }
}

function toggleDetail(id) {
  expandedId.value = expandedId.value === id ? '' : id
}

async function submitApply(item) {
  const action = ecnActionStates(item, { permissionSet: props.permissionSet }).apply
  if (!action.allowed) {
    showToast(action.reason || '当前状态不可生效')
    return
  }
  try {
    await client.value.applyEcn(item.id)
    showToast(`${item.ecnNo} 已生效`)
    await load()
  } catch (error) {
    showToast(error.message || '生效失败')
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
  filters.type = ''
  load()
}

watch(() => props.seedBomId, value => {
  if (value) {
    openCreate(value)
    emit('seed-consumed')
  }
})

onMounted(async () => {
  await Promise.all([load(), loadBoms()])
  if (props.seedBomId) {
    openCreate(props.seedBomId)
    emit('seed-consumed')
  }
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索 ECN</span>
          <input
            v-model="filters.keyword"
            type="search"
            placeholder="搜索 ECN 编号、标题、BOM 或申请人"
            @input="onKeywordInput"
          />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按 ECN 状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in ECN_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>类型</span>
          <select v-model="filters.type" aria-label="按 ECN 类型筛选" @change="load">
            <option value="">全部类型</option>
            <option v-for="item in ECN_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button v-if="canWrite" class="mom-btn small primary" type="button" @click="openCreate()">发起 ECN</button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>变更单总数</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>BOM 与工艺路线变更</em>
      </div>
      <div class="mom-metric">
        <span>待审批</span>
        <strong class="is-warn">{{ integer(summary.pending) }}</strong>
        <em>需 <code>mom:bom:release</code> 审批</em>
      </div>
      <div class="mom-metric">
        <span>已通过</span>
        <strong class="is-ok">{{ integer(summary.approved) }}</strong>
        <em>生效后同步版本与工艺参数</em>
      </div>
      <div class="mom-metric">
        <span>草稿 / 驳回</span>
        <strong>{{ integer(summary.draft) }} / {{ integer(summary.rejected) }}</strong>
        <em>草稿可提交后进入审批</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载 ECN 变更单…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="ECN 列表加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的 ECN"
      description="调整筛选条件，或基于 BOM 详情发起新的变更单。"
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
              <th>ECN 编号</th>
              <th>类型</th>
              <th>关联 BOM</th>
              <th>变更标题</th>
              <th class="mom-hide-lg">影响行</th>
              <th class="mom-hide-md">生效日期</th>
              <th class="mom-hide-sm">申请人</th>
              <th>状态</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <template v-for="row in state.items" :key="row.id">
              <tr>
                <td><code class="mom-cell-no">{{ row.ecnNo }}</code></td>
                <td>
                  <span class="mom-type-pill" :class="row.type === 'ROUTING' ? 'is-route' : 'is-bom'">
                    {{ row.type === 'ROUTING' ? '工艺' : 'BOM' }}
                  </span>
                </td>
                <td>
                  <div class="mom-cell-title">
                    <code class="mom-cell-no">{{ row.bomNo }}</code>
                    <span class="mom-cell-sub">{{ row.bomName }}</span>
                  </div>
                </td>
                <td>
                  <button class="mom-title-link" type="button" @click="toggleDetail(row.id)">{{ row.title }}</button>
                </td>
                <td class="mom-hide-lg mom-num">{{ row.impactLines }} 行</td>
                <td class="mom-hide-md mom-num">{{ dateText(row.effectDate) }}</td>
                <td class="mom-hide-sm">{{ row.applicant }}</td>
                <td><StatusBadge kind="ecn" :value="row.status" /></td>
                <td class="mom-col-actions">
                  <button class="mom-link" type="button" @click="toggleDetail(row.id)">
                    {{ expandedId === row.id ? '收起' : '详情' }}
                  </button>
                  <button
                    v-if="row.status === 'DRAFT' && ecnActionStates(row, { permissionSet }).submit.visible"
                    class="mom-link"
                    type="button"
                    @click="submitDraft(row)"
                  >
                    提交
                  </button>
                  <template v-if="row.status === 'PENDING'">
                    <button
                      v-if="ecnActionStates(row, { permissionSet }).approve.visible"
                      class="mom-link"
                      type="button"
                      @click="openDecision(row, 'APPROVE')"
                    >
                      通过
                    </button>
                    <button
                      v-if="ecnActionStates(row, { permissionSet }).reject.visible"
                      class="mom-link danger"
                      type="button"
                      @click="openDecision(row, 'REJECT')"
                    >
                      驳回
                    </button>
                  </template>
                  <button
                    v-if="row.status === 'APPROVED' && ecnActionStates(row, { permissionSet }).apply.visible"
                    class="mom-link"
                    type="button"
                    @click="submitApply(row)"
                  >
                    生效
                  </button>
                </td>
              </tr>
              <tr v-if="expandedId === row.id" class="mom-expand-row">
                <td colspan="9">
                  <div class="mom-ecn-detail">
                    <div>
                      <span class="mom-muted">变更原因</span>
                      <p>{{ row.reason }}</p>
                    </div>
                    <div class="mom-ecn-detail-meta">
                      <span>发起时间：{{ timeText(row.createdAt) }}</span>
                      <span>审批人：{{ row.approver || '—' }}</span>
                      <span>审批时间：{{ timeText(row.decidedAt) }}</span>
                      <span v-if="row.comment">审批意见：{{ row.comment }}</span>
                    </div>
                  </div>
                </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 条 ECN，点击标题展开变更原因与审批意见</span>
        <span class="mom-muted">审批动作需 <code>mom:bom:release</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="ECN 发起与审批入口已按权限收起"
      description="当前角色可查看变更单；以下动作需要额外授权："
    />

    <ModalShell
      v-if="createOpen"
      title="发起 ECN 变更"
      subtitle="提交后进入待审批状态，审批通过后随版本生效"
      width="620px"
      @close="createOpen = false"
    >
      <div class="mom-form-grid">
        <label class="mom-field mom-field-full">
          <span>关联 BOM</span>
          <select v-model="form.bomId" aria-label="选择关联 BOM">
            <option v-for="item in boms" :key="item.id" :value="item.id">
              {{ item.bomNo }} · {{ item.name }}（{{ item.version }}）
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>变更类型</span>
          <select v-model="form.type" aria-label="变更类型">
            <option v-for="item in ECN_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>计划生效日期</span>
          <input v-model="form.effectDate" type="date" />
        </label>
        <label class="mom-field mom-field-full">
          <span>变更标题</span>
          <input v-model="form.title" type="text" maxlength="80" placeholder="如：主控芯片替代料导入与用量调整" />
        </label>
        <label class="mom-field mom-field-full">
          <span>变更原因与影响</span>
          <textarea v-model="form.reason" rows="4" placeholder="说明变更原因、影响物料行与验证结论" />
        </label>
        <label class="mom-field">
          <span>影响物料行数</span>
          <input v-model.number="form.impactLines" type="number" min="0" step="1" />
        </label>
      </div>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="createOpen = false">取消</button>
        <button class="mom-btn primary" type="button" :disabled="submitting" @click="submitCreate">
          {{ submitting ? '提交中…' : '提交审批' }}
        </button>
      </template>
    </ModalShell>

    <ModalShell
      v-if="decision"
      :title="decision.type === 'APPROVE' ? '通过 ECN 变更' : '驳回 ECN 变更'"
      :subtitle="`${decision.item.ecnNo} · ${decision.item.title}`"
      width="520px"
      @close="decision = null"
    >
      <label class="mom-field mom-field-full">
        <span>{{ decision.type === 'APPROVE' ? '审批意见（选填）' : '驳回原因（必填）' }}</span>
        <textarea v-model="decisionComment" rows="4" placeholder="填写审批意见或驳回原因" />
      </label>
      <template #footer>
        <button class="mom-btn" type="button" @click="decision = null">取消</button>
        <button
          class="mom-btn"
          :class="decision.type === 'APPROVE' ? 'primary' : 'danger'"
          type="button"
          :disabled="deciding"
          @click="submitDecision"
        >
          {{ deciding ? '提交中…' : (decision.type === 'APPROVE' ? '确认通过' : '确认驳回') }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
