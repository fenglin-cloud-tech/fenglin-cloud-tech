<script setup>
import { computed } from 'vue'
import StatusState from '../components/StatusState.vue'
import { PIPELINE_STAGES, priorityMeta, requisitionStatusMeta, stageMeta } from './constants'

const props = defineProps({
  detail: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false }
})

const emit = defineEmits(['close', 'retry', 'status-change', 'open-candidate'])

const requisition = computed(() => props.detail?.requisition || null)
const statusMeta = computed(() => requisitionStatusMeta(requisition.value?.status))
const priority = computed(() => priorityMeta(requisition.value?.priority))
const stageCounts = computed(() => requisition.value?.stageCounts || props.detail?.stageCounts || {})
const candidates = computed(() => props.detail?.candidates || [])
const totalPipeline = computed(() =>
  PIPELINE_STAGES.reduce((sum, stage) => sum + (stageCounts.value[stage.key] || 0), 0))

const availableActions = computed(() => {
  if (!props.canWrite || !requisition.value) {
    return []
  }
  if (requisition.value.status === 'OPEN') {
    return [
      { status: 'PAUSED', label: '暂停招聘' },
      { status: 'CLOSED', label: '关闭需求', danger: true }
    ]
  }
  if (requisition.value.status === 'CLOSED') {
    return [{ status: 'OPEN', label: '重新开启' }]
  }
  return [{ status: 'OPEN', label: '开启招聘' }]
})
</script>

<template>
  <div class="hcm-mask" @click.self="emit('close')">
    <div class="hcm-modal wide" role="dialog" aria-modal="true" aria-label="招聘需求详情">
      <div class="hcm-modal-head">
        <div>
          <h3>{{ requisition?.title || '招聘需求详情' }}</h3>
          <p class="hcm-modal-sub hcm-muted">
            <span>{{ requisition?.code }}</span>
            <span class="hcm-badge" :class="`tone-${statusMeta.tone}`">{{ statusMeta.label }}</span>
            <span class="hcm-badge" :class="`tone-${priority.tone}`">优先级 {{ priority.label }}</span>
            <span>{{ requisition?.departmentName }}</span>
          </p>
        </div>
        <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>

      <div class="hcm-modal-body">
        <StatusState v-if="loading" state="loading" title="正在加载招聘需求详情…" />
        <StatusState v-else-if="error" state="error" title="招聘需求详情加载失败" :description="error" @retry="emit('retry')" />
        <template v-else-if="requisition">
          <section class="hcm-kpi-row five">
            <div class="hcm-kpi">
              <span>招聘人数</span>
              <b>{{ requisition.headcount }} 人</b>
            </div>
            <div class="hcm-kpi">
              <span>已入职</span>
              <b>{{ requisition.hired }} 人</b>
            </div>
            <div class="hcm-kpi">
              <span>在途候选人</span>
              <b>{{ totalPipeline }} 人</b>
            </div>
            <div class="hcm-kpi">
              <span>面试场次</span>
              <b>{{ requisition.interviewCount || 0 }}</b>
            </div>
            <div class="hcm-kpi">
              <span>目标完成</span>
              <b>{{ requisition.targetDate || '—' }}</b>
            </div>
          </section>

          <section class="hcm-detail-block">
            <h4>需求信息</h4>
            <dl class="hcm-kv">
              <dt>用人部门</dt>
              <dd>{{ requisition.departmentName }}</dd>
              <dt>任职岗位</dt>
              <dd>{{ requisition.positionName }}</dd>
              <dt>招聘负责人</dt>
              <dd>{{ requisition.owner }}</dd>
              <dt>招聘渠道</dt>
              <dd>{{ requisition.channel }}</dd>
              <dt>工作地点</dt>
              <dd>{{ requisition.location }}</dd>
              <dt>薪酬范围</dt>
              <dd>{{ requisition.salaryRange }}</dd>
              <dt>创建日期</dt>
              <dd>{{ requisition.createdAt }}</dd>
            </dl>
          </section>

          <section class="hcm-detail-block">
            <h4>岗位职责</h4>
            <p class="hcm-detail-text">{{ requisition.description || '未填写岗位职责' }}</p>
            <h4>任职要求</h4>
            <p class="hcm-detail-text">{{ requisition.requirements || '未填写任职要求' }}</p>
          </section>

          <section class="hcm-detail-block">
            <h4>管道分布</h4>
            <div class="hcm-stage-strip">
              <div v-for="stage in PIPELINE_STAGES" :key="stage.key" class="hcm-stage-chip">
                <span>{{ stage.label }}</span>
                <b>{{ stageCounts[stage.key] || 0 }}</b>
              </div>
            </div>
          </section>

          <section class="hcm-detail-block">
            <h4>关联候选人</h4>
            <div v-if="!candidates.length" class="hcm-empty-line hcm-muted">暂无在途候选人</div>
            <div v-else class="hcm-table-wrap">
              <table class="hcm-table">
                <thead>
                  <tr>
                    <th>候选人</th>
                    <th>当前阶段</th>
                    <th>来源</th>
                    <th>评分</th>
                    <th>下次面试</th>
                    <th class="right">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="item in candidates" :key="item.id">
                    <td>
                      <span class="hcm-cell-main">{{ item.name }}</span>
                      <span class="hcm-cell-sub hcm-muted">{{ item.currentCompany || '—' }}</span>
                    </td>
                    <td>
                      <span class="hcm-badge" :class="`tone-${stageMeta(item.stage).tone}`">{{ stageMeta(item.stage).label }}</span>
                    </td>
                    <td>{{ item.source }}</td>
                    <td>{{ item.rating || '—' }}</td>
                    <td>{{ item.nextInterviewAt || '待安排' }}</td>
                    <td class="right">
                      <button class="hcm-btn small ghost" type="button" @click="emit('open-candidate', item.id)">候选人详情</button>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>
        </template>
      </div>

      <div class="hcm-modal-foot">
        <span v-if="!canWrite" class="hcm-muted hcm-foot-hint">状态调整已禁用：缺少 hcm:recruit:write 权限</span>
        <button
          v-for="action in availableActions"
          :key="action.status"
          class="hcm-btn"
          :class="{ danger: action.danger }"
          type="button"
          @click="emit('status-change', action.status)"
        >
          {{ action.label }}
        </button>
        <button class="hcm-btn ghost" type="button" @click="emit('close')">关闭</button>
      </div>
    </div>
  </div>
</template>
