<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { budgetVersionActionState } from './actions'
import {
  BUDGET_PERMISSIONS,
  budgetModelStatusMeta,
  budgetVersionStatusMeta,
  dimensionLabel,
  percentText
} from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  modelId: { type: String, required: true },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['back', 'changed'])

const data = ref(null)
const loading = ref(true)
const error = ref('')
const busyId = ref('')
const toast = ref('')
const rejectTarget = ref(null)
const rejectReason = ref('')
const rejecting = ref(false)
const rejectError = ref('')
let toastTimer = null

const model = computed(() => data.value?.model || null)
const versions = computed(() => data.value?.versions || [])
const realMode = computed(() => props.client?.mock === false)
const creating = ref(false)

async function createVersion() {
  creating.value = true
  try {
    await props.client.createBudgetVersion(props.modelId)
    showToast('已复制当前版本新建草稿版本，请到「版本编制」调整预算项')
    await load()
    emit('changed', '')
  } catch (e) {
    showToast(e.message || '新建版本失败')
  } finally {
    creating.value = false
  }
}

function can(permission) {
  if (permission === BUDGET_PERMISSIONS.WRITE) {
    return props.canWrite
  }
  if (permission === BUDGET_PERMISSIONS.APPROVE) {
    return props.canApprove
  }
  return false
}

function actionState(version) {
  return budgetVersionActionState(version, {
    can,
    userName: props.userName,
    allowReject: props.client?.mock !== false
  })
}

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 4000)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.budgetModel(props.modelId)
  } catch (e) {
    error.value = e.message || '预算模型加载失败'
  } finally {
    loading.value = false
  }
}

async function runAction(version, action) {
  const state = actionState(version)[action]
  if (!state?.allowed) {
    showToast(state?.reason || '当前操作不可用')
    return
  }
  if (action === 'reject') {
    rejectTarget.value = version
    rejectReason.value = ''
    rejectError.value = ''
    return
  }
  busyId.value = version.id
  try {
    if (action === 'submit') {
      await props.client.submitBudgetVersion(version.id)
      showToast(`版本 ${version.no} 已提交审批`)
    } else if (action === 'approve') {
      await props.client.approveBudgetVersion(version.id)
      showToast(`版本 ${version.no} 审批通过`)
    } else if (action === 'lock') {
      await props.client.lockBudgetVersion(version.id)
      showToast(`版本 ${version.no} 已锁定为执行基线`)
    }
    await load()
    emit('changed', '')
  } catch (e) {
    showToast(e.message || '预算版本操作失败')
  } finally {
    busyId.value = ''
  }
}

async function submitReject() {
  if (!rejectTarget.value) {
    return
  }
  rejecting.value = true
  rejectError.value = ''
  try {
    if (!rejectReason.value.trim()) {
      throw new Error('请填写驳回原因')
    }
    await props.client.rejectBudgetVersion(rejectTarget.value.id, { comment: rejectReason.value.trim() })
    showToast(`版本 ${rejectTarget.value.no} 已驳回`)
    rejectTarget.value = null
    await load()
    emit('changed', '')
  } catch (e) {
    rejectError.value = e.message || '驳回失败'
  } finally {
    rejecting.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="fin-party-detail">
    <div class="fin-detail-bar">
      <button class="fin-btn small" type="button" @click="emit('back')">返回模型列表</button>
      <span class="fin-muted">{{ model?.code || modelId }}</span>
      <button
        v-if="realMode && canWrite"
        class="fin-btn small primary"
        type="button"
        :disabled="creating || !model"
        @click="createVersion"
      >
        {{ creating ? '创建中…' : '新建草稿版本' }}
      </button>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载预算模型详情…" />
    <StatusState v-else-if="error" state="error" title="预算模型详情加载失败" :description="error" @retry="load" />

    <template v-else-if="model">
      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>{{ model.name }}</h3>
            <p class="fin-muted">{{ model.description }}</p>
          </div>
          <StatusBadge :label="budgetModelStatusMeta(model.status).label" :tone="budgetModelStatusMeta(model.status).tone" />
        </div>
        <dl class="fin-kv fin-detail-kv">
          <div>
            <dt>模型编码</dt>
            <dd>{{ model.code }}</dd>
          </div>
          <div>
            <dt>预算年度</dt>
            <dd>{{ model.year }} 年</dd>
          </div>
          <div>
            <dt>适用范围</dt>
            <dd>{{ model.scope }}</dd>
          </div>
          <div>
            <dt>负责人</dt>
            <dd>{{ model.owner }}</dd>
          </div>
          <div>
            <dt>编制维度</dt>
            <dd>{{ (model.dimensionKeys || []).map(dimensionLabel).join(' / ') || '—' }}</dd>
          </div>
          <div>
            <dt>创建日期</dt>
            <dd>{{ model.createdAt || '—' }}</dd>
          </div>
        </dl>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>预算版本</h3>
            <p class="fin-muted">提交 → 审批 → 锁定后成为执行基线；锁定版本不可修改编制数据。</p>
          </div>
          <span class="fin-muted">共 {{ versions.length }} 个版本</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>版本</th>
                <th>状态</th>
                <th>编制人</th>
                <th>提交 / 审批</th>
                <th class="right">预算总额</th>
                <th class="right">执行率</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="version in versions" :key="version.id">
                <td>
                  <span class="fin-cell-main">{{ version.no }} · {{ version.name }}</span>
                  <span class="fin-cell-sub fin-muted">{{ version.isCurrent ? '当前执行版本' : '历史 / 草拟版本' }}</span>
                </td>
                <td>
                  <StatusBadge :label="budgetVersionStatusMeta(version.status).label" :tone="budgetVersionStatusMeta(version.status).tone" />
                  <span v-if="version.rejectReason" class="fin-cell-sub fin-danger-text">{{ version.rejectReason }}</span>
                </td>
                <td>{{ version.createdBy }}</td>
                <td>
                  <span class="fin-cell-main">{{ version.submittedAt || '—' }}</span>
                  <span class="fin-cell-sub fin-muted">{{ version.approvedBy ? `${version.approvedBy} · ${version.approvedAt || ''}` : '待审批' }}</span>
                </td>
                <td class="right fin-num">{{ money(version.totals?.budget) }}</td>
                <td class="right fin-num">{{ percentText(version.totals?.rate) }}</td>
                <td class="right">
                  <div class="fin-row-actions">
                    <button
                      v-if="actionState(version).submit.visible"
                      class="fin-btn small"
                      type="button"
                      :disabled="busyId === version.id || !actionState(version).submit.allowed"
                      :title="actionState(version).submit.reason"
                      @click="runAction(version, 'submit')"
                    >
                      提交
                    </button>
                    <button
                      v-if="actionState(version).approve.visible"
                      class="fin-btn small"
                      type="button"
                      :disabled="busyId === version.id || !actionState(version).approve.allowed"
                      :title="actionState(version).approve.reason"
                      @click="runAction(version, 'approve')"
                    >
                      审批
                    </button>
                    <button
                      v-if="actionState(version).reject.visible"
                      class="fin-btn small"
                      type="button"
                      :disabled="busyId === version.id || !actionState(version).reject.allowed"
                      :title="actionState(version).reject.reason"
                      @click="runAction(version, 'reject')"
                    >
                      驳回
                    </button>
                    <button
                      v-if="actionState(version).lock.visible"
                      class="fin-btn small"
                      type="button"
                      :disabled="busyId === version.id || !actionState(version).lock.allowed"
                      :title="actionState(version).lock.reason"
                      @click="runAction(version, 'lock')"
                    >
                      锁定
                    </button>
                    <span v-if="!actionState(version).submit.visible && !actionState(version).approve.visible" class="fin-muted">—</span>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <div v-if="rejectTarget" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="驳回预算版本">
        <div class="fin-modal-head">
          <div>
            <h3>驳回 {{ rejectTarget.no }} · {{ rejectTarget.name }}</h3>
            <p class="fin-modal-sub fin-muted">驳回原因会记录在版本时间线，编制人可修改后重新提交。</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="rejectTarget = null">×</button>
        </div>
        <div class="fin-modal-body">
          <label class="fin-field">
            <span>驳回原因</span>
            <textarea v-model="rejectReason" rows="4" placeholder="请说明金额、口径或依据方面的问题"></textarea>
          </label>
          <p v-if="rejectError" class="fin-form-error">{{ rejectError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="rejectTarget = null">取消</button>
          <button class="fin-btn danger" type="button" :disabled="rejecting" @click="submitReject">
            {{ rejecting ? '提交中…' : '确认驳回' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
