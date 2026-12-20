<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { session } from '../store'
import { refreshSummary } from '../workbench-store'
import AppShell from '../components/AppShell.vue'
import StatusState from '../components/StatusState.vue'
import AppTile from '../components/AppTile.vue'
import { formatRelative } from '../format'
import { normalizeAppManifest, expandAppEntries, appendBiEntries, appendAiEntries, appendOacEntries, appendMomEntries } from '../constants'

const router = useRouter()

const keywordInput = ref('')
const keyword = ref('')
const subscribed = ref([])
const available = ref([])
const recent = ref([])
const loading = ref(true)
const error = ref('')
const busyId = ref('')
const notice = ref('')
let noticeTimer = null
let searchTimer = null

const hasResult = computed(() => subscribed.value.length + available.value.length > 0)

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
    const data = await api.apps(session.token, { keyword: keyword.value })
    const normalizedSubscribed = (data.subscribed || []).map(normalizeAppManifest)
    const normalizedAvailable = (data.available || []).map(normalizeAppManifest)
    // 前端接管的应用（如固定资产）即使后端仍为未订阅占位，也提升为已订阅可启动入口
    const promoted = normalizedAvailable.filter(
      app => app.subscription === 'SUBSCRIBED'
        && !normalizedSubscribed.some(item => item.appId === app.appId)
    )
    subscribed.value = appendMomEntries(
      appendOacEntries(
        appendAiEntries(
          appendBiEntries(expandAppEntries([...normalizedSubscribed, ...promoted]), keyword.value),
          keyword.value
        ),
        keyword.value
      ),
      keyword.value
    )
    available.value = normalizedAvailable.filter(app => app.subscription !== 'SUBSCRIBED')
    recent.value = keyword.value ? [] : (data.recent || []).map(normalizeAppManifest)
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
    :subtitle="`已订阅 ${subscribed.length} 个应用，另有 ${available.length} 个可开通；应用入口由租户订阅与角色权限共同决定`"
  >
    <template #actions>
      <button class="btn" type="button" @click="load">刷新</button>
    </template>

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
          <span class="muted">费用报销、组织人事、考勤与排班、招聘与人才、绩效与目标、财务会计、应收与收入、应付与结算、全面预算、税务与发票、固定资产、合同全生命周期、薪酬与个税、协同办公（含档案管理与知识库）、供应链、客户域、项目域、数据域、智能域与制造域已可启动，其余应用按产品矩阵逐步上线</span>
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
