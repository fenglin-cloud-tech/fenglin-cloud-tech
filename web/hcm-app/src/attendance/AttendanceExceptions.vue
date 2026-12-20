<script setup>
import { onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { EXCEPTION_STATUSES, exceptionStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canAppeal: { type: Boolean, default: false },
  canResolve: { type: Boolean, default: false },
  mine: { type: Boolean, default: false }
})

const status = ref('ALL')
const list = reactive({ items: [], loading: false, error: '', summary: null })
const notice = ref('')
const modal = reactive({ open: false, mode: 'appeal', item: null, reason: '', result: '改判正常', remark: '', error: '', busy: false })

async function load() {
  list.loading = true
  list.error = ''
  try {
    const data = await props.client.attendanceExceptions({
      status: status.value,
      mine: props.mine ? '1' : ''
    })
    list.items = data?.items || []
    list.summary = data?.summary || null
  } catch (e) {
    list.error = e.message || '考勤异常加载失败'
  } finally {
    list.loading = false
  }
}

function openAppeal(item) {
  modal.mode = 'appeal'
  modal.item = item
  modal.reason = ''
  modal.error = ''
  modal.open = true
}

function openResolve(item) {
  modal.mode = 'resolve'
  modal.item = item
  modal.result = '改判正常'
  modal.remark = ''
  modal.error = ''
  modal.open = true
}

function closeModal() {
  if (modal.busy) {
    return
  }
  modal.open = false
  modal.item = null
}

async function submitModal() {
  if (!modal.item || modal.busy) {
    return
  }
  if (modal.mode === 'appeal' && !modal.reason.trim()) {
    modal.error = '请填写申诉理由'
    return
  }
  if (modal.mode === 'resolve' && !modal.remark.trim()) {
    modal.error = '请填写处理说明'
    return
  }
  modal.busy = true
  modal.error = ''
  try {
    if (modal.mode === 'appeal') {
      await props.client.appealAttendanceException(modal.item.id, { reason: modal.reason.trim() })
      notice.value = `已提交 ${modal.item.date} 的异常申诉，等待 HR 处理`
    } else {
      await props.client.resolveAttendanceException(modal.item.id, {
        result: modal.result,
        remark: modal.remark.trim()
      })
      notice.value = `已处理 ${modal.item.date} 的考勤异常`
    }
    modal.open = false
    modal.item = null
    await load()
  } catch (e) {
    modal.error = e.message || '操作失败，请稍后重试'
  } finally {
    modal.busy = false
  }
}

onMounted(load)

defineExpose({ load })
</script>

<template>
  <div class="att-exceptions">
    <section class="att-filter-bar">
      <div class="att-chips">
        <button
          class="att-chip"
          :class="{ active: status === 'ALL' }"
          type="button"
          @click="status = 'ALL'; load()"
        >
          全部
        </button>
        <button
          v-for="item in EXCEPTION_STATUSES"
          :key="item.value"
          class="att-chip"
          :class="{ active: status === item.value }"
          type="button"
          @click="status = item.value; load()"
        >
          {{ item.label }}
        </button>
      </div>
      <span v-if="list.summary" class="hcm-muted">
        待处理 {{ list.summary.open }} · 申诉中 {{ list.summary.appealing }} · 已处理 {{ list.summary.resolved }}
      </span>
      <button class="hcm-btn small" type="button" @click="load">刷新</button>
    </section>

    <p v-if="notice" class="att-notice" role="status">{{ notice }}</p>

    <StatusState v-if="list.loading" state="loading" title="正在加载考勤异常…" />
    <StatusState
      v-else-if="list.error"
      state="error"
      title="考勤异常加载失败"
      :description="list.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!list.items.length"
      state="empty"
      title="暂无考勤异常"
      description="迟到、早退、缺卡与定位异常会产生记录，可在此提交申诉。"
    />

    <ul v-else class="att-exc-list">
      <li v-for="item in list.items" :key="item.id" class="att-exc-item">
        <div class="att-exc-head">
          <div class="att-exc-title">
            <span class="att-exc-type">{{ item.typeLabel }}</span>
            <strong>{{ item.date }}</strong>
            <span class="hcm-badge" :class="`tone-${exceptionStatusMeta(item.status).tone}`">
              {{ exceptionStatusMeta(item.status).label }}
            </span>
          </div>
          <div class="att-exc-actions">
            <button
              v-if="canAppeal && item.status === 'OPEN'"
              class="hcm-btn small"
              type="button"
              @click="openAppeal(item)"
            >
              提交申诉
            </button>
            <button
              v-if="canResolve && item.status !== 'RESOLVED'"
              class="hcm-btn small primary"
              type="button"
              @click="openResolve(item)"
            >
              处理申诉
            </button>
          </div>
        </div>
        <p class="att-exc-detail">{{ item.detail }}</p>
        <p class="hcm-muted att-exc-meta">{{ item.shiftName }} · {{ item.applicant }}</p>
        <div v-if="item.appeal" class="att-exc-block">
          <span class="att-exc-label">申诉理由</span>
          <p>{{ item.appeal.reason }}</p>
          <span class="hcm-muted">提交于 {{ item.appeal.submittedAt }}</span>
        </div>
        <div v-if="item.resolution" class="att-exc-block is-resolved">
          <span class="att-exc-label">处理结果</span>
          <p>{{ item.resolution.result }} · {{ item.resolution.remark }}</p>
          <span class="hcm-muted">{{ item.resolution.resolvedBy }} · {{ item.resolution.resolvedAt }}</span>
        </div>
      </li>
    </ul>

    <div v-if="modal.open" class="hcm-mask" role="dialog" aria-modal="true" aria-label="考勤异常处理">
      <div class="hcm-modal att-modal-sm">
        <div class="hcm-modal-head">
          <div>
            <h3>{{ modal.mode === 'appeal' ? '提交异常申诉' : '处理异常申诉' }}</h3>
            <p class="hcm-muted hcm-modal-sub">
              {{ modal.item?.date }} · {{ modal.item?.typeLabel }} · {{ modal.item?.applicant }}
            </p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="closeModal">×</button>
        </div>
        <div class="hcm-modal-body">
          <template v-if="modal.mode === 'appeal'">
            <label class="hcm-field">
              <span>申诉理由</span>
              <textarea
                v-model="modal.reason"
                rows="4"
                aria-label="申诉理由"
                placeholder="请说明当日异常情况，如外勤、交通故障、设备定位问题"
              />
            </label>
          </template>
          <template v-else>
            <label class="hcm-field">
              <span>处理结果</span>
              <select v-model="modal.result" aria-label="处理结果">
                <option value="改判正常">改判正常</option>
                <option value="维持原判">维持原判</option>
                <option value="按请假处理">按请假处理</option>
              </select>
            </label>
            <label class="hcm-field att-reason-field">
              <span>处理说明</span>
              <textarea v-model="modal.remark" rows="3" aria-label="处理说明" placeholder="记录核实情况与处理依据" />
            </label>
          </template>
          <p v-if="modal.error" class="hcm-form-error" role="alert">{{ modal.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn" type="button" :disabled="modal.busy" @click="closeModal">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="modal.busy" @click="submitModal">
            {{ modal.busy ? '提交中…' : '确认提交' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
