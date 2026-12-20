<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import { session } from '../store'
import AppShell from '../components/AppShell.vue'
import StatusState from '../components/StatusState.vue'
import { formatDateTime } from '../format'
import {
  PERMISSION_LAYERS,
  SEARCH_SORTS,
  buildSearchQuery,
  groupHits,
  mergeFacetApps,
  mergeFacetTypes,
  resolveHitUrl,
  safeHighlight,
  searchScopeNotice,
  totalOf
} from '../search/query'

const route = useRoute()
const router = useRouter()

const keyword = ref(String(route.query.q || ''))
const draft = ref(keyword.value)
const selectedTypes = ref(
  String(route.query.types || '')
    .split(',')
    .map(item => item.trim())
    .filter(Boolean)
)
const selectedApp = ref(String(route.query.appId || ''))
const sort = ref(String(route.query.sort || 'RELEVANCE'))
const page = ref(1)
const size = 20

const result = ref(null)
const facets = ref(null)
const loading = ref(false)
const facetLoading = ref(false)
const error = ref('')
const expanded = reactive({})

const typeFacets = computed(() => mergeFacetTypes(facets.value))
const appFacets = computed(() => mergeFacetApps(facets.value))
const groups = computed(() => groupHits(result.value?.items, 5))
const total = computed(() => totalOf(result.value))
const scopeNotice = computed(() => searchScopeNotice(result.value))
const totalPages = computed(() => {
  const value = result.value?.page?.total ?? total.value
  return Math.max(1, Math.ceil(value / (result.value?.page?.size || size)))
})

async function runSearch() {
  const q = keyword.value.trim()
  if (!q) {
    result.value = null
    return
  }
  loading.value = true
  error.value = ''
  Object.keys(expanded).forEach(key => delete expanded[key])
  try {
    const params = buildSearchQuery({
      q,
      types: selectedTypes.value,
      appId: selectedApp.value,
      sort: sort.value,
      page: page.value,
      size
    })
    result.value = await api.search(session.token, params)
  } catch (e) {
    result.value = null
    error.value = e.code === 'FL150103'
      ? '结果过深（超过前 1000 条），请缩小关键词或补充筛选条件。'
      : e.message || '搜索失败'
  } finally {
    loading.value = false
  }
  runFacets()
}

async function runFacets() {
  if (!keyword.value.trim()) {
    return
  }
  facetLoading.value = true
  try {
    facets.value = await api.searchFacets(session.token, {
      q: keyword.value.trim(),
      types: selectedTypes.value.join(',') || undefined,
      facetFields: 'type,appId'
    })
  } catch {
    // 聚合是增强信息，失败不影响结果列表
    facets.value = null
  } finally {
    facetLoading.value = false
  }
}

function syncRoute() {
  router.push({
    name: 'search',
    query: {
      q: keyword.value.trim(),
      ...(selectedTypes.value.length ? { types: selectedTypes.value.join(',') } : {}),
      ...(selectedApp.value ? { appId: selectedApp.value } : {}),
      ...(sort.value !== 'RELEVANCE' ? { sort: sort.value } : {})
    }
  })
}

function submit() {
  keyword.value = draft.value.trim()
  if (!keyword.value) {
    return
  }
  page.value = 1
  syncRoute()
}

function toggleType(value) {
  const index = selectedTypes.value.indexOf(value)
  if (index >= 0) {
    selectedTypes.value.splice(index, 1)
  } else {
    selectedTypes.value.push(value)
  }
  page.value = 1
  syncRoute()
}

function pickApp(value) {
  selectedApp.value = selectedApp.value === value ? '' : value
  page.value = 1
  syncRoute()
}

function changeSort() {
  page.value = 1
  syncRoute()
}

function goPage(next) {
  page.value = Math.min(Math.max(1, next), totalPages.value)
  runSearch()
}

function toggleGroup(groupKey) {
  expanded[groupKey] = !expanded[groupKey]
}

function retry() {
  runSearch()
}

watch(
  () => route.query,
  query => {
    keyword.value = String(query.q || '')
    draft.value = keyword.value
    selectedTypes.value = String(query.types || '')
      .split(',')
      .map(item => item.trim())
      .filter(Boolean)
    selectedApp.value = String(query.appId || '')
    sort.value = String(query.sort || 'RELEVANCE')
    page.value = 1
    runSearch()
  }
)

onMounted(runSearch)
</script>

<template>
  <AppShell
    active="search"
    title="全局搜索"
    :subtitle="
      keyword
        ? `“${keyword}” 共命中 ${total} 条，结果已按租户、单元、数据范围与权限码四层过滤`
        : '一个搜索框检索全部已订阅业务单元的主数据与单据'
    "
  >
    <template #actions>
      <button class="btn" type="button" :disabled="!keyword" @click="runSearch">重新检索</button>
    </template>

    <section class="card search-box-card">
      <form class="search-form" @submit.prevent="submit">
        <input v-model="draft" type="search" placeholder="输入关键词、单号或客户名，支持拼音首字母" aria-label="搜索关键词" />
        <button class="btn primary" type="submit">搜索</button>
      </form>
      <div class="search-form-row">
        <label class="field compact-field">
          <span>排序</span>
          <select v-model="sort" @change="changeSort">
            <option v-for="item in SEARCH_SORTS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <span v-if="result?.took !== undefined" class="muted">服务端耗时 {{ result.took }} ms</span>
        <span v-if="facetLoading" class="muted">聚合加载中…</span>
      </div>
    </section>

    <section class="card permission-card">
      <div class="section-head">
        <h2>权限范围</h2>
        <span class="pill tone-info">四层过滤，服务端强制</span>
      </div>
      <ul class="permission-layers">
        <li v-for="layer in PERMISSION_LAYERS" :key="layer">{{ layer }}</li>
      </ul>
      <p class="muted">
        未授权对象不会出现在结果中，也不提供“申请权限”入口，避免越权探测；如需扩大可见范围，请联系管理员调整角色或数据范围。
      </p>
    </section>

    <div v-if="scopeNotice" class="alert warn">{{ scopeNotice }}</div>

    <StatusState v-if="loading" state="loading" title="正在检索…" />
    <StatusState v-else-if="error" state="error" title="搜索失败" :description="error" @retry="retry" />
    <StatusState
      v-else-if="keyword && !total"
      state="empty"
      title="没有匹配结果"
      description="可能关键词过长、筛选条件过窄，或该对象不在你的权限范围内。"
    >
      <template #action>
        <button class="btn" type="button" @click="selectedTypes = []; selectedApp = ''; syncRoute()">
          清空筛选
        </button>
      </template>
    </StatusState>

    <div v-else-if="keyword" class="search-layout">
      <aside class="card search-side">
        <h2>按类型</h2>
        <div v-if="!typeFacets.length" class="muted">暂无聚合计数</div>
        <div v-else class="facet-list">
          <button
            v-for="item in typeFacets"
            :key="item.value"
            type="button"
            class="facet-item"
            :class="{ active: selectedTypes.includes(item.value) }"
            @click="toggleType(item.value)"
          >
            <span class="mono">{{ item.value }}</span>
            <span class="facet-count">{{ item.count }}</span>
          </button>
        </div>

        <h2 style="margin-top: 18px;">按应用</h2>
        <div v-if="!appFacets.length" class="muted">暂无聚合计数</div>
        <div v-else class="facet-list">
          <button
            v-for="item in appFacets"
            :key="item.value"
            type="button"
            class="facet-item"
            :class="{ active: selectedApp === item.value }"
            @click="pickApp(item.value)"
          >
            <span>{{ item.value }}</span>
            <span class="facet-count">{{ item.count }}</span>
          </button>
        </div>
        <button
          v-if="selectedTypes.length || selectedApp"
          class="btn small"
          type="button"
          style="margin-top: 14px;"
          @click="selectedTypes = []; selectedApp = ''; syncRoute()"
        >
          清空筛选
        </button>
      </aside>

      <section class="search-main">
        <div class="section-head">
          <h2>搜索结果</h2>
          <span class="muted">按应用分组 · 默认每应用 5 条</span>
        </div>

        <div v-for="group in groups" :key="group.key" class="card hit-group">
          <div class="hit-group-head">
            <div>
              <strong>{{ group.appName }}</strong>
              <span class="mono muted">{{ group.appId || 'unknown' }}</span>
            </div>
            <span class="muted">{{ group.total }} 条</span>
          </div>

          <a
            v-for="hit in expanded[group.key] ? group.items : group.visible"
            :key="`${hit.type}:${hit.docId}`"
            class="hit-card"
            :href="resolveHitUrl(hit)"
          >
            <div class="hit-head">
              <span class="hit-title" v-html="safeHighlight(hit.titleHighlight || hit.title)"></span>
              <span v-if="hit.status" class="pill tone-gray">{{ hit.status }}</span>
            </div>
            <p v-if="hit.summary" class="muted hit-summary">{{ hit.summary }}</p>
            <div class="hit-meta">
              <span class="mono">{{ hit.type }}</span>
              <span v-if="hit.ownerId" class="muted">负责人 {{ hit.ownerId }}</span>
              <span v-if="hit.updatedAt" class="muted">{{ formatDateTime(hit.updatedAt) }}</span>
              <span v-for="badge in hit.badges || []" :key="badge" class="chip">{{ badge }}</span>
            </div>
          </a>

          <button v-if="group.truncated" class="btn small" type="button" @click="toggleGroup(group.key)">
            {{ expanded[group.key] ? '收起' : `查看全部 ${group.total} 条` }}
          </button>
        </div>

        <div v-if="totalPages > 1" class="pager">
          <button class="btn small" type="button" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
          <span class="muted">第 {{ page }} / {{ totalPages }} 页</span>
          <button class="btn small" type="button" :disabled="page >= totalPages" @click="goPage(page + 1)">下一页</button>
        </div>
      </section>
    </div>
  </AppShell>
</template>
