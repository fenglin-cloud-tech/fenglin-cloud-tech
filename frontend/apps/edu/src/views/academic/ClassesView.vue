<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu } from '../../composables'
import { EDU_PERMISSIONS } from '../../constants'
import { classActionState } from '../../permissions'

const edu = useEdu()
const canWrite = computed(() => edu.can(EDU_PERMISSIONS.ACADEMIC_WRITE))

const filters = reactive({ classType: '', campusId: edu.filters.campusId, teacherId: '' })
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '',
  courses: [], students: []
})
const dialog = reactive({ open: false, busy: false, error: '', mode: 'create' })
const form = reactive({})
const editDialog = reactive({ open: false, busy: false, error: '', item: null })
const editForm = reactive({})
const assignDialog = reactive({ open: false, busy: false, error: '', item: null })
const assignState = reactive({ candidates: [], members: [], selected: [], loading: false, error: '' })

const columns = [
  { key: 'classNo', label: '班级编号', width: '144px' },
  { key: 'className', label: '班级名称' },
  { key: 'classType', label: '类型', width: '76px' },
  { key: 'campusId', label: '校区', width: '86px' },
  { key: 'grade', label: '年级', width: '64px' },
  { key: 'occupancy', label: '人数 / 容量', width: '116px' },
  { key: 'publishStatus', label: '发布', width: '80px' },
  { key: 'actions', label: '操作', width: '150px' }
]

const stats = computed(() => ({
  total: state.total,
  admin: state.items.filter(item => item.classType === 'ADMIN').length,
  teaching: state.items.filter(item => item.classType === 'TEACHING').length,
  students: state.items.reduce((sum, item) => sum + (item.studentCount || 0), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.classes({
      term: edu.filters.term,
      classType: filters.classType,
      campusId: filters.campusId,
      teacherId: filters.teacherId,
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ classes: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

async function loadCourses() {
  try {
    const page = await edu.api.courses({ size: 100 })
    state.courses = page.items.filter(item => item.isActive)
    edu.absorb({ courses: page.items })
  } catch {
    state.courses = []
  }
}

async function loadStudents() {
  try {
    const page = await edu.api.students({ term: edu.filters.term, size: 100 })
    state.students = page.items
    edu.absorb({ students: page.items })
  } catch {
    state.students = []
  }
}

function resetForm() {
  Object.assign(form, {
    classType: 'ADMIN',
    classNo: '',
    className: '',
    term: edu.filters.term,
    campusId: filters.campusId || edu.meta.campuses[0]?.value || '',
    departmentId: edu.meta.departments[0]?.value || '',
    majorCode: edu.meta.majors[0]?.value || '',
    grade: edu.meta.grades[0]?.value || '',
    courseId: '',
    teachingPlanId: '',
    teacherId: '',
    headTeacherId: '',
    capacity: 45
  })
}

function openCreate() {
  resetForm()
  dialog.error = ''
  dialog.open = true
}

function changeCourse() {
  const course = state.courses.find(item => item.courseId === form.courseId)
  if (course) {
    form.departmentId = course.departmentId
    form.className = `${course.name} · ${form.grade} 级`
  }
}

async function submitCreate() {
  const required = ['classType', 'classNo', 'className', 'term', 'campusId', 'departmentId', 'capacity']
  const missing = required.filter(key => !form[key])
  if (missing.length) {
    dialog.error = `请填写：${missing.join('、')}`
    return
  }
  if (form.classType === 'TEACHING' && !form.courseId) {
    dialog.error = '教学班必须选择课程'
    return
  }
  dialog.busy = true
  dialog.error = ''
  try {
    const created = await edu.api.createClass({ ...form, capacity: Number(form.capacity) })
    edu.notify(`班级 ${created.classNo} 已创建`)
    dialog.open = false
    await load()
  } catch (error) {
    dialog.error = edu.describeError(error)
  } finally {
    dialog.busy = false
  }
}

function openEdit(row) {
  Object.assign(editForm, {
    capacity: row.capacity,
    teacherId: row.teacherId || '',
    headTeacherId: row.headTeacherId || '',
    status: row.status,
    version: row.version
  })
  editDialog.item = row
  editDialog.error = ''
  editDialog.open = true
}

async function submitEdit() {
  editDialog.busy = true
  editDialog.error = ''
  try {
    await edu.api.updateClass(editDialog.item.classId, {
      ...editForm,
      capacity: Number(editForm.capacity)
    })
    edu.notify('班级信息已更新')
    editDialog.open = false
    await load()
  } catch (error) {
    editDialog.error = edu.describeError(error)
  } finally {
    editDialog.busy = false
  }
}

async function openAssign(row) {
  assignDialog.item = row
  assignDialog.error = ''
  assignDialog.open = true
  assignState.loading = true
  assignState.error = ''
  assignState.selected = []
  try {
    const page = await edu.api.students({
      campusId: row.campusId,
      majorCode: row.majorCode || '',
      size: 100
    })
    assignState.candidates = page.items
    if (row.classType === 'ADMIN') {
      assignState.members = page.items.filter(item => item.classId === row.classId)
    } else {
      assignState.members = page.items.filter(item => (row.memberIds || []).includes(item.studentId))
    }
  } catch (error) {
    assignState.error = edu.describeError(error)
  } finally {
    assignState.loading = false
  }
}

function isMember(student) {
  if (assignDialog.item?.classType === 'ADMIN') {
    return student.classId === assignDialog.item.classId
  }
  return (assignDialog.item?.memberIds || []).includes(student.studentId)
}

async function addSelected() {
  if (!assignState.selected.length) {
    assignDialog.error = '请选择要加入的学生'
    return
  }
  assignDialog.busy = true
  assignDialog.error = ''
  try {
    const result = await edu.api.assignClassStudents(assignDialog.item.classId, {
      action: 'ADD',
      studentIds: [...assignState.selected]
    })
    edu.notify(`已加入 ${result.succeeded} 人，失败 ${result.failed} 人`)
    assignState.selected = []
    await openAssign(assignDialog.item)
    await load()
  } catch (error) {
    assignDialog.error = edu.describeError(error)
  } finally {
    assignDialog.busy = false
  }
}

async function removeMember(student) {
  assignDialog.busy = true
  assignDialog.error = ''
  try {
    await edu.api.assignClassStudents(assignDialog.item.classId, {
      action: 'REMOVE',
      studentIds: [student.studentId]
    })
    edu.notify(`${student.name} 已移出班级`)
    await openAssign(assignDialog.item)
    await load()
  } catch (error) {
    assignDialog.error = edu.describeError(error)
  } finally {
    assignDialog.busy = false
  }
}

function toggleSelected(studentId) {
  const index = assignState.selected.indexOf(studentId)
  if (index >= 0) {
    assignState.selected.splice(index, 1)
  } else {
    assignState.selected.push(studentId)
  }
}

function changePage(page) {
  state.page = page
  load()
}

onMounted(async () => {
  await Promise.all([loadCourses(), loadStudents()])
  await load()
})
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="班级总数" :value="stats.total" hint="当前学期" />
      <StatTile label="行政班" :value="stats.admin" hint="承载学籍与辅导员" />
      <StatTile label="教学班" :value="stats.teaching" hint="承载课程与排课" />
      <StatTile label="学生人次" :value="stats.students" hint="含教学班名单" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>班级类型</label>
        <select v-model="filters.classType" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部类型</option>
          <option value="ADMIN">行政班</option>
          <option value="TEACHING">教学班</option>
        </select>
      </div>
      <div class="edu-field">
        <label>校区</label>
        <select v-model="filters.campusId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>任课教师</label>
        <select v-model="filters.teacherId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部教师</option>
          <option v-for="item in edu.meta.teachers" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">查询</button>
      <button v-if="canWrite" class="edu-btn is-primary" type="button" @click="openCreate">新建班级</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>班级与名单</h2><p>行政班维护学籍归属，教学班维护课程名单；容量满时编班被拒绝</p></div>
        <span class="edu-tag">{{ state.total }} 个</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="classId"
          :loading="state.loading"
          empty-text="当前条件下没有班级"
          empty-hint="先新建行政班，或由已审核教学计划生成教学班。"
        >
          <template #cell-classNo="{ row }"><span class="edu-num">{{ row.classNo }}</span></template>
          <template #cell-className="{ row }">
            <div><strong>{{ row.className }}</strong></div>
            <div class="edu-hint">{{ row.courseName || row.majorCode }}</div>
          </template>
          <template #cell-classType="{ row }">
            <span class="edu-tag" :class="row.classType === 'ADMIN' ? 'is-pine' : 'is-brass'">
              {{ row.classType === 'ADMIN' ? '行政班' : '教学班' }}
            </span>
          </template>
          <template #cell-campusId="{ row }">
            {{ edu.meta.campuses.find(item => item.value === row.campusId)?.label || row.campusId }}
          </template>
          <template #cell-occupancy="{ row }">
            <div>{{ row.studentCount }} / {{ row.capacity }}</div>
            <span class="edu-channel-bar" style="display: block; margin-top: 3px;">
              <i :style="{ width: `${Math.min(100, Math.round((row.studentCount / Math.max(1, row.capacity)) * 100))}%` }"></i>
            </span>
          </template>
          <template #cell-publishStatus="{ row }"><StatusPill :status="row.publishStatus || row.status" /></template>
          <template #cell-actions="{ row }">
            <div class="edu-actions">
              <button
                v-if="canWrite"
                class="edu-btn is-text is-small"
                type="button"
                @click="openAssign(row)"
              >名单</button>
              <button
                v-if="canWrite && classActionState(row, edu.can).edit.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openEdit(row)"
              >编辑</button>
            </div>
          </template>
        </DataTable>
        <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
      </div>
    </section>

    <ModalDialog
      :open="dialog.open"
      title="新建班级"
      subtitle="行政班按专业与年级编班；教学班绑定课程与任课教师。"
      width="720px"
      :busy="dialog.busy"
      confirm-text="创建班级"
      @close="dialog.open = false"
      @confirm="submitCreate"
    >
      <div v-if="dialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ dialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>班级类型</label>
          <select v-model="form.classType" class="edu-select">
            <option value="ADMIN">行政班</option>
            <option value="TEACHING">教学班</option>
          </select>
        </div>
        <div class="edu-field">
          <label>班级编号 <span class="edu-required">*</span></label>
          <input v-model="form.classNo" class="edu-input" placeholder="XZ-2026-CS-01" />
        </div>
        <div class="edu-field is-span-2">
          <label>班级名称 <span class="edu-required">*</span></label>
          <input v-model="form.className" class="edu-input" />
        </div>
        <div class="edu-field">
          <label>学期</label>
          <select v-model="form.term" class="edu-select">
            <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>校区 <span class="edu-required">*</span></label>
          <select v-model="form.campusId" class="edu-select">
            <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>院系</label>
          <select v-model="form.departmentId" class="edu-select">
            <option v-for="item in edu.meta.departments" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>专业</label>
          <select v-model="form.majorCode" class="edu-select">
            <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>年级</label>
          <select v-model="form.grade" class="edu-select">
            <option v-for="item in edu.meta.grades" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div v-if="form.classType === 'TEACHING'" class="edu-field">
          <label>课程</label>
          <select v-model="form.courseId" class="edu-select" @change="changeCourse">
            <option value="">请选择课程</option>
            <option v-for="item in state.courses" :key="item.courseId" :value="item.courseId">
              {{ item.courseCode }} · {{ item.name }}
            </option>
          </select>
        </div>
        <div v-if="form.classType === 'TEACHING'" class="edu-field">
          <label>任课教师</label>
          <select v-model="form.teacherId" class="edu-select">
            <option value="">待定</option>
            <option v-for="item in edu.meta.teachers" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div v-if="form.classType === 'ADMIN'" class="edu-field">
          <label>班主任</label>
          <select v-model="form.headTeacherId" class="edu-select">
            <option value="">待定</option>
            <option v-for="item in edu.meta.teachers" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>容量</label>
          <input v-model.number="form.capacity" class="edu-input" type="number" min="1" max="200" />
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="editDialog.open"
      title="编辑班级"
      :subtitle="editDialog.item?.className || ''"
      width="540px"
      :busy="editDialog.busy"
      confirm-text="保存"
      @close="editDialog.open = false"
      @confirm="submitEdit"
    >
      <div v-if="editDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ editDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>容量</label>
          <input v-model.number="editForm.capacity" class="edu-input" type="number" min="1" />
        </div>
        <div class="edu-field">
          <label>状态</label>
          <select v-model="editForm.status" class="edu-select">
            <option value="DRAFT">草稿</option>
            <option value="OPEN">开放</option>
            <option value="PUBLISHED">已发布</option>
            <option value="CLOSED">已关闭</option>
          </select>
        </div>
        <div v-if="editDialog.item?.classType === 'TEACHING'" class="edu-field">
          <label>任课教师</label>
          <select v-model="editForm.teacherId" class="edu-select">
            <option value="">待定</option>
            <option v-for="item in edu.meta.teachers" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div v-if="editDialog.item?.classType === 'ADMIN'" class="edu-field">
          <label>班主任</label>
          <select v-model="editForm.headTeacherId" class="edu-select">
            <option value="">待定</option>
            <option v-for="item in edu.meta.teachers" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
      </div>
      <div v-if="editDialog.item" class="edu-note" style="margin-top: 10px;">
        当前名单 {{ editDialog.item.studentCount }} 人 / 容量 {{ editDialog.item.capacity }}；
        缩容至低于现有人数时服务端会拒绝。
      </div>
    </ModalDialog>

    <ModalDialog
      :open="assignDialog.open"
      title="班级名单"
      :subtitle="assignDialog.item?.className || ''"
      width="820px"
      hide-footer
      @close="assignDialog.open = false"
    >
      <div v-if="assignState.error" class="edu-note is-danger">{{ assignState.error }}</div>
      <div v-if="assignState.loading" class="edu-loading"><span class="edu-spin"></span>加载学生名单…</div>
      <template v-else>
        <div class="edu-note">
          当前成员 {{ assignState.members.length }} 人；仅同校区、本学期已注册的在籍学生可编入。
          教学班名单不改变行政班归属。
        </div>
        <div class="edu-section-title" style="margin-top: 12px;">待加入学生</div>
        <div class="edu-table-scroll" style="max-height: 220px;">
          <table class="edu-table is-dense">
            <thead><tr><th style="width: 34px;"></th><th>学号</th><th>姓名</th><th>专业</th><th>注册</th></tr></thead>
            <tbody>
              <tr v-for="student in assignState.candidates.filter(item => !isMember(item))" :key="student.studentId">
                <td>
                  <input
                    type="checkbox"
                    :checked="assignState.selected.includes(student.studentId)"
                    @change="toggleSelected(student.studentId)"
                  />
                </td>
                <td class="is-mono">{{ student.studentNo }}</td>
                <td>{{ student.name }}</td>
                <td>{{ student.majorName }}</td>
                <td><StatusPill :status="student.registrationStatus" /></td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="edu-actions" style="margin-top: 9px;">
          <button class="edu-btn is-primary is-small" type="button" :disabled="assignDialog.busy || !assignState.selected.length" @click="addSelected">
            加入班级（{{ assignState.selected.length }}）
          </button>
          <span class="edu-hint">容量 {{ assignDialog.item?.studentCount }} / {{ assignDialog.item?.capacity }}</span>
        </div>

        <div class="edu-section-title" style="margin-top: 14px;">当前成员</div>
        <div v-if="!assignState.members.length" class="edu-hint">暂无成员。</div>
        <div v-else class="edu-table-scroll" style="max-height: 220px;">
          <table class="edu-table is-dense">
            <thead><tr><th>学号</th><th>姓名</th><th>专业</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="student in assignState.members" :key="student.studentId">
                <td class="is-mono">{{ student.studentNo }}</td>
                <td>{{ student.name }}</td>
                <td>{{ student.majorName }}</td>
                <td>
                  <button
                    class="edu-btn is-text is-small"
                    type="button"
                    :disabled="assignDialog.busy"
                    @click="removeMember(student)"
                  >移出</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
    </ModalDialog>
  </div>
</template>
