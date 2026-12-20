<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import {
  ARCHIVE_SECURITY_MAP,
  ARCHIVE_VOLUME_STATUS_MAP,
  BORROW_ACTION_STATUSES,
  BORROW_STATUS_MAP,
  BORROW_TYPES,
  BORROW_TYPE_MAP,
  RETENTION_PERIOD_MAP,
  RETENTION_STATUS_MAP,
  RETENTION_STATUSES
} from '../constants'
import { fileSize, fmtDateTime, fmtFullDate, todayISO } from '../format'

const props = defineProps({
  categories: { type: Array, default: () => [] },
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: {
    type: Object,
    default: () => ({ keyword: '', categoryId: 'ALL', retention: 'ALL', retentionStatus: 'ALL', status: 'ALL' })
  },
  selected: { type: Object, default: null },
  detailLoading: { type: Boolean, default: false },
  detailError: { type: String, default: '' },
  borrows: { type: Array, default: () => [] },
  borrowsLoading: { type: Boolean, default: false },
  borrowsError: { type: String, default: '' },
  borrowFilter: { type: String, default: 'ALL' },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  userId: { type: String, default: '' },
  actionLoading: { type: Boolean, default: false },
  actionError: { type: String, default: '' },
  actionNotice: { type: String, default: '' }
})

const emit = defineEmits([
  'search', 'select', 'retry', 'reload-borrows',
  'apply-borrow', 'review-borrow', 'return-borrow', 'register-version',
  'archive-record'
])

const keywordInput = ref(props.filters.keyword || '')
const mode = ref('volumes')
const section = ref('overview')
const showBorrow = ref(false)
const showVersion = ref(false)
const versionNote = ref('')
const formError = ref('')
const reviewTarget = ref(null)
const reviewComment = ref('')
const fileId = ref('')

const borrowForm = reactive({
  borrowType: 'VIEW',
  purpose: '',
  days: 7
})

watch(() => props.filters, value => {
  keywordInput.value = value.keyword || ''
}, { deep: true })

watch(() => props.selected, () => {
  section.value = 'overview'
  fileId.value = ''
})

const currentCategory = computed(() =>
  props.categories.find(item => item.id === props.filters.categoryId))

const dueSoonCount = computed(() =>
  props.items.filter(item => item.retentionStatus === 'DUE_SOON').length)
const expiredCount = computed(() =>
  props.items.filter(item => item.retentionStatus === 'EXPIRED').length)

const selectedSecurity = computed(() =>
  ARCHIVE_SECURITY_MAP[props.selected?.securityLevel] || ARCHIVE_SECURITY_MAP.INTERNAL)
const selectedVolumeStatus = computed(() =>
  ARCHIVE_VOLUME_STATUS_MAP[props.selected?.status] || ARCHIVE_VOLUME_STATUS_MAP.ACTIVE)
const selectedRetention = computed(() =>
  RETENTION_PERIOD_MAP[props.selected?.retention] || RETENTION_PERIOD_MAP['10Y'])
const selectedRetentionStatus = computed(() =>
  RETENTION_STATUS_MAP[props.selected?.retentionStatus] || RETENTION_STATUS_MAP.NORMAL)

const sectionTabs = computed(() => [
  { key: 'overview', label: '案卷信息' },
  { key: 'files', label: `卷内文件 (${props.selected?.files?.length || 0})` },
  { key: 'versions', label: `版本 (${props.selected?.versions?.length || 0})` },
  { key: 'logs', label: `访问日志 (${props.selected?.accessLogs?.length || 0})` }
])

function retentionLabelOf(value) {
  return RETENTION_PERIOD_MAP[value]?.short || '10年'
}

function retentionToneOf(item) {
  return RETENTION_STATUS_MAP[item.retentionStatus]?.tone || 'ok'
}

function retentionTextOf(item) {
  if (item.retention === 'PERMANENT') {
    return '永久保管'
  }
  if (item.daysToExpire === null || item.daysToExpire === undefined) {
    return item.retentionEndAt ? `到期 ${item.retentionEndAt}` : '到期日待登记'
  }
  if (item.daysToExpire < 0) {
    return `已到期 ${Math.abs(item.daysToExpire)} 天`
  }
  if (item.daysToExpire === 0) {
    return '今日到期'
  }
  return `${item.daysToExpire} 天后到期`
}

function securityOf(item) {
  return ARCHIVE_SECURITY_MAP[item.securityLevel] || ARCHIVE_SECURITY_MAP.INTERNAL
}

function statusOf(item) {
  return ARCHIVE_VOLUME_STATUS_MAP[item.status] || ARCHIVE_VOLUME_STATUS_MAP.ACTIVE
}

function borrowStatusOf(item) {
  if (item.status === 'APPROVED' && item.dueAt && item.dueAt < todayISO()) {
    return { label: '已逾期', tone: 'danger' }
  }
  return BORROW_STATUS_MAP[item.status] || BORROW_STATUS_MAP.PENDING
}

function borrowTypeOf(value) {
  return BORROW_TYPE_MAP[value]?.label || '查阅'
}

function submitSearch() {
  emit('search', {
    ...props.filters,
    keyword: keywordInput.value.trim()
  })
}

function selectCategory(id) {
  emit('search', { ...props.filters, categoryId: id })
}

function changeRetention(event) {
  emit('search', { ...props.filters, retentionStatus: event.target.value })
}

function switchMode(next) {
  mode.value = next
  if (next === 'borrows') {
    emit('reload-borrows', props.borrowFilter)
  }
}

function changeBorrowFilter(event) {
  emit('reload-borrows', event.target.value)
}

function openBorrow() {
  if (!props.selected) {
    return
  }
  Object.assign(borrowForm, { borrowType: 'VIEW', purpose: '', days: 7 })
  fileId.value = ''
  formError.value = ''
  showBorrow.value = true
}

function submitBorrow() {
  if (!borrowForm.purpose.trim()) {
    formError.value = '请填写借阅用途，审批人据此判断借阅必要性'
    return
  }
  if (!borrowForm.days || borrowForm.days < 1 || borrowForm.days > 30) {
    formError.value = '借阅天数需在 1 至 30 天之间'
    return
  }
  formError.value = ''
  emit('apply-borrow', {
    volumeId: props.selected.id,
    fileId: fileId.value,
    borrowType: borrowForm.borrowType,
    purpose: borrowForm.purpose.trim(),
    days: Number(borrowForm.days)
  })
  showBorrow.value = false
}

function openReview(borrow, approved) {
  reviewTarget.value = { ...borrow, approved }
  reviewComment.value = ''
  formError.value = ''
}

function submitReview() {
  if (!reviewTarget.value.approved && !reviewComment.value.trim()) {
    formError.value = '驳回借阅申请需填写原因'
    return
  }
  formError.value = ''
  emit('review-borrow', {
    id: reviewTarget.value.id,
    approved: reviewTarget.value.approved,
    comment: reviewComment.value.trim()
  })
  reviewTarget.value = null
}

function submitVersion() {
  if (!versionNote.value.trim()) {
    formError.value = '请填写版本变更说明'
    return
  }
  formError.value = ''
  emit('register-version', { id: props.selected.id, note: versionNote.value.trim() })
  versionNote.value = ''
  showVersion.value = false
}

function openVersion() {
  versionNote.value = ''
  formError.value = ''
  showVersion.value = true
}
</script>

<template>
  <div v-if="actionError" class="oac-banner error" role="alert">{{ actionError }}</div>
  <div v-else-if="actionNotice" class="oac-banner info" role="status">{{ actionNotice }}</div>

  <div class="oac-archive-layout">
    <aside class="oac-card oac-folder-rail" aria-label="档案分类">
      <header class="oac-folder-head">
        <span class="oac-kicker">ARCHIVE FUNDS</span>
        <h2>档案分类</h2>
      </header>
      <button
        class="oac-folder-item"
        :class="{ active: filters.categoryId === 'ALL' }"
        type="button"
        @click="selectCategory('ALL')"
      >
        <span class="oac-folder-icon" aria-hidden="true">全</span>
        <span class="oac-folder-name">全部档案</span>
        <span class="oac-folder-count oac-num">{{ total }}</span>
      </button>
      <button
        v-for="category in categories"
        :key="category.id"
        class="oac-folder-item"
        :class="{ active: filters.categoryId === category.id }"
        type="button"
        @click="selectCategory(category.id)"
      >
        <span class="oac-folder-icon" aria-hidden="true">{{ category.code?.charAt(0) || '档' }}</span>
        <span class="oac-folder-name">{{ category.name }}</span>
        <span class="oac-folder-count oac-num">{{ category.volumeCount || 0 }}</span>
      </button>
      <div class="oac-archive-reminder">
        <span class="oac-kicker">RETENTION ALERT</span>
        <strong>保管期限提醒</strong>
        <div class="oac-reminder-row">
          <span>临期 30 天内</span>
          <span class="oac-num" :class="{ 'oac-danger-text': dueSoonCount > 0 }">{{ dueSoonCount }}</span>
        </div>
        <div class="oac-reminder-row">
          <span>已到期待鉴定</span>
          <span class="oac-num" :class="{ 'oac-danger-text': expiredCount > 0 }">{{ expiredCount }}</span>
        </div>
        <p class="oac-muted">到期档案须发起鉴定，鉴定通过后方可移交或销毁。</p>
      </div>
    </aside>

    <div class="oac-archive-main">
      <section class="oac-toolbar oac-card">
        <div class="oac-seg" role="tablist" aria-label="档案视图">
          <button
            class="oac-seg-btn"
            :class="{ active: mode === 'volumes' }"
            type="button"
            role="tab"
            :aria-selected="mode === 'volumes'"
            @click="switchMode('volumes')"
          >
            案卷目录
          </button>
          <button
            class="oac-seg-btn"
            :class="{ active: mode === 'borrows' }"
            type="button"
            role="tab"
            :aria-selected="mode === 'borrows'"
            @click="switchMode('borrows')"
          >
            借阅台账
          </button>
        </div>
        <div v-if="mode === 'volumes'" class="oac-filters">
          <label class="oac-field">
            <span class="oac-field-label">检索</span>
            <input
              v-model="keywordInput"
              class="oac-input"
              type="search"
              placeholder="搜索档号、题名、部门或关键词"
              aria-label="检索档案"
              @keyup.enter="submitSearch"
            />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">到期提醒</span>
            <select class="oac-select" :value="filters.retentionStatus" aria-label="到期提醒筛选" @change="changeRetention">
              <option value="ALL">全部期限</option>
              <option v-for="item in RETENTION_STATUSES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <button class="oac-btn" type="button" @click="submitSearch">查询</button>
        </div>
        <div v-else class="oac-filters">
          <label class="oac-field">
            <span class="oac-field-label">借阅状态</span>
            <select class="oac-select" :value="borrowFilter" aria-label="借阅状态筛选" @change="changeBorrowFilter">
              <option v-for="item in BORROW_ACTION_STATUSES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <button class="oac-btn" type="button" @click="emit('reload-borrows', borrowFilter)">刷新台账</button>
        </div>
        <div class="oac-toolbar-right">
          <span class="oac-muted">
            {{ mode === 'volumes' ? `${currentCategory?.name || '全部档案'} · ${total} 卷` : `${borrows.length} 条借阅记录` }}
          </span>
          <span v-if="!canApprove" class="oac-readonly-chip" title="缺少 oac:archive:borrow 权限">
            借阅审批只读
          </span>
        </div>
      </section>

      <template v-if="mode === 'volumes'">
        <div class="oac-split oac-archive-split">
          <section class="oac-card oac-list-pane" aria-label="案卷列表">
            <StatusState v-if="loading" state="loading" title="正在加载案卷…" compact />
            <StatusState
              v-else-if="error"
              state="error"
              title="案卷列表加载失败"
              :description="error"
              compact
              @retry="emit('retry')"
            />
            <ul v-else-if="items.length" class="oac-archive-list">
              <li
                v-for="volume in items"
                :key="volume.id"
                class="oac-archive-row"
                :class="{ active: selected && selected.id === volume.id }"
                role="button"
                tabindex="0"
                @click="emit('select', volume.id)"
                @keyup.enter="emit('select', volume.id)"
              >
                <span class="oac-archive-glyph" aria-hidden="true">{{ volume.code?.slice(0, 2) || '档' }}</span>
                <div class="oac-archive-cell">
                  <div class="oac-archive-name-line">
                    <span class="oac-archive-name">{{ volume.title }}</span>
                    <StatusBadge :label="securityOf(volume).label" :tone="securityOf(volume).tone" />
                  </div>
                  <div class="oac-archive-meta">
                    <span class="oac-num">{{ volume.code }}</span>
                    <span>{{ volume.department }}</span>
                    <span class="oac-num">{{ volume.fileCount }} 件 / {{ volume.pageCount }} 页</span>
                  </div>
                  <div class="oac-archive-badges">
                    <StatusBadge
                      :label="`保管 ${retentionLabelOf(volume.retention)}`"
                      tone="gray"
                    />
                    <StatusBadge
                      :label="retentionTextOf(volume)"
                      :tone="retentionToneOf(volume)"
                    />
                    <span class="oac-chip">{{ statusOf(volume).label }}</span>
                  </div>
                </div>
              </li>
            </ul>
            <StatusState
              v-else
              state="empty"
              compact
              title="没有匹配的案卷"
              description="换一个关键词，或切换左侧档案分类与到期提醒筛选。"
            />
          </section>

          <section class="oac-card oac-detail-pane" aria-label="案卷详情">
            <StatusState v-if="detailLoading" state="loading" title="正在加载案卷详情…" compact />
            <StatusState
              v-else-if="detailError"
              state="error"
              title="案卷详情加载失败"
              :description="detailError"
              compact
              @retry="emit('select', selected?.id)"
            />
            <StatusState
              v-else-if="!selected"
              state="empty"
              title="选择一卷档案查看详情"
              description="可查看卷内文件、保管期限与到期提醒、版本记录、借阅申请与访问日志。"
            />
            <template v-else>
              <header class="oac-detail-head">
                <div class="oac-detail-badges">
                  <StatusBadge :label="selectedSecurity.label" :tone="selectedSecurity.tone" />
                  <StatusBadge :label="`保管 ${selectedRetention.short}`" tone="gray" />
                  <StatusBadge :label="selectedRetentionStatus.label" :tone="selectedRetentionStatus.tone" />
                  <span class="oac-chip">{{ selectedVolumeStatus.label }}</span>
                </div>
                <h1>{{ selected.title }}</h1>
                <div class="oac-detail-meta">
                  <span class="oac-num">{{ selected.code }}</span>
                  <span>{{ selected.department }}</span>
                  <span>更新 {{ fmtDateTime(selected.updatedAt) }}</span>
                </div>
                <div class="oac-detail-actions">
                  <button class="oac-btn small primary" type="button" :disabled="actionLoading" @click="openBorrow">
                    发起借阅
                  </button>
                  <button
                    v-if="canWrite && selected.status === 'DRAFT'"
                    class="oac-btn small primary"
                    type="button"
                    :disabled="actionLoading"
                    @click="emit('archive-record', selected.id)"
                  >
                    归档入库
                  </button>
                  <button
                    v-if="canWrite"
                    class="oac-btn small"
                    type="button"
                    :disabled="actionLoading"
                    @click="openVersion"
                  >
                    登记新版本
                  </button>
                  <span v-else class="oac-muted" style="font-size: 11.5px;">
                    缺少 oac:archive:write，仅可查看版本记录
                  </span>
                </div>
              </header>

              <div class="oac-retention-banner" :class="`is-${selectedRetentionStatus.tone}`">
                <div>
                  <strong>保管期限 {{ selectedRetention.label }}</strong>
                  <span class="oac-muted">
                    {{ selected.retentionEndAt ? `到期日 ${fmtFullDate(selected.retentionEndAt)}` : '永久保管，无需到期鉴定' }}
                  </span>
                </div>
                <StatusBadge :label="retentionTextOf(selected)" :tone="selectedRetentionStatus.tone" />
              </div>

              <nav class="oac-section-tabs" aria-label="案卷详情分区">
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

              <section v-if="section === 'overview'" class="oac-detail-section">
                <dl class="oac-meta-grid">
                  <div>
                    <dt>所属分类</dt>
                    <dd>{{ selected.categoryName }}</dd>
                  </div>
                  <div>
                    <dt>立卷年度</dt>
                    <dd class="oac-num">{{ selected.year }} 年</dd>
                  </div>
                  <div>
                    <dt>责任部门</dt>
                    <dd>{{ selected.department }}</dd>
                  </div>
                  <div>
                    <dt>档案保管人</dt>
                    <dd>{{ selected.custodian }}</dd>
                  </div>
                  <div>
                    <dt>库房位置</dt>
                    <dd>{{ selected.location }}</dd>
                  </div>
                  <div>
                    <dt>卷内规模</dt>
                    <dd class="oac-num">{{ selected.fileCount }} 件 / {{ selected.pageCount }} 页 / {{ fileSize(selected.size) }}</dd>
                  </div>
                </dl>
                <p class="oac-doc-summary">{{ selected.description }}</p>
                <div v-if="selected.keywords?.length" class="oac-tag-list">
                  <span v-for="tag in selected.keywords" :key="tag" class="oac-tag">{{ tag }}</span>
                </div>
              </section>

              <section v-else-if="section === 'files'" class="oac-detail-section">
                <h3>卷内文件 <span class="oac-muted">({{ selected.files.length }} 件)</span></h3>
                <div class="oac-table-wrap">
                  <table class="oac-table oac-file-table">
                    <thead>
                      <tr>
                        <th>档号</th>
                        <th>题名</th>
                        <th>文件日期</th>
                        <th>页数</th>
                        <th>密级</th>
                        <th>状态</th>
                      </tr>
                    </thead>
                    <tbody>
                      <tr v-for="file in selected.files" :key="file.id" class="oac-table-row">
                        <td class="oac-num">{{ file.archiveNo }}</td>
                        <td>
                          <div class="oac-table-title">{{ file.title }}</div>
                          <div class="oac-doc-meta">
                            <span class="oac-num">{{ file.format }}</span>
                            <span class="oac-num">{{ fileSize(file.size) }}</span>
                          </div>
                        </td>
                        <td class="oac-num">{{ fmtFullDate(file.docDate) }}</td>
                        <td class="oac-num">{{ file.pageCount }}</td>
                        <td>
                          <StatusBadge
                            :label="(ARCHIVE_SECURITY_MAP[file.securityLevel] || ARCHIVE_SECURITY_MAP.INTERNAL).label"
                            :tone="(ARCHIVE_SECURITY_MAP[file.securityLevel] || ARCHIVE_SECURITY_MAP.INTERNAL).tone"
                          />
                        </td>
                        <td><span class="oac-chip">{{ file.status }}</span></td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </section>

              <section v-else-if="section === 'versions'" class="oac-detail-section">
                <h3>版本记录 <span class="oac-muted">({{ selected.versions.length }})</span></h3>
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
                <h3>访问日志 <span class="oac-muted">({{ selected.accessLogs.length }})</span></h3>
                <ol class="oac-log-list">
                  <li v-for="log in selected.accessLogs" :key="log.id" class="oac-log-item">
                    <div class="oac-log-head">
                      <strong>{{ log.action }}</strong>
                      <span class="oac-muted oac-num">{{ fmtDateTime(log.at) }}</span>
                    </div>
                    <p>{{ log.detail }}</p>
                    <span class="oac-muted">{{ log.user }} · IP {{ log.ip }}</span>
                  </li>
                </ol>
              </section>
            </template>
          </section>
        </div>
      </template>

      <template v-else>
        <section class="oac-card oac-borrow-card" aria-label="借阅台账">
          <StatusState v-if="borrowsLoading" state="loading" title="正在加载借阅记录…" compact />
          <StatusState
            v-else-if="borrowsError"
            state="error"
            title="借阅记录加载失败"
            :description="borrowsError"
            compact
            @retry="emit('reload-borrows', borrowFilter)"
          />
          <StatusState
            v-else-if="!borrows.length"
            state="empty"
            title="暂无借阅记录"
            description="从案卷详情发起借阅申请，或切换借阅状态查看其他记录。"
          />
          <ol v-else class="oac-borrow-list">
            <li v-for="borrow in borrows" :key="borrow.id" class="oac-borrow-item">
              <div class="oac-borrow-main">
                <div class="oac-borrow-head">
                  <span class="oac-num oac-borrow-code">{{ borrow.code }}</span>
                  <StatusBadge :label="borrowStatusOf(borrow).label" :tone="borrowStatusOf(borrow).tone" />
                  <span class="oac-chip">{{ borrowTypeOf(borrow.borrowType) }}</span>
                </div>
                <div class="oac-borrow-title">{{ borrow.volumeTitle }}</div>
                <div v-if="borrow.fileTitle" class="oac-borrow-file">卷内文件：{{ borrow.fileTitle }}</div>
                <dl class="oac-borrow-meta">
                  <div>
                    <dt>申请人</dt>
                    <dd>{{ borrow.applicant }} · {{ borrow.department }}</dd>
                  </div>
                  <div>
                    <dt>用途</dt>
                    <dd>{{ borrow.purpose }}</dd>
                  </div>
                  <div>
                    <dt>借期</dt>
                    <dd class="oac-num">
                      {{ borrow.days }} 天{{ borrow.dueAt ? ` · 应还 ${fmtFullDate(borrow.dueAt)}` : '' }}
                    </dd>
                  </div>
                  <div>
                    <dt>审批</dt>
                    <dd>{{ borrow.approver || '—' }}{{ borrow.comment ? ` · ${borrow.comment}` : '' }}</dd>
                  </div>
                </dl>
                <span class="oac-muted">提交 {{ fmtDateTime(borrow.submittedAt) }}</span>
              </div>
              <div class="oac-borrow-actions">
                <template v-if="borrow.status === 'PENDING'">
                  <template v-if="canApprove">
                    <button class="oac-btn small primary" type="button" :disabled="actionLoading" @click="openReview(borrow, true)">
                      通过
                    </button>
                    <button class="oac-btn small ghost" type="button" :disabled="actionLoading" @click="openReview(borrow, false)">
                      驳回
                    </button>
                  </template>
                  <span v-else class="oac-muted oac-borrow-hint">缺少 oac:archive:borrow，不可审批</span>
                </template>
                <template v-else-if="borrow.status === 'APPROVED'">
                  <button
                    v-if="canApprove || borrow.applicantId === userId"
                    class="oac-btn small"
                    type="button"
                    :disabled="actionLoading"
                    @click="emit('return-borrow', borrow.id)"
                  >
                    登记归还
                  </button>
                  <span v-else class="oac-muted oac-borrow-hint">由申请人与档案管理员登记归还</span>
                </template>
                <span v-else class="oac-muted oac-borrow-hint">
                  {{ borrow.status === 'RETURNED' ? '已完成归还' : '已驳回，未产生借阅' }}
                </span>
              </div>
            </li>
          </ol>
        </section>
      </template>
    </div>
  </div>

  <div v-if="showBorrow" class="oac-modal-backdrop" role="presentation" @click.self="showBorrow = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="发起借阅申请">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">BORROW REQUEST</span>
          <h2>发起借阅申请</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="showBorrow = false">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted" style="margin-bottom: 12px;">
          {{ selected?.code }} · {{ selected?.title }}
        </p>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">借阅方式</span>
            <select v-model="borrowForm.borrowType" class="oac-select" aria-label="借阅方式">
              <option v-for="item in BORROW_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">借阅天数</span>
            <input
              v-model.number="borrowForm.days"
              class="oac-input"
              type="number"
              min="1"
              max="30"
              aria-label="借阅天数"
            />
          </label>
        </div>
        <label class="oac-field full">
          <span class="oac-field-label">卷内文件（可选）</span>
          <select v-model="fileId" class="oac-select" aria-label="卷内文件">
            <option value="">整卷借阅</option>
            <option v-for="file in selected?.files || []" :key="file.id" :value="file.id">
              {{ file.archiveNo }} · {{ file.title }}
            </option>
          </select>
        </label>
        <label class="oac-field full">
          <span class="oac-field-label">借阅用途 *</span>
          <textarea
            v-model="borrowForm.purpose"
            class="oac-textarea"
            rows="3"
            placeholder="说明借阅用途与使用范围，审批人据此判断是否通过。"
            aria-label="借阅用途"
          ></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
        <p class="oac-hint">
          {{ BORROW_TYPE_MAP[borrowForm.borrowType]?.hint }}。机密级档案需部门负责人与法务双重审批，审批记录与访问日志全程留痕。
        </p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="showBorrow = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitBorrow">提交申请</button>
      </footer>
    </section>
  </div>

  <div v-if="reviewTarget" class="oac-modal-backdrop" role="presentation" @click.self="reviewTarget = null">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="借阅审批">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">BORROW REVIEW</span>
          <h2>{{ reviewTarget.approved ? '通过借阅申请' : '驳回借阅申请' }}</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="reviewTarget = null">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted" style="margin-bottom: 12px;">
          {{ reviewTarget.code }} · {{ reviewTarget.volumeTitle }}
        </p>
        <label class="oac-field full">
          <span class="oac-field-label">{{ reviewTarget.approved ? '审批意见' : '驳回原因 *' }}</span>
          <textarea
            v-model="reviewComment"
            class="oac-textarea"
            rows="3"
            :placeholder="reviewTarget.approved ? '可选，填写借阅注意事项。' : '说明驳回原因，申请人将收到通知。'"
            aria-label="审批意见"
          ></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="reviewTarget = null">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitReview">
          {{ reviewTarget.approved ? '确认通过' : '确认驳回' }}
        </button>
      </footer>
    </section>
  </div>

  <div v-if="showVersion" class="oac-modal-backdrop" role="presentation" @click.self="showVersion = false">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="登记案卷新版本">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">NEW ARCHIVE VERSION</span>
          <h2>登记案卷新版本</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="showVersion = false">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted" style="margin-bottom: 12px;">
          {{ selected?.code }} · {{ selected?.title }}
        </p>
        <label class="oac-field full">
          <span class="oac-field-label">变更说明 *</span>
          <textarea
            v-model="versionNote"
            class="oac-textarea"
            rows="3"
            placeholder="说明本次登记的变更内容，如补充卷内文件、更新保管期限。"
            aria-label="版本变更说明"
          ></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
        <p class="oac-hint">版本登记与访问日志同时留痕，历史版本保留供审计追溯。</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="showVersion = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitVersion">确认登记</button>
      </footer>
    </section>
  </div>
</template>
