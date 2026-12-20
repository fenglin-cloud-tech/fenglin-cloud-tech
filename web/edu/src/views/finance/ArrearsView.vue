<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import { useEdu } from '../../composables'
import { dateText, money } from '../../format'
import { AGING_BUCKETS, optionLabel } from '../../constants'

const edu = useEdu()
const filters = reactive({ campusId: edu.filters.campusId, grade: '', agingBucket: '' })
const state = reactive({ items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '', data: null })

const columns = [
  { key: 'nameMasked', label: '学生', width: '106px' },
  { key: 'studentNo', label: '学号', width: '124px' },
  { key: 'campusId', label: '校区', width: '86px' },
  { key: 'majorCode', label: '年级 / 专业' },
  { key: 'billId', label: '账单', width: '124px' },
  { key: 'arrearsAmount', label: '欠费', width: '112px', align: 'right', mono: true },
  { key: 'dueDate', label: '到期', width: '94px' },
  { key: 'overdueDays', label: '逾期天数', width: '80px', align: 'right', mono: true },
  { key: 'agingBucket', label: '账龄', width: '92px' }
]

const summary = computed(() => state.data?.summary || { totalArrears: 0, studentCount: 0, byBucket: [] })
const bucketMax = computed(() => Math.max(1, ...(summary.value.byBucket || []).map(item => item.amount)))
const bucketRows = computed(() => (summary.value.byBucket || []).map(item => ({
  ...item,
  label: optionLabel(AGING_BUCKETS, item.bucket),
  width: Math.round((item.amount / bucketMax.value) * 100)
})))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await edu.api.arrears({
      term: edu.filters.term,
      campusId: filters.campusId,
      grade: filters.grade,
      agingBucket: filters.agingBucket,
      page: state.page,
      size: state.size
    })
    state.data = data
    Object.assign(state, data)
    edu.absorb({ arrears: data.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function changePage(page) {
  state.page = page
  load()
}

onMounted(load)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="欠费总额" :value="money(summary.totalArrears, 2)" hint="当前筛选" tone="accent" />
      <StatTile label="欠费学生" :value="summary.studentCount" hint="去重学生数" />
      <StatTile label="欠费账单" :value="state.total" hint="未缴清账单数" />
      <StatTile label="最长账龄" :value="state.items.length ? Math.max(...state.items.map(item => item.overdueDays)) : 0" suffix="天" hint="本页" tone="brass" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>校区</label>
        <select v-model="filters.campusId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>年级</label>
        <select v-model="filters.grade" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部年级</option>
          <option v-for="item in edu.meta.grades" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>账龄</label>
        <select v-model="filters.agingBucket" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部账龄</option>
          <option v-for="item in AGING_BUCKETS" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">刷新</button>
      <button class="edu-btn is-ghost" type="button" @click="edu.navigate('finance-payment')">去收费台</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <div class="edu-grid-main">
      <section class="edu-card">
        <div class="edu-card-head">
          <div><h2>欠费明细</h2><p>按账龄区间与校区汇总；金额与 FIN 应收余额同源</p></div>
          <span class="edu-tag">{{ state.total }} 张</span>
        </div>
        <div class="edu-card-body is-flush">
          <DataTable
            :columns="columns"
            :rows="state.items"
            row-key="billId"
            :loading="state.loading"
            dense
            empty-text="当前范围没有欠费"
            empty-hint="调整校区、年级或账龄筛选。"
          >
            <template #cell-nameMasked="{ row }"><strong>{{ row.nameMasked }}</strong></template>
            <template #cell-studentNo="{ row }"><span class="edu-num">{{ row.studentNo }}</span></template>
            <template #cell-campusId="{ row }">
              {{ edu.meta.campuses.find(item => item.value === row.campusId)?.label || row.campusId }}
            </template>
            <template #cell-majorCode="{ row }">
              {{ row.grade }} 级
              <div class="edu-hint">{{ edu.meta.majors.find(item => item.value === row.majorCode)?.label }}</div>
            </template>
            <template #cell-billId="{ row }"><span class="edu-mono">{{ row.billId }}</span></template>
            <template #cell-arrearsAmount="{ row }">{{ money(row.arrearsAmount, 2) }}</template>
            <template #cell-dueDate="{ row }">{{ dateText(row.dueDate) }}</template>
            <template #cell-agingBucket="{ row }">{{ optionLabel(AGING_BUCKETS, row.agingBucket) }}</template>
          </DataTable>
          <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
        </div>
      </section>

      <aside class="edu-stack">
        <section class="edu-card">
          <div class="edu-card-head"><div><h3>账龄结构</h3><p>金额与人数</p></div></div>
          <div class="edu-card-body">
            <div v-for="bucket in bucketRows" :key="bucket.bucket" style="margin-bottom: 10px;">
              <div class="edu-split" style="font-size: 11px;">
                <span>{{ bucket.label }}</span>
                <strong class="edu-num">{{ money(bucket.amount, 2) }}</strong>
              </div>
              <span class="edu-channel-bar" style="display: block; margin-top: 3px;">
                <i :style="{ width: `${bucket.width}%` }"></i>
              </span>
              <div class="edu-hint">{{ bucket.count }} 名学生</div>
            </div>
            <div v-if="!bucketRows.length" class="edu-hint">暂无欠费数据。</div>
          </div>
        </section>

        <section class="edu-card">
          <div class="edu-card-head"><div><h3>催缴口径</h3><p>不重复打扰</p></div></div>
          <div class="edu-card-body">
            <div class="edu-note is-warn">
              <div>
                催缴按学生去重，聚合多张账单为一条通知；缴费成功后自动停止催缴。
                通知模板与触达渠道由工作台消息中心统一配置。
              </div>
            </div>
          </div>
        </section>
      </aside>
    </div>
  </div>
</template>
