<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import {
  KNOWLEDGE_STATUS_FILTERS,
  KNOWLEDGE_STATUS_MAP,
  KNOWLEDGE_VISIBILITIES,
  KNOWLEDGE_VISIBILITY_MAP
} from '../constants'
import { fileSize, fmtDateTime, relativeTime } from '../format'

const props = defineProps({
  spaces: { type: Array, default: () => [] },
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: {
    type: Object,
    default: () => ({
      keyword: '', spaceId: 'ALL', categoryId: 'ALL', status: 'ALL', visibility: 'ALL', sort: 'updated'
    })
  },
  selected: { type: Object, default: null },
  detailLoading: { type: Boolean, default: false },
  detailError: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  canReview: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false },
  actionError: { type: String, default: '' },
  actionNotice: { type: String, default: '' }
})

const emit = defineEmits([
  'search', 'select', 'retry', 'create', 'update', 'submit-review', 'review', 'comment'
])

const keywordInput = ref(props.filters.keyword || '')
const section = ref('content')
const editor = ref(null)
const reviewOpen = ref(false)
const reviewApproved = ref(true)
const reviewComment = ref('')
const commentInput = ref('')
const formError = ref('')

const editorForm = reactive({
  spaceId: '',
  categoryId: '',
  title: '',
  summary: '',
  content: '',
  // 契约要求部门可见时必须携带 departmentId，协同办公微应用未注入部门上下文，默认全员可见
  visibility: 'PUBLIC',
  tags: ''
})

watch(() => props.filters, value => {
  keywordInput.value = value.keyword || ''
}, { deep: true })

watch(() => props.selected, () => {
  section.value = 'content'
  commentInput.value = ''
})

const currentSpace = computed(() =>
  props.spaces.find(item => item.id === props.filters.spaceId) || null)
const activeSpace = computed(() =>
  props.spaces.find(item => item.id === (editor.value ? editorForm.spaceId : props.filters.spaceId)) || null)
const activeCategories = computed(() => activeSpace.value?.categories || [])

const selectedStatus = computed(() =>
  KNOWLEDGE_STATUS_MAP[props.selected?.status] || KNOWLEDGE_STATUS_MAP.DRAFT)
const selectedVisibility = computed(() =>
  KNOWLEDGE_VISIBILITY_MAP[props.selected?.visibility] || KNOWLEDGE_VISIBILITY_MAP.DEPARTMENT)
const canSubmit = computed(() =>
  props.canWrite && ['DRAFT', 'REJECTED'].includes(props.selected?.status))
const canReviewArticle = computed(() =>
  props.canReview && props.selected?.status === 'PENDING')

const sectionTabs = computed(() => [
  { key: 'content', label: '正文' },
  { key: 'versions', label: `版本历史 (${props.selected?.versions?.length || 0})` },
  { key: 'comments', label: `评论 (${props.selected?.comments?.length || 0})` }
])

function statusOf(item) {
  return KNOWLEDGE_STATUS_MAP[item.status] || KNOWLEDGE_STATUS_MAP.DRAFT
}

function visibilityOf(item) {
  return KNOWLEDGE_VISIBILITY_MAP[item.visibility] || KNOWLEDGE_VISIBILITY_MAP.DEPARTMENT
}

function submitSearch() {
  emit('search', { ...props.filters, keyword: keywordInput.value.trim() })
}

function selectSpace(id) {
  emit('search', { ...props.filters, spaceId: id, categoryId: 'ALL' })
}

function selectCategory(id) {
  emit('search', { ...props.filters, categoryId: id })
}

function changeStatus(event) {
  emit('search', { ...props.filters, status: event.target.value })
}

function changeVisibility(event) {
  emit('search', { ...props.filters, visibility: event.target.value })
}

function openCreate() {
  const space = currentSpace.value || props.spaces[0]
  Object.assign(editorForm, {
    spaceId: space?.id || '',
    categoryId: space?.categories?.[0]?.id || '',
    title: '',
    summary: '',
    content: '',
    // 同新建文章：未注入部门上下文时默认全员可见
    visibility: 'PUBLIC',
    tags: ''
  })
  formError.value = ''
  editor.value = 'create'
}

function openEdit() {
  if (!props.selected) {
    return
  }
  Object.assign(editorForm, {
    spaceId: props.selected.spaceId,
    categoryId: props.selected.categoryId,
    title: props.selected.title,
    summary: props.selected.summary,
    content: (props.selected.content || []).join('\n'),
    visibility: props.selected.visibility,
    tags: (props.selected.tags || []).join('，')
  })
  formError.value = ''
  editor.value = 'edit'
}

function onEditorSpaceChange() {
  const space = props.spaces.find(item => item.id === editorForm.spaceId)
  editorForm.categoryId = space?.categories?.[0]?.id || ''
}

function submitEditor() {
  if (!editorForm.title.trim()) {
    formError.value = '请填写文章标题'
    return
  }
  if (!editorForm.content.trim()) {
    formError.value = '请填写文章正文'
    return
  }
  formError.value = ''
  const payload = {
    spaceId: editorForm.spaceId,
    categoryId: editorForm.categoryId,
    title: editorForm.title.trim(),
    summary: editorForm.summary.trim(),
    content: editorForm.content.trim(),
    visibility: editorForm.visibility,
    tags: editorForm.tags.split(/[，,]/).map(tag => tag.trim()).filter(Boolean),
    changeNote: editor.value === 'edit' ? '编辑文章内容' : '创建文章'
  }
  if (editor.value === 'edit') {
    emit('update', { ...payload, id: props.selected.id })
  } else {
    emit('create', payload)
  }
  editor.value = null
}

function openReview(approved) {
  reviewApproved.value = approved
  reviewComment.value = ''
  formError.value = ''
  reviewOpen.value = true
}

function submitReview() {
  if (!reviewApproved.value && !reviewComment.value.trim()) {
    formError.value = '驳回文章需填写审核意见'
    return
  }
  formError.value = ''
  emit('review', {
    id: props.selected.id,
    approved: reviewApproved.value,
    comment: reviewComment.value.trim()
  })
  reviewOpen.value = false
}

function submitComment() {
  if (!commentInput.value.trim()) {
    return
  }
  emit('comment', { id: props.selected.id, content: commentInput.value.trim() })
  commentInput.value = ''
}
</script>

<template>
  <div v-if="actionError" class="oac-banner error" role="alert">{{ actionError }}</div>
  <div v-else-if="actionNotice" class="oac-banner info" role="status">{{ actionNotice }}</div>

  <div class="oac-knowledge-layout">
    <aside class="oac-card oac-folder-rail" aria-label="知识空间">
      <header class="oac-folder-head">
        <span class="oac-kicker">KNOWLEDGE SPACES</span>
        <h2>知识空间</h2>
      </header>
      <button
        class="oac-folder-item"
        :class="{ active: filters.spaceId === 'ALL' }"
        type="button"
        @click="selectSpace('ALL')"
      >
        <span class="oac-folder-icon" aria-hidden="true">全</span>
        <span class="oac-folder-name">全部空间</span>
        <span class="oac-folder-count oac-num">{{ total }}</span>
      </button>
      <button
        v-for="space in spaces"
        :key="space.id"
        class="oac-folder-item"
        :class="{ active: filters.spaceId === space.id }"
        type="button"
        @click="selectSpace(space.id)"
      >
        <span class="oac-folder-icon" aria-hidden="true">{{ space.icon || space.name.charAt(0) }}</span>
        <span class="oac-folder-name">{{ space.name }}</span>
        <span class="oac-folder-count oac-num">{{ space.articleCount || 0 }}</span>
      </button>
      <div v-if="currentSpace" class="oac-knowledge-cats">
        <span class="oac-muted">空间分类</span>
        <button
          class="oac-knowledge-cat"
          :class="{ active: filters.categoryId === 'ALL' }"
          type="button"
          @click="selectCategory('ALL')"
        >
          全部分类
        </button>
        <button
          v-for="category in currentSpace.categories"
          :key="category.id"
          class="oac-knowledge-cat"
          :class="{ active: filters.categoryId === category.id }"
          type="button"
          @click="selectCategory(category.id)"
        >
          {{ category.name }}
          <span class="oac-num">{{ category.articleCount || 0 }}</span>
        </button>
      </div>
      <div class="oac-folder-foot">
        <span class="oac-muted">可见性标识</span>
        <div class="oac-permission-legend">
          <span v-for="item in KNOWLEDGE_VISIBILITIES" :key="item.value" class="oac-legend-item">
            <StatusBadge :label="item.label" :tone="item.tone" />
          </span>
        </div>
      </div>
    </aside>

    <div class="oac-knowledge-main">
      <section class="oac-toolbar oac-card">
        <div class="oac-filters">
          <label class="oac-field">
            <span class="oac-field-label">全文检索</span>
            <input
              v-model="keywordInput"
              class="oac-input"
              type="search"
              placeholder="搜索标题、摘要、正文或标签"
              aria-label="全文检索知识"
              @keyup.enter="submitSearch"
            />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">状态</span>
            <select class="oac-select" :value="filters.status" aria-label="文章状态筛选" @change="changeStatus">
              <option v-for="item in KNOWLEDGE_STATUS_FILTERS" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">可见性</span>
            <select class="oac-select" :value="filters.visibility" aria-label="可见性筛选" @change="changeVisibility">
              <option value="ALL">全部可见性</option>
              <option v-for="item in KNOWLEDGE_VISIBILITIES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <button class="oac-btn" type="button" @click="submitSearch">查询</button>
        </div>
        <div class="oac-toolbar-right">
          <span class="oac-muted">{{ currentSpace?.name || '全部空间' }} · {{ total }} 篇</span>
          <button v-if="canWrite" class="oac-btn primary" type="button" @click="openCreate">新建文章</button>
          <span v-else class="oac-readonly-chip" title="缺少 oac:knowledge:write 权限">知识库只读</span>
        </div>
      </section>

      <div class="oac-split oac-knowledge-split">
        <section class="oac-card oac-list-pane" aria-label="文章列表">
          <StatusState v-if="loading" state="loading" title="正在加载文章…" compact />
          <StatusState
            v-else-if="error"
            state="error"
            title="文章列表加载失败"
            :description="error"
            compact
            @retry="emit('retry')"
          />
          <ul v-else-if="items.length" class="oac-knowledge-list">
            <li
              v-for="article in items"
              :key="article.id"
              class="oac-knowledge-row"
              :class="{ active: selected && selected.id === article.id }"
              role="button"
              tabindex="0"
              @click="emit('select', article.id)"
              @keyup.enter="emit('select', article.id)"
            >
              <div class="oac-knowledge-row-head">
                <span class="oac-knowledge-title">{{ article.title }}</span>
                <StatusBadge :label="visibilityOf(article).label" :tone="visibilityOf(article).tone" />
              </div>
              <p class="oac-knowledge-summary">{{ article.summary }}</p>
              <div class="oac-knowledge-meta">
                <StatusBadge :label="statusOf(article).label" :tone="statusOf(article).tone" />
                <span class="oac-num">{{ article.version }}</span>
                <span>{{ article.author }}</span>
                <span class="oac-num">{{ article.viewCount }} 次浏览</span>
                <span>{{ relativeTime(article.updatedAt) }}</span>
              </div>
            </li>
          </ul>
          <StatusState
            v-else
            state="empty"
            compact
            title="没有匹配的文章"
            description="尝试更换关键词、状态或可见性筛选，或切换左侧知识空间。"
          />
        </section>

        <section class="oac-card oac-detail-pane" aria-label="文章详情">
          <StatusState v-if="detailLoading" state="loading" title="正在加载文章详情…" compact />
          <StatusState
            v-else-if="detailError"
            state="error"
            title="文章详情加载失败"
            :description="detailError"
            compact
            @retry="emit('select', selected?.id)"
          />
          <StatusState
            v-else-if="!selected"
            state="empty"
            title="选择一篇文章查看详情"
            description="可查看正文、可见性标识、附件元数据、版本历史与评论。"
          />
          <template v-else>
            <header class="oac-detail-head">
              <div class="oac-detail-badges">
                <StatusBadge :label="selectedStatus.label" :tone="selectedStatus.tone" />
                <StatusBadge :label="selectedVisibility.label" :tone="selectedVisibility.tone" />
                <span class="oac-chip oac-num">{{ selected.version }}</span>
                <span class="oac-chip">{{ selected.categoryName }}</span>
              </div>
              <h1>{{ selected.title }}</h1>
              <div class="oac-detail-meta">
                <span>{{ selected.author }} · {{ selected.department }}</span>
                <span class="oac-num">{{ selected.viewCount }} 次浏览</span>
                <span>更新 {{ fmtDateTime(selected.updatedAt) }}</span>
              </div>
              <div class="oac-detail-actions">
                <button
                  v-if="canWrite"
                  class="oac-btn small"
                  type="button"
                  :disabled="actionLoading"
                  @click="openEdit"
                >
                  编辑文章
                </button>
                <button
                  v-if="canSubmit"
                  class="oac-btn small primary"
                  type="button"
                  :disabled="actionLoading"
                  @click="emit('submit-review', selected.id)"
                >
                  提交审核
                </button>
                <template v-if="canReviewArticle">
                  <button class="oac-btn small primary" type="button" :disabled="actionLoading" @click="openReview(true)">
                    审核通过
                  </button>
                  <button class="oac-btn small ghost" type="button" :disabled="actionLoading" @click="openReview(false)">
                    驳回
                  </button>
                </template>
                <span v-if="!canWrite" class="oac-muted" style="font-size: 11.5px;">
                  缺少 oac:knowledge:write，仅可浏览与检索
                </span>
              </div>
            </header>

            <div v-if="selected.status === 'PENDING' && !canReview" class="oac-retention-banner is-warn">
              <div>
                <strong>文章待审核</strong>
                <span class="oac-muted">需具备 oac:knowledge:publish 权限的审核人处理后方可发布。</span>
              </div>
              <StatusBadge label="待审核" tone="warn" />
            </div>
            <div v-else-if="selected.status === 'REJECTED'" class="oac-retention-banner is-danger">
              <div>
                <strong>审核未通过</strong>
                <span class="oac-muted">{{ selected.reviewer }} · {{ selected.reviewComment }}</span>
              </div>
              <StatusBadge label="已驳回" tone="danger" />
            </div>

            <nav class="oac-section-tabs" aria-label="文章详情分区">
              <button
                v-for="tab in sectionTabs"
                :key="tab.key"
                class="oac-section-tab"
                :class="{ active: section === tab.key }"
                type="button"
                @click="section = tab.key"
              >
                {{ tab.label }}
              </button>
            </nav>

            <section v-if="section === 'content'" class="oac-detail-section">
              <div class="oac-detail-body">
                <p v-for="(paragraph, index) in selected.content" :key="index">{{ paragraph }}</p>
              </div>
              <div v-if="selected.tags?.length" class="oac-tag-list">
                <span v-for="tag in selected.tags" :key="tag" class="oac-tag">{{ tag }}</span>
              </div>
              <h3>附件元数据 <span class="oac-muted">({{ selected.attachments.length }})</span></h3>
              <ul v-if="selected.attachments.length" class="oac-attachment-list">
                <li v-for="file in selected.attachments" :key="file.id">
                  <span class="oac-file-mark" aria-hidden="true">{{ (file.name || '附').charAt(0) }}</span>
                  <div>
                    <div class="oac-attachment-name">{{ file.name }}</div>
                    <span class="oac-muted">
                      {{ file.contentType || '附件' }} · {{ fileSize(file.size) }} · 上传 {{ fmtDateTime(file.uploadedAt) }}
                    </span>
                  </div>
                </li>
              </ul>
              <p v-else class="oac-muted">暂无附件，仅保留文章正文。</p>
            </section>

            <section v-else-if="section === 'versions'" class="oac-detail-section">
              <h3>版本历史 <span class="oac-muted">({{ selected.versions.length }})</span></h3>
              <ol class="oac-version-list">
                <li
                  v-for="version in selected.versions"
                  :key="version.version"
                  class="oac-version"
                  :class="{ current: version.current }"
                >
                  <span class="oac-version-dot" aria-hidden="true"></span>
                  <div class="oac-version-body">
                    <div class="oac-version-head">
                      <strong class="oac-num">{{ version.version }}</strong>
                      <span v-if="version.current" class="oac-chip is-ok">当前版本</span>
                    </div>
                    <p class="oac-version-note">{{ version.note }}</p>
                    <span class="oac-muted">{{ version.author }} · {{ fmtDateTime(version.createdAt) }}</span>
                  </div>
                </li>
              </ol>
            </section>

            <section v-else class="oac-detail-section">
              <h3>评论 <span class="oac-muted">({{ selected.comments.length }})</span></h3>
              <ol v-if="selected.comments.length" class="oac-comment-list">
                <li v-for="comment in selected.comments" :key="comment.id" class="oac-comment">
                  <div class="oac-comment-body">
                    <div class="oac-comment-head">
                      <strong>{{ comment.author }}</strong>
                      <span class="oac-muted oac-num">{{ fmtDateTime(comment.at) }}</span>
                    </div>
                    <p>{{ comment.content }}</p>
                  </div>
                </li>
              </ol>
              <p v-else class="oac-muted">暂无评论，欢迎补充使用反馈。</p>
              <form v-if="canWrite" class="oac-comment-form" @submit.prevent="submitComment">
                <input
                  v-model="commentInput"
                  class="oac-input"
                  placeholder="补充评论或使用反馈"
                  aria-label="文章评论"
                />
                <button class="oac-btn primary" type="submit" :disabled="actionLoading || !commentInput.trim()">
                  发布评论
                </button>
              </form>
              <p v-else class="oac-muted" style="margin-top: 10px;">
                缺少 oac:knowledge:write，仅可浏览评论。
              </p>
            </section>
          </template>
        </section>
      </div>
    </div>
  </div>

  <div v-if="editor" class="oac-modal-backdrop" role="presentation" @click.self="editor = null">
    <section class="oac-modal oac-knowledge-editor" role="dialog" aria-modal="true" aria-label="编辑知识文章">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">{{ editor === 'edit' ? 'EDIT ARTICLE' : 'NEW ARTICLE' }}</span>
          <h2>{{ editor === 'edit' ? '编辑文章' : '新建文章' }}</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="editor = null">×</button>
      </header>
      <div class="oac-modal-body">
        <label class="oac-field full">
          <span class="oac-field-label">文章标题 *</span>
          <input v-model="editorForm.title" class="oac-input" placeholder="如：档案借阅与归还操作指引" aria-label="文章标题" />
        </label>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">知识空间</span>
            <select v-model="editorForm.spaceId" class="oac-select" aria-label="知识空间" @change="onEditorSpaceChange">
              <option v-for="space in spaces" :key="space.id" :value="space.id">{{ space.name }}</option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">分类</span>
            <select v-model="editorForm.categoryId" class="oac-select" aria-label="文章分类">
              <option v-for="category in activeCategories" :key="category.id" :value="category.id">
                {{ category.name }}
              </option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">可见性</span>
            <select v-model="editorForm.visibility" class="oac-select" aria-label="文章可见性">
              <option v-for="item in KNOWLEDGE_VISIBILITIES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">标签</span>
            <input v-model="editorForm.tags" class="oac-input" placeholder="逗号分隔，如：档案,借阅" />
          </label>
        </div>
        <label class="oac-field full">
          <span class="oac-field-label">摘要</span>
          <input v-model="editorForm.summary" class="oac-input" placeholder="一句话说明文章适用场景。" />
        </label>
        <label class="oac-field full">
          <span class="oac-field-label">正文 *（按段落换行）</span>
          <textarea
            v-model="editorForm.content"
            class="oac-textarea oac-knowledge-content"
            rows="10"
            placeholder="按段落填写正文，每行一段。"
            aria-label="文章正文"
          ></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
        <p class="oac-hint">
          {{ editor === 'edit'
            ? '保存后生成新版本并回退为草稿，需重新提交审核后发布。'
            : '新建文章保存为草稿，提交审核通过后对可见范围内的成员发布。' }}
        </p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="editor = null">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitEditor">
          {{ editor === 'edit' ? '保存新版本' : '保存草稿' }}
        </button>
      </footer>
    </section>
  </div>

  <div v-if="reviewOpen" class="oac-modal-backdrop" role="presentation" @click.self="reviewOpen = false">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="文章审核">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">ARTICLE REVIEW</span>
          <h2>{{ reviewApproved ? '审核通过并发布' : '驳回文章' }}</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="reviewOpen = false">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted" style="margin-bottom: 12px;">{{ selected?.title }} · {{ selected?.version }}</p>
        <label class="oac-field full">
          <span class="oac-field-label">{{ reviewApproved ? '审核意见' : '驳回原因 *' }}</span>
          <textarea
            v-model="reviewComment"
            class="oac-textarea"
            rows="3"
            :placeholder="reviewApproved ? '可选，填写发布范围或注意事项。' : '说明需补充的内容，作者修改后可重新提交。'"
            aria-label="审核意见"
          ></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="reviewOpen = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitReview">
          {{ reviewApproved ? '确认发布' : '确认驳回' }}
        </button>
      </footer>
    </section>
  </div>
</template>
