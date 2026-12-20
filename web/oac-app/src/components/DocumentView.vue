<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import {
  DOCUMENT_PERMISSIONS,
  DOCUMENT_PERMISSION_MAP,
  DOCUMENT_TYPES,
  DOCUMENT_TYPE_LABELS
} from '../constants'
import { fileSize, fmtDateTime, relativeTime } from '../format'

const props = defineProps({
  folders: { type: Array, default: () => [] },
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({ keyword: '', folderId: 'ALL', permission: '' }) },
  selected: { type: Object, default: null },
  detailLoading: { type: Boolean, default: false },
  detailError: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false },
  actionError: { type: String, default: '' },
  actionNotice: { type: String, default: '' }
})

const emit = defineEmits(['search', 'select', 'retry', 'create', 'upload-version'])

const keywordInput = ref(props.filters.keyword || '')
const permissionValue = ref(props.filters.permission || '')
const folderId = computed(() => props.filters.folderId || 'ALL')
const showCreate = ref(false)
const showVersion = ref(false)
const formError = ref('')

const createForm = reactive({
  name: '',
  folderId: 'fld_policy',
  type: 'DOC',
  permission: 'DEPARTMENT',
  summary: '',
  tags: ''
})

const versionForm = reactive({ note: '' })

watch(() => props.filters, value => {
  keywordInput.value = value.keyword || ''
  permissionValue.value = value.permission || ''
}, { deep: true })

watch(() => props.folders, list => {
  if (list.length && !list.some(item => item.id === createForm.folderId)) {
    createForm.folderId = list[0].id
  }
}, { immediate: true })

const selectedPermission = computed(() =>
  DOCUMENT_PERMISSION_MAP[props.selected?.permission] || DOCUMENT_PERMISSION_MAP.ALL)

const currentFolderName = computed(() => {
  if (folderId.value === 'ALL') {
    return '全部文档'
  }
  return props.folders.find(item => item.id === folderId.value)?.name || '文档'
})

function selectFolder(id) {
  emit('search', { keyword: keywordInput.value.trim(), folderId: id, permission: permissionValue.value })
}

function submitSearch() {
  emit('search', {
    keyword: keywordInput.value.trim(),
    folderId: folderId.value,
    permission: permissionValue.value
  })
}

function openCreate() {
  Object.assign(createForm, {
    name: '',
    folderId: props.folders[0]?.id || 'fld_policy',
    type: 'DOC',
    permission: 'DEPARTMENT',
    summary: '',
    tags: ''
  })
  formError.value = ''
  showCreate.value = true
}

function submitCreate() {
  if (!createForm.name.trim()) {
    formError.value = '请填写文档名称'
    return
  }
  formError.value = ''
  emit('create', {
    name: createForm.name.trim(),
    folderId: createForm.folderId,
    type: createForm.type,
    permission: createForm.permission,
    summary: createForm.summary.trim(),
    tags: createForm.tags.split(/[，,]/).map(tag => tag.trim()).filter(Boolean)
  })
  showCreate.value = false
}

function submitVersion() {
  if (!versionForm.note.trim()) {
    formError.value = '请填写版本变更说明'
    return
  }
  formError.value = ''
  emit('upload-version', { id: props.selected.id, note: versionForm.note.trim() })
  versionForm.note = ''
  showVersion.value = false
}

function permissionTone(permission) {
  return DOCUMENT_PERMISSION_MAP[permission]?.tone || 'gray'
}

function permissionLabel(permission) {
  return DOCUMENT_PERMISSION_MAP[permission]?.label || '全员可见'
}

function typeLabel(type) {
  return DOCUMENT_TYPE_LABELS[type] || '文档'
}
</script>

<template>
  <div v-if="actionError" class="oac-banner error" role="alert">{{ actionError }}</div>
  <div v-else-if="actionNotice" class="oac-banner info" role="status">{{ actionNotice }}</div>

  <div class="oac-doc-layout">
    <aside class="oac-card oac-folder-rail" aria-label="文档目录">
      <header class="oac-folder-head">
        <span class="oac-kicker">DOCUMENT LIBRARY</span>
        <h2>文档目录</h2>
      </header>
      <button
        class="oac-folder-item"
        :class="{ active: folderId === 'ALL' }"
        type="button"
        @click="selectFolder('ALL')"
      >
        <span class="oac-folder-icon" aria-hidden="true">全</span>
        <span class="oac-folder-name">全部文档</span>
        <span class="oac-folder-count oac-num">{{ total }}</span>
      </button>
      <button
        v-for="folder in folders"
        :key="folder.id"
        class="oac-folder-item"
        :class="{ active: folderId === folder.id }"
        type="button"
        @click="selectFolder(folder.id)"
      >
        <span class="oac-folder-icon" aria-hidden="true">{{ folder.icon }}</span>
        <span class="oac-folder-name">{{ folder.name }}</span>
        <span class="oac-folder-count oac-num">{{ folder.count || 0 }}</span>
      </button>
      <div class="oac-folder-foot">
        <span class="oac-muted">权限标识</span>
        <div class="oac-permission-legend">
          <span v-for="item in DOCUMENT_PERMISSIONS" :key="item.value" class="oac-legend-item">
            <StatusBadge :label="item.label" :tone="item.tone" />
          </span>
        </div>
      </div>
    </aside>

    <div class="oac-doc-main">
      <section class="oac-toolbar oac-card">
        <div class="oac-filters">
          <label class="oac-field">
            <span class="oac-field-label">搜索</span>
            <input
              v-model="keywordInput"
              class="oac-input"
              type="search"
              placeholder="搜索文档名称、标签或摘要"
              aria-label="搜索文档"
              @keyup.enter="submitSearch"
            />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">权限</span>
            <select v-model="permissionValue" class="oac-select" aria-label="权限标识" @change="submitSearch">
              <option value="">全部权限</option>
              <option v-for="item in DOCUMENT_PERMISSIONS" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <button class="oac-btn" type="button" @click="submitSearch">查询</button>
        </div>
        <div class="oac-toolbar-right">
          <span class="oac-muted">{{ currentFolderName }} · {{ total }} 份</span>
          <button v-if="canWrite" class="oac-btn primary" type="button" @click="openCreate">新建文档</button>
          <span v-else class="oac-readonly-chip" title="缺少 oac:document:write 权限">文档只读</span>
        </div>
      </section>

      <div class="oac-split oac-doc-split">
        <section class="oac-card oac-list-pane" aria-label="文档列表">
          <StatusState v-if="loading" state="loading" title="正在加载文档…" compact />
          <StatusState
            v-else-if="error"
            state="error"
            title="文档列表加载失败"
            :description="error"
            compact
            @retry="emit('retry')"
          />
          <ul v-else-if="items.length" class="oac-doc-list">
            <li
              v-for="doc in items"
              :key="doc.id"
              class="oac-doc-row"
              :class="{ active: selected && selected.id === doc.id }"
              role="button"
              tabindex="0"
              @click="emit('select', doc.id)"
              @keyup.enter="emit('select', doc.id)"
            >
              <span class="oac-doc-glyph" aria-hidden="true">{{ typeLabel(doc.type).charAt(0) }}</span>
              <div class="oac-doc-main-cell">
                <div class="oac-doc-name-line">
                  <span class="oac-doc-name">{{ doc.name }}</span>
                  <span class="oac-doc-version oac-num">{{ doc.version }}</span>
                </div>
                <div class="oac-doc-meta">
                  <span>{{ doc.owner }} · {{ doc.department }}</span>
                  <span class="oac-num">{{ fileSize(doc.size) }}</span>
                  <span>{{ relativeTime(doc.updatedAt) }}</span>
                </div>
                <div v-if="doc.tags && doc.tags.length" class="oac-tag-list">
                  <span v-for="tag in doc.tags" :key="tag" class="oac-tag">{{ tag }}</span>
                </div>
              </div>
              <StatusBadge :label="permissionLabel(doc.permission)" :tone="permissionTone(doc.permission)" />
            </li>
          </ul>
          <StatusState
            v-else
            state="empty"
            compact
            title="没有匹配的文档"
            description="换一个关键词，或切换左侧目录查看其他文档。"
          />
        </section>

        <section class="oac-card oac-detail-pane" aria-label="文档详情">
          <StatusState v-if="detailLoading" state="loading" title="正在加载文档详情…" compact />
          <StatusState
            v-else-if="detailError"
            state="error"
            title="文档详情加载失败"
            :description="detailError"
            compact
            @retry="emit('select', selected?.id)"
          />
          <StatusState
            v-else-if="!selected"
            state="empty"
            title="选择一份文档查看详情"
            description="可查看版本记录、权限标识与最近更新。"
          />
          <template v-else>
            <header class="oac-detail-head">
              <div class="oac-detail-badges">
                <StatusBadge :label="selectedPermission.label" :tone="selectedPermission.tone" />
                <span class="oac-chip">{{ typeLabel(selected.type) }}</span>
                <span class="oac-chip oac-num">{{ selected.version }}</span>
              </div>
              <h1>{{ selected.name }}</h1>
              <div class="oac-detail-meta">
                <span>{{ selected.owner }} · {{ selected.department }}</span>
                <span class="oac-num">{{ fileSize(selected.size) }}</span>
                <span>更新 {{ fmtDateTime(selected.updatedAt) }}</span>
              </div>
              <div class="oac-detail-actions">
                <button
                  v-if="canWrite"
                  class="oac-btn small primary"
                  type="button"
                  :disabled="actionLoading"
                  @click="versionForm.note = ''; formError = ''; showVersion = true"
                >
                  上传新版本
                </button>
                <span v-else class="oac-muted" style="font-size: 11.5px;">缺少 oac:document:write，仅可查看与下载</span>
              </div>
            </header>

            <dl class="oac-meta-grid">
              <div>
                <dt>所属目录</dt>
                <dd>{{ folders.find(item => item.id === selected.folderId)?.name || '—' }}</dd>
              </div>
              <div>
                <dt>文档负责人</dt>
                <dd>{{ selected.owner }}</dd>
              </div>
              <div>
                <dt>可见范围</dt>
                <dd>{{ selectedPermission.label }}</dd>
              </div>
              <div>
                <dt>最近更新</dt>
                <dd>{{ relativeTime(selected.updatedAt) }}</dd>
              </div>
            </dl>

            <section class="oac-detail-section">
              <h3>摘要</h3>
              <p class="oac-doc-summary">{{ selected.summary }}</p>
              <div v-if="selected.tags && selected.tags.length" class="oac-tag-list">
                <span v-for="tag in selected.tags" :key="tag" class="oac-tag">{{ tag }}</span>
              </div>
            </section>

            <section class="oac-detail-section">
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
                      <span class="oac-muted oac-num">{{ fileSize(version.size) }}</span>
                    </div>
                    <p class="oac-version-note">{{ version.note }}</p>
                    <span class="oac-muted">{{ version.author }} · {{ fmtDateTime(version.createdAt) }}</span>
                  </div>
                </li>
              </ol>
            </section>
          </template>
        </section>
      </div>
    </div>
  </div>

  <div v-if="showCreate" class="oac-modal-backdrop" role="presentation" @click.self="showCreate = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="新建文档">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">NEW DOCUMENT</span>
          <h2>新建文档</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="showCreate = false">×</button>
      </header>
      <div class="oac-modal-body">
        <label class="oac-field full">
          <span class="oac-field-label">文档名称 *</span>
          <input v-model="createForm.name" class="oac-input" placeholder="如：协同办公验收记录" aria-label="文档名称" />
        </label>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">所属目录</span>
            <select v-model="createForm.folderId" class="oac-select">
              <option v-for="folder in folders" :key="folder.id" :value="folder.id">{{ folder.name }}</option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">文档类型</span>
            <select v-model="createForm.type" class="oac-select">
              <option v-for="item in DOCUMENT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">权限标识</span>
            <select v-model="createForm.permission" class="oac-select">
              <option v-for="item in DOCUMENT_PERMISSIONS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">标签</span>
            <input v-model="createForm.tags" class="oac-input" placeholder="逗号分隔，如：验收,协同办公" />
          </label>
        </div>
        <label class="oac-field full">
          <span class="oac-field-label">摘要</span>
          <textarea v-model="createForm.summary" class="oac-textarea" rows="3" placeholder="简要说明文档用途与适用范围。"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="showCreate = false">取消</button>
        <button class="oac-btn primary" type="button" @click="submitCreate">创建文档</button>
      </footer>
    </section>
  </div>

  <div v-if="showVersion" class="oac-modal-backdrop" role="presentation" @click.self="showVersion = false">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="上传新版本">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">NEW VERSION</span>
          <h2>上传新版本</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="showVersion = false">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted" style="margin-bottom: 12px;">{{ selected?.name }} · 当前 {{ selected?.version }}</p>
        <label class="oac-field full">
          <span class="oac-field-label">变更说明 *</span>
          <textarea v-model="versionForm.note" class="oac-textarea" rows="3" placeholder="说明本次版本的主要变更。"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
        <p class="oac-hint">演示模式仅记录版本元数据；真实模式由后端生成新版本并保留最近 20 个历史版本。</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="showVersion = false">取消</button>
        <button class="oac-btn primary" type="button" @click="submitVersion">确认上传</button>
      </footer>
    </section>
  </div>
</template>
