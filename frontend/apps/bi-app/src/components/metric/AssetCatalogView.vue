<script setup>
import { computed, inject, onMounted, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import { ASSET_TYPES } from '../../constants'
import { formatDateTime, formatNumber, formatPercent } from '../../format'

const props = defineProps({
  refreshToken: { type: Number, default: 0 }
})

const { client } = inject('bi')

const items = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const type = ref('ALL')

const stats = computed(() => ({
  active: items.value.filter(item => item.status === 'ACTIVE').length,
  sensitive: items.value.filter(item => item.sensitivity === 'L4' || item.sensitivity === 'L3').length,
  avgQuality: items.value.length
    ? (items.value.reduce((sum, item) => sum + (Number(item.qualityScore) || 0), 0) / items.value.length).toFixed(1)
    : '—'
}))

const TYPE_LABELS = { TABLE: '数据表', VIEW: '视图', API: '接口', FILE: '文件' }

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.assets({
      keyword: keyword.value.trim(),
      type: type.value,
      page: 1,
      size: 100
    })
    items.value = data.items || []
    total.value = data.total || 0
  } catch (e) {
    error.value = e.message || '数据资产加载失败'
  } finally {
    loading.value = false
  }
}

function reset() {
  keyword.value = ''
  type.value = 'ALL'
  load()
}

watch(() => props.refreshToken, load)
onMounted(load)
</script>

<template>
  <section class="bi-asset-catalog">
    <div class="bi-stat-row">
      <div class="bi-panel bi-stat">
        <span>资产总数</span>
        <strong class="bi-num">{{ total || items.length }}</strong>
        <em>覆盖交易、财务、供应链、人力与客户域</em>
      </div>
      <div class="bi-panel bi-stat">
        <span>在用资产</span>
        <strong class="bi-num">{{ stats.active }}</strong>
        <em>状态为 ACTIVE 的数据资产</em>
      </div>
      <div class="bi-panel bi-stat">
        <span>敏感级别 L3+</span>
        <strong class="bi-num">{{ stats.sensitive }}</strong>
        <em>需按等保三级要求授权访问</em>
      </div>
      <div class="bi-panel bi-stat">
        <span>平均质量分</span>
        <strong class="bi-num">{{ stats.avgQuality }}</strong>
        <em>质量规则校验通过率均值</em>
      </div>
    </div>

    <div class="bi-toolbar bi-panel">
      <div class="bi-search">
        <input
          v-model="keyword"
          type="search"
          placeholder="搜索资产名称、业务域或负责人"
          aria-label="搜索数据资产"
          @keyup.enter="load"
        />
        <button class="bi-btn primary" type="button" @click="load">搜索</button>
      </div>
      <div class="bi-toolbar-filters">
        <label class="bi-field">
          <span>资产类型</span>
          <select v-model="type" @change="load">
            <option v-for="item in ASSET_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button class="bi-btn ghost" type="button" @click="reset">重置</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载数据资产目录…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="数据资产加载失败"
      :description="error"
      @retry="load"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有匹配的数据资产"
      description="尝试更换关键词或资产类型；新资产需经数据治理登记后进入目录。"
    >
      <template #action>
        <button class="bi-btn" type="button" @click="reset">清空筛选</button>
      </template>
    </StatusState>

    <div v-else class="bi-panel">
      <div class="bi-table-wrap">
        <table class="bi-table">
          <thead>
            <tr>
              <th>资产</th>
              <th>类型</th>
              <th>业务域</th>
              <th>负责人</th>
              <th>规模</th>
              <th>敏感级别</th>
              <th>质量分</th>
              <th>状态</th>
              <th>更新时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <strong class="bi-cell-title">{{ item.name }}</strong>
                <span class="bi-cell-sub">{{ item.label }} · {{ item.description }}</span>
              </td>
              <td><span class="bi-badge is-quiet">{{ TYPE_LABELS[item.type] || item.type }}</span></td>
              <td>{{ item.domain }}</td>
              <td>{{ item.owner }}</td>
              <td class="bi-num">
                {{ item.rows === null ? item.size : `${formatNumber(item.rows)} 行` }}
                <span class="bi-cell-sub">{{ item.size }}</span>
              </td>
              <td>
                <span class="bi-badge" :class="item.sensitivity === 'L4' ? 'is-danger' : item.sensitivity === 'L3' ? 'is-warn' : 'is-quiet'">
                  {{ item.sensitivity }}
                </span>
              </td>
              <td class="bi-num">{{ formatPercent(item.qualityScore) }}</td>
              <td>
                <span class="bi-badge" :class="item.status === 'ACTIVE' ? 'is-ok' : 'is-quiet'">
                  {{ item.status === 'ACTIVE' ? '在用' : '已下线' }}
                </span>
              </td>
              <td class="bi-num">{{ formatDateTime(item.updatedAt) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </section>
</template>
