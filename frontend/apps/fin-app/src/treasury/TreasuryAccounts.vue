<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { treasuryAccountStatusMeta, treasuryAccountTypeMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ keyword: '' })

const hasItems = computed(() => list.value.items.length > 0)

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.treasuryAccounts(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '银行账户加载失败' }
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { keyword: '' }
  load()
}

onMounted(load)
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>账户搜索</span>
          <input v-model="filters.keyword" type="text" placeholder="账户号 / 开户行 / 法人主体" aria-label="搜索银行账户" @keyup.enter="search" />
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          正常账户 <b>{{ list.summary.active || 0 }}</b> · 冻结 <b class="fin-danger-text">{{ list.summary.frozen || 0 }}</b> · 余额合计 <b>{{ money(list.summary.balance) }}</b> · 可用 <b>{{ money(list.summary.available) }}</b>
        </div>
        <span class="fin-badge tone-info">开户与销户由财务共享中心办理</span>
      </div>
      <p class="fin-perm-hint">
        银行账户为只读主数据：开户、变更与销户需经财务共享中心审批，本页仅供资金监控与银企余额查询。
      </p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载银行账户…" />
      <StatusState v-else-if="list.error" state="error" title="银行账户加载失败" :description="list.error" @retry="load" />
      <StatusState v-else-if="!hasItems" state="empty" title="没有符合条件的银行账户" description="调整搜索关键词后重试。" />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>账户 / 开户行</th>
              <th>账户类型</th>
              <th>法人主体</th>
              <th class="right">余额</th>
              <th class="right">可用 / 冻结</th>
              <th>状态</th>
              <th>最近同步</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.bank }} {{ item.accountNo }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.branch }}<template v-if="item.isMain"> · 主账户</template></span>
              </td>
              <td>{{ treasuryAccountTypeMeta(item.type).label }}</td>
              <td>{{ item.entity }}</td>
              <td class="right fin-num">{{ item.currency }} {{ money(item.balance) }}</td>
              <td class="right fin-num">
                {{ money(item.available) }}
                <span v-if="item.frozen" class="fin-cell-sub fin-danger-text">冻结 {{ money(item.frozen) }}</span>
              </td>
              <td>
                <StatusBadge
                  :label="treasuryAccountStatusMeta(item.status).label"
                  :tone="treasuryAccountStatusMeta(item.status).tone"
                />
              </td>
              <td class="fin-muted">{{ item.lastSyncAt || '—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>
