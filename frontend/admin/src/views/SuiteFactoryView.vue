<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { api, createIdempotencyKey } from '../api'
import { session } from '../store'
import AdminShell from '../components/AdminShell.vue'
import {
  CHANNELS,
  IMPORT_STAGES,
  REVIEW_DECISIONS,
  REVIEW_STAGES,
  bundleStatusMeta,
  errorHint,
  exportFilename,
  formatBytes,
  formatDuration,
  fullChecklist,
  importProgress,
  importStatusMeta,
  isTerminalImport,
  nextReviewStage,
  publishBlocker,
  sha256Hex,
  summarizeReport,
  validateFlsuiteFile
} from '../ecosystem/suiteFactory'

const STORAGE_KEY = 'fl.admin.suiteFactory.reviews'

const tab = ref('bundles')
const loading = ref(true)
const error = ref('')

// ---------------- 制品库 ----------------
const bundles = ref([])
const bundleTotal = ref(0)
const bundleFilters = reactive({ q: '', channel: '', status: '', page: 1, size: 20 })
const selectedBundle = ref(null)
const versionInput = ref('')
const actionBusy = ref('')
const actionError = ref('')
const actionResult = ref(null)

// ---------------- 导入 ----------------
const file = ref(null)
const fileHash = ref('')
const fileChecking = ref(false)
const importForm = reactive({ channel: 'GA', submitForReview: true, dryRunTenantId: '__sandbox__' })
const importTask = ref(null)
const importing = ref(false)
const importError = ref('')
let pollTimer = null

// ---------------- 评审 / 发布 ----------------
const entries = ref([])
const entryTotal = ref(0)
const entryFilters = reactive({ industryCode: '', pricing: '', page: 1, size: 20 })
const selectedEntry = ref(null)
const reviewStage = ref('TECH_REVIEW')
const checklist = reactive({})
const decision = ref('APPROVE')
const reviewComment = ref('')
const reviewBusy = ref(false)
const reviewError = ref('')
const lastReview = ref(null)
const approvals = reactive(loadApprovals())

const publishForm = reactive({
  suiteCode: '',
  version: '',
  reviewId: '',
  releaseNotes: '',
  effectiveFrom: ''
})
const publishBusy = ref(false)
const publishError = ref('')
const publishNotice = ref('')

const deprecateForm = reactive({ suiteCode: '', version: '', reason: '', replacement: '', revoke: true })
const deprecateBusy = ref(false)
const deprecateError = ref('')
const deprecateNotice = ref('')

const stats = computed(() => ({
  bundles: bundleTotal.value,
  reviewing: entries.value.filter(entry => ['REVIEWING', 'VALIDATED'].includes(entry.reviewStatus)).length,
  published: entries.value.filter(entry => entry.reviewStatus === 'PUBLISHED').length,
  entries: entryTotal.value
}))

const report = computed(() => summarizeReport(importTask.value?.report || actionResult.value?.report))
const currentStageMeta = computed(() => REVIEW_STAGES.find(stage => stage.code === reviewStage.value))
const entryApprovals = computed(() => approvals[selectedEntry.value?.entryId] || { stages: [], reviewIds: {} })
const suggestedStage = computed(() => nextReviewStage(selectedEntry.value, entryApprovals.value.stages))

function loadApprovals() {
  try {
    return JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}')
  } catch {
    return {}
  }
}

function persistApprovals() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(approvals))
  } catch {
    // 本地记录仅用于回填 reviewId，写入失败不影响服务端流程
  }
}

async function loadBundles() {
  loading.value = true
  error.value = ''
  try {
    const page = await api.suiteBundles(session.token, bundleFilters)
    bundles.value = page.items || []
    bundleTotal.value = page.page?.total ?? bundles.value.length
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function loadEntries() {
  try {
    const page = await api.suiteMarketEntries(session.token, {
      industryCode: entryFilters.industryCode,
      pricing: entryFilters.pricing,
      page: entryFilters.page,
      size: entryFilters.size
    })
    entries.value = page.items || []
    entryTotal.value = page.page?.total ?? entries.value.length
  } catch (e) {
    error.value = e.message
  }
}

onMounted(async () => {
  await Promise.all([loadBundles(), loadEntries()])
})

onBeforeUnmount(() => {
  clearInterval(pollTimer)
})

function selectBundle(item, version) {
  selectedBundle.value = item
  versionInput.value = version || item.latestVersion
  actionResult.value = null
  actionError.value = ''
}

async function runBundleAction(kind) {
  if (!selectedBundle.value) {
    actionError.value = '请先在制品库中选择套件'
    return
  }
  const suiteCode = selectedBundle.value.suiteCode
  const version = versionInput.value || selectedBundle.value.latestVersion
  actionBusy.value = kind
  actionError.value = ''
  actionResult.value = null
  try {
    if (kind === 'validate') {
      const data = await api.validateSuiteVersion(session.token, suiteCode, version)
      actionResult.value = { kind, title: `重新校验 ${suiteCode}@${version}`, report: data }
    } else if (kind === 'dry-run') {
      const data = await api.dryRunSuiteVersion(session.token, suiteCode, version, {
        sampleData: true,
        expectedUnitCodes: []
      })
      actionResult.value = { kind, title: `沙箱试装 ${suiteCode}@${version}`, dryRun: data }
    } else if (kind === 'export') {
      const data = await api.exportSuiteVersion(session.token, suiteCode, version, {
        includeMasterData: true,
        includeSamples: true,
        sign: true
      })
      actionResult.value = { kind, title: `导出任务 ${suiteCode}@${version}`, exportView: data }
    }
    await Promise.all([loadBundles(), loadEntries()])
  } catch (e) {
    actionError.value = `${e.message}${e.code ? `（${e.code}：${errorHint(e.code)}）` : ''}`
  } finally {
    actionBusy.value = ''
  }
}

async function downloadExport(exportView) {
  try {
    const result = await api.downloadSuiteExport(session.token, exportView.exportId)
    const url = URL.createObjectURL(result.blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = result.filename || exportFilename(exportView)
    anchor.click()
    URL.revokeObjectURL(url)
  } catch (e) {
    actionError.value = e.message
  }
}

// ---------------- 导入流程 ----------------
async function onFileChange(event) {
  const picked = event.target.files?.[0] || null
  file.value = picked
  fileHash.value = ''
  importTask.value = null
  importError.value = ''
  if (!picked) {
    return
  }
  const invalid = validateFlsuiteFile(picked)
  if (invalid) {
    importError.value = invalid
    return
  }
  fileChecking.value = true
  try {
    fileHash.value = await sha256Hex(await picked.arrayBuffer())
  } catch (e) {
    importError.value = e.message
  } finally {
    fileChecking.value = false
  }
}

async function startImport() {
  if (!file.value) {
    importError.value = '请选择 .flsuite 制品包'
    return
  }
  if (!fileHash.value) {
    importError.value = '尚未完成 sha256 计算，请重新选择文件'
    return
  }
  importing.value = true
  importError.value = ''
  importTask.value = null
  try {
    const upload = await api.createSuiteUpload(session.token, {
      fileName: file.value.name,
      sizeBytes: file.value.size,
      sha256: fileHash.value
    })
    await api.uploadSuiteContent(session.token, upload.uploadId, file.value, upload.uploadUrl)
    const task = await api.startSuiteImport(session.token, {
      uploadId: upload.uploadId,
      channel: importForm.channel,
      submitForReview: importForm.submitForReview,
      dryRunTenantId: importForm.dryRunTenantId || null
    })
    importTask.value = task
    pollImport(task.importId)
  } catch (e) {
    importError.value = `${e.message}${e.code ? `（${e.code}：${errorHint(e.code)}）` : ''}`
  } finally {
    importing.value = false
  }
}

function pollImport(importId) {
  clearInterval(pollTimer)
  pollTimer = setInterval(async () => {
    try {
      const task = await api.suiteImportTask(session.token, importId)
      importTask.value = task
      if (isTerminalImport(task.status)) {
        clearInterval(pollTimer)
        pollTimer = null
        await Promise.all([loadBundles(), loadEntries()])
      }
    } catch (e) {
      clearInterval(pollTimer)
      pollTimer = null
      importError.value = `导入进度查询失败：${e.message}`
    }
  }, 1200)
}

function stageMeta(code) {
  return IMPORT_STAGES.find(item => item.code === code) || { label: code, hint: '' }
}

function stageTone(status) {
  if (status === 'PASSED') return 'ok'
  if (status === 'FAILED') return 'bad'
  if (status === 'SKIPPED') return 'gray'
  if (status === 'RUNNING') return 'warn'
  return 'gray'
}

// ---------------- 评审 ----------------
watch(reviewStage, stage => {
  Object.keys(checklist).forEach(key => delete checklist[key])
  Object.assign(checklist, fullChecklist(stage))
})

function openEntry(entry) {
  selectedEntry.value = entry
  const saved = approvals[entry.entryId]
  reviewStage.value = nextReviewStage(entry, saved?.stages || []) || 'TECH_REVIEW'
  Object.keys(checklist).forEach(key => delete checklist[key])
  Object.assign(checklist, fullChecklist(reviewStage.value))
  decision.value = 'APPROVE'
  reviewComment.value = ''
  lastReview.value = null
  reviewError.value = ''
  publishForm.suiteCode = entry.suiteCode
  publishForm.version = entry.version
  publishForm.reviewId = saved?.reviewIds?.BUSINESS_REVIEW || ''
  publishNotice.value = ''
}

async function submitReview() {
  if (!selectedEntry.value) {
    return
  }
  reviewBusy.value = true
  reviewError.value = ''
  try {
    const body = {
      stage: reviewStage.value,
      decision: decision.value,
      comment: reviewComment.value.trim(),
      checklist: { ...checklist }
    }
    const result = await api.submitSuiteReview(session.token, selectedEntry.value.entryId, body)
    lastReview.value = result
    const record = approvals[selectedEntry.value.entryId] || { stages: [], reviewIds: {} }
    record.reviewIds = { ...record.reviewIds, [reviewStage.value]: result.reviewId }
    if (decision.value === 'APPROVE') {
      record.stages = [...new Set([...(record.stages || []), reviewStage.value])]
    } else {
      record.stages = (record.stages || []).filter(stage => stage !== reviewStage.value)
    }
    approvals[selectedEntry.value.entryId] = record
    persistApprovals()
    if (reviewStage.value === 'BUSINESS_REVIEW' && decision.value === 'APPROVE') {
      publishForm.reviewId = result.reviewId
    }
    await loadEntries()
    const refreshed = entries.value.find(item => item.entryId === selectedEntry.value.entryId)
    if (refreshed) {
      selectedEntry.value = refreshed
    }
    const next = nextReviewStage(selectedEntry.value, record.stages)
    if (next && decision.value === 'APPROVE') {
      reviewStage.value = next
    }
  } catch (e) {
    reviewError.value = `${e.message}${e.code ? `（${e.code}）` : ''}`
  } finally {
    reviewBusy.value = false
  }
}

async function publishVersion() {
  const blocker = publishBlocker(selectedEntry.value, publishForm.reviewId)
  if (blocker) {
    publishError.value = blocker
    return
  }
  publishBusy.value = true
  publishError.value = ''
  publishNotice.value = ''
  try {
    const view = await api.publishSuiteVersion(session.token, publishForm.suiteCode, publishForm.version, {
      reviewId: publishForm.reviewId.trim(),
      releaseNotes: publishForm.releaseNotes.trim() || undefined,
      effectiveFrom: publishForm.effectiveFrom || undefined
    })
    publishNotice.value = `已发布 ${view.suiteCode}@${view.version}（checksum ${view.checksum}）`
    await Promise.all([loadBundles(), loadEntries()])
  } catch (e) {
    publishError.value = `${e.message}${e.code ? `（${e.code}：${errorHint(e.code)}）` : ''}`
  } finally {
    publishBusy.value = false
  }
}

async function deprecateVersion() {
  if (!deprecateForm.suiteCode || !deprecateForm.version) {
    deprecateError.value = '请填写套件编码与版本'
    return
  }
  if (!deprecateForm.reason.trim()) {
    deprecateError.value = '弃用/召回必须填写原因'
    return
  }
  deprecateBusy.value = true
  deprecateError.value = ''
  deprecateNotice.value = ''
  try {
    const view = await api.deprecateSuiteVersion(
      session.token,
      deprecateForm.suiteCode.trim(),
      deprecateForm.version.trim(),
      {
        reason: deprecateForm.reason.trim(),
        replacement: deprecateForm.replacement.trim() || undefined,
        revoke: deprecateForm.revoke
      }
    )
    deprecateNotice.value = `${deprecateForm.revoke ? '已召回' : '已弃用'} ${view.suiteCode}@${view.version}（当前状态 ${view.status}）`
    await Promise.all([loadBundles(), loadEntries()])
  } catch (e) {
    deprecateError.value = `${e.message}${e.code ? `（${e.code}：${errorHint(e.code)}）` : ''}`
  } finally {
    deprecateBusy.value = false
  }
}

function fillDeprecate(entry) {
  deprecateForm.suiteCode = entry.suiteCode
  deprecateForm.version = entry.version
  deprecateForm.reason = ''
  deprecateForm.replacement = ''
  deprecateForm.revoke = true
  tab.value = 'review'
}
</script>

<template>
  <AdminShell
    title="套件工厂"
    subtitle="制品导入 → 六段校验 → 沙箱试装 → 三阶段评审 → 发布/召回，全链路对齐 fl-mid-suite 与 fl-suite.* 事件"
  >
    <template #actions>
      <span v-if="actionBusy" class="muted">处理中…</span>
      <button class="btn" type="button" @click="() => { loadBundles(); loadEntries() }">刷新</button>
    </template>

    <div class="stats eco-stats">
      <div class="stat"><span class="muted eco-stat-label">套件制品</span><div class="num">{{ stats.bundles }}</div></div>
      <div class="stat"><span class="muted eco-stat-label">待评审 / 评审中</span><div class="num">{{ stats.reviewing }}</div></div>
      <div class="stat"><span class="muted eco-stat-label">已发布版本</span><div class="num">{{ stats.published }}</div></div>
      <div class="stat"><span class="muted eco-stat-label">市场条目</span><div class="num">{{ stats.entries }}</div></div>
    </div>

    <div class="error">{{ error }}</div>

    <div class="eco-tabs" role="tablist" aria-label="套件工厂分区">
      <button type="button" class="eco-tab" :class="{ active: tab === 'bundles' }" @click="tab = 'bundles'">制品库</button>
      <button type="button" class="eco-tab" :class="{ active: tab === 'import' }" @click="tab = 'import'">导入与校验</button>
      <button type="button" class="eco-tab" :class="{ active: tab === 'review' }" @click="tab = 'review'">评审与发布</button>
      <button type="button" class="eco-tab" :class="{ active: tab === 'market' }" @click="tab = 'market'">市场目录</button>
    </div>

    <!-- ================= 制品库 ================= -->
    <template v-if="tab === 'bundles'">
      <section class="card">
        <div class="eco-filter-row">
          <input v-model="bundleFilters.q" placeholder="搜索套件编码或名称" aria-label="搜索套件" />
          <select v-model="bundleFilters.channel" aria-label="通道">
            <option value="">全部通道</option>
            <option v-for="item in CHANNELS" :key="item.value" :value="item.value">{{ item.value }}</option>
          </select>
          <select v-model="bundleFilters.status" aria-label="状态">
            <option value="">全部状态</option>
            <option value="VALIDATED">VALIDATED</option>
            <option value="REVIEWING">REVIEWING</option>
            <option value="PUBLISHED">PUBLISHED</option>
            <option value="DEPRECATED">DEPRECATED</option>
            <option value="REVOKED">REVOKED</option>
          </select>
          <button class="btn primary" type="button" @click="bundleFilters.page = 1; loadBundles()">筛选</button>
        </div>
        <div class="table-scroll">
          <table>
            <thead>
              <tr><th>套件</th><th>行业</th><th>最新版本</th><th>通道</th><th>状态</th><th>在装租户</th><th>操作</th></tr>
            </thead>
            <tbody>
              <tr v-for="item in bundles" :key="item.suiteCode" :class="{ 'row-active': selectedBundle?.suiteCode === item.suiteCode }">
                <td>
                  <strong>{{ item.suiteName }}</strong>
                  <div class="mono muted">{{ item.suiteCode }}</div>
                </td>
                <td class="mono">{{ item.industryCode }}</td>
                <td>{{ item.latestVersion }}</td>
                <td>{{ item.channel }}</td>
                <td><span class="pill" :class="`tone-${bundleStatusMeta(item.status).tone}`">{{ bundleStatusMeta(item.status).label }}</span></td>
                <td>{{ item.installedTenantCount }}</td>
                <td>
                  <button class="btn small" type="button" @click="selectBundle(item)">选择</button>
                </td>
              </tr>
              <tr v-if="!bundles.length">
                <td colspan="7" class="empty-cell muted">暂无套件制品，请先导入 .flsuite。</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>制品操作</h2>
            <p class="muted">重新校验、沙箱试装与导出均按 suiteCode + version 定位；导出产物 24 小时内可下载。</p>
          </div>
          <div v-if="selectedBundle" class="mono muted">
            {{ selectedBundle.suiteCode }} · {{ selectedBundle.suiteName }}
          </div>
        </div>
        <div class="eco-filter-row">
          <input v-model="versionInput" placeholder="版本，如 1.4.0" aria-label="版本" />
          <button class="btn" type="button" :disabled="!selectedBundle || actionBusy" @click="runBundleAction('validate')">重新校验</button>
          <button class="btn" type="button" :disabled="!selectedBundle || actionBusy" @click="runBundleAction('dry-run')">沙箱试装</button>
          <button class="btn" type="button" :disabled="!selectedBundle || actionBusy" @click="runBundleAction('export')">导出</button>
        </div>
        <p v-if="!selectedBundle" class="muted eco-hint">请在上表点击「选择」后执行操作。</p>
        <div v-if="actionError" class="alert danger">{{ actionError }}</div>

        <div v-if="actionResult?.report" class="eco-result">
          <h3>{{ actionResult.title }} · 校验报告</h3>
          <p>
            <span class="pill" :class="actionResult.report.passed ? 'tone-ok' : 'tone-danger'">
              {{ actionResult.report.passed ? '通过' : '未通过' }}
            </span>
          </p>
          <ul v-if="actionResult.report.errors?.length" class="eco-error-list">
            <li v-for="(item, index) in actionResult.report.errors" :key="index">
              <span class="mono">{{ item.code }}</span>
              <span class="mono muted">{{ item.path }}</span>
              {{ item.message }}
            </li>
          </ul>
          <div v-if="actionResult.report.unitDiff" class="eco-diff">
            <span>新增单元：{{ (actionResult.report.unitDiff.added || []).join('、') || '—' }}</span>
            <span>移除单元：{{ (actionResult.report.unitDiff.removed || []).join('、') || '—' }}</span>
            <span>变更单元：{{ (actionResult.report.unitDiff.changed || []).join('、') || '—' }}</span>
          </div>
        </div>

        <div v-if="actionResult?.dryRun" class="eco-result">
          <h3>{{ actionResult.title }} · 沙箱试装</h3>
          <p class="muted">
            沙箱租户 {{ actionResult.dryRun.sandboxTenantId }} · 状态 {{ actionResult.dryRun.status }} ·
            dryRunId <span class="mono">{{ actionResult.dryRun.dryRunId }}</span>
          </p>
          <table>
            <thead><tr><th>步骤</th><th>状态</th><th>耗时</th><th>说明</th></tr></thead>
            <tbody>
              <tr v-for="step in actionResult.dryRun.steps || []" :key="step.stepCode">
                <td class="mono">{{ step.stepCode }}</td>
                <td><span class="pill" :class="`tone-${step.status === 'PASSED' ? 'ok' : step.status === 'FAILED' ? 'bad' : 'gray'}`">{{ step.status }}</span></td>
                <td>{{ formatDuration(step.durationMs) }}</td>
                <td class="muted">{{ step.message }}</td>
              </tr>
            </tbody>
          </table>
          <details v-if="actionResult.dryRun.menuPreview?.length" class="eco-details">
            <summary>菜单预览树（{{ actionResult.dryRun.menuPreview.length }} 项）</summary>
            <pre class="eco-pre">{{ JSON.stringify(actionResult.dryRun.menuPreview, null, 2) }}</pre>
          </details>
        </div>

        <div v-if="actionResult?.exportView" class="eco-result">
          <h3>{{ actionResult.title }}</h3>
          <p class="muted">
            exportId <span class="mono">{{ actionResult.exportView.exportId }}</span> ·
            状态 {{ actionResult.exportView.status }} · 过期时间 {{ actionResult.exportView.expiresAt }}
          </p>
          <p class="mono muted">sha256 {{ actionResult.exportView.sha256 }}</p>
          <button class="btn primary" type="button" @click="downloadExport(actionResult.exportView)">下载 .flsuite</button>
        </div>
      </section>
    </template>

    <!-- ================= 导入与校验 ================= -->
    <template v-else-if="tab === 'import'">
      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>上传 .flsuite 制品</h2>
            <p class="muted">前端计算 sha256 后登记上传 URL，再直传二进制；导入任务异步执行六段校验。</p>
          </div>
        </div>
        <div class="eco-form-grid">
          <label class="field">
            <span>制品包</span>
            <input type="file" accept=".flsuite" @change="onFileChange" />
          </label>
          <label class="field">
            <span>发布通道</span>
            <select v-model="importForm.channel">
              <option v-for="item in CHANNELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="field">
            <span>沙箱租户</span>
            <input v-model="importForm.dryRunTenantId" placeholder="__sandbox__" />
          </label>
          <label class="field eco-check-field">
            <span>导入后提交技术评审</span>
            <input v-model="importForm.submitForReview" type="checkbox" />
          </label>
        </div>

        <div v-if="file" class="eco-file-meta">
          <span>{{ file.name }}</span>
          <span class="muted">{{ formatBytes(file.size) }}</span>
          <span class="mono muted">{{ fileChecking ? '计算 sha256…' : fileHash || '—' }}</span>
        </div>
        <div v-if="importError" class="alert danger">{{ importError }}</div>

        <button class="btn primary" type="button" :disabled="importing || !file || !fileHash" @click="startImport">
          {{ importing ? '上传并导入中…' : '开始导入' }}
        </button>
        <p class="muted eco-hint">重新选择文件会重置导入结果；上传 URL 由服务端签发，前端不持有存储凭据。</p>
      </section>

      <section v-if="importTask" class="card">
        <div class="section-head-row">
          <div>
            <h2>导入任务 {{ importTask.importId }}</h2>
            <p class="muted">
              {{ importTask.suiteCode || '待识别' }} {{ importTask.version ? `@${importTask.version}` : '' }} ·
              {{ importTask.startedAt || '—' }} → {{ importTask.finishedAt || '进行中' }}
            </p>
          </div>
          <span class="pill" :class="`tone-${importStatusMeta(importTask.status).tone}`">
            {{ importStatusMeta(importTask.status).label }}
          </span>
        </div>

        <div class="progress eco-progress"><i :style="{ width: `${importProgress(importTask)}%` }"></i></div>

        <ol class="eco-stages">
          <li v-for="stage in importTask.stages || []" :key="stage.stage" class="eco-stage">
            <span class="eco-stage-dot" :class="`tone-${stageTone(stage.status)}`"></span>
            <div class="eco-stage-body">
              <div class="eco-stage-head">
                <strong>{{ stageMeta(stage.stage).label }}</strong>
                <span class="mono muted">{{ stage.stage }}</span>
                <span class="pill" :class="`tone-${stageTone(stage.status)}`">{{ stage.status }}</span>
                <span class="muted">{{ formatDuration(stage.durationMs) }}</span>
              </div>
              <div class="muted eco-stage-hint">{{ stageMeta(stage.stage).hint }}</div>
              <div v-if="stage.message" class="eco-stage-message">{{ stage.message }}</div>
            </div>
          </li>
        </ol>

        <div v-if="importTask.report" class="eco-result">
          <h3>校验报告</h3>
          <p>
            <span class="pill" :class="report.passed ? 'tone-ok' : 'tone-danger'">{{ report.passed ? '通过' : '未通过' }}</span>
          </p>
          <ul v-if="report.errors.length" class="eco-error-list">
            <li v-for="(item, index) in report.errors" :key="index">
              <span class="mono">{{ item.code }}</span>
              <span class="mono muted">{{ item.path }}</span>
              {{ item.message }}
              <div class="muted">{{ errorHint(item.code) }}</div>
            </li>
          </ul>
          <div v-if="report.unitDiff" class="eco-diff">
            <span>新增：{{ (report.unitDiff.added || []).join('、') || '—' }}</span>
            <span>移除：{{ (report.unitDiff.removed || []).join('、') || '—' }}</span>
            <span>变更：{{ (report.unitDiff.changed || []).join('、') || '—' }}</span>
          </div>
          <p v-if="importTask.status === 'SUCCEEDED'" class="muted">
            导入成功仅代表「可发布」；请到「评审与发布」完成三阶段评审后发布。
          </p>
        </div>
      </section>
    </template>

    <!-- ================= 评审与发布 ================= -->
    <template v-else-if="tab === 'review'">
      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>市场条目</h2>
            <p class="muted">评审按技术 → 安全 → 商务顺序推进；发布必须关联商务评审通过记录。</p>
          </div>
          <div class="eco-filter-row">
            <input v-model="entryFilters.industryCode" placeholder="行业编码" aria-label="行业编码" />
            <select v-model="entryFilters.pricing" aria-label="定价">
              <option value="">全部定价</option>
              <option value="FREE">FREE</option>
              <option value="PAID">PAID</option>
              <option value="INTERNAL">INTERNAL</option>
            </select>
            <button class="btn" type="button" @click="loadEntries">筛选</button>
          </div>
        </div>
        <div class="table-scroll">
          <table>
            <thead><tr><th>条目</th><th>定价</th><th>认证</th><th>评审状态</th><th>安装量</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="entry in entries" :key="entry.entryId" :class="{ 'row-active': selectedEntry?.entryId === entry.entryId }">
                <td>
                  <strong>{{ entry.title }}</strong>
                  <div class="mono muted">{{ entry.suiteCode }}@{{ entry.version }}</div>
                </td>
                <td>{{ entry.pricing }}</td>
                <td><span class="pill" :class="entry.certified ? 'tone-ok' : 'tone-gray'">{{ entry.certified ? '已认证' : '未认证' }}</span></td>
                <td><span class="pill" :class="`tone-${bundleStatusMeta(entry.reviewStatus).tone}`">{{ entry.reviewStatus }}</span></td>
                <td>{{ entry.installCount }}</td>
                <td class="row-actions">
                  <button class="btn small" type="button" @click="openEntry(entry)">评审/发布</button>
                  <button class="btn small" type="button" @click="fillDeprecate(entry)">弃用/召回</button>
                </td>
              </tr>
              <tr v-if="!entries.length">
                <td colspan="6" class="empty-cell muted">暂无市场条目；导入制品后会自动生成条目。</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <div v-if="selectedEntry" class="two-col eco-review-grid">
        <section class="card">
          <div class="section-head-row">
            <div>
              <h2>三阶段评审</h2>
              <p class="muted">{{ selectedEntry.title }} · {{ selectedEntry.suiteCode }}@{{ selectedEntry.version }}</p>
            </div>
            <span v-if="suggestedStage" class="pill tone-info">建议阶段 {{ suggestedStage }}</span>
          </div>

          <div class="eco-stage-picker">
            <button
              v-for="stage in REVIEW_STAGES"
              :key="stage.code"
              type="button"
              class="eco-stage-chip"
              :class="{ active: reviewStage === stage.code, done: entryApprovals.stages.includes(stage.code) }"
              @click="reviewStage = stage.code"
            >
              {{ stage.label }}
              <span class="mono">{{ entryApprovals.stages.includes(stage.code) ? '已通过' : '' }}</span>
            </button>
          </div>
          <p class="muted eco-hint">
            责任方 {{ currentStageMeta?.owner }} · SLA {{ currentStageMeta?.sla }}；
            同一阶段重复提交会追加评审记录，阶段顺序由服务端强校验。
          </p>

          <div class="eco-checklist">
            <label v-for="item in currentStageMeta?.checklist || []" :key="item.code" class="eco-check">
              <input v-model="checklist[item.code]" type="checkbox" />
              <span>{{ item.label }}</span>
              <span class="mono muted">{{ item.code }}</span>
            </label>
          </div>

          <div class="eco-form-grid">
            <label class="field">
              <span>决议</span>
              <select v-model="decision">
                <option v-for="item in REVIEW_DECISIONS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="field eco-wide-field">
              <span>评审意见</span>
              <textarea v-model="reviewComment" rows="3" placeholder="通过/退回/驳回的依据，会写入评审记录与审计"></textarea>
            </label>
          </div>
          <div v-if="reviewError" class="alert danger">{{ reviewError }}</div>
          <div v-if="lastReview" class="alert ok">
            已提交 {{ lastReview.stage }} · {{ lastReview.status }} · reviewId
            <span class="mono">{{ lastReview.reviewId }}</span>
          </div>
          <button class="btn primary" type="button" :disabled="reviewBusy" @click="submitReview">
            {{ reviewBusy ? '提交中…' : '提交评审决议' }}
          </button>
        </section>

        <section class="card">
          <h2>发布</h2>
          <p class="muted eco-hint">
            发布接口要求 reviewId 指向 BUSINESS_REVIEW 的 APPROVED 记录；本页会在商务评审通过后自动回填，
            也可手动粘贴历史 reviewId。
          </p>
          <div class="eco-form-grid">
            <label class="field"><span>套件编码</span><input v-model="publishForm.suiteCode" /></label>
            <label class="field"><span>版本</span><input v-model="publishForm.version" /></label>
            <label class="field eco-wide-field"><span>reviewId</span><input v-model="publishForm.reviewId" placeholder="rev_..." /></label>
            <label class="field eco-wide-field"><span>发布说明</span><textarea v-model="publishForm.releaseNotes" rows="2"></textarea></label>
            <label class="field"><span>生效时间（可选）</span><input v-model="publishForm.effectiveFrom" placeholder="2026-12-20T00:00:00Z" /></label>
          </div>
          <div v-if="publishError" class="alert danger">{{ publishError }}</div>
          <div v-if="publishNotice" class="alert ok">{{ publishNotice }}</div>
          <button class="btn primary" type="button" :disabled="publishBusy" @click="publishVersion">
            {{ publishBusy ? '发布中…' : '发布版本' }}
          </button>

          <hr class="eco-divider" />
          <h2>弃用 / 召回</h2>
          <p class="muted eco-hint">
            弃用停止新装但已装租户可运行；召回额外下架市场、告警在装租户并阻断升级（不自动卸载）。
          </p>
          <div class="eco-form-grid">
            <label class="field"><span>套件编码</span><input v-model="deprecateForm.suiteCode" /></label>
            <label class="field"><span>版本</span><input v-model="deprecateForm.version" /></label>
            <label class="field"><span>替代版本（可选）</span><input v-model="deprecateForm.replacement" placeholder="1.4.1" /></label>
            <label class="field eco-check-field"><span>强制召回</span><input v-model="deprecateForm.revoke" type="checkbox" /></label>
            <label class="field eco-wide-field"><span>原因（必填）</span><textarea v-model="deprecateForm.reason" rows="2"></textarea></label>
          </div>
          <div v-if="deprecateError" class="alert danger">{{ deprecateError }}</div>
          <div v-if="deprecateNotice" class="alert ok">{{ deprecateNotice }}</div>
          <button class="btn danger" type="button" :disabled="deprecateBusy" @click="deprecateVersion">
            {{ deprecateBusy ? '提交中…' : deprecateForm.revoke ? '召回版本' : '弃用版本' }}
          </button>
          <p class="muted eco-hint">
            本地已记录评审通过的 reviewId（浏览器 localStorage 仅用于回填，不作为服务端凭证）。
          </p>
        </section>
      </div>
    </template>

    <!-- ================= 市场目录 ================= -->
    <template v-else>
      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>市场目录</h2>
            <p class="muted">只读视图：定价口径、认证状态、安装量与可见性由市场条目维护。</p>
          </div>
        </div>
        <div class="table-scroll">
          <table>
            <thead>
              <tr><th>套件</th><th>行业</th><th>版本</th><th>定价</th><th>认证</th><th>状态</th><th>安装量</th><th>评分</th><th>上架时间</th></tr>
            </thead>
            <tbody>
              <tr v-for="entry in entries" :key="entry.entryId">
                <td>
                  <strong>{{ entry.title }}</strong>
                  <div class="mono muted">{{ entry.entryId }}</div>
                </td>
                <td class="mono">{{ entry.industryCode }}</td>
                <td>{{ entry.version }}</td>
                <td>{{ entry.pricing }}</td>
                <td>{{ entry.certified ? '已认证' : '未认证' }}</td>
                <td><span class="pill" :class="`tone-${bundleStatusMeta(entry.reviewStatus).tone}`">{{ entry.reviewStatus }}</span></td>
                <td>{{ entry.installCount }}</td>
                <td>{{ entry.rating ?? '—' }}</td>
                <td class="muted">{{ entry.listedAt || '—' }}</td>
              </tr>
              <tr v-if="!entries.length">
                <td colspan="9" class="empty-cell muted">市场暂无条目。</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </AdminShell>
</template>
