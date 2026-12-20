<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { courseCategoryLabel } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const filters = reactive({ keyword: '' })
const expanded = ref('')

const hasItems = computed(() => data.items.length > 0)

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.trainingRecords({ keyword: filters.keyword })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '培训档案加载失败'
  } finally {
    data.loading = false
  }
}

function toggle(id) {
  expanded.value = expanded.value === id ? '' : id
}

function rateTone(rate) {
  if (rate >= 100) {
    return 'ok'
  }
  if (rate >= 75) {
    return 'warn'
  }
  return 'danger'
}

onMounted(load)
</script>

<template>
  <div class="hcm-training-records">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>纳入档案员工</span>
        <b>{{ data.summary.employees || data.items.length }}</b>
      </div>
      <div class="hcm-kpi">
        <span>必修学时合计</span>
        <b>{{ data.summary.requiredHours || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已完成学时</span>
        <b>{{ data.summary.completedHours || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>平均完成率</span>
        <b>{{ data.summary.avgCompletion || 0 }}%</b>
      </div>
      <div class="hcm-kpi">
        <span>累计课程数</span>
        <b>{{ data.summary.courses || 0 }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="员工姓名 / 部门" aria-label="搜索培训档案" @keyup.enter="load" />
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <button class="hcm-btn small ghost" type="button" @click="filters.keyword = ''; load()">重置</button>
        <button class="hcm-btn small" type="button" @click="load">查询</button>
      </div>
    </section>

    <StatusState v-if="data.loading" state="loading" title="正在加载培训档案…" />
    <StatusState v-else-if="data.error" state="error" title="培训档案加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无培训档案" description="员工完成课程、考试与证书后，自动沉淀培训档案与学时统计。" />

    <section v-else class="hcm-card hcm-table-wrap">
      <table class="hcm-table">
        <thead>
          <tr>
            <th>员工</th>
            <th>岗位</th>
            <th class="right">必修学时</th>
            <th class="right">已完成</th>
            <th class="right">缺口</th>
            <th class="right">课程 / 证书</th>
            <th>完成率</th>
            <th>最近培训</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <template v-for="row in data.items" :key="row.employeeId">
            <tr>
              <td>
                <p class="hcm-cell-main">{{ row.employeeName }}</p>
                <p class="hcm-muted hcm-cell-sub">{{ row.departmentName }}</p>
              </td>
              <td>{{ row.positionName }}</td>
              <td class="right">{{ row.requiredHours }}</td>
              <td class="right">{{ row.completedHours }}</td>
              <td class="right" :class="{ 'hcm-training-danger': row.gapHours > 0 }">{{ row.gapHours }}</td>
              <td class="right">{{ row.courseCount }} / {{ row.certificateCount }}</td>
              <td>
                <div class="hcm-training-rate">
                  <span class="hcm-badge" :class="`tone-${rateTone(row.completionRate)}`">{{ row.completionRate }}%</span>
                  <div class="hcm-progress thin">
                    <span :style="{ width: `${Math.min(100, row.completionRate)}%` }"></span>
                  </div>
                </div>
              </td>
              <td>{{ row.lastTrainingAt || '—' }}</td>
              <td>
                <button class="hcm-btn small ghost" type="button" @click="toggle(row.employeeId)">
                  {{ expanded === row.employeeId ? '收起档案' : '档案明细' }}
                </button>
              </td>
            </tr>
            <tr v-if="expanded === row.employeeId" class="hcm-training-detail-row">
              <td colspan="9">
                <div class="hcm-training-record-list">
                  <div v-for="record in row.records" :key="record.id" class="hcm-training-record">
                    <div>
                      <p class="hcm-cell-main">{{ record.courseTitle }}</p>
                      <p class="hcm-muted hcm-cell-sub">
                        {{ courseCategoryLabel(record.category) }} · 完成于 {{ record.finishedAt }}
                      </p>
                    </div>
                    <div class="hcm-training-record-meta">
                      <span>{{ record.hours }} 学时</span>
                      <span>成绩 {{ record.score }}</span>
                      <span class="hcm-badge tone-ok">{{ record.result }}</span>
                    </div>
                  </div>
                  <p v-if="!row.records?.length" class="hcm-muted">暂无培训记录</p>
                </div>
              </td>
            </tr>
          </template>
        </tbody>
      </table>
    </section>
  </div>
</template>
