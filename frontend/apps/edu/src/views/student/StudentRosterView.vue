<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, dateLocal } from '../../composables'
import { dateText, dateTimeText, money } from '../../format'
import { EDU_PERMISSIONS, STATUS_CHANGE_TYPES, STUDY_FORMS, LEVELS, statusLabel } from '../../constants'
import { termRegisterState } from '../../permissions'

const edu = useEdu()
const canWrite = computed(() => edu.can(EDU_PERMISSIONS.STUDENT_WRITE))
const canStatus = computed(() => edu.can(EDU_PERMISSIONS.STUDENT_STATUS))

const STATUS_OPTIONS = ['PRE_ENROLLED', 'ENROLLED', 'SUSPENDED', 'WITHDRAWN', 'GRADUATED', 'COMPLETED', 'INCOMPLETE']

const filters = reactive({
  keyword: '',
  campusId: edu.filters.campusId,
  departmentId: '',
  majorCode: '',
  grade: '',
  classId: '',
  status: ''
})
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '',
  classes: [], stats: null
})
const detail = reactive({ open: false, loading: false, error: '', student: null, status: null, changes: [] })
const createDialog = reactive({ open: false, busy: false, error: '' })
const form = reactive({})

const columns = [
  { key: 'studentNo', label: '学号', width: '124px' },
  { key: 'name', label: '姓名', width: '92px' },
  { key: 'campusId', label: '校区', width: '86px' },
  { key: 'majorCode', label: '专业 / 班级' },
  { key: 'grade', label: '年级', width: '64px' },
  { key: 'status', label: '学籍', width: '82px' },
  { key: 'feeStatus', label: '缴费', width: '82px' },
  { key: 'registrationStatus', label: '注册', width: '82px' },
  { key: 'actions', label: '操作', width: '150px' }
]

const classOptions = computed(() => state.classes.filter(item =>
  (!filters.campusId || item.campusId === filters.campusId)
  && (!filters.majorCode || item.majorCode === filters.majorCode)
))
const createClassOptions = computed(() => state.classes.filter(item =>
  (!form.campusId || item.campusId === form.campusId)
  && (!form.majorCode || item.majorCode === form.majorCode)
))
const stats = computed(() => {
  const groups = state.stats?.groups || []
  const byStatus = key => groups.find(item => item.key === key)?.enrolled
    ?? groups.find(item => item.key === key)?.suspended
    ?? 0
  const total = state.stats?.total ?? state.total
  return {
    total,
    enrolled: groups.find(item => item.key === 'ENROLLED')?.enrolled || 0,
    suspended: groups.find(item => item.key === 'SUSPENDED')?.suspended || 0,
    withdrawn: groups.find(item => item.key === 'WITHDRAWN')?.withdrawn || 0,
    registered: groups.reduce((sum, item) => sum + (item.registered || 0), 0),
    byStatus
  }
})

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.students({
      keyword: filters.keyword,
      campusId: filters.campusId,
      departmentId: filters.departmentId,
      majorCode: filters.majorCode,
      grade: filters.grade,
      classId: filters.classId,
      status: filters.status,
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ students: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

async function loadAux() {
  try {
    const [classes, stats] = await Promise.all([
      edu.api.classes({ classType: 'ADMIN', term: edu.filters.term, size: 100 }),
      edu.api.studentStatistics({ campusId: filters.campusId, term: edu.filters.term, groupBy: 'STATUS' })
    ])
    state.classes = classes.items
    state.stats = stats
    edu.absorb({ classes: classes.items })
  } catch {
    state.classes = []
  }
}

async function openDetail(row) {
  detail.open = true
  detail.loading = true
  detail.error = ''
  detail.student = row
  detail.status = null
  detail.changes = []
  try {
    const [student, status, changes] = await Promise.all([
      edu.api.student(row.studentId),
      edu.api.studentStatus(row.studentId),
      edu.api.statusChanges(row.studentId)
    ])
    detail.student = student
    detail.status = status
    detail.changes = changes
  } catch (error) {
    detail.error = edu.describeError(error)
  } finally {
    detail.loading = false
  }
}

function resetCreate() {
  Object.assign(form, {
    name: '',
    gender: 'FEMALE',
    birthDate: '',
    idCard: '',
    phone: '',
    campusId: filters.campusId || edu.meta.campuses[0]?.value || '',
    departmentId: edu.meta.departments[0]?.value || '',
    majorCode: edu.meta.majors[0]?.value || '',
    grade: edu.meta.grades[0]?.value || String(new Date().getFullYear()),
    classId: '',
    level: 'HIGHER_VOCATIONAL',
    studyForm: 'FULL_TIME',
    enrollmentDate: dateLocal(0),
    expectedGraduationDate: '',
    sourceType: 'MANUAL'
  })
}

function openCreate() {
  resetCreate()
  createDialog.error = ''
  createDialog.open = true
}

function changeMajor() {
  const major = edu.meta.majors.find(item => item.value === form.majorCode)
  if (major?.departmentId) {
    form.departmentId = major.departmentId
  }
}

async function submitCreate() {
  const required = ['name', 'birthDate', 'idCard', 'phone', 'campusId', 'departmentId',
    'majorCode', 'grade', 'level', 'studyForm', 'enrollmentDate']
  const missing = required.filter(key => !form[key])
  if (missing.length) {
    createDialog.error = `请填写：${missing.join('、')}`
    return
  }
  createDialog.busy = true
  createDialog.error = ''
  try {
    const created = await edu.api.createStudent(form)
    edu.notify(created.duplicated
      ? `检测到重复学籍：${created.studentNo}（${created.name}）`
      : `学籍已建档：${created.studentNo} · ${statusLabel(created.status)}`)
    createDialog.open = false
    await load()
    await loadAux()
  } catch (error) {
    createDialog.error = edu.describeError(error)
  } finally {
    createDialog.busy = false
  }
}

async function registerTerm(student) {
  const gate = termRegisterState(student, edu.can)
  if (!gate.allowed) {
    edu.notify(gate.reason, 'error')
    return
  }
  try {
    await edu.api.registerStudentTerm(student.studentId, { term: edu.filters.term })
    edu.notify(`${student.name} 已完成 ${edu.filters.term} 学期注册`)
    await load()
    if (detail.open && detail.student?.studentId === student.studentId) {
      await openDetail(student)
    }
  } catch (error) {
    edu.failToast(error)
  }
}

function goChanges(student) {
  detail.open = false
  edu.navigate('student-changes')
  edu.notify(`已切换到异动办理，请检索学号 ${student.studentNo}`)
}

function changePage(page) {
  state.page = page
  load()
}

function resetFilters() {
  Object.assign(filters, {
    keyword: '', campusId: edu.filters.campusId, departmentId: '', majorCode: '',
    grade: '', classId: '', status: ''
  })
  state.page = 1
  load()
}

onMounted(async () => {
  await loadAux()
  await load()
})
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="学籍总数" :value="stats.total" hint="当前数据范围" />
      <StatTile label="在籍" :value="stats.enrolled" hint="可注册与编班" />
      <StatTile label="休学" :value="stats.suspended" hint="复学后恢复在籍" tone="brass" />
      <StatTile label="退学" :value="stats.withdrawn" hint="含转出" tone="accent" />
      <StatTile label="已注册" :value="stats.registered" hint="本学期注册口径" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field is-grow">
        <label>关键词</label>
        <input v-model="filters.keyword" class="edu-input" placeholder="学号 / 姓名" @keyup.enter="state.page = 1; load()" />
      </div>
      <div class="edu-field">
        <label>校区</label>
        <select v-model="filters.campusId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>院系</label>
        <select v-model="filters.departmentId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部院系</option>
          <option v-for="item in edu.meta.departments" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>专业</label>
        <select v-model="filters.majorCode" class="edu-select" @change="state.page = 1; filters.classId = ''; load()">
          <option value="">全部专业</option>
          <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>年级</label>
        <select v-model="filters.grade" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部年级</option>
          <option v-for="item in edu.meta.grades" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>班级</label>
        <select v-model="filters.classId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部班级</option>
          <option v-for="item in classOptions" :key="item.classId" :value="item.classId">{{ item.className }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>学籍状态</label>
        <select v-model="filters.status" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部状态</option>
          <option v-for="item in STATUS_OPTIONS" :key="item" :value="item">{{ statusLabel(item) }}</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" @click="resetFilters">重置</button>
      <button v-if="canWrite" class="edu-btn is-primary" type="button" @click="openCreate">新建学籍</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">
      <div>学籍列表加载失败：{{ state.error }}</div>
    </div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div>
          <h2>学籍花名册</h2>
          <p>按校区、院系、专业、年级、班级与状态组合检索；详情含四块状态与异动台账</p>
        </div>
        <div class="edu-actions">
          <span class="edu-tag">{{ state.total }} 人</span>
          <button class="edu-btn is-ghost is-small" type="button" @click="edu.navigate('student-register')">批量注册</button>
        </div>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="studentId"
          :loading="state.loading"
          clickable
          empty-text="当前条件下没有学籍"
          empty-hint="调整筛选，或新建学籍 / 从招生报到生成。"
          @row-click="openDetail"
        >
          <template #cell-studentNo="{ row }"><span class="edu-num">{{ row.studentNo }}</span></template>
          <template #cell-name="{ row }"><strong>{{ row.name }}</strong></template>
          <template #cell-campusId="{ row }">
            {{ edu.meta.campuses.find(item => item.value === row.campusId)?.label || row.campusId }}
          </template>
          <template #cell-majorCode="{ row }">
            <div>{{ row.majorName || edu.meta.majors.find(item => item.value === row.majorCode)?.label }}</div>
            <div class="edu-hint">{{ row.className || '未分班' }}</div>
          </template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-feeStatus="{ row }">
            <StatusPill
              :status="row.feeStatus"
              :label="row.feeStatus === 'CLEAR' ? '已缴清' : row.feeStatus === 'PARTIAL' ? '部分缴费' : '欠费'"
            />
          </template>
          <template #cell-registrationStatus="{ row }">
            <StatusPill :status="row.registrationStatus" />
          </template>
          <template #cell-actions="{ row }">
            <div class="edu-actions" @click.stop>
              <button class="edu-btn is-text is-small" type="button" @click="openDetail(row)">学籍卡</button>
              <button
                v-if="termRegisterState(row, edu.can).allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="registerTerm(row)"
              >注册</button>
              <button
                v-if="canStatus"
                class="edu-btn is-text is-small"
                type="button"
                @click="goChanges(row)"
              >异动</button>
            </div>
          </template>
        </DataTable>
        <PaginationBar
          :page="state.page"
          :size="state.size"
          :total="state.total"
          :pages="state.pages"
          @change="changePage"
        />
      </div>
    </section>

    <ModalDialog
      :open="detail.open"
      title="学籍卡"
      :subtitle="detail.student ? `${detail.student.studentNo} · ${detail.student.name}` : ''"
      width="820px"
      hide-footer
      @close="detail.open = false"
    >
      <div v-if="detail.error" class="edu-note is-danger">{{ detail.error }}</div>
      <div v-else-if="detail.loading" class="edu-loading"><span class="edu-spin"></span>正在读取学籍状态…</div>
      <template v-else-if="detail.student">
        <div class="edu-detail-head">
          <div>
            <div class="edu-detail-title">{{ detail.student.name }}</div>
            <div class="edu-detail-sub">
              {{ edu.meta.campuses.find(item => item.value === detail.student.campusId)?.label }}
              · {{ detail.student.majorName || edu.meta.majors.find(item => item.value === detail.student.majorCode)?.label }}
              · {{ detail.student.grade }} 级
            </div>
          </div>
          <div class="edu-inline">
            <StatusPill :status="detail.student.status" />
            <StatusPill :status="detail.student.registrationStatus" />
            <StatusPill :status="detail.student.feeStatus" />
          </div>
        </div>

        <div class="edu-grid-2">
          <div>
            <div class="edu-section-title">基本信息</div>
            <dl class="edu-kv">
              <dt>学号</dt><dd class="is-strong">{{ detail.student.studentNo }}</dd>
              <dt>证件号</dt><dd class="is-strong">{{ detail.student.idCardMasked || '—' }}</dd>
              <dt>手机号</dt><dd class="is-strong">{{ detail.student.phoneMasked || '—' }}</dd>
              <dt>出生日期</dt><dd>{{ dateText(detail.student.birthDate) }}</dd>
              <dt>院系</dt><dd>{{ edu.meta.departments.find(item => item.value === detail.student.departmentId)?.label || detail.student.departmentId }}</dd>
              <dt>班级</dt><dd>{{ detail.student.className || '未分班' }}</dd>
              <dt>学习形式</dt><dd>{{ (STUDY_FORMS.find(item => item.value === detail.student.studyForm) || {}).label || detail.student.studyForm }}</dd>
              <dt>层次</dt><dd>{{ (LEVELS.find(item => item.value === detail.student.level) || {}).label || detail.student.level }}</dd>
            </dl>
          </div>
          <div>
            <div class="edu-section-title">学籍时间</div>
            <dl class="edu-kv">
              <dt>入学日期</dt><dd>{{ dateText(detail.student.enrollmentDate) }}</dd>
              <dt>预计毕业</dt><dd>{{ dateText(detail.student.expectedGraduationDate) }}</dd>
              <dt>实际毕业</dt><dd>{{ dateText(detail.student.actualGraduationDate) }}</dd>
              <dt>来源</dt><dd>{{ detail.student.sourceType }}</dd>
              <dt>本学期注册</dt><dd>{{ detail.status?.registrationStatus ? statusLabel(detail.status.registrationStatus) : '—' }}</dd>
              <dt>注册时间</dt><dd>{{ dateTimeText(detail.status?.terms?.[0]?.registeredAt) }}</dd>
              <dt>缴费状态</dt><dd>{{ statusLabel(detail.student.feeStatus) }}</dd>
              <dt>数据版本</dt><dd class="is-strong">v{{ detail.student.version }}</dd>
            </dl>
          </div>
        </div>

        <div class="edu-note" style="margin-top: 12px;">
          四块状态：学籍（{{ statusLabel(detail.student.status) }}）· 学期注册（{{ statusLabel(detail.student.registrationStatus) }}）·
          缴费（{{ statusLabel(detail.student.feeStatus) }}）· 异动（{{ detail.status?.pendingChanges?.length || 0 }} 条在办）。
          缴费状态只作为注册门禁，与 FIN 应收余额对账一致。
        </div>

        <div class="edu-section-title" style="margin-top: 14px;">异动台账</div>
        <div v-if="detail.changes.length" class="edu-timeline">
          <div v-for="change in detail.changes" :key="change.statusChangeId" class="edu-timeline-item">
            <div class="edu-timeline-title">
              <strong>{{ (STATUS_CHANGE_TYPES.find(item => item.value === change.changeType) || {}).label || change.changeType }}</strong>
              <StatusPill :status="change.approvalStatus" />
              <span class="edu-hint">{{ change.changeNo }}</span>
            </div>
            <div class="edu-timeline-meta">
              申请 {{ dateText(change.applyDate) }} · 生效 {{ dateText(change.effectiveDate) }}
            </div>
            <div class="edu-timeline-body">{{ change.reason }}</div>
          </div>
        </div>
        <div v-else class="edu-hint">暂无学籍异动记录。</div>

        <div class="edu-drawer-actions">
          <button
            v-if="termRegisterState(detail.student, edu.can).allowed"
            class="edu-btn is-primary is-small"
            type="button"
            @click="registerTerm(detail.student)"
          >学期注册</button>
          <button
            v-if="canStatus"
            class="edu-btn is-ghost is-small"
            type="button"
            @click="goChanges(detail.student)"
          >发起异动</button>
          <button class="edu-btn is-ghost is-small" type="button" @click="edu.navigate('finance-bills')">查看账单</button>
          <span v-if="!termRegisterState(detail.student, edu.can).allowed" class="edu-hint">
            注册不可用：{{ termRegisterState(detail.student, edu.can).reason }}
          </span>
        </div>
      </template>
    </ModalDialog>

    <ModalDialog
      :open="createDialog.open"
      title="新建学籍"
      subtitle="手工建档默认预注册；转入学生直接进入在籍。"
      width="760px"
      :busy="createDialog.busy"
      confirm-text="提交建档"
      @close="createDialog.open = false"
      @confirm="submitCreate"
    >
      <div v-if="createDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ createDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>姓名 <span class="edu-required">*</span></label>
          <input v-model="form.name" class="edu-input" maxlength="64" />
        </div>
        <div class="edu-field">
          <label>性别</label>
          <select v-model="form.gender" class="edu-select">
            <option value="FEMALE">女</option>
            <option value="MALE">男</option>
            <option value="UNKNOWN">未知</option>
          </select>
        </div>
        <div class="edu-field">
          <label>出生日期 <span class="edu-required">*</span></label>
          <input v-model="form.birthDate" class="edu-input" type="date" />
        </div>
        <div class="edu-field">
          <label>证件号 <span class="edu-required">*</span></label>
          <input v-model="form.idCard" class="edu-input" maxlength="32" />
        </div>
        <div class="edu-field">
          <label>手机号 <span class="edu-required">*</span></label>
          <input v-model="form.phone" class="edu-input" maxlength="20" />
        </div>
        <div class="edu-field">
          <label>校区 <span class="edu-required">*</span></label>
          <select v-model="form.campusId" class="edu-select">
            <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>院系 <span class="edu-required">*</span></label>
          <select v-model="form.departmentId" class="edu-select">
            <option v-for="item in edu.meta.departments" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>专业 <span class="edu-required">*</span></label>
          <select v-model="form.majorCode" class="edu-select" @change="changeMajor">
            <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>年级 <span class="edu-required">*</span></label>
          <select v-model="form.grade" class="edu-select">
            <option v-for="item in edu.meta.grades" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>行政班</label>
          <select v-model="form.classId" class="edu-select">
            <option value="">暂不分班</option>
            <option v-for="item in createClassOptions" :key="item.classId" :value="item.classId">{{ item.className }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>层次</label>
          <select v-model="form.level" class="edu-select">
            <option v-for="item in LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>学习形式</label>
          <select v-model="form.studyForm" class="edu-select">
            <option v-for="item in STUDY_FORMS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>入学日期 <span class="edu-required">*</span></label>
          <input v-model="form.enrollmentDate" class="edu-input" type="date" />
        </div>
        <div class="edu-field">
          <label>预计毕业日期</label>
          <input v-model="form.expectedGraduationDate" class="edu-input" type="date" />
        </div>
        <div class="edu-field">
          <label>来源</label>
          <select v-model="form.sourceType" class="edu-select">
            <option value="MANUAL">手工建档</option>
            <option value="TRANSFER_IN">转入</option>
            <option value="IMPORT">批量导入</option>
          </select>
        </div>
      </div>
      <div class="edu-note" style="margin-top: 12px;">
        建档不自动生成账单；收费由 FIN 教育包按学期出账，避免双写。
      </div>
    </ModalDialog>
  </div>
</template>
