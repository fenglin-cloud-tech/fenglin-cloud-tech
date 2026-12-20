<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, dateLocal } from '../../composables'
import { dateText, dateTimeText } from '../../format'
import {
  APPLICATION_CHANNELS,
  EDU_PERMISSIONS,
  optionLabel,
  statusLabel
} from '../../constants'
import { applicationActionState } from '../../permissions'

const edu = useEdu()
const canWrite = computed(() => edu.can(EDU_PERMISSIONS.ADMISSION_WRITE))

const STATUS_OPTIONS = [
  'SUBMITTED', 'UNDER_REVIEW', 'RETURNED', 'REVIEW_PASSED', 'EXAM_SCHEDULED',
  'REVIEW_REJECTED', 'OFFERED', 'CONFIRMED', 'CHECKED_IN', 'CANCELLED'
]

const filters = reactive({ planId: '', status: '', channel: '', keyword: '' })
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: ''
})
const plans = ref([])

const detail = reactive({ open: false, loading: false, item: null, error: '' })
const createDialog = reactive({ open: false, busy: false, error: '' })
const createForm = reactive({})
const reviewDialog = reactive({ open: false, busy: false, error: '', item: null })
const reviewForm = reactive({ result: 'APPROVED', reasonCode: '', reason: '', resubmitDeadline: '' })
const examDialog = reactive({ open: false, busy: false, error: '', item: null })
const examForm = reactive({ examScore: 0, interviewScore: 0, remark: '' })
const cancelDialog = reactive({ open: false, busy: false, error: '', item: null, reason: '' })

const columns = [
  { key: 'applicationNo', label: '报名号', width: '142px' },
  { key: 'applicantName', label: '考生' },
  { key: 'firstChoiceMajor', label: '第一志愿', width: '128px' },
  { key: 'channel', label: '渠道', width: '86px' },
  { key: 'totalScore', label: '总分', width: '62px', align: 'right', mono: true },
  { key: 'status', label: '状态', width: '96px' },
  { key: 'paymentStatus', label: '缴费', width: '86px' },
  { key: 'submittedAt', label: '提交', width: '96px' },
  { key: 'actions', label: '操作', width: '156px' }
]

const planMap = computed(() => Object.fromEntries(plans.value.map(item => [item.planId, item])))
const stats = computed(() => ({
  total: state.total,
  pending: state.items.filter(item => ['SUBMITTED', 'UNDER_REVIEW', 'RETURNED'].includes(item.status)).length,
  passed: state.items.filter(item => ['REVIEW_PASSED', 'EXAM_SCHEDULED'].includes(item.status)).length,
  offered: state.items.filter(item => ['OFFERED', 'CONFIRMED', 'CHECKED_IN'].includes(item.status)).length
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.applications({
      planId: filters.planId,
      status: filters.status,
      channel: filters.channel,
      keyword: filters.keyword,
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ applications: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

async function loadPlans() {
  try {
    const page = await edu.api.admissionPlans({ size: 100 })
    plans.value = page.items
    edu.absorb({ plans: page.items })
  } catch {
    plans.value = []
  }
}

function resetCreate() {
  const plan = plans.value.find(item => item.status === 'PUBLISHED')
  Object.assign(createForm, {
    planId: plan?.planId || '',
    applicantName: '',
    idCard: '',
    gender: 'FEMALE',
    birthDate: '',
    phone: '',
    guardianName: '',
    guardianPhone: '',
    channel: 'ONSITE',
    firstChoiceMajor: plan?.majorCode || edu.meta.majors[0]?.value || '',
    secondChoiceMajor: '',
    remark: ''
  })
}

function openCreate() {
  resetCreate()
  createDialog.error = ''
  createDialog.open = true
}

async function submitCreate() {
  const required = ['planId', 'applicantName', 'idCard', 'birthDate', 'phone', 'channel', 'firstChoiceMajor']
  const missing = required.filter(key => !createForm[key])
  if (missing.length) {
    createDialog.error = `请填写：${missing.join('、')}`
    return
  }
  createDialog.busy = true
  createDialog.error = ''
  try {
    const created = await edu.api.createApplication(createForm)
    edu.notify(`报名已受理：${created.applicationNo}（${statusLabel(created.status)}）`)
    createDialog.open = false
    await load()
  } catch (error) {
    createDialog.error = edu.describeError(error)
  } finally {
    createDialog.busy = false
  }
}

async function openDetail(row) {
  detail.open = true
  detail.loading = true
  detail.error = ''
  detail.item = row
  try {
    detail.item = await edu.api.application(row.applicationId)
  } catch (error) {
    detail.error = edu.describeError(error)
  } finally {
    detail.loading = false
  }
}

function openReview(row) {
  reviewDialog.item = row
  reviewDialog.error = ''
  Object.assign(reviewForm, {
    result: 'APPROVED',
    reasonCode: '',
    reason: '',
    resubmitDeadline: dateLocal(7)
  })
  reviewDialog.open = true
}

async function submitReview() {
  if (reviewForm.result === 'RETURNED' && !reviewForm.reason) {
    reviewDialog.error = '退回补正必须填写原因'
    return
  }
  reviewDialog.busy = true
  reviewDialog.error = ''
  try {
    await edu.api.reviewApplication(reviewDialog.item.applicationId, {
      result: reviewForm.result,
      reasonCode: reviewForm.reasonCode,
      reason: reviewForm.reason,
      resubmitDeadline: reviewForm.result === 'RETURNED'
        ? new Date(reviewForm.resubmitDeadline).toISOString()
        : undefined
    })
    edu.notify('审核结果已提交，留痕已记录')
    reviewDialog.open = false
    detail.open = false
    await load()
  } catch (error) {
    reviewDialog.error = edu.describeError(error)
  } finally {
    reviewDialog.busy = false
  }
}

function openExam(row) {
  examDialog.item = row
  examDialog.error = ''
  Object.assign(examForm, {
    examScore: row.examScore || 0,
    interviewScore: row.interviewScore || 0,
    remark: ''
  })
  examDialog.open = true
}

async function submitExam() {
  examDialog.busy = true
  examDialog.error = ''
  try {
    const updated = await edu.api.recordApplicationExamResult(examDialog.item.applicationId, {
      examId: examDialog.item.examId || '',
      examScore: Number(examForm.examScore),
      interviewScore: Number(examForm.interviewScore),
      remark: examForm.remark
    })
    edu.notify(`成绩已录入，总分 ${updated.totalScore}${updated.qualified ? '（入围）' : '（未达线）'}`)
    examDialog.open = false
    detail.open = false
    await load()
  } catch (error) {
    examDialog.error = edu.describeError(error)
  } finally {
    examDialog.busy = false
  }
}

function openCancel(row) {
  cancelDialog.item = row
  cancelDialog.reason = ''
  cancelDialog.error = ''
  cancelDialog.open = true
}

async function submitCancel() {
  if (!cancelDialog.reason) {
    cancelDialog.error = '取消报名必须填写原因'
    return
  }
  cancelDialog.busy = true
  cancelDialog.error = ''
  try {
    await edu.api.cancelApplication(cancelDialog.item.applicationId, cancelDialog.reason)
    edu.notify('报名已取消')
    cancelDialog.open = false
    detail.open = false
    await load()
  } catch (error) {
    cancelDialog.error = edu.describeError(error)
  } finally {
    cancelDialog.busy = false
  }
}

function changePage(page) {
  state.page = page
  load()
}

function planLabel(planId) {
  const plan = planMap.value[planId]
  return plan ? `${plan.majorName} · ${plan.batchCode}` : planId || '—'
}

onMounted(async () => {
  await loadPlans()
  await load()
})
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="报名总数" :value="stats.total" hint="当前筛选条件" />
      <StatTile label="待审核（本页）" :value="stats.pending" hint="提交 / 审核中 / 退回" tone="brass" />
      <StatTile label="已通过（本页）" :value="stats.passed" hint="可录入成绩或发放录取" />
      <StatTile label="已录取（本页）" :value="stats.offered" hint="含确认与报到" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field is-grow">
        <label>关键词</label>
        <input
          v-model="filters.keyword"
          class="edu-input"
          placeholder="姓名 / 报名号 / 手机号掩码"
          @keyup.enter="state.page = 1; load()"
        />
      </div>
      <div class="edu-field">
        <label>招生计划</label>
        <select v-model="filters.planId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部计划</option>
          <option v-for="plan in plans" :key="plan.planId" :value="plan.planId">
            {{ plan.majorName }} · {{ plan.batchCode }}
          </option>
        </select>
      </div>
      <div class="edu-field">
        <label>状态</label>
        <select v-model="filters.status" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部状态</option>
          <option v-for="item in STATUS_OPTIONS" :key="item" :value="item">{{ statusLabel(item) }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>渠道</label>
        <select v-model="filters.channel" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部渠道</option>
          <option v-for="item in APPLICATION_CHANNELS" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">查询</button>
      <button v-if="canWrite" class="edu-btn is-primary" type="button" @click="openCreate">代录报名</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">
      <div>报名列表加载失败：{{ state.error }}</div>
    </div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div>
          <h2>报名受理与审核</h2>
          <p>重复报名按同计划同证件拦截；退回补正需填写原因与重交截止时间</p>
        </div>
        <div class="edu-actions">
          <span class="edu-tag">{{ state.total }} 条</span>
          <button class="edu-btn is-ghost is-small" type="button" @click="edu.navigate('admission-exams')">考试场次</button>
          <button class="edu-btn is-ghost is-small" type="button" @click="edu.navigate('admission-offers')">发放录取</button>
        </div>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="applicationId"
          :loading="state.loading"
          clickable
          empty-text="当前条件下没有报名记录"
          empty-hint="可代录报名，或确认招生计划处于已发布状态。"
          @row-click="openDetail"
        >
          <template #cell-applicantName="{ row }">
            <div><strong>{{ row.applicantName }}</strong></div>
            <div class="edu-hint">{{ row.idCardMasked }}</div>
          </template>
          <template #cell-firstChoiceMajor="{ row }">
            {{ edu.meta.majors.find(item => item.value === row.firstChoiceMajor)?.label || row.firstChoiceMajor }}
            <div class="edu-hint">{{ planLabel(row.planId) }}</div>
          </template>
          <template #cell-channel="{ row }">{{ optionLabel(APPLICATION_CHANNELS, row.channel) }}</template>
          <template #cell-totalScore="{ row }">
            {{ row.totalScore === null || row.totalScore === undefined ? '—' : row.totalScore }}
          </template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-paymentStatus="{ row }">
            <StatusPill :status="row.paymentStatus" :label="row.paymentStatus === 'PAID' ? '已缴' : '未缴'" />
          </template>
          <template #cell-submittedAt="{ row }">{{ dateText(row.submittedAt) }}</template>
          <template #cell-actions="{ row }">
            <div class="edu-actions" @click.stop>
              <button class="edu-btn is-text is-small" type="button" @click="openDetail(row)">详情</button>
              <button
                v-if="applicationActionState(row, edu.can).review.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openReview(row)"
              >审核</button>
              <button
                v-if="applicationActionState(row, edu.can).examResult.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openExam(row)"
              >录成绩</button>
              <button
                v-if="applicationActionState(row, edu.can).cancel.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openCancel(row)"
              >取消</button>
            </div>
          </template>
        </DataTable>
        <PaginationBar
          :page="state.page"
          :size="state.size"
          :total="state.total"
          :pages="state.pages"
          @change="changePage"
        />
      </div>
    </section>

    <!-- 报名详情 -->
    <ModalDialog
      :open="detail.open"
      title="报名详情"
      :subtitle="detail.item?.applicationNo || ''"
      width="760px"
      hide-footer
      @close="detail.open = false"
    >
      <div v-if="detail.error" class="edu-note is-danger">{{ detail.error }}</div>
      <div v-else-if="detail.loading" class="edu-loading"><span class="edu-spin"></span>加载报名详情…</div>
      <template v-else-if="detail.item">
        <div class="edu-detail-head">
          <div>
            <div class="edu-detail-title">{{ detail.item.applicantName }}</div>
            <div class="edu-detail-sub">
              {{ planLabel(detail.item.planId) }} · {{ optionLabel(APPLICATION_CHANNELS, detail.item.channel) }}
            </div>
          </div>
          <StatusPill :status="detail.item.status" />
        </div>
        <div class="edu-grid-2">
          <dl class="edu-kv">
            <dt>证件号</dt><dd class="is-strong">{{ detail.item.idCardMasked || '—' }}</dd>
            <dt>手机号</dt><dd class="is-strong">{{ detail.item.phoneMasked || '—' }}</dd>
            <dt>出生日期</dt><dd>{{ dateText(detail.item.birthDate) }}</dd>
            <dt>性别</dt><dd>{{ detail.item.gender === 'MALE' ? '男' : detail.item.gender === 'FEMALE' ? '女' : '未知' }}</dd>
            <dt>第一志愿</dt><dd>{{ edu.meta.majors.find(item => item.value === detail.item.firstChoiceMajor)?.label || detail.item.firstChoiceMajor }}</dd>
            <dt>第二志愿</dt><dd>{{ edu.meta.majors.find(item => item.value === detail.item.secondChoiceMajor)?.label || detail.item.secondChoiceMajor || '—' }}</dd>
          </dl>
          <dl class="edu-kv">
            <dt>笔试成绩</dt><dd class="is-strong">{{ detail.item.examScore ?? '—' }}</dd>
            <dt>面试成绩</dt><dd class="is-strong">{{ detail.item.interviewScore ?? '—' }}</dd>
            <dt>总分</dt><dd class="is-strong">{{ detail.item.totalScore ?? '—' }}</dd>
            <dt>是否入围</dt><dd>{{ detail.item.qualified ? '是' : '否 / 未判定' }}</dd>
            <dt>提交时间</dt><dd>{{ dateTimeText(detail.item.submittedAt) }}</dd>
            <dt>确认时间</dt><dd>{{ dateTimeText(detail.item.confirmedAt) }}</dd>
          </dl>
        </div>

        <div class="edu-section-title" style="margin-top: 14px;">审核留痕</div>
        <div v-if="detail.item.reviewLog?.length" class="edu-timeline">
          <div v-for="log in detail.item.reviewLog" :key="log.logId" class="edu-timeline-item">
            <div class="edu-timeline-title">
              <strong>{{ statusLabel(log.result === 'APPROVED' ? 'REVIEW_PASSED' : log.result) }}</strong>
              <span>{{ log.operatorName }}</span>
            </div>
            <div class="edu-timeline-meta">{{ dateTimeText(log.reviewedAt) }}</div>
            <div v-if="log.reason" class="edu-timeline-body">{{ log.reason }}</div>
          </div>
        </div>
        <div v-else class="edu-hint">暂无审核留痕，提交审核后自动记录。</div>

        <div class="edu-drawer-actions">
          <button
            v-if="applicationActionState(detail.item, edu.can).review.allowed"
            class="edu-btn is-primary is-small"
            type="button"
            @click="openReview(detail.item)"
          >资料审核</button>
          <button
            v-if="applicationActionState(detail.item, edu.can).examResult.allowed"
            class="edu-btn is-ghost is-small"
            type="button"
            @click="openExam(detail.item)"
          >录入成绩</button>
          <button
            v-if="applicationActionState(detail.item, edu.can).cancel.allowed"
            class="edu-btn is-danger is-small"
            type="button"
            @click="openCancel(detail.item)"
          >取消报名</button>
        </div>
      </template>
    </ModalDialog>

    <!-- 代录报名 -->
    <ModalDialog
      :open="createDialog.open"
      title="代录报名"
      subtitle="证件号与手机号明文入参，服务端加密后只回传掩码。"
      width="720px"
      :busy="createDialog.busy"
      confirm-text="提交报名"
      @close="createDialog.open = false"
      @confirm="submitCreate"
    >
      <div v-if="createDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ createDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field is-span-2">
          <label>招生计划 <span class="edu-required">*</span></label>
          <select v-model="createForm.planId" class="edu-select">
            <option value="">请选择已发布计划</option>
            <option v-for="plan in plans.filter(item => item.status === 'PUBLISHED')" :key="plan.planId" :value="plan.planId">
              {{ plan.majorName }} · {{ plan.batchCode }} · 剩余 {{ plan.remaining }}
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>考生姓名 <span class="edu-required">*</span></label>
          <input v-model="createForm.applicantName" class="edu-input" maxlength="64" />
        </div>
        <div class="edu-field">
          <label>证件号 <span class="edu-required">*</span></label>
          <input v-model="createForm.idCard" class="edu-input" maxlength="32" />
        </div>
        <div class="edu-field">
          <label>性别</label>
          <select v-model="createForm.gender" class="edu-select">
            <option value="FEMALE">女</option>
            <option value="MALE">男</option>
            <option value="UNKNOWN">未知</option>
          </select>
        </div>
        <div class="edu-field">
          <label>出生日期 <span class="edu-required">*</span></label>
          <input v-model="createForm.birthDate" class="edu-input" type="date" />
        </div>
        <div class="edu-field">
          <label>手机号 <span class="edu-required">*</span></label>
          <input v-model="createForm.phone" class="edu-input" maxlength="20" />
        </div>
        <div class="edu-field">
          <label>报名渠道 <span class="edu-required">*</span></label>
          <select v-model="createForm.channel" class="edu-select">
            <option v-for="item in APPLICATION_CHANNELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>第一志愿 <span class="edu-required">*</span></label>
          <select v-model="createForm.firstChoiceMajor" class="edu-select">
            <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>第二志愿</label>
          <select v-model="createForm.secondChoiceMajor" class="edu-select">
            <option value="">不填</option>
            <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>监护人姓名</label>
          <input v-model="createForm.guardianName" class="edu-input" maxlength="64" />
        </div>
        <div class="edu-field">
          <label>监护人电话</label>
          <input v-model="createForm.guardianPhone" class="edu-input" maxlength="20" />
        </div>
        <div class="edu-field is-span-2">
          <label>备注</label>
          <textarea v-model="createForm.remark" class="edu-textarea" maxlength="500"></textarea>
        </div>
      </div>
    </ModalDialog>

    <!-- 资料审核 -->
    <ModalDialog
      :open="reviewDialog.open"
      title="资料审核"
      :subtitle="reviewDialog.item ? `${reviewDialog.item.applicantName} · ${reviewDialog.item.applicationNo}` : ''"
      width="580px"
      :busy="reviewDialog.busy"
      confirm-text="提交审核"
      @close="reviewDialog.open = false"
      @confirm="submitReview"
    >
      <div v-if="reviewDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ reviewDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field is-span-2">
          <label>审核结果</label>
          <select v-model="reviewForm.result" class="edu-select">
            <option value="APPROVED">通过（进入考试 / 录取环节）</option>
            <option value="RETURNED">退回补正</option>
            <option value="REJECTED">拒绝</option>
          </select>
        </div>
        <div v-if="reviewForm.result === 'RETURNED'" class="edu-field is-span-2">
          <label>重交截止日期</label>
          <input v-model="reviewForm.resubmitDeadline" class="edu-input" type="date" />
        </div>
        <div class="edu-field is-span-2">
          <label>原因 / 备注</label>
          <textarea
            v-model="reviewForm.reason"
            class="edu-textarea"
            :placeholder="reviewForm.result === 'RETURNED' ? '退回补正必填，说明需补充的材料' : '可选，记录审核意见'"
          ></textarea>
        </div>
      </div>
    </ModalDialog>

    <!-- 成绩录入 -->
    <ModalDialog
      :open="examDialog.open"
      title="录入入学考试成绩"
      :subtitle="examDialog.item ? `${examDialog.item.applicantName} · ${examDialog.item.applicationNo}` : ''"
      width="540px"
      :busy="examDialog.busy"
      confirm-text="保存成绩"
      @close="examDialog.open = false"
      @confirm="submitExam"
    >
      <div v-if="examDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ examDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>笔试成绩（0-1000）</label>
          <input v-model.number="examForm.examScore" class="edu-input" type="number" min="0" max="1000" />
        </div>
        <div class="edu-field">
          <label>面试成绩（0-1000）</label>
          <input v-model.number="examForm.interviewScore" class="edu-input" type="number" min="0" max="1000" />
        </div>
        <div class="edu-field is-span-2">
          <label>备注</label>
          <input v-model="examForm.remark" class="edu-input" maxlength="200" />
        </div>
      </div>
      <div class="edu-note" style="margin-top: 12px;">
        总分 = 笔试 + 面试，达到计划最低分数线时标记为入围；未录成绩不阻止发放录取，但看板会提示。
      </div>
    </ModalDialog>

    <!-- 取消报名 -->
    <ModalDialog
      :open="cancelDialog.open"
      title="取消报名"
      :subtitle="cancelDialog.item?.applicationNo || ''"
      width="500px"
      :busy="cancelDialog.busy"
      confirm-text="确认取消"
      @close="cancelDialog.open = false"
      @confirm="submitCancel"
    >
      <div v-if="cancelDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ cancelDialog.error }}</div>
      <div class="edu-field">
        <label>取消原因 <span class="edu-required">*</span></label>
        <textarea v-model="cancelDialog.reason" class="edu-textarea" maxlength="200"></textarea>
      </div>
    </ModalDialog>
  </div>
</template>
