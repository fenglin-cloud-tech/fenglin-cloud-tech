<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { api, setActiveTenant } from '../api'
import { session } from '../store'
import AdminShell from '../components/AdminShell.vue'
import {
  AUTH_TYPES,
  CONNECTOR_DIRECTIONS,
  CONNECTOR_DOMAINS,
  CONNECTOR_PROTOCOLS,
  DEAD_LETTER_SOURCES,
  DEAD_LETTER_STATUS_META,
  DELETE_POLICIES,
  DELIVERY_STATUS_META,
  INSTANCE_STATUS_META,
  MAPPING_FUNCTIONS,
  RUN_STATUS_META,
  SYNC_JOB_STATUS_META,
  SYNC_MODES,
  SYNC_POLICIES,
  WEBHOOK_EVENTS,
  buildInstancePayload,
  buildMappingPayload,
  buildSyncJobPayload,
  conflictResolutionLabel,
  emptyInstanceForm,
  emptyMappingForm,
  emptyMappingRule,
  emptySyncJobForm,
  mappingFormFromDocument,
  mappingStats,
  statusMeta,
  validateInstanceForm
} from '../ecosystem/connector'

const tab = ref('catalog')
const globalError = ref('')

// ---------------- 目录 ----------------
const catalog = ref([])
const catalogTotal = ref(0)
const catalogFilters = reactive({ domain: '', protocol: '', direction: '', page: 1, size: 20 })
const catalogDetail = ref(null)

async function loadCatalog() {
  try {
    const page = await api.connectorCatalog(session.token, catalogFilters)
    catalog.value = page.items || []
    catalogTotal.value = page.page?.total ?? catalog.value.length
  } catch (e) {
    globalError.value = e.message
  }
}

async function openCatalog(connectorCode) {
  try {
    catalogDetail.value = await api.connectorCatalogDetail(session.token, connectorCode)
  } catch (e) {
    globalError.value = e.message
  }
}

// ---------------- 实例 ----------------
const instances = ref([])
const instanceTotal = ref(0)
const instanceFilters = reactive({ status: '', connectorCode: '', page: 1, size: 20 })
const selectedInstance = ref(null)
const showCreate = ref(false)
const instanceForm = reactive(emptyInstanceForm())
const instanceBusy = ref(false)
const instanceError = ref('')
const testResult = ref(null)
const rotateForm = reactive({ authType: 'NONE', credentialText: '{}', overlapMinutes: 10 })
const rotateResult = ref(null)

// 平台级控制台：实例/映射/同步/Webhook 均按租户隔离，需先选定租户并随请求传给网关。
const tenants = ref([])
const activeTenant = ref('')

async function loadTenants() {
  try {
    tenants.value = await api.tenants(session.token)
    if (!activeTenant.value) {
      activeTenant.value = tenants.value[0]?.tenantId || ''
    }
    setActiveTenant(activeTenant.value)
  } catch (e) {
    globalError.value = e.message
  }
}

function switchTenant() {
  setActiveTenant(activeTenant.value)
  selectedInstance.value = null
  showCreate.value = false
  instanceError.value = ''
  loadInstances()
}

async function loadInstances() {
  try {
    const page = await api.connectorInstances(session.token, instanceFilters)
    instances.value = page.items || []
    instanceTotal.value = page.page?.total ?? instances.value.length
  } catch (e) {
    globalError.value = e.message
  }
}

async function openInstance(instance) {
  selectedInstance.value = instance
  testResult.value = null
  rotateResult.value = null
  rotateForm.authType = instance.authType || 'NONE'
  rotateForm.credentialText = '{}'
  try {
    await openCatalog(instance.connectorCode)
    const defaultObject = catalogDetail.value?.objects?.[0]?.objectCode || ''
    mapping.objectCode = defaultObject
    mapping.direction = catalogDetail.value?.direction === 'OUTBOUND' ? 'OUTBOUND' : 'INBOUND'
    mapping.form = emptyMappingForm(defaultObject, mapping.direction)
    mapping.document = null
    mapping.preview = null
    mapping.validation = null
    await Promise.all([loadSyncJobs(), loadWebhooks()])
  } catch (e) {
    globalError.value = e.message
  }
}

function openCreateForm() {
  Object.assign(instanceForm, emptyInstanceForm(catalog.value[0]?.connectorCode || ''))
  showCreate.value = true
  instanceError.value = ''
}

async function onConnectorPicked() {
  const connector = catalog.value.find(item => item.connectorCode === instanceForm.connectorCode)
  const authType = connector?.authTypes?.[0]
  if (authType) {
    instanceForm.authType = authType
  }
  if (instanceForm.connectorCode) {
    await openCatalog(instanceForm.connectorCode)
  }
}

// 创建实例必须至少带 1 个对象的字段映射（契约 required: mappings）。
// 控制台在新建时按目录对象声明生成“同名直连”的初始映射，创建后可在「字段映射」页签细化。
function buildDefaultMappings() {
  const object = catalogDetail.value?.objects?.[0]
  if (!object) {
    return []
  }
  const fields = (object.fields || []).filter(field => field.path && !field.pii).slice(0, 2)
  const rules = fields.map(field => ({
    source: field.path,
    target: field.path,
    transforms: [],
    required: Boolean(field.required),
    pii: Boolean(field.pii),
    onError: 'FAIL'
  }))
  return [{
    objectCode: object.objectCode,
    direction: 'INBOUND',
    mode: 'UPSERT',
    rules
  }]
}

async function createInstance() {
  const errors = validateInstanceForm(instanceForm)
  if (errors.length) {
    instanceError.value = errors.join('；')
    return
  }
  const mappings = buildDefaultMappings()
  if (!mappings.length) {
    instanceError.value = '请选择连接器后再创建（缺少可映射的对象字段）'
    return
  }
  instanceBusy.value = true
  instanceError.value = ''
  try {
    const payload = buildInstancePayload(instanceForm)
    payload.mappings = mappings
    const created = await api.createConnectorInstance(session.token, payload)
    showCreate.value = false
    await loadInstances()
    await openInstance(created)
  } catch (e) {
    instanceError.value = e.message
  } finally {
    instanceBusy.value = false
  }
}

async function testConnection() {
  if (!selectedInstance.value) return
  instanceBusy.value = true
  testResult.value = null
  try {
    testResult.value = await api.testConnectorInstance(session.token, selectedInstance.value.instanceId, {
      dryRunLimit: 1
    })
    await loadInstances()
  } catch (e) {
    instanceError.value = e.message
  } finally {
    instanceBusy.value = false
  }
}

async function rotateCredential() {
  if (!selectedInstance.value) return
  instanceBusy.value = true
  instanceError.value = ''
  rotateResult.value = null
  try {
    let credential
    try {
      credential = JSON.parse(rotateForm.credentialText || '{}')
    } catch {
      throw new Error('凭据必须是合法 JSON 对象')
    }
    rotateResult.value = await api.rotateConnectorCredential(session.token, selectedInstance.value.instanceId, {
      authType: rotateForm.authType,
      credential,
      overlapMinutes: Number(rotateForm.overlapMinutes) || 10
    })
    await loadInstances()
  } catch (e) {
    instanceError.value = e.message
  } finally {
    instanceBusy.value = false
  }
}

async function disableInstance() {
  if (!selectedInstance.value) return
  instanceBusy.value = true
  instanceError.value = ''
  try {
    await api.disableConnectorInstance(session.token, selectedInstance.value.instanceId)
    selectedInstance.value = null
    await loadInstances()
  } catch (e) {
    instanceError.value = e.message
  } finally {
    instanceBusy.value = false
  }
}

// ---------------- 字段映射 ----------------
const mapping = reactive({
  objectCode: '',
  direction: 'INBOUND',
  form: emptyMappingForm(),
  document: null,
  busy: false,
  error: '',
  validation: null,
  preview: null
})

async function loadMapping() {
  if (!selectedInstance.value || !mapping.objectCode) {
    mapping.error = '请选择实例与对象'
    return
  }
  mapping.busy = true
  mapping.error = ''
  mapping.validation = null
  mapping.preview = null
  try {
    const doc = await api.connectorMapping(
      session.token,
      selectedInstance.value.instanceId,
      mapping.objectCode,
      mapping.direction
    )
    mapping.document = doc
    mapping.form = mappingFormFromDocument(doc, mapping.objectCode)
  } catch (e) {
    mapping.document = null
    mapping.form = emptyMappingForm(mapping.objectCode, mapping.direction)
    mapping.error = e.status === 404 ? '该对象尚无生效映射，可新建后保存。' : e.message
  } finally {
    mapping.busy = false
  }
}

function addRule() {
  mapping.form.rules.push(emptyMappingRule())
}

function removeRule(index) {
  mapping.form.rules.splice(index, 1)
  if (!mapping.form.rules.length) {
    mapping.form.rules.push(emptyMappingRule())
  }
}

async function saveMapping() {
  if (!selectedInstance.value) return
  mapping.busy = true
  mapping.error = ''
  try {
    const payload = buildMappingPayload(mapping.form)
    mapping.document = await api.saveConnectorMapping(
      session.token,
      selectedInstance.value.instanceId,
      mapping.objectCode,
      payload
    )
    mapping.form = mappingFormFromDocument(mapping.document, mapping.objectCode)
    mapping.validation = null
  } catch (e) {
    mapping.error = e.message
  } finally {
    mapping.busy = false
  }
}

async function validateMapping() {
  if (!selectedInstance.value) return
  mapping.busy = true
  mapping.error = ''
  try {
    mapping.validation = await api.validateConnectorMapping(
      session.token,
      selectedInstance.value.instanceId,
      mapping.objectCode,
      mapping.direction
    )
  } catch (e) {
    mapping.error = e.message
  } finally {
    mapping.busy = false
  }
}

async function previewMapping() {
  if (!selectedInstance.value) return
  mapping.busy = true
  mapping.error = ''
  try {
    mapping.preview = await api.previewConnectorMapping(
      session.token,
      selectedInstance.value.instanceId,
      mapping.objectCode,
      { limit: 10, direction: mapping.direction }
    )
  } catch (e) {
    mapping.error = e.message
  } finally {
    mapping.busy = false
  }
}

const mappingSummary = computed(() => mappingStats(mapping.document))
const objectOptions = computed(() => catalogDetail.value?.objects || [])

// ---------------- 同步任务 ----------------
const jobs = ref([])
const selectedJob = ref(null)
const runs = ref([])
const syncForm = reactive(emptySyncJobForm())
const syncBusy = ref(false)
const syncError = ref('')
const runForm = reactive({ mode: 'DELTA' })

async function loadSyncJobs() {
  if (!selectedInstance.value) return
  try {
    const data = await api.connectorSyncJobs(session.token, selectedInstance.value.instanceId)
    jobs.value = data.items || []
    if (selectedJob.value) {
      selectedJob.value = jobs.value.find(item => item.jobId === selectedJob.value.jobId) || null
    }
  } catch (e) {
    syncError.value = e.message
  }
}

async function createSyncJob() {
  if (!selectedInstance.value) return
  syncBusy.value = true
  syncError.value = ''
  try {
    const created = await api.createConnectorSyncJob(
      session.token,
      selectedInstance.value.instanceId,
      buildSyncJobPayload(syncForm)
    )
    await loadSyncJobs()
    await openJob(created)
  } catch (e) {
    syncError.value = e.message
  } finally {
    syncBusy.value = false
  }
}

async function openJob(job) {
  selectedJob.value = job
  runs.value = []
  try {
    const page = await api.connectorSyncRuns(session.token, job.jobId, { size: 20 })
    runs.value = page.items || []
  } catch (e) {
    syncError.value = e.message
  }
}

async function runJob() {
  if (!selectedJob.value) return
  syncBusy.value = true
  syncError.value = ''
  try {
    await api.runConnectorSyncJob(session.token, selectedJob.value.jobId, { mode: runForm.mode })
    await openJob(selectedJob.value)
    await loadSyncJobs()
  } catch (e) {
    syncError.value = e.message
  } finally {
    syncBusy.value = false
  }
}

async function pauseJob() {
  if (!selectedJob.value) return
  syncBusy.value = true
  syncError.value = ''
  try {
    await api.pauseConnectorSyncJob(session.token, selectedJob.value.jobId)
    await loadSyncJobs()
  } catch (e) {
    syncError.value = e.message
  } finally {
    syncBusy.value = false
  }
}

// ---------------- Webhook / 死信 ----------------
const subscriptions = ref([])
const deliveries = ref([])
const deliveryTotal = ref(0)
const deliveryFilter = reactive({ status: 'DEAD', page: 1, size: 20 })
const deadLetters = ref([])
const deadLetterTotal = ref(0)
const deadLetterFilter = reactive({ source: '', status: 'OPEN', page: 1, size: 20 })
const webhookForm = reactive({
  objectCode: '',
  eventsText: 'created,updated',
  url: '',
  maxAttempts: 8,
  timeoutMs: 5000,
  ordering: 'PARALLEL'
})
const webhookBusy = ref(false)
const webhookError = ref('')
const createdSecret = ref('')
const deadLetterReason = reactive({})

async function loadWebhooks() {
  if (!selectedInstance.value) return
  try {
    const data = await api.connectorWebhooks(session.token, selectedInstance.value.instanceId)
    subscriptions.value = data.items || []
  } catch (e) {
    webhookError.value = e.message
  }
  await Promise.all([loadDeliveries(), loadDeadLetters()])
}

async function createWebhook() {
  if (!selectedInstance.value) return
  webhookBusy.value = true
  webhookError.value = ''
  createdSecret.value = ''
  try {
    const view = await api.createConnectorWebhook(session.token, selectedInstance.value.instanceId, {
      objectCode: webhookForm.objectCode || mapping.objectCode,
      events: webhookForm.eventsText.split(/[,\s]+/).filter(Boolean),
      url: webhookForm.url.trim(),
      maxAttempts: Number(webhookForm.maxAttempts) || 8,
      timeoutMs: Number(webhookForm.timeoutMs) || 5000,
      ordering: webhookForm.ordering
    })
    createdSecret.value = view.secret || ''
    await loadWebhooks()
  } catch (e) {
    webhookError.value = e.message
  } finally {
    webhookBusy.value = false
  }
}

async function loadDeliveries() {
  try {
    const page = await api.connectorDeliveries(session.token, deliveryFilter)
    deliveries.value = page.items || []
    deliveryTotal.value = page.page?.total ?? deliveries.value.length
  } catch (e) {
    webhookError.value = e.message
  }
}

async function replayDelivery(delivery) {
  try {
    await api.replayConnectorDelivery(session.token, delivery.deliveryId)
    await loadDeliveries()
  } catch (e) {
    webhookError.value = e.message
  }
}

async function loadDeadLetters() {
  try {
    const page = await api.connectorDeadLetters(session.token, deadLetterFilter)
    deadLetters.value = page.items || []
    deadLetterTotal.value = page.page?.total ?? deadLetters.value.length
  } catch (e) {
    webhookError.value = e.message
  }
}

async function replayDeadLetter(item) {
  try {
    await api.replayConnectorDeadLetter(session.token, item.deadLetterId)
    await loadDeadLetters()
  } catch (e) {
    webhookError.value = e.message
  }
}

async function discardDeadLetter(item) {
  const reason = String(deadLetterReason[item.deadLetterId] || '').trim()
  if (!reason) {
    webhookError.value = '丢弃死信必须填写原因'
    return
  }
  try {
    await api.discardConnectorDeadLetter(session.token, item.deadLetterId, reason)
    deadLetterReason[item.deadLetterId] = ''
    await loadDeadLetters()
  } catch (e) {
    webhookError.value = e.message
  }
}

// ---------------- 冲突裁决 ----------------
const conflicts = ref([])
const conflictBusy = ref(false)
const conflictError = ref('')
const conflictNotice = ref('')

async function loadConflicts() {
  conflictBusy.value = true
  conflictError.value = ''
  try {
    const data = await api.connectorConflicts(session.token)
    conflicts.value = data.items || []
  } catch (e) {
    if (e.status === 403 || e.status === 404) {
      conflictError.value = '网关未开放内部接口：冲突裁决需运维 BFF 以服务账号转发 /api/internal/integration/conflicts。'
    } else {
      conflictError.value = e.message
    }
  } finally {
    conflictBusy.value = false
  }
}

async function resolveConflict(item, resolution) {
  conflictBusy.value = true
  conflictError.value = ''
  conflictNotice.value = ''
  try {
    await api.resolveConnectorConflict(session.token, item.conflictId, resolution)
    conflictNotice.value = `已裁决 ${item.conflictId}：${conflictResolutionLabel(resolution)}`
    await loadConflicts()
  } catch (e) {
    conflictError.value = e.message
  } finally {
    conflictBusy.value = false
  }
}

onMounted(async () => {
  await loadTenants()
  await Promise.all([loadCatalog(), loadInstances()])
  if (catalog.value[0]) {
    await openCatalog(catalog.value[0].connectorCode)
  }
})
</script>

<template>
  <AdminShell
    title="连接器控制台"
    subtitle="目录 → 实例与凭据 → 字段映射 → 同步任务 → Webhook/死信 → 冲突裁决，全部经管理端网关 /api/admin/connectors"
  >
    <template #actions>
      <span class="muted mono">{{ instanceTotal }} 实例 / {{ catalogTotal }} 目录</span>
    </template>

    <div class="error">{{ globalError }}</div>

    <div class="eco-tabs" role="tablist" aria-label="连接器控制台分区">
      <button type="button" class="eco-tab" :class="{ active: tab === 'catalog' }" @click="tab = 'catalog'">连接器目录</button>
      <button type="button" class="eco-tab" :class="{ active: tab === 'instances' }" @click="tab = 'instances'">实例与认证</button>
      <button type="button" class="eco-tab" :class="{ active: tab === 'mapping' }" @click="tab = 'mapping'">字段映射</button>
      <button type="button" class="eco-tab" :class="{ active: tab === 'sync' }" @click="tab = 'sync'">同步任务</button>
      <button type="button" class="eco-tab" :class="{ active: tab === 'webhook' }" @click="tab = 'webhook'">Webhook 与死信</button>
      <button type="button" class="eco-tab" :class="{ active: tab === 'conflict' }" @click="tab = 'conflict'">冲突裁决</button>
    </div>

    <!-- ================= 目录 ================= -->
    <template v-if="tab === 'catalog'">
      <section class="card">
        <div class="eco-filter-row">
          <select v-model="catalogFilters.domain" aria-label="行业域">
            <option value="">全部行业域</option>
            <option v-for="item in CONNECTOR_DOMAINS" :key="item" :value="item">{{ item }}</option>
          </select>
          <select v-model="catalogFilters.protocol" aria-label="协议">
            <option value="">全部协议</option>
            <option v-for="item in CONNECTOR_PROTOCOLS" :key="item" :value="item">{{ item }}</option>
          </select>
          <select v-model="catalogFilters.direction" aria-label="方向">
            <option value="">全部方向</option>
            <option v-for="item in CONNECTOR_DIRECTIONS" :key="item" :value="item">{{ item }}</option>
          </select>
          <button class="btn primary" type="button" @click="loadCatalog">筛选</button>
        </div>
        <div class="table-scroll">
          <table>
            <thead><tr><th>连接器</th><th>行业域</th><th>协议</th><th>方向</th><th>认证</th><th>对象</th><th>认证状态</th><th></th></tr></thead>
            <tbody>
              <tr v-for="item in catalog" :key="item.connectorCode">
                <td><strong>{{ item.name }}</strong><div class="mono muted">{{ item.connectorCode }} · {{ item.vendor }}</div></td>
                <td>{{ item.domain }}</td>
                <td>{{ item.protocol }}</td>
                <td>{{ item.direction }}</td>
                <td class="muted">{{ (item.authTypes || []).join(' / ') }}</td>
                <td>{{ item.objectCount }}</td>
                <td><span class="pill" :class="item.certified ? 'tone-ok' : 'tone-gray'">{{ item.certified ? '已认证' : '未认证' }}</span></td>
                <td><button class="btn small" type="button" @click="openCatalog(item.connectorCode)">详情</button></td>
              </tr>
              <tr v-if="!catalog.length"><td colspan="8" class="empty-cell muted">目录为空。</td></tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-if="catalogDetail" class="card">
        <div class="section-head-row">
          <div>
            <h2>{{ catalogDetail.name }}</h2>
            <p class="muted">
              {{ catalogDetail.connectorCode }} · v{{ catalogDetail.version }} · {{ catalogDetail.protocol }} ·
              {{ catalogDetail.direction }} · 状态 {{ catalogDetail.status }}
            </p>
          </div>
          <span class="pill" :class="catalogDetail.certified ? 'tone-ok' : 'tone-gray'">
            {{ catalogDetail.certified ? '平台认证' : '未认证' }}
          </span>
        </div>
        <p class="muted">{{ catalogDetail.description }}</p>
        <table>
          <thead><tr><th>对象</th><th>方向</th><th>主键</th><th>水位字段</th><th>字段数</th></tr></thead>
          <tbody>
            <tr v-for="object in catalogDetail.objects || []" :key="object.objectCode">
              <td><strong>{{ object.objectCode }}</strong><div class="muted">{{ object.name }}</div></td>
              <td>{{ object.direction }}</td>
              <td class="mono">{{ object.primaryKey }}</td>
              <td class="mono">{{ object.watermarkField || '—' }}</td>
              <td>{{ (object.fields || []).length }}</td>
            </tr>
          </tbody>
        </table>
      </section>
    </template>

    <!-- ================= 实例 ================= -->
    <template v-else-if="tab === 'instances'">
      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>连接器实例</h2>
            <p class="muted">凭据只写不读；列表仅返回指纹与轮换时间。</p>
          </div>
          <button class="btn primary" type="button" @click="openCreateForm">新建实例</button>
        </div>
        <div class="eco-filter-row">
          <select v-model="activeTenant" aria-label="租户" @change="switchTenant">
            <option v-for="tenant in tenants" :key="tenant.tenantId" :value="tenant.tenantId">
              {{ tenant.tenantName }}（{{ tenant.tenantCode }}）
            </option>
          </select>
          <select v-model="instanceFilters.status" aria-label="实例状态" @change="loadInstances">
            <option value="">全部状态</option>
            <option v-for="(meta, key) in INSTANCE_STATUS_META" :key="key" :value="key">{{ key }} · {{ meta.label }}</option>
          </select>
          <input v-model="instanceFilters.connectorCode" placeholder="按连接器编码过滤" aria-label="连接器编码" />
          <button class="btn" type="button" @click="loadInstances">筛选</button>
        </div>
        <div class="table-scroll">
          <table>
            <thead><tr><th>实例</th><th>连接器</th><th>地址</th><th>认证</th><th>状态</th><th>健康</th><th></th></tr></thead>
            <tbody>
              <tr v-for="item in instances" :key="item.instanceId" :class="{ 'row-active': selectedInstance?.instanceId === item.instanceId }">
                <td><strong>{{ item.name }}</strong><div class="mono muted">{{ item.instanceId }}</div></td>
                <td class="mono">{{ item.connectorCode }}</td>
                <td class="mono cell-desc">{{ item.endpoint }}</td>
                <td>{{ item.authType }}<div class="mono muted">{{ item.credentialFingerprint }}</div></td>
                <td><span class="pill" :class="`tone-${statusMeta(INSTANCE_STATUS_META, item.status).tone}`">{{ statusMeta(INSTANCE_STATUS_META, item.status).label }}</span></td>
                <td>{{ item.health?.status || '—' }}</td>
                <td><button class="btn small" type="button" @click="openInstance(item)">管理</button></td>
              </tr>
              <tr v-if="!instances.length"><td colspan="7" class="empty-cell muted">暂无实例，请先新建。</td></tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-if="showCreate" class="card">
        <h2>新建实例</h2>
        <div class="eco-form-grid">
          <label class="field">
            <span>连接器</span>
            <select v-model="instanceForm.connectorCode" @change="onConnectorPicked">
              <option value="">请选择</option>
              <option v-for="item in catalog" :key="item.connectorCode" :value="item.connectorCode">{{ item.name }}（{{ item.connectorCode }}）</option>
            </select>
          </label>
          <label class="field"><span>实例名称</span><input v-model="instanceForm.name" /></label>
          <label class="field eco-wide-field"><span>接入地址</span><input v-model="instanceForm.endpoint" placeholder="https://..." /></label>
          <label class="field">
            <span>认证方式</span>
            <select v-model="instanceForm.authType">
              <option v-for="item in AUTH_TYPES" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label class="field"><span>网络配置</span><input v-model="instanceForm.networkProfile" placeholder="PUBLIC / PRIVATE_VPC" /></label>
          <label class="field eco-wide-field">
            <span>凭据（JSON，只写不读）</span>
            <textarea v-model="instanceForm.credentialText" rows="3" class="mono"></textarea>
          </label>
          <label class="field"><span>每秒请求</span><input v-model="instanceForm.maxRequestsPerSecond" type="number" min="1" /></label>
          <label class="field"><span>并发</span><input v-model="instanceForm.maxConcurrency" type="number" min="1" /></label>
          <label class="field"><span>突发</span><input v-model="instanceForm.burst" type="number" min="1" /></label>
          <label class="field"><span>时区</span><input v-model="instanceForm.timezone" /></label>
          <label class="field eco-wide-field"><span>标签（逗号分隔）</span><input v-model="instanceForm.tagsText" /></label>
        </div>
        <div v-if="instanceError" class="alert danger">{{ instanceError }}</div>
        <div class="row-actions">
          <button class="btn primary" type="button" :disabled="instanceBusy" @click="createInstance">创建</button>
          <button class="btn" type="button" @click="showCreate = false">取消</button>
        </div>
      </section>

      <section v-if="selectedInstance" class="two-col">
        <div class="card">
          <h2>{{ selectedInstance.name }}</h2>
          <p class="muted">{{ selectedInstance.connectorCode }} · {{ selectedInstance.instanceId }}</p>
          <dl class="kv">
            <div><dt>状态</dt><dd>{{ selectedInstance.status }}</dd></div>
            <div><dt>健康</dt><dd>{{ selectedInstance.health?.status || '—' }}</dd></div>
            <div><dt>认证方式</dt><dd>{{ selectedInstance.authType }}</dd></div>
            <div><dt>凭据指纹</dt><dd class="mono">{{ selectedInstance.credentialFingerprint }}</dd></div>
            <div><dt>最近探测</dt><dd>{{ selectedInstance.health?.lastCheckAt || '—' }}</dd></div>
            <div><dt>轮换时间</dt><dd>{{ selectedInstance.credentialRotatedAt || '—' }}</dd></div>
          </dl>
          <div v-if="testResult" class="alert" :class="testResult.ok ? 'ok' : 'warn'">
            连通性 {{ testResult.ok ? '通过' : '异常' }} · {{ testResult.latencyMs }}ms
            <ul>
              <li v-for="check in testResult.checks || []" :key="check.name">
                {{ check.name }}：{{ check.ok ? 'OK' : 'FAIL' }} · {{ check.message }}
              </li>
            </ul>
          </div>
          <div v-if="instanceError" class="alert danger">{{ instanceError }}</div>
          <div class="row-actions">
            <button class="btn" type="button" :disabled="instanceBusy" @click="testConnection">连通性探测</button>
            <button class="btn danger" type="button" :disabled="instanceBusy" @click="disableInstance">停用实例</button>
          </div>
        </div>

        <div class="card">
          <h2>凭据轮换</h2>
          <p class="muted">新旧凭据双活 overlapMinutes 分钟后旧凭据失效。</p>
          <div class="eco-form-grid">
            <label class="field">
              <span>认证方式</span>
              <select v-model="rotateForm.authType">
                <option v-for="item in AUTH_TYPES" :key="item" :value="item">{{ item }}</option>
              </select>
            </label>
            <label class="field"><span>重叠分钟</span><input v-model="rotateForm.overlapMinutes" type="number" min="0" max="60" /></label>
            <label class="field eco-wide-field"><span>新凭据（JSON）</span><textarea v-model="rotateForm.credentialText" rows="3" class="mono"></textarea></label>
          </div>
          <div v-if="rotateResult" class="alert ok">
            新指纹 <span class="mono">{{ rotateResult.credentialFingerprint }}</span> ·
            旧凭据失效 {{ rotateResult.oldCredentialExpiresAt }}
          </div>
          <button class="btn primary" type="button" :disabled="instanceBusy" @click="rotateCredential">轮换凭据</button>
        </div>
      </section>
    </template>

    <!-- ================= 映射 ================= -->
    <template v-else-if="tab === 'mapping'">
      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>字段映射</h2>
            <p class="muted">保存前建议先校验；预览使用真实样本（最多 20 条，敏感字段由服务端脱敏）。</p>
          </div>
          <span v-if="selectedInstance" class="mono muted">{{ selectedInstance.name }}</span>
        </div>
        <p v-if="!selectedInstance" class="muted">请先在「实例与认证」中选择实例。</p>
        <template v-else>
          <div class="eco-filter-row">
            <select v-model="mapping.objectCode" aria-label="对象">
              <option value="">选择对象</option>
              <option v-for="object in objectOptions" :key="object.objectCode" :value="object.objectCode">
                {{ object.objectCode }} · {{ object.name }}
              </option>
            </select>
            <select v-model="mapping.direction" aria-label="方向">
              <option value="INBOUND">INBOUND</option>
              <option value="OUTBOUND">OUTBOUND</option>
            </select>
            <button class="btn" type="button" :disabled="mapping.busy" @click="loadMapping">读取映射</button>
            <button class="btn" type="button" :disabled="mapping.busy" @click="validateMapping">校验</button>
            <button class="btn" type="button" :disabled="mapping.busy" @click="previewMapping">样本预览</button>
          </div>

          <div v-if="mapping.error" class="alert" :class="mapping.document ? 'danger' : 'warn'">{{ mapping.error }}</div>

          <div v-if="mapping.document" class="eco-diff">
            <span>版本 v{{ mapping.document.version }}</span>
            <span>模式 {{ mapping.document.mode }}</span>
            <span>{{ mappingSummary.ruleCount }} 条规则</span>
            <span>必填 {{ mappingSummary.requiredCount }}</span>
            <span>PII {{ mappingSummary.piiCount }}</span>
            <span>转换 {{ mappingSummary.transformCount }}</span>
          </div>

          <div class="eco-form-grid">
            <label class="field"><span>对象</span><input v-model="mapping.form.objectCode" /></label>
            <label class="field"><span>版本</span><input v-model="mapping.form.version" type="number" min="1" /></label>
            <label class="field">
              <span>模式</span>
              <select v-model="mapping.form.mode"><option>UPSERT</option><option>INSERT</option><option>UPDATE</option></select>
            </label>
            <label class="field"><span>幂等键字段（逗号分隔）</span><input v-model="mapping.form.idempotencyFieldsText" /></label>
            <label class="field eco-wide-field"><span>默认值（JSON）</span><textarea v-model="mapping.form.defaultsText" rows="2" class="mono"></textarea></label>
          </div>

          <div class="eco-rule-head">
            <h3>映射规则</h3>
            <button class="btn small" type="button" @click="addRule">新增规则</button>
          </div>
          <div v-for="(rule, index) in mapping.form.rules" :key="index" class="eco-rule">
            <div class="eco-rule-grid">
              <label class="field"><span>source</span><input v-model="rule.source" placeholder="patient.name" /></label>
              <label class="field"><span>target</span><input v-model="rule.target" placeholder="customerName" /></label>
              <label class="field"><span>onError</span><select v-model="rule.onError"><option>FAIL</option><option>SKIP</option><option>NULL</option></select></label>
              <label class="field eco-check-field"><span>required</span><input v-model="rule.required" type="checkbox" /></label>
              <label class="field eco-check-field"><span>pii</span><input v-model="rule.pii" type="checkbox" /></label>
              <button class="btn small danger" type="button" @click="removeRule(index)">删除</button>
            </div>
            <label class="field">
              <span>transforms（JSON 数组，白名单函数）</span>
              <textarea v-model="rule.transformsText" rows="2" class="mono"></textarea>
            </label>
          </div>
          <p class="muted eco-hint">白名单函数：{{ MAPPING_FUNCTIONS.join('、') }}</p>

          <div v-if="mapping.validation" class="alert" :class="mapping.validation.passed ? 'ok' : 'danger'">
            校验{{ mapping.validation.passed ? '通过' : '未通过' }}
            <ul v-if="mapping.validation.errors?.length">
              <li v-for="(item, i) in mapping.validation.errors" :key="i">
                {{ item.sourcePath }} → {{ item.targetField }}：{{ item.reason }}
              </li>
            </ul>
            <ul v-if="mapping.validation.warnings?.length">
              <li v-for="(item, i) in mapping.validation.warnings" :key="`w-${i}`" class="muted">警告：{{ item }}</li>
            </ul>
          </div>

          <div v-if="mapping.preview" class="eco-result">
            <h3>样本预览</h3>
            <p class="muted">采样 {{ mapping.preview.sampled }} · 成功 {{ mapping.preview.mapped }} · 失败 {{ mapping.preview.failed }}</p>
            <div v-for="(row, index) in mapping.preview.rows || []" :key="index" class="eco-preview-row">
              <div><span class="muted">source</span><pre class="eco-pre">{{ JSON.stringify(row.source, null, 2) }}</pre></div>
              <div><span class="muted">target</span><pre class="eco-pre">{{ JSON.stringify(row.target, null, 2) }}</pre></div>
              <div v-if="row.errors?.length" class="text-danger">{{ row.errors.join('；') }}</div>
            </div>
          </div>

          <button class="btn primary" type="button" :disabled="mapping.busy" @click="saveMapping">保存映射</button>
        </template>
      </section>
    </template>

    <!-- ================= 同步 ================= -->
    <template v-else-if="tab === 'sync'">
      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>同步任务</h2>
            <p class="muted">游标按 job 持久化；MANUAL 冲突策略会把差异写入待裁决表。</p>
          </div>
          <span v-if="selectedInstance" class="mono muted">{{ selectedInstance.name }}</span>
        </div>
        <p v-if="!selectedInstance" class="muted">请先在「实例与认证」中选择实例。</p>
        <template v-else>
          <div class="table-scroll">
            <table>
              <thead><tr><th>任务</th><th>对象</th><th>方向</th><th>状态</th><th>最近运行</th><th>成功率(24h)</th><th>延迟(s)</th><th></th></tr></thead>
              <tbody>
                <tr v-for="job in jobs" :key="job.jobId" :class="{ 'row-active': selectedJob?.jobId === job.jobId }">
                  <td class="mono">{{ job.jobId }}</td>
                  <td>{{ job.objectCode }}</td>
                  <td>{{ job.direction }}</td>
                  <td><span class="pill" :class="`tone-${statusMeta(SYNC_JOB_STATUS_META, job.status).tone}`">{{ statusMeta(SYNC_JOB_STATUS_META, job.status).label }}</span></td>
                  <td class="muted">{{ job.stats?.lastRunAt || '—' }}</td>
                  <td>{{ job.stats?.successRate24h ?? '—' }}</td>
                  <td>{{ job.stats?.lagSeconds ?? '—' }}</td>
                  <td><button class="btn small" type="button" @click="openJob(job)">执行记录</button></td>
                </tr>
                <tr v-if="!jobs.length"><td colspan="8" class="empty-cell muted">暂无同步任务。</td></tr>
              </tbody>
            </table>
          </div>

          <hr class="eco-divider" />
          <h3>新建同步任务</h3>
          <div class="eco-form-grid">
            <label class="field"><span>对象</span><input v-model="syncForm.objectCode" /></label>
            <label class="field"><span>方向</span><select v-model="syncForm.direction"><option>INBOUND</option><option>OUTBOUND</option><option>BIDIRECTIONAL</option></select></label>
            <label class="field"><span>调度</span><select v-model="syncForm.scheduleType"><option value="INTERVAL">间隔</option><option value="CRON">Cron</option></select></label>
            <label class="field" v-if="syncForm.scheduleType === 'INTERVAL'"><span>间隔秒</span><input v-model="syncForm.intervalSeconds" type="number" min="30" /></label>
            <label class="field" v-else><span>Cron</span><input v-model="syncForm.cron" placeholder="0 */5 * * * ?" /></label>
            <label class="field"><span>回看分钟</span><input v-model="syncForm.lookbackMinutes" type="number" min="1" /></label>
            <label class="field"><span>分页大小</span><input v-model="syncForm.pageSize" type="number" min="1" max="500" /></label>
            <label class="field"><span>冲突策略</span><select v-model="syncForm.conflictPolicy"><option v-for="item in SYNC_POLICIES" :key="item" :value="item">{{ item }}</option></select></label>
            <label class="field"><span>删除策略</span><select v-model="syncForm.deletePolicy"><option v-for="item in DELETE_POLICIES" :key="item" :value="item">{{ item }}</option></select></label>
            <label class="field eco-check-field"><span>环回抑制</span><input v-model="syncForm.loopPreventionEnabled" type="checkbox" /></label>
            <label class="field"><span>环回窗口(分钟)</span><input v-model="syncForm.loopPreventionWindowMinutes" type="number" min="1" /></label>
          </div>
          <div v-if="syncError" class="alert danger">{{ syncError }}</div>
          <button class="btn primary" type="button" :disabled="syncBusy" @click="createSyncJob">创建任务</button>

          <template v-if="selectedJob">
            <hr class="eco-divider" />
            <div class="section-head-row">
              <h3>执行记录 {{ selectedJob.jobId }}</h3>
              <div class="eco-filter-row">
                <select v-model="runForm.mode" aria-label="执行模式">
                  <option v-for="item in SYNC_MODES" :key="item" :value="item">{{ item }}</option>
                </select>
                <button class="btn primary" type="button" :disabled="syncBusy" @click="runJob">手动执行</button>
                <button class="btn" type="button" :disabled="syncBusy" @click="pauseJob">暂停任务</button>
              </div>
            </div>
            <table>
              <thead><tr><th>runId</th><th>模式</th><th>状态</th><th>读/写/跳过/失败/冲突</th><th>开始</th><th>结束</th><th>错误</th></tr></thead>
              <tbody>
                <tr v-for="run in runs" :key="run.runId">
                  <td class="mono">{{ run.runId }}</td>
                  <td>{{ run.mode }}</td>
                  <td><span class="pill" :class="`tone-${statusMeta(RUN_STATUS_META, run.status).tone}`">{{ statusMeta(RUN_STATUS_META, run.status).label }}</span></td>
                  <td class="mono">
                    {{ run.counters?.read ?? 0 }} / {{ run.counters?.written ?? 0 }} /
                    {{ run.counters?.skipped ?? 0 }} / {{ run.counters?.failed ?? 0 }} /
                    {{ run.counters?.conflicts ?? 0 }}
                  </td>
                  <td class="muted">{{ run.startedAt }}</td>
                  <td class="muted">{{ run.finishedAt || '—' }}</td>
                  <td class="text-danger">{{ run.errorCode || '' }} {{ run.errorMessage || '' }}</td>
                </tr>
                <tr v-if="!runs.length"><td colspan="7" class="empty-cell muted">暂无执行记录。</td></tr>
              </tbody>
            </table>
          </template>
        </template>
      </section>
    </template>

    <!-- ================= Webhook / 死信 ================= -->
    <template v-else-if="tab === 'webhook'">
      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>Webhook 订阅</h2>
            <p class="muted">创建后签名密钥只返回一次，请立即保存到接收方配置。</p>
          </div>
          <span v-if="selectedInstance" class="mono muted">{{ selectedInstance.name }}</span>
        </div>
        <p v-if="!selectedInstance" class="muted">请先在「实例与认证」中选择实例。</p>
        <template v-else>
          <table>
            <thead><tr><th>订阅</th><th>对象</th><th>事件</th><th>目标地址</th><th>状态</th><th>密钥尾号</th></tr></thead>
            <tbody>
              <tr v-for="item in subscriptions" :key="item.subscriptionId">
                <td class="mono">{{ item.subscriptionId }}</td>
                <td>{{ item.objectCode }}</td>
                <td class="muted">{{ (item.events || []).join('、') }}</td>
                <td class="mono cell-desc">{{ item.url }}</td>
                <td>{{ item.status }}</td>
                <td class="mono">{{ item.secretLast4 }}</td>
              </tr>
              <tr v-if="!subscriptions.length"><td colspan="6" class="empty-cell muted">暂无订阅。</td></tr>
            </tbody>
          </table>

          <div class="eco-form-grid">
            <label class="field"><span>对象</span><input v-model="webhookForm.objectCode" placeholder="customer" /></label>
            <label class="field eco-wide-field"><span>事件（逗号分隔）</span><input v-model="webhookForm.eventsText" :placeholder="WEBHOOK_EVENTS.join(',')" /></label>
            <label class="field eco-wide-field"><span>目标地址（仅 https）</span><input v-model="webhookForm.url" placeholder="https://receiver.example.com/fl" /></label>
            <label class="field"><span>最大重试</span><input v-model="webhookForm.maxAttempts" type="number" min="1" max="20" /></label>
            <label class="field"><span>超时(ms)</span><input v-model="webhookForm.timeoutMs" type="number" min="1000" max="15000" /></label>
            <label class="field"><span>顺序</span><select v-model="webhookForm.ordering"><option>PARALLEL</option><option>PER_OBJECT</option></select></label>
          </div>
          <div v-if="webhookError" class="alert danger">{{ webhookError }}</div>
          <div v-if="createdSecret" class="alert warn">
            签名密钥仅显示一次：<span class="mono">{{ createdSecret }}</span>
          </div>
          <button class="btn primary" type="button" :disabled="webhookBusy" @click="createWebhook">创建订阅</button>
        </template>
      </section>

      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>投递记录</h2>
            <p class="muted">重放保留原 deliveryId 作为接收方幂等键。</p>
          </div>
          <div class="eco-filter-row">
            <select v-model="deliveryFilter.status" aria-label="投递状态" @change="loadDeliveries">
              <option value="">全部</option>
              <option v-for="(meta, key) in DELIVERY_STATUS_META" :key="key" :value="key">{{ key }}</option>
            </select>
            <button class="btn" type="button" @click="loadDeliveries">刷新</button>
          </div>
        </div>
        <table>
          <thead><tr><th>deliveryId</th><th>事件</th><th>状态</th><th>尝试</th><th>HTTP</th><th>错误</th><th></th></tr></thead>
          <tbody>
            <tr v-for="item in deliveries" :key="item.deliveryId">
              <td class="mono">{{ item.deliveryId }}</td>
              <td class="mono">{{ item.eventId }}</td>
              <td><span class="pill" :class="`tone-${statusMeta(DELIVERY_STATUS_META, item.status).tone}`">{{ statusMeta(DELIVERY_STATUS_META, item.status).label }}</span></td>
              <td>{{ item.attempts }}</td>
              <td>{{ item.lastHttpStatus ?? '—' }}</td>
              <td class="muted cell-desc">{{ item.lastError || '—' }}</td>
              <td><button class="btn small" type="button" @click="replayDelivery(item)">重放</button></td>
            </tr>
            <tr v-if="!deliveries.length"><td colspan="7" class="empty-cell muted">暂无投递记录。</td></tr>
          </tbody>
        </table>
      </section>

      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>死信</h2>
            <p class="muted">Webhook / 同步 / 事件共用死信视图；丢弃必须填写原因并写审计。</p>
          </div>
          <div class="eco-filter-row">
            <select v-model="deadLetterFilter.source" aria-label="死信来源" @change="loadDeadLetters">
              <option value="">全部来源</option>
              <option v-for="item in DEAD_LETTER_SOURCES" :key="item" :value="item">{{ item }}</option>
            </select>
            <select v-model="deadLetterFilter.status" aria-label="死信状态" @change="loadDeadLetters">
              <option value="">全部状态</option>
              <option v-for="(meta, key) in DEAD_LETTER_STATUS_META" :key="key" :value="key">{{ key }}</option>
            </select>
          </div>
        </div>
        <table>
          <thead><tr><th>死信</th><th>来源</th><th>错误</th><th>状态</th><th>尝试</th><th>创建</th><th>处置</th></tr></thead>
          <tbody>
            <tr v-for="item in deadLetters" :key="item.deadLetterId">
              <td class="mono">{{ item.deadLetterId }}<div class="muted mono">{{ item.refId }}</div></td>
              <td>{{ item.source }}</td>
              <td class="cell-desc"><span class="mono">{{ item.errorCode }}</span> {{ item.errorMessage }}</td>
              <td><span class="pill" :class="`tone-${statusMeta(DEAD_LETTER_STATUS_META, item.status).tone}`">{{ statusMeta(DEAD_LETTER_STATUS_META, item.status).label }}</span></td>
              <td>{{ item.attempts }}</td>
              <td class="muted">{{ item.createdAt }}</td>
              <td>
                <div class="eco-dead-actions">
                  <button class="btn small" type="button" @click="replayDeadLetter(item)">重放</button>
                  <input v-model="deadLetterReason[item.deadLetterId]" placeholder="丢弃原因" aria-label="丢弃原因" />
                  <button class="btn small danger" type="button" @click="discardDeadLetter(item)">丢弃</button>
                </div>
              </td>
            </tr>
            <tr v-if="!deadLetters.length"><td colspan="7" class="empty-cell muted">没有待处理死信。</td></tr>
          </tbody>
        </table>
      </section>
    </template>

    <!-- ================= 冲突裁决 ================= -->
    <template v-else>
      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>同步冲突裁决</h2>
            <p class="muted">
              仅 MANUAL 冲突策略会产生待裁决记录；裁决「采用对端值」会把对端快照写为本地新版本，
              裁决动作写审计。
            </p>
          </div>
          <button class="btn" type="button" :disabled="conflictBusy" @click="loadConflicts">刷新</button>
        </div>
        <div class="alert warn">
          P7 后端仅暴露内部端点 <span class="mono">/api/internal/integration/conflicts</span>（mTLS + 服务账号），
          管理端网关默认拒绝 <span class="mono">/api/internal/**</span>。真实环境需由运维 BFF 转发；
          本地可用 <span class="mono">?mock=1</span> 完整演示裁决流程。
        </div>
        <div v-if="conflictError" class="alert danger">{{ conflictError }}</div>
        <div v-if="conflictNotice" class="alert ok">{{ conflictNotice }}</div>
        <table>
          <thead><tr><th>冲突</th><th>任务/对象</th><th>外部 ID</th><th>本地值</th><th>对端值</th><th>创建时间</th><th>裁决</th></tr></thead>
          <tbody>
            <tr v-for="item in conflicts" :key="item.conflictId">
              <td class="mono">{{ item.conflictId }}</td>
              <td class="mono">{{ item.jobId }}<div class="muted">{{ item.objectCode }}</div></td>
              <td class="mono">{{ item.externalId }}</td>
              <td class="cell-desc">{{ item.localValue }}</td>
              <td class="cell-desc">{{ item.remoteValue }}</td>
              <td class="muted">{{ item.createdAt }}</td>
              <td class="row-actions">
                <button class="btn small" type="button" :disabled="conflictBusy" @click="resolveConflict(item, 'LOCAL')">保留本地</button>
                <button class="btn small" type="button" :disabled="conflictBusy" @click="resolveConflict(item, 'REMOTE')">采用对端</button>
              </td>
            </tr>
            <tr v-if="!conflicts.length"><td colspan="7" class="empty-cell muted">没有待裁决冲突（或内部接口不可达）。</td></tr>
          </tbody>
        </table>
      </section>
    </template>
  </AdminShell>
</template>
