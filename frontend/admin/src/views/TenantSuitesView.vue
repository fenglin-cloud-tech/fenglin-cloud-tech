<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api'
import { session } from '../store'
import { STEP_STATUS_LABELS } from '../suite/provisioning'
import { SUITE_BY_CODE } from '../../../shared/suite-catalog'
import AdminShell from '../components/AdminShell.vue'

const route = useRoute()

const tenants = ref([])
const tenantId = ref('')
const installs = ref([])
const catalog = ref({})
const loading = ref(true)
const detailLoading = ref(false)
const error = ref('')
const notice = ref('')
const busy = ref('')
const detailId = ref('')
const detail = ref(null)
let pollTimer = null

const dialog = reactive({
  type: '',
  install: null,
  version: '',
  suiteCode: '',
  acknowledged: false
})

const selectedTenant = computed(() => tenants.value.find(item => item.tenantId === tenantId.value) || null)
const activeInstalls = computed(() =>
  installs.value.filter(item => ['INSTALLING', 'UPGRADING', 'UNINSTALLING'].includes(item.status))
)

function suiteName(suiteCode) {
  return catalog.value[suiteCode]?.suiteName || SUITE_BY_CODE[suiteCode]?.suiteName || suiteCode
}

function latestVersion(suiteCode) {
  return catalog.value[suiteCode]?.latestVersion || SUITE_BY_CODE[suiteCode]?.latestVersion || ''
}

function statusTone(status) {
  if (status === 'INSTALLED') {
    return ''
  }
  if (['FAILED', 'UNINSTALLED', 'CANCELLED'].includes(status)) {
    return 'red'
  }
  return 'gray'
}

function describeError(e) {
  const hints = {
    FL110203: '安装实例状态不允许该操作，请刷新后重试',
    FL110601: '套餐未覆盖套件必选单元',
    FL110206: '幂等键冲突，请重新提交',
    FL110501: '安装实例不存在',
    FL110401: '服务令牌/租户上下文缺失'
  }
  const prefix = e.code ? `[${e.code}] ` : ''
  return `${prefix}${e.message}${hints[e.code] ? `（${hints[e.code]}）` : ''}`
}

async function loadTenants() {
  error.value = ''
  try {
    tenants.value = await api.tenants(session.token)
    const preset = String(route.query.tenant || '')
    tenantId.value = tenants.value.some(item => item.tenantId === preset)
      ? preset
      : tenants.value[0]?.tenantId || ''
  } catch (e) {
    error.value = describeError(e)
  }
}

async function loadCatalog() {
  try {
    const page = await api.suites(session.token, { size: 100 })
    catalog.value = (page.items || []).reduce((map, item) => {
      map[item.suiteCode] = item
      return map
    }, {})
  } catch {
    catalog.value = {}
  }
}

async function loadInstalls({ silent = false } = {}) {
  if (!tenantId.value) {
    installs.value = []
    return
  }
  if (!silent) {
    loading.value = true
  }
  error.value = ''
  try {
    const data = await api.suiteInstallations(session.token, tenantId.value)
    const items = Array.isArray(data) ? data : data?.items || []
    installs.value = items.sort((a, b) => new Date(b.startedAt || 0) - new Date(a.startedAt || 0))
    if (detailId.value) {
      await loadDetail(detailId.value, { silent: true })
    }
    syncPolling()
  } catch (e) {
    error.value = describeError(e)
    stopPolling()
  } finally {
    loading.value = false
  }
}

async function loadDetail(installId, { silent = false } = {}) {
  if (!silent) {
    detailLoading.value = true
  }
  try {
    detail.value = await api.suiteInstallation(session.token, tenantId.value, installId)
  } catch (e) {
    if (!silent) {
      error.value = describeError(e)
    }
  } finally {
    detailLoading.value = false
  }
}

function toggleDetail(install) {
  if (detailId.value === install.installId) {
    detailId.value = ''
    detail.value = null
    return
  }
  detailId.value = install.installId
  loadDetail(install.installId)
}

function switchTenant() {
  detailId.value = ''
  detail.value = null
  loadInstalls()
}

function syncPolling() {
  if (activeInstalls.value.length && !pollTimer) {
    pollTimer = setInterval(() => loadInstalls({ silent: true }), 1200)
  } else if (!activeInstalls.value.length && pollTimer) {
    stopPolling()
  }
}

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function openUpgrade(install) {
  dialog.type = 'upgrade'
  dialog.install = install
  dialog.version = latestVersion(install.suiteCode)
  dialog.acknowledged = false
}

function openUninstall(install) {
  dialog.type = 'uninstall'
  dialog.install = install
  dialog.acknowledged = false
}

function openReinstall(install) {
  dialog.type = 'reinstall'
  dialog.install = install
  dialog.version = latestVersion(install.suiteCode) || install.suiteVersion
  dialog.acknowledged = false
}

// 已有租户安装新套件：套件目录来自 /api/admin/suites，版本取目录最新版本
function openInstall() {
  dialog.type = 'install'
  dialog.install = null
  dialog.suiteCode = Object.keys(catalog.value)[0] || ''
  dialog.version = latestVersion(dialog.suiteCode)
  dialog.acknowledged = false
}

function selectSuite(suiteCode) {
  dialog.suiteCode = suiteCode
  dialog.version = latestVersion(suiteCode)
}

function closeDialog() {
  dialog.type = ''
  dialog.install = null
  dialog.version = ''
  dialog.suiteCode = ''
  dialog.acknowledged = false
}

async function submitInstall() {
  if (!dialog.suiteCode || !dialog.version || !tenantId.value) {
    return
  }
  busy.value = 'install'
  error.value = ''
  notice.value = ''
  try {
    await api.installSuite(session.token, tenantId.value, {
      suiteCode: dialog.suiteCode,
      version: dialog.version,
      mode: 'PRODUCTION',
      sampleData: false
    })
    notice.value = `已提交安装 ${suiteName(dialog.suiteCode)} v${dialog.version}，`
      + '完成后该套件来源的单元、应用入口与角色在用户端生效'
    closeDialog()
    detailId.value = ''
    await loadInstalls()
  } catch (e) {
    error.value = describeError(e)
  } finally {
    busy.value = ''
  }
}

async function submitUpgrade() {
  if (!dialog.install || !dialog.version) {
    return
  }
  busy.value = dialog.install.installId
  error.value = ''
  notice.value = ''
  try {
    await api.upgradeSuite(session.token, tenantId.value, dialog.install.installId, {
      version: dialog.version
    })
    notice.value = `已提交升级到 v${dialog.version}，升级按灰度执行，新增单元生效后旧配置保留`
    closeDialog()
    detailId.value = ''
    await loadInstalls()
  } catch (e) {
    error.value = describeError(e)
  } finally {
    busy.value = ''
  }
}

async function submitUninstall() {
  if (!dialog.install || !dialog.acknowledged) {
    return
  }
  busy.value = dialog.install.installId
  error.value = ''
  notice.value = ''
  try {
    await api.uninstallSuite(session.token, tenantId.value, dialog.install.installId)
    notice.value = '卸载已提交：应用入口停用、权益撤销，业务数据保留（默认 90 天保留期）'
    closeDialog()
    detailId.value = ''
    await loadInstalls()
  } catch (e) {
    error.value = describeError(e)
  } finally {
    busy.value = ''
  }
}

async function submitReinstall() {
  if (!dialog.install || !dialog.version) {
    return
  }
  busy.value = dialog.install.installId
  error.value = ''
  notice.value = ''
  try {
    await api.installSuite(session.token, tenantId.value, {
      suiteCode: dialog.install.suiteCode,
      version: dialog.version,
      mode: 'PRODUCTION',
      sampleData: false
    })
    notice.value = `已提交重新安装 v${dialog.version}，完成后该套件来源的应用入口与权益恢复`
    closeDialog()
    detailId.value = ''
    await loadInstalls()
  } catch (e) {
    error.value = describeError(e)
  } finally {
    busy.value = ''
  }
}

async function retry(install) {  busy.value = install.installId
  error.value = ''
  notice.value = ''
  try {
    await api.retryInstallation(session.token, tenantId.value, install.installId)
    notice.value = '已从第一个未完成步骤重试，已完成步骤不会重复执行'
    await loadInstalls()
  } catch (e) {
    error.value = describeError(e)
  } finally {
    busy.value = ''
  }
}

onMounted(async () => {
  await Promise.all([loadTenants(), loadCatalog()])
  await loadInstalls()
})
onBeforeUnmount(stopPolling)
</script>

<template>
  <AdminShell
    title="租户套件管理"
    subtitle="已安装套件、升级与卸载：卸载只停用入口与权益，不删除业务数据；基础套件（含 P0-2/P0-4/P0-8）不可卸载"
  >
    <template #actions>
      <button class="btn primary" type="button" :disabled="!tenantId" @click="openInstall">安装套件</button>
      <button class="btn" type="button" @click="loadInstalls()">刷新</button>
    </template>

    <section class="card">
      <div class="inline-filters">
        <div class="field" style="margin: 0; min-width: 280px;">
          <label>租户</label>
          <select v-model="tenantId" @change="switchTenant">
            <option v-for="tenant in tenants" :key="tenant.tenantId" :value="tenant.tenantId">
              {{ tenant.tenantName }}（{{ tenant.tenantCode }} · {{ tenant.planCode }}）
            </option>
          </select>
        </div>
        <div v-if="selectedTenant" class="tenant-meta">
          <span class="pill" :class="{ gray: selectedTenant.status !== 'ACTIVE' }">{{ selectedTenant.status }}</span>
          <span class="muted">隔离等级 L{{ selectedTenant.isolationLevel }}</span>
          <span class="muted">席位 {{ selectedTenant.seatQuota }}</span>
        </div>
      </div>
    </section>

    <div v-if="error" class="notice-box">{{ error }}</div>
    <div v-if="notice" class="notice-box ok">{{ notice }}</div>

    <section class="card">
      <div class="section-head-row">
        <h2 style="font-size: 16px;">已安装套件（{{ installs.length }}）</h2>
        <span v-if="activeInstalls.length" class="muted" style="font-size: 12px;">
          {{ activeInstalls.length }} 个实例执行中，页面每 1.2s 轮询步骤
        </span>
      </div>

      <div v-if="loading" class="muted">正在加载安装实例…</div>
      <div v-else-if="!installs.length" class="muted">
        该租户尚未安装行业套件；可在
        <router-link :to="{ name: 'suite-provisioning' }" style="color: var(--teal);">租户开通向导</router-link>
        新建租户，或点击右上角「安装套件」直接为本租户安装行业套件。
      </div>

      <table v-else>
        <thead>
          <tr>
            <th>套件</th><th>版本</th><th>状态</th><th>模式</th><th>当前步骤</th><th>开始时间</th><th>操作</th>
          </tr>
        </thead>
        <tbody>
          <template v-for="install in installs" :key="install.installId">
            <tr>
              <td>
                <strong>{{ suiteName(install.suiteCode) }}</strong>
                <div class="muted mono" style="font-size: 11px;">{{ install.suiteCode }} · {{ install.installId }}</div>
              </td>
              <td>v{{ install.suiteVersion }}</td>
              <td><span class="pill" :class="statusTone(install.status)">{{ install.status }}</span></td>
              <td>{{ install.mode }}{{ install.sampleData ? ' · 示例数据' : '' }}</td>
              <td class="mono muted">{{ install.currentStep || '—' }}</td>
              <td class="muted" style="font-size: 12px;">
                {{ install.startedAt?.replace('T', ' ').slice(0, 19) || '—' }}
              </td>
              <td>
                <div class="row-actions">
                  <button class="btn small" type="button" @click="toggleDetail(install)">
                    {{ detailId === install.installId ? '收起' : '步骤' }}
                  </button>
                  <button
                    class="btn small"
                    type="button"
                    :disabled="install.status !== 'INSTALLED' || busy === install.installId"
                    @click="openUpgrade(install)"
                  >
                    升级
                  </button>
                  <button
                    v-if="install.status === 'FAILED'"
                    class="btn small"
                    type="button"
                    :disabled="busy === install.installId"
                    @click="retry(install)"
                  >
                    重试
                  </button>
                  <button
                    class="btn small danger"
                    type="button"
                    :disabled="!['INSTALLED', 'FAILED'].includes(install.status) || busy === install.installId"
                    @click="openUninstall(install)"
                  >
                    卸载
                  </button>
                  <button
                    v-if="['UNINSTALLED', 'CANCELLED', 'FAILED'].includes(install.status)"
                    class="btn small"
                    type="button"
                    :disabled="busy === install.installId"
                    @click="openReinstall(install)"
                  >
                    重新安装
                  </button>
                </div>
              </td>
            </tr>
            <tr v-if="detailId === install.installId" class="detail-row">
              <td colspan="7">
                <div v-if="detailLoading" class="muted">正在加载安装详情…</div>
                <template v-else-if="detail">
                  <div v-if="detail.lastError" class="notice-box">{{ detail.lastError }}</div>
                  <table>
                    <thead><tr><th>步骤</th><th>状态</th><th>尝试</th><th>开始</th><th>结束</th><th>错误</th></tr></thead>
                    <tbody>
                      <tr v-for="step in detail.steps || []" :key="step.stepCode">
                        <td class="mono">{{ step.stepCode }}</td>
                        <td>
                          <span class="pill" :class="{ gray: step.status === 'PENDING', red: step.status === 'FAILED' }">
                            {{ STEP_STATUS_LABELS[step.status] || step.status }}
                          </span>
                        </td>
                        <td>{{ step.attempts }}</td>
                        <td class="muted" style="font-size: 12px;">{{ step.startedAt?.replace('T', ' ').slice(0, 19) || '—' }}</td>
                        <td class="muted" style="font-size: 12px;">{{ step.finishedAt?.replace('T', ' ').slice(0, 19) || '—' }}</td>
                        <td class="muted" style="font-size: 12px;">{{ step.error || '—' }}</td>
                      </tr>
                    </tbody>
                  </table>
                  <div v-if="detail.result" class="result-summary">
                    <div>
                      <span class="muted">单元（{{ (detail.result.units || []).length }}）</span>
                      <div class="chip-wrap">
                        <span v-for="unit in detail.result.units || []" :key="unit" class="chip mono">{{ unit }}</span>
                      </div>
                    </div>
                    <div>
                      <span class="muted">应用入口（{{ (detail.result.appIds || []).length }}）</span>
                      <div class="chip-wrap">
                        <span v-for="appId in detail.result.appIds || []" :key="appId" class="chip mono">{{ appId }}</span>
                      </div>
                    </div>
                    <div>
                      <span class="muted">角色（{{ (detail.result.roles || []).length }}）</span>
                      <div class="chip-wrap">
                        <span v-for="role in detail.result.roles || []" :key="role" class="chip">{{ role }}</span>
                      </div>
                    </div>
                  </div>
                </template>
              </td>
            </tr>
          </template>
        </tbody>
      </table>
    </section>

    <div v-if="dialog.type" class="modal-mask" @click.self="closeDialog">
      <div class="modal-box">
        <h3 style="font-size: 16px; margin-bottom: 10px;">
          {{ dialog.type === 'install' ? '安装行业套件' : dialog.type === 'upgrade' ? '升级套件' : dialog.type === 'reinstall' ? '重新安装套件' : '卸载套件确认' }}
        </h3>
        <p v-if="dialog.type !== 'install'" class="muted" style="font-size: 13px;">
          {{ suiteName(dialog.install?.suiteCode) }}（{{ dialog.install?.suiteCode }}）当前版本
          v{{ dialog.install?.suiteVersion }}
        </p>

        <template v-if="dialog.type === 'install'">
          <div class="field">
            <label>目标套件</label>
            <select v-model="dialog.suiteCode" data-testid="install-suite" @change="selectSuite(dialog.suiteCode)">
              <option v-for="(item, code) in catalog" :key="code" :value="code">
                {{ item.suiteName }}（{{ code }} · v{{ item.latestVersion }}）
              </option>
            </select>
          </div>
          <p class="muted hint">
            为当前租户 {{ selectedTenant?.tenantName }} 安装 {{ suiteName(dialog.suiteCode) }} v{{ dialog.version }}；
            调用 POST /api/admin/tenants/{tenantId}/suite-installations，按套件必选单元写入权益快照并在用户端生成入口。
          </p>
        </template>
        <template v-else-if="dialog.type === 'upgrade'">
          <div class="field">
            <label>目标版本（SemVer，需高于当前版本）</label>
            <input v-model="dialog.version" placeholder="1.1.0" />
          </div>
          <p class="muted hint">
            升级请求调用 POST .../suite-installations/{installId}/upgrade（需 Idempotency-Key）。
            新增单元若不在套餐内需走加购；租户手工覆盖的开关不会被升级覆盖。
          </p>
        </template>

        <template v-else-if="dialog.type === 'reinstall'">
          <div class="field">
            <label>安装版本</label>
            <input v-model="dialog.version" placeholder="1.0.0" />
          </div>
          <p class="muted hint">
            重新安装调用 POST .../suite-installations，按套件定义重建单元、入口与角色，业务数据保留。
          </p>
        </template>

        <template v-else-if="dialog.type === 'uninstall'">
          <ul class="consequence-list">
            <li>应用入口停用：工作台不再展示该套件来源的应用（wb_app_subscription 置 DISABLED）。</li>
            <li>权益撤销：该套件来源的 tenant_entitlement 与功能开关失效，套餐来源不受影响。</li>
            <li>角色停用：该套件创建的租户角色停用，仍被绑定的角色置 ORPHANED 并告警。</li>
            <li>计费：加购单元下期停止计费，当期仍计费；非加购单元不影响订阅。</li>
            <li>业务数据保留：按合同默认保留 90 天，物理删除走独立的租户注销流程。</li>
          </ul>
          <label class="check-line">
            <input v-model="dialog.acknowledged" type="checkbox" />
            我已确认上述影响，并已知悉业务数据不会随卸载删除
          </label>
        </template>

        <div class="wizard-actions" style="margin-top: 16px;">
          <button class="btn" type="button" @click="closeDialog">取消</button>
          <button
            v-if="dialog.type === 'install'"
            class="btn primary"
            type="button"
            :disabled="!dialog.suiteCode || !dialog.version || busy === 'install'"
            data-testid="submit-install"
            @click="submitInstall"
          >
            {{ busy === 'install' ? '提交中…' : '提交安装' }}
          </button>
          <button
            v-else-if="dialog.type === 'upgrade'"
            class="btn primary"
            type="button"
            :disabled="!dialog.version || busy === dialog.install?.installId"
            @click="submitUpgrade"
          >
            提交升级
          </button>
          <button
            v-else-if="dialog.type === 'reinstall'"
            class="btn primary"
            type="button"
            :disabled="!dialog.version || busy === dialog.install?.installId"
            @click="submitReinstall"
          >
            提交安装
          </button>
          <button
            v-else
            class="btn danger"
            type="button"
            :disabled="!dialog.acknowledged || busy === dialog.install?.installId"
            @click="submitUninstall"
          >
            确认卸载
          </button>
        </div>
      </div>
    </div>
  </AdminShell>
</template>
