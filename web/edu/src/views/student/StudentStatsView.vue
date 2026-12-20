<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatTile from '../../components/StatTile.vue'
import { useEdu } from '../../composables'
import { statusLabel } from '../../constants'

const edu = useEdu()
const groupBy = reactive({ value: 'DEPARTMENT', campusId: edu.filters.campusId, term: edu.filters.term })
const state = reactive({ loading: false, error: '', data: null })

const columns = [
  { key: 'label', label: '分组' },
  { key: 'enrolled', label: '在籍', width: '80px', align: 'right', mono: true },
  { key: 'suspended', label: '休学', width: '80px', align: 'right', mono: true },
  { key: 'withdrawn', label: '退学', width: '80px', align: 'right', mono: true },
  { key: 'graduated', label: '毕业', width: '80px', align: 'right', mono: true },
  { key: 'registered', label: '已注册', width: '90px', align: 'right', mono: true },
  { key: 'rate', label: '在籍占比', width: '130px' }
]

const totals = computed(() => {
  const groups = state.data?.groups || []
  return {
    total: state.data?.total || 0,
    enrolled: groups.reduce((sum, item) => sum + item.enrolled, 0),
    suspended: groups.reduce((sum, item) => sum + item.suspended, 0),
    withdrawn: groups.reduce((sum, item) => sum + item.withdrawn, 0),
    graduated: groups.reduce((sum, item) => sum + item.graduated, 0),
    registered: groups.reduce((sum, item) => sum + item.registered, 0)
  }
})

const rows = computed(() => {
  const groups = state.data?.groups || []
  const max = Math.max(1, ...groups.map(item => item.enrolled))
  return groups.map(item => ({
    ...item,
    label: groupBy.value === 'STATUS' ? statusLabel(item.key) : item.label,
    rate: Math.round((item.enrolled / max) * 100)
  }))
})

async function load() {
  state.loading = true
  state.error = ''
  try {
    state.data = await edu.api.studentStatistics({
      term: groupBy.term,
      campusId: groupBy.campusId,
      groupBy: groupBy.value
    })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

onMounted(load)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="学籍总数" :value="totals.total" hint="当前数据范围" />
      <StatTile label="在籍" :value="totals.enrolled" hint="在籍状态" />
      <StatTile label="休学" :value="totals.suspended" hint="复学后恢复" tone="brass" />
      <StatTile label="退学 / 毕业" :value="totals.withdrawn + totals.graduated" hint="退学与毕业合计" tone="accent" />
      <StatTile label="学期注册" :value="totals.registered" hint="已注册人数" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>分组维度</label>
        <select v-model="groupBy.value" class="edu-select" @change="load">
          <option value="DEPARTMENT">院系</option>
          <option value="MAJOR">专业</option>
          <option value="GRADE">年级</option>
          <option value="CLASS">班级</option>
          <option value="STATUS">学籍状态</option>
        </select>
      </div>
      <div class="edu-field">
        <label>校区</label>
        <select v-model="groupBy.campusId" class="edu-select" @change="load">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>学期</label>
        <select v-model="groupBy.term" class="edu-select" @change="load">
          <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">刷新</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>学籍分布</h2><p>按{{ { DEPARTMENT: '院系', MAJOR: '专业', GRADE: '年级', CLASS: '班级', STATUS: '学籍状态' }[groupBy.value] }}分组</p></div>
        <span class="edu-tag">{{ groupBy.term }}</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="rows"
          row-key="key"
          :loading="state.loading"
          empty-text="暂无统计数据"
          empty-hint="切换校区或学期后重试。"
        >
          <template #cell-label="{ row }"><strong>{{ row.label }}</strong></template>
          <template #cell-rate="{ row }">
            <span class="edu-channel-bar" style="display: inline-block; width: 86px; vertical-align: middle;">
              <i :style="{ width: `${row.rate}%` }"></i>
            </span>
            <span class="edu-hint" style="margin-left: 6px;">{{ row.enrolled }}</span>
          </template>
        </DataTable>
        <div class="edu-card-body" style="border-top: 1px solid var(--edu-line);">
          <div class="edu-deflist">
            <div class="edu-deflist-row"><span>合计（在籍 / 休学 / 退学 / 毕业）</span><strong>{{ totals.enrolled }} / {{ totals.suspended }} / {{ totals.withdrawn }} / {{ totals.graduated }}</strong></div>
            <div class="edu-deflist-row"><span>学期注册率</span><strong>{{ totals.total ? ((totals.registered / totals.total) * 100).toFixed(1) : '0.0' }}%</strong></div>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>
