<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu } from '../../composables'
import { ASSESSMENT_TYPES, COURSE_TYPES, EDU_PERMISSIONS, optionLabel } from '../../constants'
import { courseActionState } from '../../permissions'

const edu = useEdu()
const canWrite = computed(() => edu.can(EDU_PERMISSIONS.ACADEMIC_WRITE))

const filters = reactive({ keyword: '', departmentId: '', courseType: '' })
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: ''
})
const dialog = reactive({ open: false, busy: false, error: '', mode: 'create' })
const form = reactive({})

const columns = [
  { key: 'courseCode', label: '课程编码', width: '106px' },
  { key: 'name', label: '课程名称' },
  { key: 'courseType', label: '类型', width: '82px' },
  { key: 'credits', label: '学分', width: '62px', align: 'right', mono: true },
  { key: 'totalHours', label: '总课时', width: '70px', align: 'right', mono: true },
  { key: 'theoryHours', label: '理论', width: '62px', align: 'right', mono: true },
  { key: 'practiceHours', label: '实践', width: '62px', align: 'right', mono: true },
  { key: 'assessmentType', label: '考核', width: '70px' },
  { key: 'departmentId', label: '开课院系', width: '112px' },
  { key: 'isActive', label: '状态', width: '76px' },
  { key: 'actions', label: '操作', width: '108px' }
]

const stats = computed(() => ({
  total: state.total,
  active: state.items.filter(item => item.isActive).length,
  credits: state.items.reduce((sum, item) => sum + (item.credits || 0), 0),
  practice: state.items.reduce((sum, item) => sum + (item.practiceHours || 0), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.courses({
      keyword: filters.keyword,
      departmentId: filters.departmentId,
      courseType: filters.courseType,
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ courses: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function resetForm() {
  Object.assign(form, {
    courseId: '',
    courseCode: '',
    name: '',
    credits: 3,
    totalHours: 48,
    theoryHours: 32,
    practiceHours: 16,
    courseType: 'REQUIRED',
    assessmentType: 'EXAM',
    departmentId: edu.meta.departments[0]?.value || '',
    isActive: true,
    version: 1
  })
}

function openCreate() {
  resetForm()
  dialog.mode = 'create'
  dialog.error = ''
  dialog.open = true
}

function openEdit(row) {
  Object.assign(form, {
    courseId: row.courseId,
    courseCode: row.courseCode,
    name: row.name,
    credits: row.credits,
    totalHours: row.totalHours,
    theoryHours: row.theoryHours,
    practiceHours: row.practiceHours,
    courseType: row.courseType,
    assessmentType: row.assessmentType,
    departmentId: row.departmentId,
    isActive: row.isActive,
    version: row.version
  })
  dialog.mode = 'edit'
  dialog.error = ''
  dialog.open = true
}

async function submit() {
  const required = ['courseCode', 'name', 'credits', 'totalHours', 'theoryHours', 'practiceHours', 'courseType', 'assessmentType', 'departmentId']
  const missing = required.filter(key => form[key] === '' || form[key] === undefined)
  if (missing.length) {
    dialog.error = `请填写：${missing.join('、')}`
    return
  }
  if (Number(form.theoryHours) + Number(form.practiceHours) !== Number(form.totalHours)) {
    dialog.error = '理论课时 + 实践课时必须等于总课时'
    return
  }
  dialog.busy = true
  dialog.error = ''
  try {
    const body = {
      ...form,
      credits: Number(form.credits),
      totalHours: Number(form.totalHours),
      theoryHours: Number(form.theoryHours),
      practiceHours: Number(form.practiceHours)
    }
    delete body.courseId
    if (dialog.mode === 'create') {
      delete body.version
      const created = await edu.api.createCourse(body)
      edu.notify(`课程 ${created.courseCode} 已创建`)
    } else {
      await edu.api.updateCourse(form.courseId, body)
      edu.notify('课程信息已更新')
    }
    dialog.open = false
    await load()
  } catch (error) {
    dialog.error = edu.describeError(error)
  } finally {
    dialog.busy = false
  }
}

async function toggle(row) {
  const gate = courseActionState(row, edu.can).toggle
  if (!gate.allowed) {
    edu.notify(gate.reason, 'error')
    return
  }
  try {
    await edu.api.updateCourse(row.courseId, { isActive: !row.isActive, version: row.version })
    edu.notify(row.isActive ? '课程已停用' : '课程已启用')
    await load()
  } catch (error) {
    edu.failToast(error)
  }
}

function changePage(page) {
  state.page = page
  load()
}

onMounted(load)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="课程总数" :value="stats.total" hint="当前筛选条件" />
      <StatTile label="启用中" :value="stats.active" hint="可编入教学计划" />
      <StatTile label="学分合计" :value="stats.credits" hint="当前页" tone="brass" />
      <StatTile label="实践课时" :value="stats.practice" hint="当前页合计" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field is-grow">
        <label>课程检索</label>
        <input v-model="filters.keyword" class="edu-input" placeholder="课程编码 / 名称" @keyup.enter="state.page = 1; load()" />
      </div>
      <div class="edu-field">
        <label>开课院系</label>
        <select v-model="filters.departmentId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部院系</option>
          <option v-for="item in edu.meta.departments" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>课程类型</label>
        <select v-model="filters.courseType" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部类型</option>
          <option v-for="item in COURSE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">查询</button>
      <button v-if="canWrite" class="edu-btn is-primary" type="button" @click="openCreate">新建课程</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>课程库</h2><p>课程编码唯一；课时结构用于教学计划审核与排课节次换算</p></div>
        <span class="edu-tag">{{ state.total }} 门</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="courseId"
          :loading="state.loading"
          empty-text="当前条件下没有课程"
          empty-hint="新建课程后即可编制教学计划。"
        >
          <template #cell-courseCode="{ row }"><span class="edu-num">{{ row.courseCode }}</span></template>
          <template #cell-name="{ row }"><strong>{{ row.name }}</strong></template>
          <template #cell-courseType="{ row }">{{ optionLabel(COURSE_TYPES, row.courseType) }}</template>
          <template #cell-assessmentType="{ row }">{{ optionLabel(ASSESSMENT_TYPES, row.assessmentType) }}</template>
          <template #cell-departmentId="{ row }">
            {{ edu.meta.departments.find(item => item.value === row.departmentId)?.label || row.departmentId }}
          </template>
          <template #cell-isActive="{ row }">
            <StatusPill :status="row.isActive ? 'ACTIVE' : 'DISABLED'" />
          </template>
          <template #cell-actions="{ row }">
            <div class="edu-actions">
              <button v-if="canWrite" class="edu-btn is-text is-small" type="button" @click="openEdit(row)">编辑</button>
              <button v-if="canWrite" class="edu-btn is-text is-small" type="button" @click="toggle(row)">
                {{ row.isActive ? '停用' : '启用' }}
              </button>
              <span v-if="!canWrite" class="edu-hint">只读</span>
            </div>
          </template>
        </DataTable>
        <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
      </div>
    </section>

    <ModalDialog
      :open="dialog.open"
      :title="dialog.mode === 'create' ? '新建课程' : '编辑课程'"
      subtitle="课时结构必须闭合：理论 + 实践 = 总课时。"
      width="680px"
      :busy="dialog.busy"
      confirm-text="保存"
      @close="dialog.open = false"
      @confirm="submit"
    >
      <div v-if="dialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ dialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>课程编码 <span class="edu-required">*</span></label>
          <input v-model="form.courseCode" class="edu-input" maxlength="32" />
        </div>
        <div class="edu-field">
          <label>课程名称 <span class="edu-required">*</span></label>
          <input v-model="form.name" class="edu-input" maxlength="128" />
        </div>
        <div class="edu-field">
          <label>课程类型</label>
          <select v-model="form.courseType" class="edu-select">
            <option v-for="item in COURSE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>考核方式</label>
          <select v-model="form.assessmentType" class="edu-select">
            <option v-for="item in ASSESSMENT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>学分 <span class="edu-required">*</span></label>
          <input v-model.number="form.credits" class="edu-input" type="number" min="0.5" step="0.5" />
        </div>
        <div class="edu-field">
          <label>总课时 <span class="edu-required">*</span></label>
          <input v-model.number="form.totalHours" class="edu-input" type="number" min="1" />
        </div>
        <div class="edu-field">
          <label>理论课时</label>
          <input v-model.number="form.theoryHours" class="edu-input" type="number" min="0" />
        </div>
        <div class="edu-field">
          <label>实践课时</label>
          <input v-model.number="form.practiceHours" class="edu-input" type="number" min="0" />
        </div>
        <div class="edu-field">
          <label>开课院系</label>
          <select v-model="form.departmentId" class="edu-select">
            <option v-for="item in edu.meta.departments" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>启用状态</label>
          <label class="edu-check">
            <input v-model="form.isActive" type="checkbox" />
            启用课程
          </label>
        </div>
      </div>
    </ModalDialog>
  </div>
</template>
