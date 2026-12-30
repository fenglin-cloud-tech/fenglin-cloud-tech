<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { INSTRUCTOR_TYPES } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const filters = reactive({ type: 'ALL', keyword: '' })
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

function typeMeta(type) {
  return INSTRUCTOR_TYPES.find(item => item.value === type) || { label: type, tone: 'gray' }
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.trainingInstructors({
      type: filters.type,
      keyword: filters.keyword
    })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '讲师加载失败'
  } finally {
    data.loading = false
  }
}

function blankInstructor() {
  return {
    name: '',
    type: 'INTERNAL',
    title: '',
    departmentName: '',
    expertise: '',
    phone: '',
    email: '',
    bio: ''
  }
}

function openCreate() {
  editor.values = blankInstructor()
  editor.error = ''
  editor.open = true
}

async function save() {
  editor.error = ''
  if (!editor.values.name.trim()) {
    editor.error = '请填写讲师姓名'
    return
  }
  if (!editor.values.title.trim()) {
    editor.error = '请填写讲师职称或专长'
    return
  }
  editor.busy = true
  try {
    await props.client.createTrainingInstructor({
      ...editor.values,
      name: editor.values.name.trim(),
      title: editor.values.title.trim()
    })
    editor.open = false
    flash(`讲师「${editor.values.name}」已加入讲师库`)
    emit('changed', '讲师已新增')
    await load()
  } catch (e) {
    editor.error = e.message || '讲师新增失败'
  } finally {
    editor.busy = false
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training-instructors">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>讲师总数</span>
        <b>{{ data.summary.total || data.items.length }}</b>
      </div>
      <div class="hcm-kpi">
        <span>内部讲师</span>
        <b>{{ data.summary.internal || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>外部讲师</span>
        <b>{{ data.summary.external || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>平均评分</span>
        <b>{{ data.summary.avgRating || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>累计授课场次</span>
        <b>{{ data.summary.sessions || 0 }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>讲师类型</span>
          <select v-model="filters.type" aria-label="按讲师类型筛选" @change="load">
            <option value="ALL">全部类型</option>
            <option v-for="item in INSTRUCTOR_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="姓名 / 职称 / 专长" aria-label="搜索讲师" @keyup.enter="load" />
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <button class="hcm-btn small ghost" type="button" @click="filters.type = 'ALL'; filters.keyword = ''; load()">重置</button>
        <button class="hcm-btn small" type="button" @click="load">查询</button>
        <button
          class="hcm-btn small primary"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少 hcm:training:write 权限'"
          @click="openCreate"
        >
          新增讲师
        </button>
      </div>
    </section>
    <p v-if="!canWrite" class="hcm-perm-hint">讲师库维护已禁用：缺少 <code>hcm:training:write</code> 权限。</p>

    <StatusState v-if="data.loading" state="loading" title="正在加载讲师库…" />
    <StatusState v-else-if="data.error" state="error" title="讲师加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无讲师" description="新增内部讲师或外部合作讲师后，可在课程中引用。" />

    <div v-else class="hcm-training-instructor-grid">
      <article v-for="item in data.items" :key="item.id" class="hcm-card hcm-training-instructor">
        <header class="hcm-training-instructor-head">
          <div class="hcm-person">
            <span class="hcm-avatar">{{ item.name.slice(0, 1) }}</span>
            <div>
              <p class="hcm-cell-main">{{ item.name }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ item.title }} · {{ item.departmentName }}</p>
            </div>
          </div>
          <span class="hcm-badge" :class="`tone-${typeMeta(item.type).tone}`">{{ typeMeta(item.type).label }}</span>
        </header>
        <p class="hcm-detail-text">{{ item.bio }}</p>
        <div class="hcm-tags">
          <span v-for="tag in item.expertise" :key="tag" class="hcm-tag">{{ tag }}</span>
        </div>
        <div class="hcm-training-instructor-stats">
          <div>
            <span>评分</span>
            <b>{{ item.rating }}</b>
          </div>
          <div>
            <span>课程</span>
            <b>{{ item.courseCount }}</b>
          </div>
          <div>
            <span>场次</span>
            <b>{{ item.sessionCount }}</b>
          </div>
          <div>
            <span>状态</span>
            <b>{{ item.status === 'ACTIVE' ? '可授课' : '暂停' }}</b>
          </div>
        </div>
        <footer class="hcm-training-instructor-foot hcm-muted">
          <span>{{ item.phone || '未登记电话' }}</span>
          <span>{{ item.email || '未登记邮箱' }}</span>
        </footer>
      </article>
    </div>

    <div v-if="editor.open" class="hcm-mask" @click.self="editor.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="新增讲师">
        <div class="hcm-modal-head">
          <div>
            <h3>新增讲师</h3>
            <p class="hcm-modal-sub hcm-muted">讲师加入后可被课程引用，并参与班次排课。</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="editor.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-form-grid">
            <label class="hcm-field">
              <span>讲师姓名 *</span>
              <input v-model="editor.values.name" type="text" placeholder="如：李思" />
            </label>
            <label class="hcm-field">
              <span>讲师类型</span>
              <select v-model="editor.values.type">
                <option v-for="item in INSTRUCTOR_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="hcm-field" style="grid-column: span 2;">
              <span>职称 / 专长 *</span>
              <input v-model="editor.values.title" type="text" placeholder="如：销售赋能负责人" />
            </label>
            <label class="hcm-field">
              <span>所属部门 / 机构</span>
              <input v-model="editor.values.departmentName" type="text" placeholder="如：华东大区" />
            </label>
            <label class="hcm-field">
              <span>擅长领域</span>
              <input v-model="editor.values.expertise" type="text" placeholder="用逗号分隔，如：销售管理, 客户经营" />
            </label>
            <label class="hcm-field">
              <span>联系电话</span>
              <input v-model="editor.values.phone" type="text" placeholder="手机号" />
            </label>
            <label class="hcm-field">
              <span>邮箱</span>
              <input v-model="editor.values.email" type="email" placeholder="name@fenglin.demo" />
            </label>
            <label class="hcm-field" style="grid-column: span 2;">
              <span>讲师简介</span>
              <textarea v-model="editor.values.bio" rows="3" placeholder="介绍讲师背景与授课风格" />
            </label>
          </div>
          <p v-if="editor.error" class="hcm-form-error">{{ editor.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="editor.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="editor.busy" @click="save">
            {{ editor.busy ? '保存中…' : '保存讲师' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
