<script setup>
import { computed, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { VISITOR_STATUSES, VISITOR_STATUS_MAP } from '../../constants'
import { countVisitors } from '../../facility'
import { visitorActionState } from '../../permissions'

const props = defineProps({
  visitors: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  can: { type: Function, default: () => false },
  writeState: { type: Object, default: () => ({ visible: false, allowed: false, reason: '' }) },
  approveState: { type: Object, default: () => ({ visible: false, allowed: false, reason: '' }) }
})

const emit = defineEmits(['create', 'action', 'retry'])

const status = ref('ALL')
const keyword = ref('')

const stats = computed(() => countVisitors(props.visitors))

const filtered = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return props.visitors.filter(item => {
    if (status.value !== 'ALL' && item.status !== status.value) {
      return false
    }
    if (!text) {
      return true
    }
    return [item.name, item.company, item.host, item.phone, item.badgeNo]
      .join(' ')
      .toLowerCase()
      .includes(text)
  })
})

function actionOf(visitor) {
  return visitorActionState(visitor, { can: props.can })
}

function statusMeta(visitor) {
  return VISITOR_STATUS_MAP[visitor.status] || { label: visitor.status, tone: 'gray' }
}

function fire(visitor, action) {
  emit('action', { visitor, action })
}
</script>

<template>
  <StatusState v-if="error" state="error" title="访客数据加载失败" :description="error" @retry="emit('retry')" />

  <div v-else class="eam-visitor-layout">
    <section class="eam-visitor-stats">
      <div class="eam-visitor-stat">
        <span>今日预约</span>
        <strong>{{ stats.total }}</strong>
      </div>
      <div class="eam-visitor-stat is-warn">
        <span>待审批</span>
        <strong>{{ stats.pending }}</strong>
      </div>
      <div class="eam-visitor-stat is-info">
        <span>已通过待入场</span>
        <strong>{{ stats.approved }}</strong>
      </div>
      <div class="eam-visitor-stat is-ok">
        <span>当前在场</span>
        <strong>{{ stats.onSite }}</strong>
      </div>
      <div class="eam-visitor-stat">
        <span>已离场</span>
        <strong>{{ stats.finished }}</strong>
      </div>
    </section>

    <section class="eam-table-wrap">
      <div class="eam-seat-toolbar">
        <div>
          <h2>访客预约与放行</h2>
          <span class="eam-muted">
            共 {{ filtered.length }} 条
            <template v-if="!approveState?.visible"> · {{ approveState?.reason }}</template>
          </span>
        </div>
        <div class="eam-filters">
          <label class="eam-field">
            <span class="eam-field-label">状态</span>
            <select v-model="status" class="eam-select">
              <option value="ALL">全部状态</option>
              <option v-for="item in VISITOR_STATUSES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <div class="eam-search">
            <input v-model="keyword" class="eam-input" type="search" placeholder="姓名 / 单位 / 接待人 / 访客码" />
          </div>
          <button
            class="eam-btn small primary"
            type="button"
            :disabled="!writeState?.allowed"
            :title="writeState?.allowed ? '登记访客预约' : writeState?.reason"
            @click="emit('create')"
          >
            访客登记
          </button>
        </div>
      </div>

      <div style="overflow-x: auto;">
        <table class="eam-table" aria-label="访客预约">
          <thead>
            <tr>
              <th style="width: 140px;">访客</th>
              <th>单位 / 事由</th>
              <th style="width: 130px;">接待人</th>
              <th style="width: 150px;">来访时间</th>
              <th style="width: 96px;">状态</th>
              <th style="width: 130px;">通行凭证</th>
              <th style="width: 210px;"></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="visitor in filtered" :key="visitor.id">
              <td>
                <div class="eam-cell-main">
                  <strong>{{ visitor.name }}</strong>
                  <span class="eam-cell-sub">{{ visitor.phone || '—' }}</span>
                </div>
              </td>
              <td>
                <div class="eam-cell-main">
                  <span>{{ visitor.company }}</span>
                  <span class="eam-cell-sub">{{ visitor.purpose }}</span>
                </div>
              </td>
              <td>{{ visitor.host }}<span class="eam-cell-sub"> · {{ visitor.hostDept || '—' }}</span></td>
              <td class="eam-num">{{ visitor.visitDate }} {{ visitor.visitTime }}</td>
              <td>
                <StatusBadge :label="statusMeta(visitor).label" :tone="statusMeta(visitor).tone" />
              </td>
              <td>
                <div class="eam-cell-main">
                  <span class="eam-cell-no">{{ visitor.badgeNo || '—' }}</span>
                  <span class="eam-cell-sub">{{ visitor.gate }}</span>
                </div>
              </td>
              <td>
                <div class="eam-task-row-actions">
                  <button
                    v-if="actionOf(visitor).approve.visible"
                    class="eam-btn small primary"
                    type="button"
                    :disabled="!actionOf(visitor).approve.allowed"
                    :title="actionOf(visitor).approve.reason || '审批通过并生成访客码'"
                    @click="fire(visitor, 'approve')"
                  >
                    通过
                  </button>
                  <button
                    v-if="actionOf(visitor).reject.visible"
                    class="eam-btn small danger"
                    type="button"
                    :disabled="!actionOf(visitor).reject.allowed"
                    :title="actionOf(visitor).reject.reason || '驳回预约'"
                    @click="fire(visitor, 'reject')"
                  >
                    驳回
                  </button>
                  <button
                    v-if="actionOf(visitor).checkIn.visible"
                    class="eam-btn small primary"
                    type="button"
                    :disabled="!actionOf(visitor).checkIn.allowed"
                    :title="actionOf(visitor).checkIn.reason || '核验后放行入场'"
                    @click="fire(visitor, 'check-in')"
                  >
                    放行
                  </button>
                  <button
                    v-if="actionOf(visitor).checkOut.visible"
                    class="eam-btn small"
                    type="button"
                    :disabled="!actionOf(visitor).checkOut.allowed"
                    :title="actionOf(visitor).checkOut.reason || '登记离场'"
                    @click="fire(visitor, 'check-out')"
                  >
                    离场
                  </button>
                  <button
                    v-if="actionOf(visitor).cancel.visible"
                    class="eam-btn small ghost"
                    type="button"
                    :disabled="!actionOf(visitor).cancel.allowed"
                    :title="actionOf(visitor).cancel.reason || '取消预约'"
                    @click="fire(visitor, 'cancel')"
                  >
                    取消
                  </button>
                </div>
              </td>
            </tr>
            <tr v-if="!filtered.length">
              <td colspan="7" class="eam-muted" style="text-align: center; padding: 26px;">
                当前筛选条件下没有访客预约。
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>
