<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref(null)
const loading = ref(true)
const error = ref('')

const groups = computed(() => data.value?.groups || [])
const items = computed(() => data.value?.items || [])
const summary = computed(() => data.value?.summary || {})

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.treasurySweep()
  } catch (e) {
    error.value = e.message || '归集数据加载失败'
  } finally {
    loading.value = false
  }
}

function flowStatusMeta(status) {
  if (status === 'SUCCESS') return { label: '归集成功', tone: 'ok' }
  if (status === 'FAILED') return { label: '归集失败', tone: 'danger' }
  return { label: '处理中', tone: 'warn' }
}

onMounted(load)
</script>

<template>
  <div class="fin-party-list">
    <StatusState v-if="loading" state="loading" title="正在加载资金归集视图…" />
    <StatusState v-else-if="error" state="error" title="归集数据加载失败" :description="error" @retry="load" />
    <StatusState v-else-if="!data" state="empty" title="暂无归集数据" description="当前租户还没有配置资金归集关系。" />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi is-ok">
          <span>归集关系</span>
          <b class="fin-num">{{ summary.groups || 0 }}</b>
          <em>覆盖 {{ summary.children || 0 }} 个子账户</em>
        </div>
        <div class="fin-kpi">
          <span>本期归集金额</span>
          <b class="fin-num">{{ money(summary.sweptAmount) }}</b>
          <em>上划 + 下拨成功流水</em>
        </div>
        <div class="fin-kpi" :class="summary.failed ? 'is-danger' : 'is-ok'">
          <span>归集失败</span>
          <b class="fin-num">{{ summary.failed || 0 }}</b>
          <em>需人工核查账户状态</em>
        </div>
      </section>

      <div class="fin-dash-grid">
        <section v-for="group in groups" :key="group.id" class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>{{ group.name }}</h3>
              <p class="fin-muted">{{ group.rule }}</p>
            </div>
            <span class="fin-badge tone-info">{{ group.children.length }} 个子账户</span>
          </div>
          <dl class="fin-standard-check">
            <div>
              <dt>主账户</dt>
              <dd>{{ group.parentAccount }}</dd>
            </div>
            <div>
              <dt>留存金额</dt>
              <dd>{{ money(group.threshold) }}</dd>
            </div>
            <div>
              <dt>主账户余额</dt>
              <dd>{{ money(group.balance) }}</dd>
            </div>
          </dl>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>子账户</th>
                  <th class="right">余额</th>
                  <th class="right">已归集</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="child in group.children" :key="`${group.id}-${child.account}`">
                  <td>
                    <span class="fin-cell-main">{{ child.entity }}</span>
                    <span class="fin-cell-sub fin-muted">{{ child.account }}</span>
                  </td>
                  <td class="right fin-num">{{ money(child.balance) }}</td>
                  <td class="right fin-num">{{ money(child.swept) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>归集流水</h3>
            <p class="fin-muted">上划（UP）与下拨（DOWN）流水，失败流水需核查账户状态后重试。</p>
          </div>
          <span class="fin-badge" :class="summary.failed ? 'tone-danger' : 'tone-ok'">{{ items.length }} 条</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>日期</th>
                <th>方向</th>
                <th>转出账户</th>
                <th>转入账户</th>
                <th class="right">金额</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in items" :key="item.id">
                <td>{{ item.date }}</td>
                <td>
                  <span class="fin-badge" :class="item.type === 'UP' ? 'tone-info' : 'tone-warn'">
                    {{ item.type === 'UP' ? '上划' : '下拨' }}
                  </span>
                </td>
                <td>{{ item.from }}</td>
                <td>{{ item.to }}</td>
                <td class="right fin-num">{{ money(item.amount) }}</td>
                <td>
                  <StatusBadge :label="flowStatusMeta(item.status).label" :tone="flowStatusMeta(item.status).tone" />
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
