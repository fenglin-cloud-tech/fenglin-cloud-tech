<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import RecordDialog from '../RecordDialog.vue'
import PermissionNote from '../PermissionNote.vue'
import { AUDIT_PLAN_STATUSES, GRC_PERMISSIONS } from '../../constants'
import { auditPlanActionState, missingPermissionNotes } from '../../permissions'
import { dateText, integer } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL' })
const selectedId = ref('')
const advancing = ref(false)

// 后端契约：计划批准与项目启动/结项需 grc:audit:execute
const writeNote = computed(() => missingPermissionNotes(props.permissionSet, [GRC_PERMISSIONS.AUDIT_EXECUTE]))

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (!keyword) return true
    return `${item.planNo} ${item.name} ${item.scope} ${item.lead} ${item.team.join(' ')}`
      .toLowerCase()
      .includes(keyword)
  })
})

const selected = computed(
  () => list.items.find(item => item.id === selectedId.value) || filtered.value[0] || null
)

const advanceState = computed(() =>
  auditPlanActionState(selected.value, { permissionSet: props.permissionSet })
)

const stats = computed(() => ({
  total: list.items.length,
  running: list.items.filter(item => item.status === 'IN_PROGRESS').length,
  findings: list.items.reduce((sum, item) => sum + item.findings, 0),
  projects: list.items.reduce((sum, item) => sum + item.projects.length, 0)
}))

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.auditPlans()
  } catch (e) {
    list.error = e.message || '审计计划与项目加载失败'
  } finally {
    list.loading = false
  }
}

async function submitAdvance(payload) {
  const plan = await client.advanceAuditPlan(selected.value.id, {
    status: advanceState.value.nextStatus,
    comment: payload.comment
  })
  advancing.value = false
  showToast(`审计计划已推进至「${plan.statusLabel}」`)
  await load()
  selectedId.value = plan.id
}

function planStatusTone(status) {
  return AUDIT_PLAN_STATUSES.find(item => item.value === status)?.tone || 'gray'
}

onMounted(load)
</script>

<template>
  <div>
    <PermissionNote :notes="writeNote" suffix="计划状态推进入口已禁用，计划与项目仍可查看。" />

    <div class="grc-stat-grid">
      <div class="grc-stat"><span class="grc-stat-label">审计计划</span><div class="grc-stat-value">{{ integer(stats.total) }}</div><div class="grc-stat-foot"><span>年度与专项</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">执行中</span><div class="grc-stat-value">{{ integer(stats.running) }}</div><div class="grc-stat-foot"><span>现场与复核阶段</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">审计项目</span><div class="grc-stat-value">{{ integer(stats.projects) }}</div><div class="grc-stat-foot"><span>按计划分解</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">累计发现问题</span><div class="grc-stat-value">{{ integer(stats.findings) }}</div><div class="grc-stat-foot"><span>转入整改跟踪</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="计划编号、名称、范围、负责人或成员" aria-label="审计计划关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">计划状态</span>
          <select v-model="filters.status" class="grc-select" aria-label="审计计划状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in AUDIT_PLAN_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 个计划</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载审计计划与项目…" />
    <StatusState v-else-if="list.error" state="error" title="审计计划加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的审计计划" description="调整状态或关键词筛选后重试。" />
    <div v-else class="grc-plan-layout">
      <aside class="grc-plan-side">
        <button
          v-for="item in filtered"
          :key="item.id"
          class="grc-plan-card"
          :class="{ active: selected?.id === item.id }"
          type="button"
          @click="selectedId = item.id"
        >
          <h3>{{ item.name }}</h3>
          <div class="grc-plan-meta">
            <span class="grc-num">{{ item.planNo }}</span>
            <StatusBadge :label="item.statusLabel" :tone="planStatusTone(item.status)" />
          </div>
          <div class="grc-plan-progress">
            <div class="grc-progress"><span class="grc-progress-fill" :style="`width: ${item.progress}%`"></span></div>
            <div class="grc-plan-meta">
              <span>{{ item.typeLabel }} · {{ item.projects.length }} 个项目</span>
              <span class="grc-num">{{ item.progress }}%</span>
            </div>
          </div>
        </button>
      </aside>

      <section v-if="selected" class="grc-plan-detail">
        <section class="grc-detail-hero">
          <div>
            <h2>{{ selected.name }}</h2>
            <div class="grc-hero-meta">
              <span class="grc-num">{{ selected.planNo }}</span>
              <span>{{ selected.typeLabel }}</span>
              <StatusBadge :label="selected.statusLabel" :tone="planStatusTone(selected.status)" />
              <span>负责人 {{ selected.lead }}</span>
            </div>
          </div>
          <div class="grc-hero-amount">
            <span>整体进度</span>
            <strong>{{ selected.progress }}%</strong>
          </div>
        </section>

        <div class="grc-detail-toolbar">
          <button
            class="grc-btn primary"
            type="button"
            :disabled="!advanceState.advance.visible || !advanceState.advance.allowed"
            :title="advanceState.advance.reason"
            @click="advancing = true"
          >
            推进至{{ advanceState.nextStatusLabel || '下一阶段' }}
          </button>
          <span v-if="!advanceState.advance.allowed" class="grc-action-reason">{{ advanceState.advance.reason }}</span>
          <span class="grc-toolbar-note">计划期 {{ dateText(selected.startDate) }} ~ {{ dateText(selected.endDate) }}</span>
        </div>

        <section class="grc-card" style="margin-bottom: 14px;">
          <header class="grc-card-head"><h3>计划要素</h3><span class="grc-head-note">范围、团队与发现</span></header>
          <div class="grc-card-body">
            <div class="grc-kv">
              <div class="grc-kv-item"><span class="grc-kv-label">审计年度</span><span class="grc-kv-value">{{ selected.year }}</span></div>
              <div class="grc-kv-item"><span class="grc-kv-label">计划类型</span><span class="grc-kv-value">{{ selected.typeLabel }}</span></div>
              <div class="grc-kv-item"><span class="grc-kv-label">项目负责人</span><span class="grc-kv-value">{{ selected.lead }}</span></div>
              <div class="grc-kv-item"><span class="grc-kv-label">审计团队</span><span class="grc-kv-value">{{ selected.team.join('、') || '—' }}</span></div>
              <div class="grc-kv-item"><span class="grc-kv-label">发现问题</span><span class="grc-kv-value">{{ selected.findings }} 项</span></div>
              <div class="grc-kv-item"><span class="grc-kv-label">审计范围</span><span class="grc-kv-value">{{ selected.scope || '—' }}</span></div>
            </div>
          </div>
        </section>

        <section class="grc-card">
          <header class="grc-card-head"><h3>审计项目</h3><span class="grc-head-note">{{ selected.projects.length }} 个</span></header>
          <div class="grc-card-body" style="padding: 0;">
            <table class="grc-table grc-plan-projects" aria-label="审计项目列表">
              <thead>
                <tr>
                  <th style="width: 100px;">项目编号</th>
                  <th>项目名称</th>
                  <th style="width: 120px;">范围</th>
                  <th style="width: 76px;">负责人</th>
                  <th style="width: 96px;">状态</th>
                  <th style="width: 120px;">进度</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="project in selected.projects" :key="project.code">
                  <td class="grc-cell-no">{{ project.code }}</td>
                  <td>{{ project.name }}</td>
                  <td>{{ project.scope }}</td>
                  <td>{{ project.lead }}</td>
                  <td><StatusBadge :label="project.statusLabel" :tone="planStatusTone(project.status)" /></td>
                  <td>
                    <div class="grc-progress"><span class="grc-progress-fill" :style="`width: ${project.progress}%`"></span></div>
                    <span class="grc-progress-text">{{ project.progress }}%</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </section>
    </div>

    <RecordDialog
      v-if="advancing && selected"
      title="推进审计计划状态"
      :description="`当前「${selected.statusLabel}」，推进后进入「${advanceState.nextStatusLabel}」。`"
      :fields="[{ key: 'comment', label: '推进说明', type: 'textarea', required: true, placeholder: '记录批准、进场、复核或关闭结论' }]"
      :summary="[
        { label: '计划', value: selected.planNo },
        { label: '当前状态', value: selected.statusLabel },
        { label: '目标状态', value: advanceState.nextStatusLabel }
      ]"
      submit-text="确认推进"
      :submit-handler="submitAdvance"
      @close="advancing = false"
      @submitted="advancing = false"
    />
  </div>
</template>
