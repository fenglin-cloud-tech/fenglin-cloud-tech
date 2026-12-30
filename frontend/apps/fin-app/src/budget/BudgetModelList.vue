<script setup>
import { computed, onMounted, ref } from 'vue'
import BudgetModelDetail from './BudgetModelDetail.vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { BUDGET_MODEL_STATUSES, budgetModelStatusMeta, budgetVersionStatusMeta, percentText } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ keyword: '', status: 'ALL' })
const selectedId = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.budgetModels(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '预算模型加载失败' }
  }
}

function search() {
  filters.value.keyword = filters.value.keyword.trim()
  load()
}

function reset() {
  filters.value = { keyword: '', status: 'ALL' }
  load()
}

function openDetail(id) {
  selectedId.value = id
}

function backToList() {
  selectedId.value = ''
  load()
}

function onDetailChanged(message) {
  if (message) {
    showToast(message)
  }
  load()
  emit('changed', message)
}

onMounted(load)
</script>

<template>
  <div class="fin-party-list">
    <BudgetModelDetail
      v-if="selectedId"
      :client="client"
      :model-id="selectedId"
      :can-write="canWrite"
      :can-approve="canApprove"
      :user-name="userName"
      @back="backToList"
      @changed="onDetailChanged"
    />

    <template v-else>
      <section class="fin-card fin-toolbar">
        <div class="fin-filter-grid fin-voucher-filter">
          <label class="fin-field">
            <span>关键词</span>
            <input v-model="filters.keyword" type="search" placeholder="模型编码 / 名称 / 范围 / 负责人" aria-label="搜索预算模型" @keyup.enter="search" />
          </label>
          <label class="fin-field">
            <span>模型状态</span>
            <select v-model="filters.status" aria-label="按模型状态筛选">
              <option value="ALL">全部状态</option>
              <option v-for="item in BUDGET_MODEL_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <div class="fin-filter-actions">
            <button class="fin-btn primary" type="button" @click="search">查询</button>
            <button class="fin-btn" type="button" @click="reset">重置</button>
          </div>
        </div>
        <div class="fin-toolbar-foot">
          <div class="fin-toolbar-note fin-muted">
            共 <b>{{ list.summary.modelCount || 0 }}</b> 个模型 · <b>{{ list.summary.versionCount || 0 }}</b> 个版本 · 待审批 <b>{{ list.summary.pendingApproval || 0 }}</b> 版
          </div>
          <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可编制预算版本' : '只读（缺少 fin:budget:write）' }}
          </span>
        </div>
      </section>

      <section class="fin-card fin-list-card">
        <StatusState v-if="list.loading" state="loading" title="正在加载预算模型…" />
        <StatusState v-else-if="list.error" state="error" title="预算模型加载失败" :description="list.error" @retry="load" />
        <StatusState
          v-else-if="!hasItems"
          state="empty"
          title="没有符合条件的预算模型"
          description="调整筛选条件，或联系财务管理员创建预算模型。"
        />

        <div v-else class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>模型</th>
                <th>年度 / 范围</th>
                <th>负责人</th>
                <th>当前版本</th>
                <th class="right">预算总额</th>
                <th class="right">执行率</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in list.items" :key="item.id">
                <td>
                  <span class="fin-cell-main">{{ item.name }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.code }}</span>
                </td>
                <td>
                  <span class="fin-cell-main">{{ item.year }} 年</span>
                  <span class="fin-cell-sub fin-muted">{{ item.scope }}</span>
                </td>
                <td>{{ item.owner }}</td>
                <td>
                  <span class="fin-cell-main">{{ item.currentVersionNo || '—' }}</span>
                  <span class="fin-cell-sub fin-muted">{{ budgetVersionStatusMeta(item.currentStatus).label }} · {{ item.versionCount }} 个版本</span>
                </td>
                <td class="right fin-num">{{ money(item.totals?.budget) }}</td>
                <td class="right fin-num">{{ percentText(item.totals?.rate) }}</td>
                <td>
                  <StatusBadge :label="budgetModelStatusMeta(item.status).label" :tone="budgetModelStatusMeta(item.status).tone" />
                </td>
                <td class="right">
                  <button class="fin-btn small" type="button" @click="openDetail(item.id)">查看版本</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
