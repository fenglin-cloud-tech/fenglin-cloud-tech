<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { AR_AGING_BUCKETS } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref(null)
const loading = ref(true)
const error = ref('')

const buckets = computed(() => {
  if (!data.value?.buckets?.length) {
    return AR_AGING_BUCKETS.map(item => ({ ...item, amount: 0, count: 0, ratio: 0 }))
  }
  return data.value.buckets
})
const customers = computed(() => data.value?.customers || [])
const invoices = computed(() => data.value?.invoices || [])
const total = computed(() => data.value?.total || 0)
const hasData = computed(() => Boolean(data.value && total.value > 0))

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.arAging()
  } catch (e) {
    error.value = e.message || '账龄分析加载失败'
  } finally {
    loading.value = false
  }
}

function bucketAmount(customer, key) {
  return Number(customer.buckets?.[key]) || 0
}

function bucketTone(key) {
  if (key === 'CURRENT') return 'ok'
  if (key === 'D1_30') return 'info'
  if (key === 'D90_PLUS') return 'danger'
  return 'warn'
}

onMounted(load)
</script>

<template>
  <div class="fin-aging-view">
    <StatusState v-if="loading" state="loading" title="正在加载应收账龄…" />
    <StatusState v-else-if="error" state="error" title="账龄分析加载失败" :description="error" @retry="load" />
    <StatusState
      v-else-if="!hasData"
      state="empty"
      title="暂无应收账龄数据"
      description="当前没有未结清的销售发票。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div v-for="item in buckets" :key="item.key" class="fin-kpi" :class="{ 'is-danger': item.key === 'D90_PLUS' }">
          <span>{{ item.label }}</span>
          <b class="fin-num">{{ money(item.amount) }}</b>
          <em>{{ item.count }} 张 · 占比 {{ item.ratio }}%</em>
        </div>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>客户账龄分布</h3>
            <p class="fin-muted">按客户汇总未结应收，账龄截至 {{ data.asOfDate }}。</p>
          </div>
          <span class="fin-muted">合计 {{ money(total) }}</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>客户</th>
                <th class="right">未结应收</th>
                <th v-for="item in buckets" :key="item.key" class="right">{{ item.label }}</th>
                <th class="right">最长逾期</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in customers" :key="item.customerId">
                <td>{{ item.customerName }}</td>
                <td class="right fin-num fin-strong">{{ money(item.outstanding) }}</td>
                <td v-for="bucket in buckets" :key="bucket.key" class="right fin-num" :class="{ 'fin-danger-text': bucket.key === 'D90_PLUS' && bucketAmount(item, bucket.key) > 0 }">
                  {{ bucketAmount(item, bucket.key) ? money(bucketAmount(item, bucket.key)) : '—' }}
                </td>
                <td class="right">
                  <StatusBadge v-if="item.overdueDays > 0" :label="`${item.overdueDays} 天`" :tone="item.overdueDays > 90 ? 'danger' : item.overdueDays > 30 ? 'warn' : 'info'" />
                  <span v-else class="fin-muted">未逾期</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>逾期发票明细</h3>
            <p class="fin-muted">逾期发票按到期日排序，可直接在「催收提醒」中登记跟进。</p>
          </div>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>发票号</th>
                <th>客户</th>
                <th>到期日</th>
                <th class="right">逾期天数</th>
                <th class="right">未收金额</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in invoices.filter(row => row.overdue)" :key="item.id">
                <td>{{ item.no }}</td>
                <td>{{ item.customerName }}</td>
                <td>{{ item.dueDate }}</td>
                <td class="right fin-num fin-danger-text">{{ item.overdueDays }}</td>
                <td class="right fin-num">{{ money(item.outstanding) }}</td>
                <td>
                  <StatusBadge :label="item.status === 'PARTIAL' ? '部分收款' : '已逾期'" :tone="item.status === 'PARTIAL' ? 'warn' : 'danger'" />
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <StatusState v-if="!invoices.some(row => row.overdue)" state="empty" title="暂无逾期发票" />
      </section>

      <p class="fin-muted" style="font-size: 12px;">
        账龄口径：以发票到期日为基准，未到期归入「未到期」；逾期 1-30 / 31-60 / 61-90 / 90 天以上分别归集。
      </p>
    </template>
  </div>
</template>
