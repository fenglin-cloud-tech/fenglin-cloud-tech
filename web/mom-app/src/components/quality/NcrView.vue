<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import {
  EIGHT_D_STAGES,
  MOM_PERMISSIONS,
  NCR_SEVERITIES,
  NCR_STATUSES
} from '../../constants'
import { missingPermissionNotes, qualityActionStates } from '../../permissions'
import { dateText, integer, timeText } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, open: 0, analysis: 0, action: 0, closed: 0, overdue: 0 })
const filters = reactive({ keyword: '', status: '', severity: '' })
const detail = reactive({ data: null, loading: false, error: '' })
const creating = ref(false)
const advancing = ref(false)
const busy = ref(false)
const formError = ref('')
const createForm = reactive({
  title: '', source: 'IPQC', materialCode: '', materialName: '', batchNo: '',
  defectQty: 1, lotQty: 100, severity: 'MAJOR', owner: '', dueDate: '', containment: ''
})
const advanceForm = reactive({ stage: 'D1', content: '', owner: '', done: true })

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.QUALITY_WRITE]))
const currentStage = computed(() => {
  const steps = detail.data?.eightD || []
  return steps.find(item => !item.done)?.stage || 'D1'
})

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.ncrs({
      keyword: filters.keyword.trim(),
      status: filters.status,
      severity: filters.severity,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || 'NCR 加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

async function openDetail(row) {
  detail.data = row
  detail.loading = true
  detail.error = ''
  try {
    const list = await client.value.ncrs({ keyword: row.ncrNo, size: 10 })
    detail.data = (list.items || []).find(item => item.id === row.id) || row
  } catch (error) {
    detail.error = error.message || 'NCR 详情加载失败'
  } finally {
    detail.loading = false
  }
}

function openCreate() {
  if (!qualityActionStates({}, { permissionSet: props.permissionSet }).createNcr.visible) {
    showToast('缺少 NCR 发起权限 mom:quality:write')
    return
  }
  Object.assign(createForm, {
    title: '', source: 'IPQC', materialCode: '', materialName: '', batchNo: '',
    defectQty: 1, lotQty: 100, severity: 'MAJOR', owner: '', dueDate: '', containment: ''
  })
  formError.value = ''
  creating.value = true
}

async function submitCreate() {
  if (!createForm.title.trim()) {
    formError.value = '请填写 NCR 标题'
    return
  }
  busy.value = true
  try {
    await client.value.createNcr({ ...createForm })
    showToast('NCR 已发起，默认进入 8D 闭环流程')
    creating.value = false
    await load()
  } catch (error) {
    formError.value = error.message || 'NCR 发起失败'
  } finally {
    busy.value = false
  }
}

function openAdvance() {
  const action = qualityActionStates(detail.data, { permissionSet: props.permissionSet }).advance
  if (!action.allowed) {
    showToast(action.reason || '当前 NCR 不可推进')
    return
  }
  const next = (detail.data.eightD || []).find(item => !item.done)
  advanceForm.stage = next?.stage || 'D8'
  advanceForm.content = next?.content || ''
  advanceForm.owner = next?.owner || ''
  advanceForm.done = true
  formError.value = ''
  advancing.value = true
}

async function submitAdvance() {
  if (!advanceForm.content.trim()) {
    formError.value = '请填写该阶段的分析或措施内容'
    return
  }
  busy.value = true
  try {
    await client.value.advanceEightD(detail.data.id, { ...advanceForm })
    showToast(`8D 阶段 ${advanceForm.stage} 已更新`)
    advancing.value = false
    await load()
    await openDetail(detail.data)
  } catch (error) {
    formError.value = error.message || '8D 阶段更新失败'
  } finally {
    busy.value = false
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
  filters.severity = ''
  load()
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索 NCR</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索 NCR 号、物料、批次或责任人" @input="onKeywordInput" />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按 NCR 状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in NCR_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>严重度</span>
          <select v-model="filters.severity" aria-label="按严重度筛选" @change="load">
            <option value="">全部严重度</option>
            <option v-for="item in NCR_SEVERITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button class="mom-btn small primary" type="button" @click="openCreate">发起 NCR</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>NCR 总数</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>不合格品报告</em>
      </div>
      <div class="mom-metric">
        <span>原因分析 / 措施执行</span>
        <strong>{{ integer(summary.analysis) }} / {{ integer(summary.action) }}</strong>
        <em>8D 推进中</em>
      </div>
      <div class="mom-metric">
        <span>已关闭</span>
        <strong class="is-ok">{{ integer(summary.closed) }}</strong>
        <em>完成 D1–D8 闭环</em>
      </div>
      <div class="mom-metric">
        <span>逾期未关闭</span>
        <strong :class="summary.overdue ? 'is-danger' : ''">{{ integer(summary.overdue) }}</strong>
        <em>超出承诺完成日期</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载 NCR…" />
    <StatusState v-else-if="state.error" state="error" title="NCR 加载失败" :description="state.error" @retry="load" />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的 NCR"
      description="调整筛选条件，或从检验单判定不合格后发起 NCR。"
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
              <th>NCR</th>
              <th>问题</th>
              <th>物料 / 批次</th>
              <th>来源</th>
              <th>不良 / 批量</th>
              <th>严重度</th>
              <th class="mom-hide-sm">责任人</th>
              <th>状态</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id" class="mom-row-clickable" @click="openDetail(row)">
              <td><code class="mom-cell-no">{{ row.ncrNo }}</code></td>
              <td>
                <button class="mom-title-link" type="button" @click.stop="openDetail(row)">{{ row.title }}</button>
              </td>
              <td>
                <div class="mom-cell-title">
                  <span>{{ row.materialName }}</span>
                  <code class="mom-cell-no">{{ row.batchNo }}</code>
                </div>
              </td>
              <td class="mom-muted">{{ row.source }} · {{ row.inspectionNo || '手工' }}</td>
              <td class="mom-num">{{ integer(row.defectQty) }} / {{ integer(row.lotQty) }}</td>
              <td><StatusBadge kind="ncrSeverity" :value="row.severity" /></td>
              <td class="mom-hide-sm">{{ row.owner }}</td>
              <td><StatusBadge kind="ncr" :value="row.status" /></td>
              <td class="mom-col-actions">
                <button class="mom-link" type="button" @click.stop="openDetail(row)">8D 详情</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 条 NCR，点击行查看根因、纠正措施与 8D 进度</span>
        <span class="mom-muted">发起与推进需 <code>mom:quality:write</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="NCR 发起与 8D 推进入口已按权限收起"
      description="当前角色可查看 NCR 与 8D；发起与推进需要以下授权："
    />

    <div v-if="detail.data" class="mom-drawer-mask" @click.self="detail.data = null">
      <aside class="mom-drawer" aria-label="NCR 与 8D 详情">
        <header class="mom-drawer-head">
          <div class="mom-drawer-title">
            <span class="mom-kicker">{{ detail.data.source }} · NCR / 8D</span>
            <h2>{{ detail.data.ncrNo }} · {{ detail.data.title }}</h2>
            <div class="mom-inline-meta">
              <StatusBadge kind="ncr" :value="detail.data.status" />
              <StatusBadge kind="ncrSeverity" :value="detail.data.severity" />
              <code>{{ detail.data.batchNo }}</code>
              <span class="mom-muted">{{ detail.data.materialName }}</span>
            </div>
          </div>
          <button class="mom-icon-btn" type="button" aria-label="关闭" @click="detail.data = null">×</button>
        </header>
        <div class="mom-drawer-body">
          <div class="mom-detail-actions">
            <button
              v-if="qualityActionStates(detail.data, { permissionSet }).advance.visible"
              class="mom-btn primary"
              type="button"
              :disabled="!qualityActionStates(detail.data, { permissionSet }).advance.allowed"
              :title="qualityActionStates(detail.data, { permissionSet }).advance.allowed ? '推进 8D 阶段' : qualityActionStates(detail.data, { permissionSet }).advance.reason"
              @click="openAdvance"
            >
              推进 8D 阶段
            </button>
            <span class="mom-muted" style="font-size: 11px;">当前阶段 {{ currentStage }}</span>
          </div>

          <p v-if="detail.error" class="mom-form-error">{{ detail.error }}</p>

          <div class="mom-detail-grid">
            <div>
              <span>不良 / 批量</span>
              <strong>{{ integer(detail.data.defectQty) }} / {{ integer(detail.data.lotQty) }}</strong>
              <em>{{ detail.data.materialCode }}</em>
            </div>
            <div>
              <span>责任人</span>
              <strong>{{ detail.data.owner }}</strong>
              <em>发起 {{ timeText(detail.data.createdAt) }}</em>
            </div>
            <div>
              <span>承诺完成</span>
              <strong>{{ dateText(detail.data.dueDate) }}</strong>
              <em>{{ detail.data.closedAt ? `关闭 ${timeText(detail.data.closedAt)}` : '未关闭' }}</em>
            </div>
            <div>
              <span>检验单</span>
              <strong>{{ detail.data.inspectionNo || '手工发起' }}</strong>
              <em>{{ detail.data.source }}</em>
            </div>
          </div>

          <section class="mom-detail-section">
            <div class="mom-section-head"><h3>围堵与根因</h3></div>
            <div class="mom-ncr-text-grid">
              <div><span>临时围堵</span><p>{{ detail.data.containment || '待补充' }}</p></div>
              <div><span>根本原因</span><p>{{ detail.data.rootCause || '待分析' }}</p></div>
              <div><span>纠正措施</span><p>{{ detail.data.corrective || '待制定' }}</p></div>
              <div><span>预防再发</span><p>{{ detail.data.preventive || '待制定' }}</p></div>
            </div>
          </section>

          <section class="mom-detail-section">
            <div class="mom-section-head">
              <h3>8D 闭环进度</h3>
              <span class="mom-muted">{{ (detail.data.eightD || []).filter(item => item.done).length }} / 8 已完成</span>
            </div>
            <div class="mom-eightd">
              <div
                v-for="step in detail.data.eightD"
                :key="step.stage"
                class="mom-eightd-item"
                :class="{ 'is-done': step.done, 'is-current': step.stage === currentStage }"
              >
                <div class="mom-eightd-marker">{{ step.stage }}</div>
                <div class="mom-eightd-main">
                  <div class="mom-eightd-head">
                    <strong>{{ EIGHT_D_STAGES.find(item => item.key === step.stage)?.label || step.title }}</strong>
                    <span class="mom-muted">{{ step.owner }} {{ step.date }}</span>
                  </div>
                  <p>{{ step.content || '待填写' }}</p>
                </div>
              </div>
            </div>
          </section>
        </div>
      </aside>
    </div>

    <ModalShell v-if="creating" title="发起 NCR" subtitle="不合格品报告将关联批次并进入 8D 闭环" width="620px" @close="creating = false">
      <div class="mom-form-grid">
        <label class="mom-field mom-field-full">
          <span>问题标题</span>
          <input v-model="createForm.title" type="text" placeholder="如 外壳尺寸超差与色差超标" />
        </label>
        <label class="mom-field">
          <span>来源</span>
          <select v-model="createForm.source" aria-label="NCR 来源">
            <option value="IQC">IQC 来料检验</option>
            <option value="IPQC">IPQC 过程检验</option>
            <option value="OQC">OQC 出货检验</option>
          </select>
        </label>
        <label class="mom-field">
          <span>严重度</span>
          <select v-model="createForm.severity" aria-label="严重度">
            <option v-for="item in NCR_SEVERITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>物料编码</span>
          <input v-model="createForm.materialCode" type="text" placeholder="如 HSG-ABS-200" />
        </label>
        <label class="mom-field">
          <span>物料名称</span>
          <input v-model="createForm.materialName" type="text" placeholder="如 外壳组件" />
        </label>
        <label class="mom-field">
          <span>批次号</span>
          <input v-model="createForm.batchNo" type="text" placeholder="如 IN-20261215-03" />
        </label>
        <label class="mom-field">
          <span>不良数 / 批量</span>
          <input v-model="createForm.defectQty" type="number" min="1" />
        </label>
        <label class="mom-field">
          <span>批量</span>
          <input v-model="createForm.lotQty" type="number" min="1" />
        </label>
        <label class="mom-field">
          <span>责任人</span>
          <input v-model="createForm.owner" type="text" placeholder="默认当前用户" />
        </label>
        <label class="mom-field">
          <span>承诺完成日期</span>
          <input v-model="createForm.dueDate" type="date" />
        </label>
        <label class="mom-field mom-field-full">
          <span>临时围堵</span>
          <textarea v-model="createForm.containment" rows="3" placeholder="隔离、全检或切换供应商等临时措施"></textarea>
        </label>
      </div>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="creating = false">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busy" @click="submitCreate">
          {{ busy ? '发起中…' : '确认发起' }}
        </button>
      </template>
    </ModalShell>

    <ModalShell
      v-if="advancing"
      title="推进 8D 阶段"
      :subtitle="`${detail.data.ncrNo} · 当前阶段 ${currentStage}`"
      width="560px"
      @close="advancing = false"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>阶段</span>
          <select v-model="advanceForm.stage" aria-label="选择 8D 阶段">
            <option v-for="step in EIGHT_D_STAGES" :key="step.key" :value="step.key">
              {{ step.key }} · {{ step.label }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>责任人</span>
          <input v-model="advanceForm.owner" type="text" placeholder="默认当前用户" />
        </label>
        <label class="mom-field mom-field-full">
          <span>阶段内容</span>
          <textarea v-model="advanceForm.content" rows="4" placeholder="填写分析结论、措施内容或验证结果"></textarea>
        </label>
        <label class="mom-check mom-field-full">
          <input v-model="advanceForm.done" type="checkbox" />
          <span>标记该阶段已完成（D8 完成时 NCR 自动关闭）</span>
        </label>
      </div>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="advancing = false">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busy" @click="submitAdvance">
          {{ busy ? '提交中…' : '确认更新' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
