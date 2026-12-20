<script setup>
import { inject, onMounted, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import { METRIC_DOMAINS, METRIC_STATUSES } from '../../constants'
import { formatDateTime, formatPercent } from '../../format'

const props = defineProps({
  refreshToken: { type: Number, default: 0 }
})

const emit = defineEmits(['open'])

const { client } = inject('bi')

const items = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const domain = ref('ALL')
const status = ref('ALL')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.metrics({
      keyword: keyword.value.trim(),
      domain: domain.value,
      status: status.value,
      page: 1,
      size: 100
    })
    items.value = data.items || []
    total.value = data.total || 0
  } catch (e) {
    error.value = e.message || '指标目录加载失败'
  } finally {
    loading.value = false
  }
}

function reset() {
  keyword.value = ''
  domain.value = 'ALL'
  status.value = 'ALL'
  load()
}

function statusTone(item) {
  if (item.status === 'ACTIVE' || item.status === 'CERTIFIED') {
    return 'is-ok'
  }
  if (item.status === 'DEPRECATED') {
    return 'is-danger'
  }
  return 'is-warn'
}

function statusLabel(item) {
  return {
    ACTIVE: '在用',
    CERTIFIED: '在用',
    DRAFT: '草稿',
    DEPRECATED: '已下线'
  }[item.status] || item.status
}

watch(() => props.refreshToken, load)
onMounted(load)
</script>

<template>
  <section class="bi-metric-catalog">
    <div class="bi-toolbar bi-panel">
      <div class="bi-search">
        <input
          v-model="keyword"
          type="search"
          placeholder="搜索指标名称、编码、英文名或负责人"
          aria-label="搜索指标"
          @keyup.enter="load"
        />
        <button class="bi-btn primary" type="button" @click="load">搜索</button>
      </div>
      <div class="bi-toolbar-filters">
        <label class="bi-field">
          <span>主题域</span>
          <select v-model="domain" @change="load">
            <option v-for="item in METRIC_DOMAINS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="bi-field">
          <span>状态</span>
          <select v-model="status" @change="load">
            <option v-for="item in METRIC_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button class="bi-btn ghost" type="button" @click="reset">重置</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载指标目录…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="指标目录加载失败"
      :description="error"
      @retry="load"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有匹配的指标"
      description="尝试更换关键词或主题域；指标由数据治理专员统一认证后发布。"
    >
      <template #action>
        <button class="bi-btn" type="button" @click="reset">清空筛选</button>
      </template>
    </StatusState>

    <div v-else class="bi-panel">
      <div class="bi-list-meta">
        <span>共 <strong class="bi-num">{{ total || items.length }}</strong> 个指标</span>
        <span class="bi-muted">口径、版本与负责人由指标治理流程维护，点击行查看详情与血缘</span>
      </div>
      <div class="bi-table-wrap">
        <table class="bi-table is-clickable">
          <thead>
            <tr>
              <th>指标</th>
              <th>主题域</th>
              <th>类型</th>
              <th>负责人</th>
              <th>版本</th>
              <th>质量分</th>
              <th>状态</th>
              <th>更新时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id" tabindex="0" @click="emit('open', item)" @keyup.enter="emit('open', item)">
              <td>
                <strong class="bi-cell-title">{{ item.name }}</strong>
                <span class="bi-cell-sub bi-num">{{ item.code }} · {{ item.english }}</span>
              </td>
              <td>{{ item.domain }}</td>
              <td>
                <span class="bi-badge is-quiet">{{ item.type === 'DERIVED' ? '派生指标' : '原子指标' }}</span>
              </td>
              <td>
                {{ item.owner }}
                <span class="bi-cell-sub">{{ item.ownerDept }}</span>
              </td>
              <td class="bi-num">{{ item.version }}</td>
              <td class="bi-num">{{ formatPercent(item.qualityScore) }}</td>
              <td><span class="bi-badge" :class="statusTone(item)">{{ statusLabel(item) }}</span></td>
              <td class="bi-num">{{ formatDateTime(item.updatedAt) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </section>
</template>
