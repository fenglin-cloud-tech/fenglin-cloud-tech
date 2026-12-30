<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import {
  ANNOUNCEMENT_CATEGORIES,
  ANNOUNCEMENT_CATEGORY_LABELS,
  ANNOUNCEMENT_PRIORITIES,
  ANNOUNCEMENT_PRIORITY_MAP,
  ANNOUNCEMENT_STATUSES,
  ANNOUNCEMENT_STATUS_MAP
} from '../constants'
import { fileSize, fmtDateTime, relativeTime } from '../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({ keyword: '', status: 'ALL', category: 'ALL' }) },
  selected: { type: Object, default: null },
  detailLoading: { type: Boolean, default: false },
  detailError: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false },
  actionError: { type: String, default: '' },
  actionNotice: { type: String, default: '' },
  userName: { type: String, default: '' }
})

const emit = defineEmits([
  'search', 'select', 'retry', 'page-change', 'publish', 'withdraw', 'mark-read', 'dismiss'
])

const keywordInput = ref(props.filters.keyword || '')
const statusValue = ref(props.filters.status || 'ALL')
const categoryValue = ref(props.filters.category || 'ALL')
const showPublish = ref(false)
const pendingWithdraw = ref('')
const formError = ref('')

const form = reactive({
  title: '',
  category: 'COMPANY',
  priority: 'NORMAL',
  audience: '全体员工',
  summary: '',
  content: '',
  pinned: false,
  publish: true
})

watch(() => props.filters, value => {
  keywordInput.value = value.keyword || ''
  statusValue.value = value.status || 'ALL'
  categoryValue.value = value.category || 'ALL'
}, { deep: true })

const statusMeta = computed(() =>
  ANNOUNCEMENT_STATUS_MAP[props.selected?.status] || ANNOUNCEMENT_STATUS_MAP.PUBLISHED)
const priorityMeta = computed(() =>
  ANNOUNCEMENT_PRIORITY_MAP[props.selected?.priority] || ANNOUNCEMENT_PRIORITY_MAP.NORMAL)
const readPercent = computed(() => {
  const selected = props.selected
  if (!selected?.totalCount) {
    return 0
  }
  return Math.round((selected.readCount / selected.totalCount) * 100)
})
const totalPages = computed(() => Math.max(1, Math.ceil(props.total / (props.size || 10))))

function submitSearch() {
  emit('search', {
    keyword: keywordInput.value.trim(),
    status: statusValue.value,
    category: categoryValue.value
  })
}

function resetFilters() {
  keywordInput.value = ''
  statusValue.value = 'ALL'
  categoryValue.value = 'ALL'
  emit('search', { keyword: '', status: 'ALL', category: 'ALL' })
}

function openPublish() {
  Object.assign(form, {
    title: '',
    category: 'COMPANY',
    priority: 'NORMAL',
    audience: '全体员工',
    summary: '',
    content: '',
    pinned: false,
    publish: true
  })
  formError.value = ''
  showPublish.value = true
}

function submitPublish(publish = true) {
  if (!form.title.trim()) {
    formError.value = '请填写公告标题'
    return
  }
  if (!form.content.trim()) {
    formError.value = '请填写公告正文'
    return
  }
  formError.value = ''
  emit('publish', {
    ...form,
    title: form.title.trim(),
    summary: form.summary.trim() || form.content.trim().slice(0, 60),
    content: form.content.trim(),
    publish
  })
  showPublish.value = false
}

function requestWithdraw() {
  if (!props.selected) {
    return
  }
  if (pendingWithdraw.value === props.selected.id) {
    emit('withdraw', props.selected.id)
    pendingWithdraw.value = ''
    return
  }
  pendingWithdraw.value = props.selected.id
}

function categoryLabel(category) {
  return ANNOUNCEMENT_CATEGORY_LABELS[category] || '公司通知'
}

function selectItem(id) {
  pendingWithdraw.value = ''
  emit('select', id)
}
</script>

<template>
  <section class="oac-toolbar oac-card">
    <div class="oac-filters">
      <label class="oac-field">
        <span class="oac-field-label">关键词</span>
        <input
          v-model="keywordInput"
          class="oac-input"
          type="search"
          placeholder="搜索公告标题或摘要"
          aria-label="搜索公告"
          @keyup.enter="submitSearch"
        />
      </label>
      <label class="oac-field">
        <span class="oac-field-label">状态</span>
        <select v-model="statusValue" class="oac-select" aria-label="公告状态" @change="submitSearch">
          <option value="ALL">全部状态</option>
          <option v-for="item in ANNOUNCEMENT_STATUSES" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>
      <label class="oac-field">
        <span class="oac-field-label">类别</span>
        <select v-model="categoryValue" class="oac-select" aria-label="公告类别" @change="submitSearch">
          <option v-for="item in ANNOUNCEMENT_CATEGORIES" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>
      <button class="oac-btn" type="button" @click="submitSearch">查询</button>
      <button class="oac-btn ghost" type="button" @click="resetFilters">重置</button>
    </div>
    <div class="oac-toolbar-right">
      <span class="oac-muted">共 {{ total }} 条 · 已读回执按人去重</span>
      <button
        v-if="canWrite"
        class="oac-btn primary"
        type="button"
        @click="openPublish"
      >
        发布公告
      </button>
      <span v-else class="oac-readonly-chip" title="缺少 oac:announcement:write 权限">公告只读</span>
    </div>
  </section>

  <div v-if="actionError" class="oac-banner error" role="alert">{{ actionError }}</div>
  <div v-else-if="actionNotice" class="oac-banner info" role="status">{{ actionNotice }}</div>

  <StatusState v-if="loading" state="loading" title="正在加载公告列表…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="公告列表加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <div v-else class="oac-split oac-announcement-layout">
    <section class="oac-card oac-list-pane" aria-label="公告列表">
      <div class="oac-list-head">
        <h2>公告列表</h2>
        <span class="oac-muted">{{ filters.status === 'ALL' ? '全部状态' : ANNOUNCEMENT_STATUS_MAP[filters.status]?.label }}</span>
      </div>
      <ul v-if="items.length" class="oac-announcement-list">
        <li
          v-for="item in items"
          :key="item.id"
          class="oac-announcement-item"
          :class="{ active: selected && selected.id === item.id }"
          role="button"
          tabindex="0"
          @click="selectItem(item.id)"
          @keyup.enter="selectItem(item.id)"
        >
          <div class="oac-announcement-top">
            <span v-if="!item.isRead && item.status === 'PUBLISHED'" class="oac-unread-dot" aria-label="未读"></span>
            <span v-if="item.pinned" class="oac-pin" title="置顶公告">置顶</span>
            <StatusBadge :label="ANNOUNCEMENT_STATUS_MAP[item.status].label" :tone="ANNOUNCEMENT_STATUS_MAP[item.status].tone" />
            <StatusBadge
              v-if="item.priority !== 'NORMAL'"
              :label="ANNOUNCEMENT_PRIORITY_MAP[item.priority].label"
              :tone="ANNOUNCEMENT_PRIORITY_MAP[item.priority].tone"
            />
          </div>
          <p class="oac-announcement-title">{{ item.title }}</p>
          <p class="oac-announcement-summary">{{ item.summary }}</p>
          <div class="oac-announcement-meta">
            <span>{{ item.department }} · {{ item.author }}</span>
            <span>{{ item.publishedAt ? relativeTime(item.publishedAt) : '未发布' }}</span>
            <span class="oac-num">{{ item.totalCount ? `已读 ${item.readCount}/${item.totalCount}` : `已读 ${item.readCount} 人` }}</span>
          </div>
        </li>
      </ul>
      <StatusState
        v-else
        state="empty"
        compact
        title="没有匹配的公告"
        description="尝试调整关键词、状态或类别筛选。"
      />
      <footer v-if="totalPages > 1" class="oac-pager">
        <button
          class="oac-btn small"
          type="button"
          :disabled="page <= 1"
          @click="emit('page-change', page - 1)"
        >
          上一页
        </button>
        <span class="oac-muted oac-num">{{ page }} / {{ totalPages }}</span>
        <button
          class="oac-btn small"
          type="button"
          :disabled="page >= totalPages"
          @click="emit('page-change', page + 1)"
        >
          下一页
        </button>
      </footer>
    </section>

    <section class="oac-card oac-detail-pane" aria-label="公告详情">
      <StatusState v-if="detailLoading" state="loading" title="正在加载公告详情…" compact />
      <StatusState
        v-else-if="detailError"
        state="error"
        title="公告详情加载失败"
        :description="detailError"
        compact
        @retry="emit('select', selected?.id)"
      />
      <StatusState
        v-else-if="!selected"
        state="empty"
        title="选择一条公告查看详情"
        description="左侧点击公告标题，可查看正文、附件与已读回执。"
      />
      <template v-else>
        <header class="oac-detail-head">
          <div class="oac-detail-badges">
            <StatusBadge :label="statusMeta.label" :tone="statusMeta.tone" />
            <StatusBadge :label="priorityMeta.label" :tone="priorityMeta.tone" />
            <span class="oac-chip">{{ categoryLabel(selected.category) }}</span>
            <span v-if="selected.pinned" class="oac-chip is-brass">置顶</span>
            <span v-if="selected.status === 'PUBLISHED' && !selected.isRead" class="oac-chip is-danger">未读</span>
          </div>
          <h1>{{ selected.title }}</h1>
          <div class="oac-detail-meta">
            <span>{{ selected.department }} · {{ selected.author }}</span>
            <span>发布 {{ selected.publishedAt ? fmtDateTime(selected.publishedAt) : '—' }}</span>
            <span>范围 {{ selected.audience || '全体员工' }}</span>
            <span>更新 {{ relativeTime(selected.updatedAt) }}</span>
          </div>
          <div class="oac-detail-actions">
            <button
              v-if="selected.status === 'PUBLISHED' && !selected.isRead"
              class="oac-btn small primary"
              type="button"
              :disabled="actionLoading"
              @click="emit('mark-read', selected.id)"
            >
              标记已读
            </button>
            <template v-if="canWrite && selected.status === 'PUBLISHED'">
              <button
                class="oac-btn small"
                :class="{ danger: pendingWithdraw === selected.id }"
                type="button"
                :disabled="actionLoading"
                @click="requestWithdraw"
              >
                {{ pendingWithdraw === selected.id ? '确认撤回' : '撤回公告' }}
              </button>
              <button
                v-if="pendingWithdraw === selected.id"
                class="oac-btn small ghost"
                type="button"
                @click="pendingWithdraw = ''"
              >
                取消
              </button>
            </template>
            <span v-if="!canWrite" class="oac-muted" style="font-size: 11.5px;">缺少 oac:announcement:write，仅可阅读</span>
          </div>
        </header>

        <div class="oac-detail-body">
          <p v-for="(paragraph, index) in selected.body" :key="index">{{ paragraph }}</p>
        </div>

        <section v-if="selected.attachments && selected.attachments.length" class="oac-detail-section">
          <h3>附件 <span class="oac-muted">({{ selected.attachments.length }})</span></h3>
          <ul class="oac-attachment-list">
            <li v-for="file in selected.attachments" :key="file.name">
              <span class="oac-file-mark" aria-hidden="true">附</span>
              <span class="oac-attachment-name">{{ file.name }}</span>
              <span class="oac-muted oac-num">{{ fileSize(file.size) }}</span>
            </li>
          </ul>
        </section>

        <section class="oac-detail-section">
          <div class="oac-receipt-head">
            <h3>已读回执</h3>
            <span class="oac-num">{{ selected.totalCount ? `${selected.readCount} / ${selected.totalCount} 人已读 · ${readPercent}%` : `${selected.readCount} 人已读` }}</span>
          </div>
          <div class="oac-progress large">
            <span :style="{ width: `${readPercent}%` }"></span>
          </div>
          <ul v-if="selected.receipts && selected.receipts.length" class="oac-receipt-list">
            <li v-for="receipt in selected.receipts" :key="receipt.userId">
              <span class="oac-avatar tiny" aria-hidden="true">{{ receipt.name.slice(-2) }}</span>
              <span class="oac-receipt-name">{{ receipt.name }}</span>
              <span class="oac-muted">{{ receipt.department }}</span>
              <span class="oac-muted oac-num">{{ fmtDateTime(receipt.readAt) }}</span>
              <span class="oac-chip">{{ receipt.channel }}</span>
            </li>
          </ul>
          <p v-else class="oac-inline-empty">尚无已读记录，发布后成员阅读将自动回执。</p>
          <p class="oac-hint">回执口径：同一成员多次阅读按一次统计，移动端与工作台阅读均计入。</p>
        </section>
      </template>
    </section>
  </div>

  <div v-if="showPublish" class="oac-modal-backdrop" role="presentation" @click.self="showPublish = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="发布公告">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">PUBLISH ANNOUNCEMENT</span>
          <h2>发布公告</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="showPublish = false">×</button>
      </header>
      <div class="oac-modal-body">
        <label class="oac-field full">
          <span class="oac-field-label">公告标题 *</span>
          <input v-model="form.title" class="oac-input" placeholder="如：关于 2027 年度预算申报的通知" aria-label="公告标题" />
        </label>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">类别</span>
            <select v-model="form.category" class="oac-select">
              <option v-for="item in ANNOUNCEMENT_CATEGORIES.filter(entry => entry.value !== 'ALL')" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">优先级</span>
            <select v-model="form.priority" class="oac-select">
              <option v-for="item in ANNOUNCEMENT_PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">发布范围</span>
            <input v-model="form.audience" class="oac-input" placeholder="全体员工" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">置顶</span>
            <select v-model="form.pinned" class="oac-select">
              <option :value="false">不置顶</option>
              <option :value="true">置顶显示</option>
            </select>
          </label>
        </div>
        <label class="oac-field full">
          <span class="oac-field-label">摘要</span>
          <input v-model="form.summary" class="oac-input" placeholder="用于列表展示的一句话摘要，留空自动截取正文" />
        </label>
        <label class="oac-field full">
          <span class="oac-field-label">正文 *</span>
          <textarea v-model="form.content" class="oac-textarea" rows="7" aria-label="公告正文" placeholder="支持按换行分段，发布后成员可在公告中心阅读并回执。"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
        <p class="oac-hint">发布后不可编辑，如需调整请撤回后重新发布并说明变更原因。</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="showPublish = false">取消</button>
        <button class="oac-btn" type="button" @click="submitPublish(false)">存为草稿</button>
        <button class="oac-btn primary" type="button" @click="submitPublish(true)">立即发布</button>
      </footer>
    </section>
  </div>
</template>
