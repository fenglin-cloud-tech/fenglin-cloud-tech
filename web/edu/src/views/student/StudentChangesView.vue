<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, dateLocal } from '../../composables'
import { dateText, dateTimeText } from '../../format'
import { EDU_PERMISSIONS, STATUS_CHANGE_TYPES, statusLabel } from '../../constants'
import { statusChangeState } from '../../permissions'

const edu = useEdu()
const canStatus = computed(() => edu.can(EDU_PERMISSIONS.STUDENT_STATUS))

const search = reactive({ keyword: '', loading: false })
const students = ref([])
const classes = ref([])
const selected = ref(null)
const status = ref(null)
const changes = ref([])
const loading = reactive({ detail: false, changes: false, error: '' })

const createDialog = reactive({ open: false, busy: false, error: '' })
const form = reactive({})
const approveDialog = reactive({ open: false, busy: false, error: '', item: null })
const approveForm = reactive({ decision: 'APPROVED', comment: '' })
const cancelDialog = reactive({ open: false, busy: false, error: '', item: null, reason: '' })

const stats = computed(() => ({
  pending: changes.value.filter(item => item.approvalStatus === 'PENDING').length,
  effective: changes.value.filter(item => item.approvalStatus === 'EFFECTIVE').length,
  total: changes.value.length
}))
const needsMajor = computed(() => form.changeType === 'MAJOR_TRANSFER')
const needsClass = computed(() => ['MAJOR_TRANSFER', 'CLASS_ADJUST'].includes(form.changeType))
const needsStatus = computed(() => form.changeType === 'STATUS_CORRECT')

async function searchStudents() {
  search.loading = true
  try {
    const page = await edu.api.students({ keyword: search.keyword, size: 50 })
    students.value = page.items
    edu.absorb({ students: page.items })
    if (students.value.length && !selected.value) {
      await selectStudent(students.value[0])
    }
  } catch (error) {
    edu.failToast(error)
  } finally {
    search.loading = false
  }
}

async function loadClasses() {
  try {
    const page = await edu.api.classes({ classType: 'ADMIN', term: edu.filters.term, size: 100 })
    classes.value = page.items
    edu.absorb({ classes: page.items })
  } catch {
    classes.value = []
  }
}

async function selectStudent(student) {
  selected.value = student
  loading.detail = true
  loading.changes = true
  loading.error = ''
  try {
    const [statusData, changeList] = await Promise.all([
      edu.api.studentStatus(student.studentId),
      edu.api.statusChanges(student.studentId)
    ])
    status.value = statusData
    changes.value = changeList
  } catch (error) {
    loading.error = edu.describeError(error)
  } finally {
    loading.detail = false
    loading.changes = false
  }
}

function openCreate() {
  if (!selected.value) {
    edu.notify('请先选择学生', 'error')
    return
  }
  Object.assign(form, {
    changeType: 'MAJOR_TRANSFER',
    effectiveDate: dateLocal(7),
    term: edu.filters.term,
    reason: '',
    toMajor: selected.value.majorCode,
    toDepartmentId: selected.value.departmentId,
    toClassId: selected.value.classId,
    suspendReason: 'HEALTH',
    expectedResumeDate: '',
    withdrawReason: 'PERSONAL',
    toStatus: 'ENROLLED',
    extendToTerm: '',
    expectedGraduationDate: selected.value.expectedGraduationDate || ''
  })
  createDialog.error = ''
  createDialog.open = true
}

function changeMajorTarget() {
  const major = edu.meta.majors.find(item => item.value === form.toMajor)
  if (major?.departmentId) {
    form.toDepartmentId = major.departmentId
  }
}

async function submitCreate() {
  const required = ['changeType', 'effectiveDate', 'term', 'reason']
  if (form.changeType === 'SUSPEND' && !form.suspendReason) {
    required.push('suspendReason')
  }
  if (form.changeType === 'WITHDRAW' && !form.withdrawReason) {
    required.push('withdrawReason')
  }
  const missing = required.filter(key => !form[key])
  if (missing.length) {
    createDialog.error = `请填写：${missing.join('、')}`
    return
  }
  createDialog.busy = true
  createDialog.error = ''
  try {
    const created = await edu.api.createStatusChange(selected.value.studentId, {
      ...form,
      effectiveDate: form.effectiveDate,
      expectedGraduationDate: form.expectedGraduationDate || undefined
    })
    edu.notify(`异动单 ${created.changeNo} 已提交，状态：${statusLabel(created.approvalStatus)}`)
    createDialog.open = false
    await selectStudent(selected.value)
  } catch (error) {
    createDialog.error = edu.describeError(error)
  } finally {
    createDialog.busy = false
  }
}

function openApprove(change) {
  approveDialog.item = change
  approveForm.decision = 'APPROVED'
  approveForm.comment = ''
  approveDialog.error = ''
  approveDialog.open = true
}

async function submitApprove() {
  approveDialog.busy = true
  approveDialog.error = ''
  try {
    const updated = await edu.api.approveStatusChange(
      selected.value.studentId,
      approveDialog.item.statusChangeId,
      { decision: approveForm.decision, comment: approveForm.comment }
    )
    edu.notify(approveForm.decision === 'APPROVED'
      ? `异动已${updated.approvalStatus === 'EFFECTIVE' ? '审批并即时生效' : '审批通过，待生效日生效'}`
      : '异动已驳回')
    approveDialog.open = false
    await selectStudent(selected.value)
  } catch (error) {
    approveDialog.error = edu.describeError(error)
  } finally {
    approveDialog.busy = false
  }
}

function openCancel(change) {
  cancelDialog.item = change
  cancelDialog.reason = ''
  cancelDialog.error = ''
  cancelDialog.open = true
}

async function submitCancel() {
  if (!cancelDialog.reason) {
    cancelDialog.error = '请填写撤回原因'
    return
  }
  cancelDialog.busy = true
  cancelDialog.error = ''
  try {
    await edu.api.cancelStatusChange(selected.value.studentId, cancelDialog.item.statusChangeId, cancelDialog.reason)
    edu.notify('异动单已撤回')
    cancelDialog.open = false
    await selectStudent(selected.value)
  } catch (error) {
    cancelDialog.error = edu.describeError(error)
  } finally {
    cancelDialog.busy = false
  }
}

onMounted(async () => {
  await loadClasses()
  await searchStudents()
})
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="异动总数" :value="stats.total" hint="当前学生全部历史" />
      <StatTile label="待审批" :value="stats.pending" hint="审批前可撤回" tone="brass" />
      <StatTile label="已生效" :value="stats.effective" hint="已回写学籍" />
      <StatTile label="当前学籍" :value="selected ? statusLabel(selected.status) : '—'" hint="选中学生状态" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field is-grow">
        <label>检索学生</label>
        <input
          v-model="search.keyword"
          class="edu-input"
          placeholder="学号 / 姓名，例如 2026YL010001"
          @keyup.enter="searchStudents"
        />
      </div>
      <button class="edu-btn is-ghost" type="button" :disabled="search.loading" @click="searchStudents">
        {{ search.loading ? '检索中…' : '检索' }}
      </button>
      <div class="edu-toolbar-spacer"></div>
      <button v-if="canStatus" class="edu-btn is-primary" type="button" :disabled="!selected" @click="openCreate">
        发起异动
      </button>
    </div>

    <div v-if="loading.error" class="edu-note is-danger">
      <div>学籍状态加载失败：{{ loading.error }}</div>
    </div>

    <div class="edu-grid-main">
      <section class="edu-card">
        <div class="edu-card-head">
          <div>
            <h2>异动台账</h2>
            <p>{{ selected ? `${selected.name} · ${selected.studentNo}` : '请选择左侧学生' }}</p>
          </div>
          <div class="edu-actions">
            <span class="edu-tag">{{ changes.length }} 条</span>
          </div>
        </div>
        <div class="edu-card-body">
          <div v-if="loading.changes" class="edu-loading"><span class="edu-spin"></span>读取异动记录…</div>
          <div v-else-if="!selected" class="edu-empty">
            <span class="edu-empty-mark">空</span>
            <div><strong>尚未选择学生</strong><p>在左侧检索并选择学生后查看异动台账。</p></div>
          </div>
          <div v-else-if="!changes.length" class="edu-empty">
            <span class="edu-empty-mark">空</span>
            <div><strong>该学生暂无异动记录</strong><p>可发起转专业、休学、复学或状态纠错。</p></div>
          </div>
          <div v-else class="edu-timeline">
            <div v-for="change in changes" :key="change.statusChangeId" class="edu-timeline-item">
              <div class="edu-timeline-title">
                <strong>{{ (STATUS_CHANGE_TYPES.find(item => item.value === change.changeType) || {}).label || change.changeType }}</strong>
                <StatusPill :status="change.approvalStatus" />
                <span class="edu-hint">{{ change.changeNo }}</span>
              </div>
              <div class="edu-timeline-meta">
                申请 {{ dateText(change.applyDate) }} · 生效 {{ dateText(change.effectiveDate) }}
                <template v-if="change.fromMajor !== change.toMajor">
                  · {{ change.fromMajor }} → {{ change.toMajor }}
                </template>
              </div>
              <div class="edu-timeline-body">{{ change.reason }}</div>
              <div v-if="change.approvalChain?.length" class="edu-hint" style="margin-top: 3px;">
                审批：{{ change.approvalChain.map(item => `${item.node || '审批'} ${item.approverName} ${statusLabel(item.decision)}`).join(' / ') }}
              </div>
              <div class="edu-actions" style="margin-top: 5px;">
                <button
                  v-if="statusChangeState(change, edu.can).approve.allowed"
                  class="edu-btn is-text is-small"
                  type="button"
                  @click="openApprove(change)"
                >审批</button>
                <button
                  v-if="statusChangeState(change, edu.can).cancel.allowed"
                  class="edu-btn is-text is-small"
                  type="button"
                  @click="openCancel(change)"
                >撤回</button>
              </div>
            </div>
          </div>
        </div>
      </section>

      <aside class="edu-stack">
        <section class="edu-card">
          <div class="edu-card-head"><div><h3>学生检索结果</h3><p>最多 50 条</p></div></div>
          <div class="edu-card-body is-flush">
            <div v-if="!students.length" class="edu-empty" style="padding: 20px;">
              <span class="edu-empty-mark">空</span>
              <div><strong>未找到学生</strong><p>修改关键词后重试。</p></div>
            </div>
            <div v-for="student in students" :key="student.studentId" class="edu-student-row" @click="selectStudent(student)">
              <div>
                <strong>{{ student.name }}</strong>
                <div class="edu-hint">{{ student.studentNo }}</div>
              </div>
              <div class="edu-inline">
                <StatusPill :status="student.status" />
              </div>
            </div>
          </div>
        </section>

        <section v-if="selected" class="edu-card">
          <div class="edu-card-head"><div><h3>学籍摘要</h3><p>{{ selected.studentNo }}</p></div></div>
          <div class="edu-card-body">
            <div class="edu-detail-head">
              <div>
                <div class="edu-detail-title">{{ selected.name }}</div>
                <div class="edu-detail-sub">
                  {{ edu.meta.majors.find(item => item.value === selected.majorCode)?.label }}
                  · {{ selected.className || '未分班' }}
                </div>
              </div>
              <StatusPill :status="selected.status" />
            </div>
            <div class="edu-deflist">
              <div class="edu-deflist-row"><span>校区</span><strong>{{ edu.meta.campuses.find(item => item.value === selected.campusId)?.label || selected.campusId }}</strong></div>
              <div class="edu-deflist-row"><span>年级</span><strong>{{ selected.grade }} 级</strong></div>
              <div class="edu-deflist-row"><span>学期注册</span><strong>{{ statusLabel(selected.registrationStatus) }}</strong></div>
              <div class="edu-deflist-row"><span>缴费状态</span><strong>{{ statusLabel(selected.feeStatus) }}</strong></div>
              <div class="edu-deflist-row"><span>在办异动</span><strong>{{ status?.pendingChanges?.length || 0 }}</strong></div>
            </div>
            <div class="edu-note is-warn" style="margin-top: 10px;">
              同一学生同一类型仅允许一张在办异动；生效日期到达后只回写一次，重复审批返回 409。
            </div>
          </div>
        </section>
      </aside>
    </div>

    <ModalDialog
      :open="createDialog.open"
      title="发起学籍异动"
      :subtitle="selected ? `${selected.name} · ${selected.studentNo}` : ''"
      width="720px"
      :busy="createDialog.busy"
      confirm-text="提交异动"
      @close="createDialog.open = false"
      @confirm="submitCreate"
    >
      <div v-if="createDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ createDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>异动类型 <span class="edu-required">*</span></label>
          <select v-model="form.changeType" class="edu-select">
            <option v-for="item in STATUS_CHANGE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>生效日期 <span class="edu-required">*</span></label>
          <input v-model="form.effectiveDate" class="edu-input" type="date" />
        </div>
        <div class="edu-field">
          <label>申请学期 <span class="edu-required">*</span></label>
          <select v-model="form.term" class="edu-select">
            <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div v-if="needsMajor" class="edu-field">
          <label>转入专业</label>
          <select v-model="form.toMajor" class="edu-select" @change="changeMajorTarget">
            <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div v-if="needsMajor" class="edu-field">
          <label>转入院系</label>
          <select v-model="form.toDepartmentId" class="edu-select">
            <option v-for="item in edu.meta.departments" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div v-if="needsClass" class="edu-field">
          <label>转入班级</label>
          <select v-model="form.toClassId" class="edu-select">
            <option value="">暂不分班</option>
            <option
              v-for="item in classes.filter(entry => entry.campusId === selected?.campusId && (!needsMajor || entry.majorCode === form.toMajor))"
              :key="item.classId"
              :value="item.classId"
            >{{ item.className }}</option>
          </select>
        </div>
        <div v-if="form.changeType === 'SUSPEND'" class="edu-field">
          <label>休学原因</label>
          <select v-model="form.suspendReason" class="edu-select">
            <option value="HEALTH">健康原因</option>
            <option value="MILITARY">应征入伍</option>
            <option value="FAMILY">家庭原因</option>
            <option value="OTHER">其他</option>
          </select>
        </div>
        <div v-if="form.changeType === 'SUSPEND'" class="edu-field">
          <label>预计复学日期</label>
          <input v-model="form.expectedResumeDate" class="edu-input" type="date" />
        </div>
        <div v-if="form.changeType === 'WITHDRAW'" class="edu-field">
          <label>退学原因</label>
          <select v-model="form.withdrawReason" class="edu-select">
            <option value="PERSONAL">个人原因</option>
            <option value="EMPLOYMENT">就业</option>
            <option value="TRANSFER">转学</option>
            <option value="OTHER">其他</option>
          </select>
        </div>
        <div v-if="needsStatus" class="edu-field">
          <label>纠正后状态</label>
          <select v-model="form.toStatus" class="edu-select">
            <option value="ENROLLED">在籍</option>
            <option value="SUSPENDED">休学</option>
            <option value="WITHDRAWN">退学</option>
            <option value="GRADUATED">毕业</option>
          </select>
        </div>
        <div v-if="form.changeType === 'EXTEND'" class="edu-field">
          <label>延长至学期</label>
          <select v-model="form.extendToTerm" class="edu-select">
            <option value="">请选择</option>
            <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div v-if="form.changeType === 'EXTEND'" class="edu-field">
          <label>预计毕业日期</label>
          <input v-model="form.expectedGraduationDate" class="edu-input" type="date" />
        </div>
        <div class="edu-field is-span-2">
          <label>异动原因 <span class="edu-required">*</span></label>
          <textarea v-model="form.reason" class="edu-textarea" maxlength="500" placeholder="说明事实、依据材料与沟通情况"></textarea>
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="approveDialog.open"
      title="审批学籍异动"
      :subtitle="approveDialog.item?.changeNo || ''"
      width="520px"
      :busy="approveDialog.busy"
      confirm-text="提交审批"
      @close="approveDialog.open = false"
      @confirm="submitApprove"
    >
      <div v-if="approveDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ approveDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field is-span-2">
          <label>审批结论</label>
          <select v-model="approveForm.decision" class="edu-select">
            <option value="APPROVED">通过</option>
            <option value="REJECTED">驳回</option>
          </select>
        </div>
        <div class="edu-field is-span-2">
          <label>审批意见</label>
          <textarea v-model="approveForm.comment" class="edu-textarea" maxlength="200"></textarea>
        </div>
      </div>
      <div class="edu-note" style="margin-top: 10px;">
        生效日期不晚于今天时审批后立即生效并回写学籍；未来日期则先置为已通过，待生效。
      </div>
    </ModalDialog>

    <ModalDialog
      :open="cancelDialog.open"
      title="撤回异动"
      :subtitle="cancelDialog.item?.changeNo || ''"
      width="480px"
      :busy="cancelDialog.busy"
      confirm-text="确认撤回"
      @close="cancelDialog.open = false"
      @confirm="submitCancel"
    >
      <div v-if="cancelDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ cancelDialog.error }}</div>
      <div class="edu-field">
        <label>撤回原因 <span class="edu-required">*</span></label>
        <textarea v-model="cancelDialog.reason" class="edu-textarea" maxlength="200"></textarea>
      </div>
    </ModalDialog>
  </div>
</template>

<style scoped>
.edu-student-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 9px 14px;
  cursor: pointer;
  border-bottom: 1px solid var(--edu-line-soft);
}

.edu-student-row:hover {
  background: #fbf8f0;
}

.edu-student-row:last-child {
  border-bottom: 0;
}

.edu-student-row strong {
  font-size: 12px;
  color: var(--edu-ink);
}
</style>
