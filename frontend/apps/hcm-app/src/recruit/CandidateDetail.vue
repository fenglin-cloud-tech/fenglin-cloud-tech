<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import {
  INTERVIEW_RESULTS,
  PIPELINE_STAGES,
  interviewResultMeta,
  interviewStatusMeta,
  interviewTypeLabel,
  nextStage,
  offerStatusMeta,
  stageIndex,
  stageMeta
} from './constants'

const props = defineProps({
  detail: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false }
})

const emit = defineEmits(['close', 'retry', 'changed', 'convert'])

const candidate = computed(() => props.detail?.candidate || null)
const interviews = computed(() => props.detail?.interviews || [])
const offer = computed(() => props.detail?.offer || props.detail?.candidate?.offer || null)
const timeline = computed(() => props.detail?.timeline || [])

const busy = ref('')
const actionError = ref('')
const toast = ref('')

const rejectOpen = ref(false)
const rejectReason = ref('')
const offerFormOpen = ref(false)
const offerForm = reactive({ level: 'P5', salary: '', bonus: '2 个月', expectedOnboardDate: '' })
const feedbackId = ref('')
const feedback = reactive({ score: 4, result: 'PASS', strengths: '', concerns: '', conclusion: '' })
const offerAction = reactive({ open: false, action: 'approve', comment: '' })

const canAdvance = computed(() =>
  Boolean(nextStage(candidate.value?.stage)) && candidate.value?.status !== 'REJECTED')
const alreadyConverted = computed(() => Boolean(candidate.value?.convertedEmployeeId))
// 契约候选人状态机 REJECTED 为终态，真实模式由适配层标记 canRestore=false
const canRestore = computed(() => props.detail?.canRestore !== false)

function flash(text) {
  toast.value = text
  setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function run(key, task, success) {
  if (busy.value) {
    return
  }
  busy.value = key
  actionError.value = ''
  try {
    await task()
    flash(success)
    emit('changed', success)
  } catch (e) {
    actionError.value = e.message || '操作失败，请稍后重试'
  } finally {
    busy.value = ''
  }
}

function advance() {
  const target = nextStage(candidate.value?.stage)
  if (!target) {
    return
  }
  if (target === 'HIRED' && !alreadyConverted.value) {
    flash('请先通过「转员工」完成入职建档')
    return
  }
  run('advance', () => props.client.moveCandidateStage(candidate.value.id, target), `已流转到「${stageMeta(target).label}」`)
}

function reject() {
  if (!rejectReason.value.trim()) {
    actionError.value = '请填写淘汰原因'
    return
  }
  run('reject', () => props.client.rejectCandidate(candidate.value.id, { reason: rejectReason.value.trim() }), '候选人已标记为淘汰')
    .then(() => {
      rejectOpen.value = false
      rejectReason.value = ''
    })
}

function restore() {
  run('restore', () => props.client.restoreCandidate(candidate.value.id), '候选人已恢复至管道')
}

function createOffer() {
  run('offer', () => props.client.createOffer({
    candidateId: candidate.value.id,
    level: offerForm.level,
    salary: offerForm.salary || candidate.value.expectedSalary,
    bonus: offerForm.bonus,
    expectedOnboardDate: offerForm.expectedOnboardDate || null
  }), 'Offer 已提交审批').then(() => {
    offerFormOpen.value = false
  })
}

function submitFeedback() {
  if (!feedback.conclusion.trim()) {
    actionError.value = '请填写面试结论'
    return
  }
  run('feedback', () => props.client.submitInterviewFeedback(feedbackId.value, { ...feedback }), '面试反馈已提交')
    .then(() => {
      feedbackId.value = ''
      feedback.strengths = ''
      feedback.concerns = ''
      feedback.conclusion = ''
    })
}

function submitOfferAction() {
  if (offerAction.action === 'reject' && !offerAction.comment.trim()) {
    actionError.value = '驳回 Offer 时请填写原因'
    return
  }
  const task = offerAction.action === 'approve'
    ? props.client.approveOffer(offer.value.id, { comment: offerAction.comment })
    : props.client.rejectOffer(offer.value.id, { comment: offerAction.comment })
  run('offer-action', () => task, offerAction.action === 'approve' ? 'Offer 已审批通过' : 'Offer 已驳回')
    .then(() => {
      offerAction.open = false
      offerAction.comment = ''
    })
}

function acceptOffer() {
  run('accept', () => props.client.acceptOffer(offer.value.id, {}), '候选人已接受 Offer，进入待入职')
}

function convert() {
  emit('close')
  emit('convert', candidate.value)
}

function openOfferAction(action) {
  offerAction.action = action
  offerAction.comment = ''
  offerAction.open = true
}
</script>

<template>
  <div class="hcm-mask" @click.self="emit('close')">
    <div class="hcm-modal wide" role="dialog" aria-modal="true" aria-label="候选人详情">
      <div class="hcm-modal-head">
        <div>
          <h3>{{ candidate?.name || '候选人详情' }}</h3>
          <p class="hcm-modal-sub hcm-muted">
            <span>{{ candidate?.requisitionTitle }}</span>
            <span v-if="candidate" class="hcm-badge" :class="`tone-${stageMeta(candidate.stage).tone}`">{{ stageMeta(candidate.stage).label }}</span>
            <span v-if="candidate?.status === 'REJECTED'" class="hcm-badge tone-gray">已淘汰</span>
            <span>{{ candidate?.source }}</span>
          </p>
        </div>
        <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>

      <div class="hcm-modal-body">
        <StatusState v-if="loading" state="loading" title="正在加载候选人详情…" />
        <StatusState v-else-if="error" state="error" title="候选人详情加载失败" :description="error" @retry="emit('retry')" />
        <template v-else-if="candidate">
          <p v-if="actionError" class="hcm-form-error">{{ actionError }}</p>

          <div class="hcm-candidate-layout">
            <div class="hcm-candidate-main">
              <section class="hcm-detail-block">
                <div class="hcm-person hcm-person-lg">
                  <span class="hcm-avatar xl">{{ candidate.name.slice(0, 1) }}</span>
                  <div>
                    <h4 class="hcm-name-line">{{ candidate.name }}</h4>
                    <p class="hcm-muted">
                      {{ candidate.years }} 年经验 · {{ candidate.education }} · {{ candidate.school }}
                    </p>
                    <p class="hcm-muted">{{ candidate.currentCompany }} · 期望 {{ candidate.expectedSalary }}</p>
                  </div>
                </div>
                <div class="hcm-tags">
                  <span v-for="skill in candidate.skills" :key="skill" class="hcm-tag">{{ skill }}</span>
                </div>
              </section>

              <section class="hcm-detail-block">
                <h4>联系方式与应聘信息</h4>
                <dl class="hcm-kv">
                  <dt>手机号</dt>
                  <dd>{{ candidate.phone }}</dd>
                  <dt>邮箱</dt>
                  <dd>{{ candidate.email }}</dd>
                  <dt>应聘部门</dt>
                  <dd>{{ candidate.departmentName }}</dd>
                  <dt>应聘岗位</dt>
                  <dd>{{ candidate.positionName }}</dd>
                  <dt>招聘负责人</dt>
                  <dd>{{ candidate.owner }}</dd>
                  <dt>投递日期</dt>
                  <dd>{{ candidate.appliedAt }}</dd>
                  <dt>最近更新</dt>
                  <dd>{{ candidate.updatedAt }}</dd>
                  <dt>备注</dt>
                  <dd>{{ candidate.note || '—' }}</dd>
                </dl>
              </section>

              <section class="hcm-detail-block">
                <h4>简历摘要</h4>
                <p class="hcm-detail-text">{{ candidate.resumeSummary || '暂无简历摘要' }}</p>
              </section>

              <section class="hcm-detail-block">
                <h4>面试记录</h4>
                <div v-if="!interviews.length" class="hcm-empty-line hcm-muted">暂无面试安排</div>
                <div v-else class="hcm-interview-list">
                  <article v-for="item in interviews" :key="item.id" class="hcm-interview-card">
                    <header>
                      <span class="hcm-cell-main">第 {{ item.round }} 轮 · {{ interviewTypeLabel(item.type) }}</span>
                      <span class="hcm-badge" :class="`tone-${interviewStatusMeta(item.status).tone}`">{{ interviewStatusMeta(item.status).label }}</span>
                    </header>
                    <p class="hcm-muted">
                      {{ item.scheduledAt }} · {{ item.duration }} 分钟 · {{ item.interviewer }} · {{ item.location }}
                    </p>
                    <div v-if="item.feedback" class="hcm-feedback">
                      <p><b>评分 {{ item.feedback.score }}</b><span class="hcm-badge" :class="`tone-${interviewResultMeta(item.result).tone}`">{{ interviewResultMeta(item.result).label }}</span></p>
                      <p><span class="hcm-muted">亮点：</span>{{ item.feedback.strengths || '—' }}</p>
                      <p><span class="hcm-muted">顾虑：</span>{{ item.feedback.concerns || '—' }}</p>
                      <p><span class="hcm-muted">结论：</span>{{ item.feedback.conclusion }}</p>
                    </div>
                    <button
                      v-else-if="canWrite && item.status === 'SCHEDULED'"
                      class="hcm-btn small ghost"
                      type="button"
                      @click="feedbackId = item.id"
                    >
                      提交面试反馈
                    </button>
                    <p v-else class="hcm-muted hcm-cell-sub">待面试官反馈</p>
                  </article>
                </div>
              </section>

              <section v-if="feedbackId" class="hcm-detail-block hcm-inline-form">
                <h4>提交面试反馈</h4>
                <div class="hcm-form-grid">
                  <label class="hcm-field">
                    <span>面试评分（1-5）</span>
                    <input v-model.number="feedback.score" type="number" min="1" max="5" step="0.5" />
                  </label>
                  <label class="hcm-field">
                    <span>面试结论</span>
                    <select v-model="feedback.result">
                      <option v-for="item in INTERVIEW_RESULTS" :key="item.value" :value="item.value">{{ item.label }}</option>
                    </select>
                  </label>
                </div>
                <label class="hcm-field" style="margin-top: 10px;">
                  <span>亮点</span>
                  <textarea v-model="feedback.strengths" rows="2" placeholder="候选人的优势与匹配点"></textarea>
                </label>
                <label class="hcm-field" style="margin-top: 10px;">
                  <span>顾虑</span>
                  <textarea v-model="feedback.concerns" rows="2" placeholder="需要进一步确认的风险"></textarea>
                </label>
                <label class="hcm-field" style="margin-top: 10px;">
                  <span>结论说明 *</span>
                  <textarea v-model="feedback.conclusion" rows="2" placeholder="给出明确的录用建议"></textarea>
                </label>
                <div class="hcm-inline-actions">
                  <button class="hcm-btn ghost" type="button" @click="feedbackId = ''">取消</button>
                  <button class="hcm-btn primary" type="button" :disabled="busy === 'feedback'" @click="submitFeedback">提交反馈</button>
                </div>
              </section>

              <section class="hcm-detail-block">
                <h4>操作时间线</h4>
                <ol class="hcm-timeline compact">
                  <li v-for="(item, index) in timeline" :key="`${item.at}-${index}`">
                    <span class="hcm-timeline-dot" aria-hidden="true"></span>
                    <div>
                      <p class="hcm-timeline-title">{{ item.title }}</p>
                      <p class="hcm-timeline-meta">{{ item.at }} · {{ item.operator || '系统' }}</p>
                    </div>
                  </li>
                </ol>
              </section>
            </div>

            <aside class="hcm-candidate-side">
              <section class="hcm-side-card">
                <h4>阶段进度</h4>
                <ol class="hcm-stage-rail">
                  <li
                    v-for="stage in PIPELINE_STAGES"
                    :key="stage.key"
                    :class="{
                      done: stageIndex(candidate.stage) > stageIndex(stage.key),
                      current: candidate.stage === stage.key
                    }"
                  >
                    <span class="hcm-stage-rail-dot" aria-hidden="true"></span>
                    <span>{{ stage.label }}</span>
                  </li>
                </ol>
                <p v-if="!canWrite" class="hcm-perm-hint">阶段推进已禁用：缺少 <code>hcm:recruit:write</code> 权限。</p>
                <div class="hcm-side-actions">
                  <button
                    v-if="canAdvance && candidate.status !== 'REJECTED'"
                    class="hcm-btn primary"
                    type="button"
                    :disabled="!canWrite || Boolean(busy)"
                    @click="advance"
                  >
                    推进至{{ stageMeta(nextStage(candidate.stage)).label }}
                  </button>
                  <button
                    v-if="canWrite && candidate.stage === 'ONBOARD' && !alreadyConverted"
                    class="hcm-btn"
                    type="button"
                    @click="convert"
                  >
                    转员工
                  </button>
                  <span v-if="alreadyConverted" class="hcm-badge tone-ok">已转员工：{{ candidate.convertedEmployeeId }}</span>
                  <button
                    v-if="canWrite && candidate.status !== 'REJECTED'"
                    class="hcm-btn danger ghost"
                    type="button"
                    @click="rejectOpen = true"
                  >
                    标记淘汰
                  </button>
                  <button
                    v-if="canWrite && canRestore && candidate.status === 'REJECTED'"
                    class="hcm-btn"
                    type="button"
                    @click="restore"
                  >
                    恢复候选人
                  </button>
                </div>
                <div v-if="rejectOpen" class="hcm-inline-form">
                  <label class="hcm-field">
                    <span>淘汰原因</span>
                    <textarea v-model="rejectReason" rows="2" placeholder="请说明淘汰原因"></textarea>
                  </label>
                  <div class="hcm-inline-actions">
                    <button class="hcm-btn ghost" type="button" @click="rejectOpen = false">取消</button>
                    <button class="hcm-btn danger" type="button" @click="reject">确认淘汰</button>
                  </div>
                </div>
              </section>

              <section class="hcm-side-card">
                <h4>Offer</h4>
                <template v-if="offer">
                  <p class="hcm-offer-status">
                    <span class="hcm-badge" :class="`tone-${offerStatusMeta(offer.status).tone}`">{{ offerStatusMeta(offer.status).label }}</span>
                    <span class="hcm-muted">{{ offer.level }} · {{ offer.salary }}</span>
                  </p>
                  <dl class="hcm-kv compact">
                    <dt>奖金</dt>
                    <dd>{{ offer.bonus || '—' }}</dd>
                    <dt>预计入职</dt>
                    <dd>{{ offer.expectedOnboardDate || '—' }}</dd>
                    <dt>发起人</dt>
                    <dd>{{ offer.createdBy || '—' }}</dd>
                    <dt>审批人</dt>
                    <dd>{{ offer.approver || '待审批' }}</dd>
                  </dl>
                  <ol class="hcm-trail">
                    <li v-for="(step, index) in offer.trail" :key="index">
                      <b>{{ step.action }}</b>
                      <span class="hcm-muted">{{ step.at }} · {{ step.operator }}</span>
                      <p v-if="step.comment" class="hcm-muted">{{ step.comment }}</p>
                    </li>
                  </ol>
                  <p v-if="!canApprove" class="hcm-perm-hint">Offer 审批已禁用：缺少 <code>hcm:recruit:approve</code> 权限。</p>
                  <div v-if="offer.status === 'PENDING_APPROVAL'" class="hcm-side-actions">
                    <button class="hcm-btn primary" type="button" :disabled="!canApprove" @click="openOfferAction('approve')">审批通过</button>
                    <button class="hcm-btn danger ghost" type="button" :disabled="!canApprove" @click="openOfferAction('reject')">驳回</button>
                  </div>
                  <div v-if="offer.status === 'APPROVED'" class="hcm-side-actions">
                    <button class="hcm-btn primary" type="button" :disabled="!canWrite" @click="acceptOffer">确认候选人接受</button>
                  </div>
                  <div v-if="offerAction.open" class="hcm-inline-form">
                    <label class="hcm-field">
                      <span>{{ offerAction.action === 'approve' ? '审批意见' : '驳回原因 *' }}</span>
                      <textarea v-model="offerAction.comment" rows="2"></textarea>
                    </label>
                    <div class="hcm-inline-actions">
                      <button class="hcm-btn ghost" type="button" @click="offerAction.open = false">取消</button>
                      <button class="hcm-btn primary" type="button" :disabled="Boolean(busy)" @click="submitOfferAction">
                        确认{{ offerAction.action === 'approve' ? '通过' : '驳回' }}
                      </button>
                    </div>
                  </div>
                </template>
                <template v-else>
                  <p class="hcm-muted">尚未发起 Offer。面试通过后可发起审批，审批通过后进入待入职阶段。</p>
                  <p v-if="!canWrite" class="hcm-perm-hint">发起 Offer 已禁用：缺少 <code>hcm:recruit:write</code> 权限。</p>
                  <button v-else class="hcm-btn" type="button" @click="offerFormOpen = true">发起 Offer 审批</button>
                  <div v-if="offerFormOpen" class="hcm-inline-form">
                    <label class="hcm-field">
                      <span>职级</span>
                      <input v-model="offerForm.level" type="text" placeholder="如：P6" />
                    </label>
                    <label class="hcm-field" style="margin-top: 8px;">
                      <span>薪酬方案</span>
                      <input v-model="offerForm.salary" type="text" placeholder="如：32K · 14 薪" />
                    </label>
                    <label class="hcm-field" style="margin-top: 8px;">
                      <span>奖金</span>
                      <input v-model="offerForm.bonus" type="text" placeholder="如：2 个月" />
                    </label>
                    <label class="hcm-field" style="margin-top: 8px;">
                      <span>预计入职日期</span>
                      <input v-model="offerForm.expectedOnboardDate" type="date" />
                    </label>
                    <div class="hcm-inline-actions">
                      <button class="hcm-btn ghost" type="button" @click="offerFormOpen = false">取消</button>
                      <button class="hcm-btn primary" type="button" :disabled="Boolean(busy)" @click="createOffer">提交审批</button>
                    </div>
                  </div>
                </template>
              </section>
            </aside>
          </div>
        </template>
      </div>

      <div class="hcm-modal-foot">
        <button class="hcm-btn ghost" type="button" @click="emit('close')">关闭</button>
      </div>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
