<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { AP_AGING_BUCKETS } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref(null)
const loading = ref(true)
const error = ref('')

const buckets = computed(() => {
  if (!data.value?.buckets?.length) {
    return AP_AGING_BUCKETS.map(item => ({ ...item, amount: 0, count: 0, ratio: 0 }))
  }
  return data.value.buckets
})
const suppliers = computed(() => data.value?.suppliers || [])
const invoices = computed(() => data.value?.invoices || [])
const total = computed(() => data.value?.total || 0)
const hasData = computed(() => Boolean(data.value && total.value > 0))

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.apAging()
  } catch (e) {
    error.value = e.message || '账龄分析加载失败'
  } finally {
    loading.value = false
  }
}

function bucketAmount(record, key) {
  return Number(record.buckets?.[key]) || 0
}

onMounted(load)
</script>

<template>
  <div class="fin-aging-view">
    <StatusState v-if="loading" state="loading" title="正在加载应付账龄…" />
    <StatusState v-else-if="error" state="error" title="账龄分析加载失败" :description="error" @retry="load" />
    <StatusState v-else-if="!hasData" state="empty" title="暂无应付账龄数据" description="当前没有未结清的采购发票。" />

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
            <h3>供应商账龄分布</h3>
            <p class="fin-muted">按供应商汇总未付采购发票，账龄截至 {{ data.asOfDate }}。</p>
          </div>
          <span class="fin-muted">合计 {{ money(total) }}</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>供应商</th>
                <th class="right">未付应付</th>
                <th v-for="item in buckets" :key="item.key" class="right">{{ item.label }}</th>
                <th class="right">最长逾期</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in suppliers" :key="item.supplierId">
                <td>{{ item.supplierName }}</td>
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
            <p class="fin-muted">逾期采购发票按到期日排序，可在「付款与核销」中安排付款。</p>
          </div>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>发票号</th>
                <th>供应商</th>
                <th>到期日</th>
                <th class="right">逾期天数</th>
                <th class="right">未付金额</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in invoices.filter(row => row.overdue)" :key="item.id">
                <td>{{ item.no }}</td>
                <td>{{ item.supplierName }}</td>
                <td>{{ item.dueDate }}</td>
                <td class="right fin-num fin-danger-text">{{ item.overdueDays }}</td>
                <td class="right fin-num">{{ money(item.outstanding) }}</td>
                <td>
                  <StatusBadge :label="item.status === 'PARTIAL' ? '部分付款' : '已逾期'" :tone="item.status === 'PARTIAL' ? 'warn' : 'danger'" />
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <StatusState v-if="!invoices.some(row => row.overdue)" state="empty" title="暂无逾期发票" />
      </section>
    </template>
  </div>
</template>
