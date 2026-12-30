<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { integer, dateText, percent } from '../format'

const props = defineProps({
  plans: { type: Array, default: () => [] },
  plan: { type: Object, default: null },
  selectedId: { type: String, default: '' },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  planLoading: { type: Boolean, default: false },
  planError: { type: String, default: '' },
  writeState: { type: Object, default: () => ({ visible: false, allowed: false, reason: '' }) }
})

const emit = defineEmits([
  'select',
  'create',
  'check',
  'handle',
  'surplus',
  'start',
  'close',
  'retry',
  'retry-plan'
])

const tasks = computed(() => props.plan?.tasks || [])

const checkedCount = computed(() => tasks.value.filter(item => item.result !== 'PENDING').length)

const progress = computed(() =>
  tasks.value.length ? checkedCount.value / tasks.value.length : 0
)

const differenceTasks = computed(() =>
  tasks.value.filter(item => ['MISSING', 'SURPLUS'].includes(item.result) && !item.handled)
)

function canCheck(task) {
  return (
    props.writeState?.allowed &&
    props.plan?.status === 'IN_PROGRESS' &&
    task.result === 'PENDING'
  )
}

function canHandle(task) {
  return (
    props.writeState?.allowed &&
    ['MISSING', 'SURPLUS'].includes(task.result) &&
    !task.handled
  )
}

function checkTitle(task) {
  if (!props.writeState?.allowed) {
    return props.writeState?.reason || '缺少盘点录入权限'
  }
  if (props.plan?.status !== 'IN_PROGRESS') {
    return '盘点计划未开始，请先开始盘点'
  }
  return task.result === 'PENDING' ? '录入实盘结果' : '已录入，如需变更请重新录入'
}
</script>

<template>
  <StatusState v-if="error" state="error" title="盘点计划加载失败" :description="error" @retry="emit('retry')" />

  <div v-else class="eam-inventory-layout">
    <section>
      <div class="eam-summary-line" style="padding-bottom: 8px;">
        <span>盘点计划 <strong>{{ plans.length }}</strong> 个</span>
        <span class="eam-muted">按计划日期倒序</span>
      </div>

      <StatusState v-if="loading && !plans.length" state="loading" title="正在加载盘点计划…" />
      <StatusState
        v-else-if="!plans.length"
        state="empty"
        title="暂无盘点计划"
        description="点击「新建盘点计划」按范围下发盘点任务。"
      />
      <div v-else class="eam-plan-list">
        <button
          v-for="item in plans"
          :key="item.id"
          class="eam-plan-card"
          :class="{ active: item.id === selectedId }"
          type="button"
          @click="emit('select', item.id)"
        >
          <h3>{{ item.name }}</h3>
          <div class="eam-plan-meta">
            <span class="eam-cell-no">{{ item.code }}</span>
            <StatusBadge :value="item.status" kind="plan" />
          </div>
          <div class="eam-plan-meta">
            <span>{{ item.scope || '全公司' }} · {{ item.owner || '—' }}</span>
            <span>{{ dateText(item.plannedDate) }}</span>
          </div>
          <div class="eam-plan-progress">
            <div class="eam-plan-meta">
              <span>已盘 {{ integer(item.checkedCount) }} / {{ integer(item.taskCount) }}</span>
              <span v-if="item.surplusCount || item.deficitCount" class="eam-warn-text">
                盘盈 {{ integer(item.surplusCount) }} · 盘亏 {{ integer(item.deficitCount) }}
              </span>
              <span v-else class="eam-muted">无差异</span>
            </div>
            <div class="eam-progress">
              <div
                class="eam-progress-fill"
                :style="{ width: `${item.taskCount ? Math.max(2, (item.checkedCount / item.taskCount) * 100) : 0}%` }"
              ></div>
            </div>
          </div>
        </button>
      </div>
    </section>

    <section class="eam-card">
      <StatusState v-if="planLoading && !plan" state="loading" title="正在加载盘点任务…" />
      <StatusState
        v-else-if="planError"
        state="error"
        title="盘点任务加载失败"
        :description="planError"
        @retry="emit('retry-plan')"
      />
      <template v-else-if="plan">
        <header class="eam-card-head" style="align-items: flex-start;">
          <div>
            <h2 style="font-family: 'Noto Serif SC', 'Songti SC', Georgia, serif; font-size: 15px;">
              {{ plan.name }}
            </h2>
            <div class="eam-detail-meta" style="margin-top: 4px;">
              <span class="eam-cell-no">{{ plan.code }}</span>
              <StatusBadge :value="plan.status" kind="plan" />
              <span>{{ plan.scope || '全公司' }}</span>
              <span>· 负责人 {{ plan.owner || '—' }}</span>
              <span>· 计划 {{ dateText(plan.plannedDate) }}</span>
            </div>
          </div>
          <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap;">
            <span class="eam-muted" style="font-size: 11.5px;">
              进度 {{ percent(progress) }}（{{ checkedCount }}/{{ tasks.length }}）
            </span>
            <button
              v-if="plan.status === 'DRAFT'"
              class="eam-btn small primary"
              type="button"
              :disabled="!writeState?.allowed"
              :title="writeState?.allowed ? '开始盘点后可录入实盘结果' : writeState?.reason"
              @click="emit('start')"
            >
              开始盘点
            </button>
            <button
              v-if="plan.status === 'IN_PROGRESS'"
              class="eam-btn small"
              type="button"
              :disabled="!writeState?.allowed"
              :title="writeState?.allowed ? '登记账外实物资产' : writeState?.reason"
              @click="emit('surplus')"
            >
              登记盘盈
            </button>
            <button
              v-if="plan.status === 'IN_PROGRESS'"
              class="eam-btn small"
              type="button"
              :disabled="!writeState?.allowed"
              :title="writeState?.allowed ? '全部盘完且差异处理后可结束' : writeState?.reason"
              @click="emit('close')"
            >
              结束盘点
            </button>
          </div>
        </header>

        <div v-if="plan.remark" class="eam-inline-note" style="margin: 12px 16px 0;">
          <span aria-hidden="true">◆</span>
          <span>{{ plan.remark }}</span>
        </div>

        <div v-if="plan.status === 'COMPLETED'" class="eam-inline-note" style="margin: 12px 16px 0; background: #e6f4ee; border-color: #cbe4d8; color: #1d6f56;">
          <span aria-hidden="true">◆</span>
          <span>盘点计划已完成，差异已全部处理，结果归档至资产变更时间线。</span>
        </div>

        <div class="eam-card-body" style="padding: 12px 16px 0;">
          <div class="eam-summary-line" style="padding: 0 0 10px;">
            <span>盘点任务 <strong>{{ tasks.length }}</strong> 项</span>
            <span>已盘 <strong>{{ checkedCount }}</strong> 项</span>
            <span>差异 <strong class="eam-warn-text">{{ differenceTasks.length }}</strong> 项</span>
            <span v-if="!writeState?.visible" class="eam-muted">当前角色仅可查看盘点结果</span>
          </div>
        </div>

        <div style="overflow-x: auto;">
          <table class="eam-table" aria-label="盘点任务">
            <thead>
              <tr>
                <th style="width: 128px;">资产编号</th>
                <th>资产名称</th>
                <th style="width: 148px;">台账地点</th>
                <th style="width: 148px;">实盘地点</th>
                <th style="width: 92px;">盘点结果</th>
                <th style="width: 96px;">差异处理</th>
                <th style="width: 158px;"></th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="task in tasks" :key="task.id">
                <td class="eam-cell-no">{{ task.assetNo }}</td>
                <td>
                  <div class="eam-cell-main">
                    <strong>{{ task.name }}</strong>
                    <span class="eam-cell-sub">{{ task.categoryName || '—' }} · {{ task.departmentName || '—' }}</span>
                  </div>
                </td>
                <td>{{ task.expectedLocationName || '—' }}</td>
                <td>{{ task.actualLocationName || '—' }}</td>
                <td><StatusBadge :value="task.result" kind="task" /></td>
                <td>
                  <span v-if="task.handled" class="eam-badge ok">已处理</span>
                  <span v-else-if="['MISSING', 'SURPLUS'].includes(task.result)" class="eam-badge warn">待处理</span>
                  <span v-else class="eam-muted">—</span>
                </td>
                <td>
                  <div class="eam-task-row-actions">
                    <button
                      class="eam-btn small ghost"
                      type="button"
                      :disabled="!canCheck(task)"
                      :title="checkTitle(task)"
                      @click="emit('check', task)"
                    >
                      录入
                    </button>
                    <button
                      v-if="['MISSING', 'SURPLUS'].includes(task.result)"
                      class="eam-btn small"
                      type="button"
                      :disabled="!canHandle(task)"
                      :title="writeState?.allowed ? '处理盘点差异' : writeState?.reason"
                      @click="emit('handle', task)"
                    >
                      处理差异
                    </button>
                  </div>
                </td>
              </tr>
              <tr v-if="!tasks.length">
                <td colspan="7" class="eam-muted" style="text-align: center; padding: 24px;">
                  该计划尚未生成盘点任务，可按范围重新创建。
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
      <StatusState
        v-else
        state="empty"
        title="请选择左侧盘点计划"
        description="选择计划后查看任务、录入实盘结果并处理差异。"
      />
    </section>
  </div>
</template>
