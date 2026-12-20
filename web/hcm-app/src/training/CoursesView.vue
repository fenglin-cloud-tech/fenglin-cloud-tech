<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import {
  COURSE_CATEGORIES,
  COURSE_FORMATS,
  COURSE_STATUSES,
  MATERIAL_TYPE_MAP,
  courseCategoryLabel,
  courseFormatLabel,
  courseStatusMeta
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  canPublish: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const instructors = ref([])
const filters = reactive({ status: 'ALL', category: 'ALL', keyword: '' })
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')
const selectedId = ref('')
const editor = reactive({ open: false, values: null, error: '', busy: false })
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
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.trainingCourses({
      status: filters.status,
      category: filters.category,
      keyword: filters.keyword
    })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '课程与课件加载失败'
  } finally {
    data.loading = false
  }
}

async function loadInstructors() {
  try {
    const result = await props.client.trainingInstructors({})
    instructors.value = result?.items || []
  } catch {
    instructors.value = []
  }
}

async function openDetail(id) {
  selectedId.value = id
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await props.client.trainingCourse(id)
  } catch (e) {
    detail.value = null
    detailError.value = e.message || '课程详情加载失败'
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  selectedId.value = ''
  detail.value = null
}

async function publishCourse() {
  if (!detail.value?.id) {
    return
  }
  try {
    await props.client.publishTrainingCourse(detail.value.id)
    flash('课程已发布，可安排班次并接受员工报名')
    await openDetail(detail.value.id)
    await load()
    emit('changed')
  } catch (e) {
    detailError.value = e.message || '课程发布失败'
  }
}

function blankCourse() {
  return {
    title: '',
    category: 'PROFESSIONAL',
    format: 'LIVE',
    level: '全员',
    durationHours: 4,
    instructorId: instructors.value[0]?.id || '',
    description: ''
  }
}

function openCreate() {
  editor.values = blankCourse()
  editor.error = ''
  editor.open = true
}

async function save() {
  editor.error = ''
  if (!editor.values.title.trim()) {
    editor.error = '请填写课程名称'
    return
  }
  if (!editor.values.instructorId) {
    editor.error = '请选择讲师'
    return
  }
  editor.busy = true
  try {
    await props.client.createTrainingCourse({
      ...editor.values,
      title: editor.values.title.trim(),
      durationHours: Number(editor.values.durationHours) || 0
    })
    editor.open = false
    flash('课程已创建，可在班次排课中安排开课')
    emit('changed', '课程已创建')
    await load()
  } catch (e) {
    editor.error = e.message || '课程创建失败'
  } finally {
    editor.busy = false
  }
}

function reset() {
  filters.status = 'ALL'
  filters.category = 'ALL'
  filters.keyword = ''
  load()
}

onMounted(() => {
  load()
  loadInstructors()
})
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training-courses">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>课程总数</span>
        <b>{{ data.summary.total || data.items.length }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已发布</span>
        <b>{{ data.summary.published || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>草稿</span>
        <b>{{ data.summary.draft || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>课件与资料</span>
        <b>{{ data.summary.materials || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>平均完成率</span>
        <b>{{ data.summary.avgCompletion || 0 }}%</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>课程状态</span>
          <select v-model="filters.status" aria-label="按课程状态筛选" @change="load">
            <option value="ALL">全部状态</option>
            <option v-for="item in COURSE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>课程分类</span>
          <select v-model="filters.category" aria-label="按课程分类筛选" @change="load">
            <option value="ALL">全部分类</option>
            <option v-for="item in COURSE_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="课程名称 / 编码 / 讲师" aria-label="搜索课程" @keyup.enter="load" />
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <button class="hcm-btn small ghost" type="button" @click="reset">重置</button>
        <button class="hcm-btn small" type="button" @click="load">查询</button>
        <button
          class="hcm-btn small primary"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少 hcm:training:write 权限'"
          @click="openCreate"
        >
          新建课程
        </button>
      </div>
    </section>
    <p v-if="!canWrite" class="hcm-perm-hint">课程与课件维护已禁用：缺少 <code>hcm:training:write</code> 权限。</p>

    <StatusState v-if="data.loading" state="loading" title="正在加载课程与课件…" />
    <StatusState v-else-if="data.error" state="error" title="课程与课件加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无课程" description="新建课程并上传课件后，可在培训计划中引用并安排班次。" />

    <section v-else class="hcm-card hcm-table-wrap">
      <table class="hcm-table">
        <thead>
          <tr>
            <th>课程</th>
            <th>分类</th>
            <th>形式</th>
            <th>学时</th>
            <th>讲师</th>
            <th class="right">报名人数</th>
            <th class="right">完成率</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="course in data.items" :key="course.id">
            <td>
              <p class="hcm-cell-main">{{ course.title }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ course.code }} · {{ course.level }}</p>
            </td>
            <td>{{ courseCategoryLabel(course.category) }}</td>
            <td>{{ courseFormatLabel(course.format) }}</td>
            <td>{{ course.durationHours }} 学时</td>
            <td>
              <p class="hcm-cell-main">{{ course.instructorName }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ course.departmentName }}</p>
            </td>
            <td class="right">{{ course.enrolledCount }}</td>
            <td class="right">{{ course.completionRate }}%</td>
            <td>
              <span class="hcm-badge" :class="`tone-${courseStatusMeta(course.status).tone}`">
                {{ courseStatusMeta(course.status).label }}
              </span>
            </td>
            <td>
              <button class="hcm-btn small ghost" type="button" @click="openDetail(course.id)">查看课件</button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <div v-if="selectedId" class="hcm-mask" @click.self="closeDetail">
      <div class="hcm-modal wide" role="dialog" aria-modal="true" aria-label="课程详情与课件">
        <div class="hcm-modal-head">
          <div>
            <h3>{{ detail?.title || '课程详情' }}</h3>
            <p class="hcm-modal-sub hcm-muted">
              {{ detail?.code }} · {{ courseCategoryLabel(detail?.category) }} · {{ courseFormatLabel(detail?.format) }}
            </p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="closeDetail">×</button>
        </div>
        <div class="hcm-modal-body">
          <StatusState v-if="detailLoading" state="loading" title="正在加载课程详情…" />
          <StatusState v-else-if="detailError" state="error" title="课程详情加载失败" :description="detailError" @retry="openDetail(selectedId)" />
          <template v-else-if="detail">
            <p class="hcm-detail-text">{{ detail.description }}</p>
            <div class="hcm-detail-block">
              <h4>培训目标</h4>
              <ul class="hcm-training-points">
                <li v-for="item in detail.objectives" :key="item">{{ item }}</li>
                <li v-if="!detail.objectives?.length" class="hcm-muted">暂无培训目标说明</li>
              </ul>
            </div>
            <div class="hcm-detail-block">
              <h4>课件与资料（{{ detail.materials?.length || 0 }}）</h4>
              <div class="hcm-table-wrap">
                <table class="hcm-table">
                  <thead>
                    <tr>
                      <th>名称</th>
                      <th>类型</th>
                      <th>版本</th>
                      <th>大小</th>
                      <th>更新</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="material in detail.materials" :key="material.id">
                      <td>{{ material.name }}</td>
                      <td>{{ MATERIAL_TYPE_MAP[material.type] || material.type }}</td>
                      <td>{{ material.version }}</td>
                      <td>{{ material.size }}</td>
                      <td>{{ material.updatedAt }}</td>
                    </tr>
                    <tr v-if="!detail.materials?.length">
                      <td colspan="5" class="hcm-empty-line">暂无课件，待讲师上传</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </template>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="closeDetail">关闭</button>
          <button
            v-if="detail?.status === 'DRAFT' && canPublish"
            class="hcm-btn primary"
            type="button"
            @click="publishCourse"
          >
            发布课程
          </button>
        </div>
      </div>
    </div>

    <div v-if="editor.open" class="hcm-mask" @click.self="editor.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="新建课程">
        <div class="hcm-modal-head">
          <div>
            <h3>新建课程</h3>
            <p class="hcm-modal-sub hcm-muted">课程创建后默认为草稿，发布后可安排班次并接受报名。</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="editor.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-form-grid">
            <label class="hcm-field" style="grid-column: span 2;">
              <span>课程名称 *</span>
              <input v-model="editor.values.title" type="text" placeholder="如：数据合规与隐私保护" />
            </label>
            <label class="hcm-field">
              <span>课程分类</span>
              <select v-model="editor.values.category">
                <option v-for="item in COURSE_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>授课形式</span>
              <select v-model="editor.values.format">
                <option v-for="item in COURSE_FORMATS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>适用对象</span>
              <input v-model="editor.values.level" type="text" placeholder="如：全员 / P5-P7" />
            </label>
            <label class="hcm-field">
              <span>学时</span>
              <input v-model.number="editor.values.durationHours" type="number" min="1" max="120" />
            </label>
            <label class="hcm-field" style="grid-column: span 2;">
              <span>讲师</span>
              <select v-model="editor.values.instructorId" aria-label="选择讲师">
                <option value="">请选择讲师</option>
                <option v-for="item in instructors" :key="item.id" :value="item.id">
                  {{ item.name }} · {{ item.title }}
                </option>
              </select>
            </label>
            <label class="hcm-field" style="grid-column: span 2;">
              <span>课程简介</span>
              <textarea v-model="editor.values.description" rows="3" placeholder="说明课程内容、适用场景与考核方式" />
            </label>
          </div>
          <p v-if="editor.error" class="hcm-form-error">{{ editor.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="editor.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="editor.busy" @click="save">
            {{ editor.busy ? '保存中…' : '保存课程' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
