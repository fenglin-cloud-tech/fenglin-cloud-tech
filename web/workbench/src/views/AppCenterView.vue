<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import { session } from '../store'
import { workbench, refreshSummary, refreshEntitlements } from '../workbench-store'
import AppShell from '../components/AppShell.vue'
import StatusState from '../components/StatusState.vue'
import AppTile from '../components/AppTile.vue'
import { formatRelative } from '../format'
import { normalizeAppManifest, expandAppEntries, appendBiEntries, appendAiEntries, appendOacEntries, appendMomEntries } from '../constants'
import { partitionAppsByUnits, entitlementUnits } from '../suite/derive'

const router = useRouter()
const route = useRoute()
const blockedNotice = computed(() => {
  const blocked = String(route.query.blocked || '')
  return blocked
    ? `「${blocked}」所属业务单元未安装或已卸载，已拦截直达访问；请先在应用中心确认可用入口。`
    : ''
})

const keywordInput = ref('')
const keyword = ref('')
const subscribed = ref([])
const available = ref([])
const recent = ref([])
const hiddenCount = ref(0)
const loading = ref(true)
const error = ref('')
const busyId = ref('')
const notice = ref('')
let noticeTimer = null
let searchTimer = null

const hasResult = computed(() => subscribed.value.length + available.value.length > 0)
const installedUnitCodes = computed(() => entitlementUnits(workbench.entitlements) || [])
const snapshotReady = computed(() => entitlementUnits(workbench.entitlements) !== null)
const subtitle = computed(() => {
  const base = `已订阅 ${subscribed.value.length} 个应用，另有 ${available.value.length} 个可开通；应用入口由租户订阅与角色权限共同决定`
  if (!snapshotReady.value) {
    return base
  }
  if (!installedUnitCodes.value.length) {
    return `${base}；当前租户未安装任何业务单元，应用入口已全部隐藏（${hiddenCount.value} 个）`
  }
  return `${base}；当前租户已安装 ${installedUnitCodes.value.length} 个业务单元，未安装单元的入口已隐藏（${hiddenCount.value} 个）`
})

function showNotice(text) {
  notice.value = text
  clearTimeout(noticeTimer)
  noticeTimer = setTimeout(() => {
    notice.value = ''
  }, 3600)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [data] = await Promise.all([
      api.apps(session.token, { keyword: keyword.value }),
      // 权益快照失败时返回 null，应用清单按原样展示（不伪造单元）
      refreshEntitlements()
    ])
    // 权益快照不可用（或从未计算）时为 null，保持原清单；已计算时按 units 裁剪
    const units = entitlementUnits(workbench.entitlements)
    const normalizedSubscribed = (data.subscribed || []).map(normalizeAppManifest)
    const normalizedAvailable = (data.available || []).map(normalizeAppManifest)
    // 前端接管的应用（如固定资产）即使后端仍为未订阅占位，也提升为已订阅可启动入口
    const promoted = normalizedAvailable.filter(
      app => app.subscription === 'SUBSCRIBED'
        && !normalizedSubscribed.some(item => item.appId === app.appId)
    )
    const expanded = appendMomEntries(
      appendOacEntries(
        appendAiEntries(
          appendBiEntries(expandAppEntries([...normalizedSubscribed, ...promoted]), keyword.value),
          keyword.value
        ),
        keyword.value
      ),
      keyword.value
    )
    // 按已安装单元裁剪：未安装单元的入口不展示
    const subscribedPartition = partitionAppsByUnits(expanded, units)
    const availablePartition = partitionAppsByUnits(
      normalizedAvailable.filter(app => app.subscription !== 'SUBSCRIBED'),
      units
    )
    const recentPartition = partitionAppsByUnits(
      keyword.value ? [] : (data.recent || []).map(normalizeAppManifest),
      units
    )
    subscribed.value = subscribedPartition.visible
    available.value = availablePartition.visible
    recent.value = recentPartition.visible
    hiddenCount.value = subscribedPartition.hidden.length
      + availablePartition.hidden.length
      + recentPartition.hidden.length
  } catch (e) {
    error.value = e.message || '应用列表加载失败'
  } finally {
    loading.value = false
  }
}

watch(keywordInput, value => {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    keyword.value = value.trim()
    load()
  }, 280)
})

function resetSearch() {
  keywordInput.value = ''
  keyword.value = ''
  load()
}

async function launch(app) {
  if (!app.entryPath) {
    return
  }
  try {
    await api.launchApp(session.token, app.appId)
  } catch {
    // 记录启动埋点失败不阻断应用打开
  }
  router.push(app.entryPath)
}

async function subscribe(app) {
  if (busyId.value) {
    return
  }
  busyId.value = app.appId
  try {
    await api.subscribeApp(session.token, app.appId)
    await load()
    refreshSummary({ silent: true }).catch(() => {})
    showNotice(`已订阅「${app.name}」，平台完成开通配置后即可在工作台启动`)
  } catch (e) {
    error.value = e.message || '订阅失败，请稍后重试'
  } finally {
    busyId.value = ''
  }
}

onMounted(load)
</script>

<template>
  <AppShell
    active="apps"
    title="应用中心"
    :subtitle="subtitle"
  >
    <template #actions>
      <button class="btn" type="button" @click="load">刷新</button>
    </template>

    <div v-if="blockedNotice" class="notice-bar">
      <span class="notice-tag">已拦截</span>
      <span>{{ blockedNotice }}</span>
      <button class="btn small" type="button" @click="router.replace({ name: 'apps' })">知道了</button>
    </div>

    <section class="toolbar card">
      <div class="app-search">
        <input
          v-model="keywordInput"
          type="search"
          placeholder="搜索应用名称、品牌或业务域，如「费用」「人力」"
          aria-label="搜索应用"
        />
        <button v-if="keyword" class="btn small" type="button" @click="resetSearch">清空</button>
      </div>
      <div v-if="recent.length" class="recent-strip">
        <span class="muted recent-label">最近使用</span>
        <button
          v-for="app in recent"
          :key="app.appId"
          type="button"
          class="recent-chip"
          @click="launch(app)"
        >
          <span class="recent-initial">{{ app.brand.replace('丰麟云', '').charAt(0) }}</span>
          {{ app.name }}
          <span class="muted">{{ formatRelative(app.lastUsedAt) }}</span>
        </button>
      </div>
    </section>

    <StatusState v-if="loading" state="loading" title="正在加载应用清单…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="应用清单加载失败"
      :description="error"
      @retry="load"
    />
    <StatusState
      v-else-if="!hasResult"
      state="empty"
      title="没有匹配的应用"
      description="尝试更换关键词，或清空搜索查看全部已订阅应用。"
    >
      <template #action>
        <button class="btn" type="button" @click="resetSearch">清空搜索</button>
      </template>
    </StatusState>

    <template v-else>
      <section v-if="subscribed.length" class="app-section">
        <div class="section-head">
          <h2>已订阅应用</h2>
          <span class="muted">
            <template v-if="installedUnitCodes.length">
              按已安装 {{ installedUnitCodes.length }} 个单元渲染，未安装单元的 {{ hiddenCount }} 个入口已隐藏
            </template>
            <template v-else-if="snapshotReady">
              当前租户未安装业务单元，应用入口已全部隐藏
            </template>
            <template v-else>
              应用入口由租户订阅与角色权限共同决定；权益快照接入后将按已安装单元裁剪
            </template>
          </span>
        </div>
        <div class="app-grid">
          <AppTile
            v-for="app in subscribed"
            :key="app.appId"
            :app="app"
            :busy="busyId === app.appId"
            @launch="launch"
            @subscribe="subscribe"
          />
        </div>
      </section>

      <section v-if="available.length" class="app-section">
        <div class="section-head">
          <h2>可开通应用</h2>
          <span class="muted">订阅申请为 mock 演示，接入计费与开通流程后由租户管理员审批</span>
        </div>
        <div class="app-grid">
          <AppTile
            v-for="app in available"
            :key="app.appId"
            :app="app"
            :busy="busyId === app.appId"
            @launch="launch"
            @subscribe="subscribe"
          />
        </div>
      </section>
    </template>

    <div v-if="notice" class="toast" role="status" aria-live="polite">{{ notice }}</div>
  </AppShell>
</template>
