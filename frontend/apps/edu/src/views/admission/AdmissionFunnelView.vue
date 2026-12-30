<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import { useEdu } from '../../composables'
import { schoolYearOfTerm, money, percent } from '../../format'
import { APPLICATION_CHANNELS, optionLabel } from '../../constants'

const edu = useEdu()
const state = reactive({
  loading: false,
  error: '',
  funnel: null,
  plans: [],
  plansLoading: false
})
const planId = ref('')
const schoolYear = computed(() => schoolYearOfTerm(edu.filters.term))

const stages = computed(() => {
  const funnel = state.funnel
  if (!funnel) {
    return []
  }
  const base = Math.max(1, Number(funnel.applied) || 0)
  return [
    { key: 'applied', index: '01', label: '报名', value: funnel.applied },
    { key: 'reviewPassed', index: '02', label: '审核通过', value: funnel.reviewPassed },
    { key: 'offered', index: '03', label: '录取', value: funnel.offered },
    { key: 'confirmed', index: '04', label: '缴费确认', value: funnel.confirmed },
    { key: 'enrolled', index: '05', label: '报到', value: funnel.enrolled }
  ].map(item => ({ ...item, width: Math.max(4, Math.round((Number(item.value || 0) / base) * 100)) }))
})

const channelRows = computed(() => {
  const rows = state.funnel?.byChannel || []
  const max = Math.max(1, ...rows.map(item => Number(item.applied) || 0))
  return rows.map(item => ({
    ...item,
    label: optionLabel(APPLICATION_CHANNELS, item.channel),
    width: Math.round((Number(item.applied) / max) * 100)
  }))
})

const planColumns = [
  { key: 'majorName', label: '专业 / 批次' },
  { key: 'campusId', label: '校区', width: '92px' },
  { key: 'planCount', label: '计划', width: '62px', align: 'right', mono: true },
  { key: 'issuedCount', label: '已录', width: '56px', align: 'right', mono: true },
  { key: 'enrollCount', label: '报到', width: '56px', align: 'right', mono: true },
  { key: 'remaining', label: '剩余', width: '62px', align: 'right', mono: true },
  { key: 'status', label: '状态', width: '82px' }
]

async function loadPlans() {
  state.plansLoading = true
  try {
    const page = await edu.api.admissionPlans({
      schoolYear: schoolYear.value,
      campusId: edu.filters.campusId,
      size: 50
    })
    state.plans = page.items
    edu.absorb({ plans: page.items })
    if (!planId.value && page.items.length) {
      planId.value = page.items[0].planId
    }
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.plansLoading = false
  }
}

async function loadFunnel() {
  state.loading = true
  state.error = ''
  try {
    state.funnel = await edu.api.admissionFunnel({
      planId: planId.value,
      schoolYear: planId.value ? '' : schoolYear.value
    })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

async function selectPlan(row) {
  planId.value = row.planId
  await loadFunnel()
}

async function refresh() {
  await loadPlans()
  await loadFunnel()
}

onMounted(refresh)
</script>

<template>
  <div class="edu-stack">
    <div v-if="state.error" class="edu-note is-danger">
      <div>招生漏斗加载失败：{{ state.error }}</div>
    </div>

    <div class="edu-stats">
      <StatTile label="报名" :value="state.funnel?.applied ?? '—'" hint="不含已取消报名" />
      <StatTile label="审核通过" :value="state.funnel?.reviewPassed ?? '—'" hint="含已排考试与已录取" tone="brass" />
      <StatTile label="录取" :value="state.funnel?.offered ?? '—'" hint="已发放且未撤回" tone="brass" />
      <StatTile label="缴费确认" :value="state.funnel?.confirmed ?? '—'" hint="线下确认计入" />
      <StatTile label="已报到" :value="state.funnel?.enrolled ?? '—'" hint="已生成学籍" tone="accent" />
      <StatTile label="报名→报到转化" :value="percent(state.funnel?.conversionRate || 0)" hint="按报名口径复算" tone="accent" />
    </div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div>
          <h2>主链漏斗</h2>
          <p>报名 → 审核 → 录取 → 缴费确认 → 报到，各环节计数同源</p>
        </div>
        <div class="edu-actions">
          <select v-model="planId" class="edu-select" aria-label="按计划筛选漏斗" @change="loadFunnel">
            <option value="">全部计划（{{ schoolYear }} 学年）</option>
            <option v-for="plan in state.plans" :key="plan.planId" :value="plan.planId">
              {{ plan.majorName }} · {{ plan.batchCode }}
            </option>
          </select>
          <button class="edu-btn is-ghost is-small" type="button" :disabled="state.loading" @click="refresh">
            刷新
          </button>
          <button class="edu-btn is-ghost is-small" type="button" @click="edu.navigate('admission-plans')">
            招生计划
          </button>
        </div>
      </div>
      <div class="edu-card-body">
        <div v-if="state.loading" class="edu-loading"><span class="edu-spin"></span>正在汇总漏斗…</div>
        <template v-else-if="stages.length">
          <div class="edu-funnel">
            <article v-for="stage in stages" :key="stage.key" class="edu-funnel-stage">
              <span class="edu-funnel-index">{{ stage.index }}</span>
              <span class="edu-funnel-label">{{ stage.label }}</span>
              <strong class="edu-funnel-value edu-num">{{ stage.value }}</strong>
              <span class="edu-funnel-bar"><i :style="{ width: `${stage.width}%` }"></i></span>
            </article>
          </div>
          <p class="edu-hint" style="margin-top: 10px;">
            转化率 = 已报到 / 报名（不含已取消）。数据按当前选择的计划或学年统计，跨学期查询请显式切换学期。
          </p>
        </template>
        <div v-else class="edu-empty">
          <span class="edu-empty-mark">空</span>
          <div><strong>当前学年暂无招生数据</strong><p>先发布招生计划并受理报名。</p></div>
        </div>
      </div>
    </section>

    <div class="edu-grid-main">
      <section class="edu-card">
        <div class="edu-card-head">
          <div>
            <h2>计划名额进度</h2>
            <p>{{ schoolYear }} 学年 · {{ edu.filters.campusId ? '本校区' : '全部校区' }}</p>
          </div>
          <div class="edu-actions">
            <span class="edu-tag">{{ state.plans.length }} 个计划</span>
          </div>
        </div>
        <div class="edu-card-body is-flush">
          <DataTable
            :columns="planColumns"
            :rows="state.plans"
            row-key="planId"
            :loading="state.plansLoading"
            :selected-key="planId"
            clickable
            empty-text="本学年还没有招生计划"
            empty-hint="前往「招生计划」新建并发布计划后开放报名。"
            @row-click="selectPlan"
          >
            <template #cell-majorName="{ row }">
              <div><strong>{{ row.majorName }}</strong></div>
              <div class="edu-hint">{{ row.batchCode }} · {{ row.planNo }}</div>
            </template>
            <template #cell-campusId="{ row }">
              {{ edu.meta.campuses.find(item => item.value === row.campusId)?.label || row.campusId }}
            </template>
            <template #cell-remaining="{ row }">
              <span :class="{ 'edu-danger-text': row.remaining <= 5 }">{{ row.remaining }}</span>
            </template>
            <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          </DataTable>
        </div>
      </section>

      <section class="edu-card">
        <div class="edu-card-head">
          <div>
            <h2>渠道结构</h2>
            <p>报名与确认按渠道拆分</p>
          </div>
        </div>
        <div class="edu-card-body">
          <div v-for="row in channelRows" :key="row.channel" class="edu-channel-row">
            <span>{{ row.label }}</span>
            <span class="edu-channel-bar"><i :style="{ width: `${row.width}%` }"></i></span>
            <strong class="edu-num" style="text-align: right;">{{ row.applied }}</strong>
          </div>
          <div v-if="!channelRows.length" class="edu-empty" style="padding: 18px 0;">
            <span class="edu-empty-mark">空</span>
            <div><strong>暂无渠道数据</strong><p>报名受理后自动汇总。</p></div>
          </div>
          <div class="edu-deflist" style="margin-top: 12px;">
            <div class="edu-deflist-row">
              <span>最高计划招生数</span>
              <strong>{{ state.plans.length ? Math.max(...state.plans.map(item => item.planCount)) : 0 }}</strong>
            </div>
            <div class="edu-deflist-row">
              <span>计划定金合计（参考）</span>
              <strong>{{ money(state.plans.reduce((sum, item) => sum + (item.depositAmount || 0), 0)) }}</strong>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>
