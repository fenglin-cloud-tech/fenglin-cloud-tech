<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, dateLocal } from '../../composables'
import { dateText, dateTimeText, money } from '../../format'
import { EDU_PERMISSIONS } from '../../constants'
import { offerActionState } from '../../permissions'

const edu = useEdu()
const canOffer = computed(() => edu.can(EDU_PERMISSIONS.ADMISSION_OFFER))
const canConfirm = computed(() => edu.can(EDU_PERMISSIONS.ADMISSION_CONFIRM))

const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '',
  applications: [], plans: [], enrollments: [], classes: []
})
const batch = reactive({
  selected: [],
  acceptDeadline: dateLocal(10),
  depositAmount: 5000,
  busy: false,
  error: '',
  result: null
})
const confirmDialog = reactive({ open: false, busy: false, error: '', item: null, offline: false })
const confirmForm = reactive({ manualPaymentNo: '', manualAmount: 0, remark: '' })
const reasonDialog = reactive({ open: false, busy: false, error: '', item: null, mode: 'decline', reason: '' })
const enrollDialog = reactive({ open: false, busy: false, error: '', item: null })
const enrollForm = reactive({})

const columns = [
  { key: 'offerNo', label: '录取号', width: '138px' },
  { key: 'applicantName', label: '考生', width: '118px' },
  { key: 'majorCode', label: '专业', width: '118px' },
  { key: 'depositAmount', label: '定金', width: '92px', align: 'right', mono: true },
  { key: 'paidAmount', label: '已缴', width: '92px', align: 'right', mono: true },
  { key: 'acceptDeadline', label: '确认截止', width: '106px' },
  { key: 'status', label: '状态', width: '88px' },
  { key: 'actions', label: '操作', width: '190px' }
]

const applicationMap = computed(() => Object.fromEntries(
  state.applications.map(item => [item.applicationId, item])
))
const enrolledOfferIds = computed(() => new Set(state.enrollments.map(item => item.offerId)))
const eligible = computed(() => state.applications.filter(item =>
  ['REVIEW_PASSED', 'EXAM_SCHEDULED'].includes(item.status)
))
const stats = computed(() => ({
  total: state.total,
  issued: state.items.filter(item => item.status === 'ISSUED').length,
  accepted: state.items.filter(item => item.status === 'ACCEPTED').length,
  unpaid: state.items.reduce((sum, item) => sum + Math.max(0, (item.depositAmount || 0) - (item.paidAmount || 0)), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [offers, applications, plans, enrollments, classes] = await Promise.all([
      edu.api.offers({ page: state.page, size: state.size }),
      edu.api.applications({ size: 100 }),
      edu.api.admissionPlans({ size: 100 }),
      edu.api.enrollments({ size: 100 }),
      edu.api.classes({ classType: 'ADMIN', term: edu.filters.term, size: 100 })
    ])
    Object.assign(state, offers)
    state.applications = applications.items
    state.plans = plans.items
    state.enrollments = enrollments.items
    state.classes = classes.items
    edu.absorb({
      offers: offers.items,
      applications: applications.items,
      plans: plans.items,
      enrollments: enrollments.items,
      classes: classes.items
    })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function appOf(offer) {
  return applicationMap.value[offer.applicationId]
}

function toggleSelected(applicationId) {
  const index = batch.selected.indexOf(applicationId)
  if (index >= 0) {
    batch.selected.splice(index, 1)
  } else {
    batch.selected.push(applicationId)
  }
}

function selectAll() {
  batch.selected = eligible.value.map(item => item.applicationId)
}

function clearSelected() {
  batch.selected = []
}

async function submitOffers() {
  if (!batch.selected.length) {
    batch.error = '请选择至少一名审核通过的考生'
    return
  }
  if (!batch.acceptDeadline) {
    batch.error = '请填写确认截止时间'
    return
  }
  batch.busy = true
  batch.error = ''
  try {
    batch.result = await edu.api.createOffers({
      applicationIds: [...batch.selected],
      acceptDeadline: new Date(`${batch.acceptDeadline}T23:59:59`).toISOString(),
      depositAmount: Number(batch.depositAmount),
      notifyChannel: ['SMS']
    })
    edu.notify(`批量录取完成：成功 ${batch.result.succeeded.length} 人，失败 ${batch.result.failed.length} 人`)
    batch.selected = []
    await load()
  } catch (error) {
    batch.error = edu.describeError(error)
  } finally {
    batch.busy = false
  }
}

function openConfirm(offer) {
  confirmDialog.item = offer
  confirmDialog.offline = false
  confirmDialog.error = ''
  Object.assign(confirmForm, {
    manualPaymentNo: '',
    manualAmount: offer.depositAmount || 0,
    remark: ''
  })
  confirmDialog.open = true
}

async function submitConfirm() {
  if (confirmDialog.offline && !confirmForm.manualPaymentNo) {
    confirmDialog.error = '线下缴费人工确认必须填写凭证号'
    return
  }
  confirmDialog.busy = true
  confirmDialog.error = ''
  try {
    await edu.api.confirmOffer(confirmDialog.item.offerId, confirmDialog.offline
      ? {
        manualPaymentNo: confirmForm.manualPaymentNo,
        manualAmount: Number(confirmForm.manualAmount),
        remark: confirmForm.remark
      }
      : {})
    edu.notify('录取已确认，报名状态更新为已确认')
    confirmDialog.open = false
    await load()
  } catch (error) {
    confirmDialog.error = edu.describeError(error)
  } finally {
    confirmDialog.busy = false
  }
}

function openReason(offer, mode) {
  reasonDialog.item = offer
  reasonDialog.mode = mode
  reasonDialog.reason = ''
  reasonDialog.error = ''
  reasonDialog.open = true
}

async function submitReason() {
  if (!reasonDialog.reason) {
    reasonDialog.error = '请填写原因'
    return
  }
  reasonDialog.busy = true
  reasonDialog.error = ''
  try {
    if (reasonDialog.mode === 'decline') {
      await edu.api.declineOffer(reasonDialog.item.offerId, reasonDialog.reason)
      edu.notify('已登记考生放弃录取，名额回退')
    } else {
      await edu.api.revokeOffer(reasonDialog.item.offerId, reasonDialog.reason)
      edu.notify('录取已撤回，名额回退')
    }
    reasonDialog.open = false
    await load()
  } catch (error) {
    reasonDialog.error = edu.describeError(error)
  } finally {
    reasonDialog.busy = false
  }
}

function openEnroll(offer) {
  const application = appOf(offer)
  enrollDialog.item = { ...offer, application }
  enrollDialog.error = ''
  Object.assign(enrollForm, {
    offerId: offer.offerId,
    campusId: offer.campusId,
    departmentId: offer.departmentId,
    majorCode: offer.majorCode,
    classId: '',
    checkinAt: `${dateLocal(0)}T09:00`
  })
  enrollDialog.open = true
}

async function submitEnroll() {
  enrollDialog.busy = true
  enrollDialog.error = ''
  try {
    const enrollment = await edu.api.createEnrollment({
      ...enrollForm,
      checkinAt: new Date(enrollForm.checkinAt).toISOString()
    })
    edu.notify(`报到完成，学号 ${enrollment.studentNo} 已生成，学籍建档成功`)
    enrollDialog.open = false
    await load()
    edu.navigate('admission-enrollments')
  } catch (error) {
    enrollDialog.error = edu.describeError(error)
  } finally {
    enrollDialog.busy = false
  }
}

function changePage(page) {
  state.page = page
  load()
}

onMounted(load)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="录取总数" :value="stats.total" hint="当前筛选条件" />
      <StatTile label="待确认（本页）" :value="stats.issued" hint="确认截止前有效" tone="brass" />
      <StatTile label="已接受（本页）" :value="stats.accepted" hint="可办理报到" />
      <StatTile label="待收定金（本页）" :value="money(stats.unpaid, 2)" hint="定金 − 已缴" tone="accent" />
    </div>

    <div v-if="state.error" class="edu-note is-danger">
      <div>录取数据加载失败：{{ state.error }}</div>
    </div>

    <section v-if="canOffer" class="edu-card">
      <div class="edu-card-head">
        <div>
          <h2>批量发放录取</h2>
          <p>仅审核通过或已排考试的报名可录取；名额不足时该考生单独失败，不影响其他</p>
        </div>
        <div class="edu-actions">
          <button class="edu-btn is-text is-small" type="button" @click="selectAll">全选</button>
          <button class="edu-btn is-text is-small" type="button" @click="clearSelected">清空</button>
        </div>
      </div>
      <div class="edu-card-body">
        <div v-if="!eligible.length" class="edu-empty" style="padding: 8px 0;">
          <span class="edu-empty-mark">空</span>
          <div><strong>暂无可发放录取的考生</strong><p>先在「报名与审核」通过资料审核。</p></div>
        </div>
        <div v-else class="edu-table-scroll">
          <table class="edu-table is-dense">
            <thead>
              <tr>
                <th style="width: 34px;"></th>
                <th>考生</th>
                <th>报名号</th>
                <th>志愿</th>
                <th>总分</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="application in eligible" :key="application.applicationId">
                <td>
                  <input
                    type="checkbox"
                    :checked="batch.selected.includes(application.applicationId)"
                    @change="toggleSelected(application.applicationId)"
                  />
                </td>
                <td><strong>{{ application.applicantName }}</strong></td>
                <td class="is-mono">{{ application.applicationNo }}</td>
                <td>{{ edu.meta.majors.find(item => item.value === application.firstChoiceMajor)?.label || application.firstChoiceMajor }}</td>
                <td class="is-mono">{{ application.totalScore ?? '未录' }}</td>
                <td><StatusPill :status="application.status" /></td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="edu-form-grid" style="margin-top: 13px;">
          <div class="edu-field">
            <label>确认截止日期</label>
            <input v-model="batch.acceptDeadline" class="edu-input" type="date" />
          </div>
          <div class="edu-field">
            <label>录取定金</label>
            <input v-model.number="batch.depositAmount" class="edu-input" type="number" min="0" step="100" />
          </div>
        </div>
        <div v-if="batch.error" class="edu-note is-danger" style="margin-top: 10px;">{{ batch.error }}</div>
        <div v-if="batch.result" class="edu-note is-ok" style="margin-top: 10px;">
          <div>
            本批成功 {{ batch.result.succeeded.length }} 人，失败 {{ batch.result.failed.length }} 人；
            计划剩余 {{ batch.result.planRemaining ?? '—' }}。
            <span v-for="item in batch.result.failed" :key="item.applicationId">
              失败 {{ item.code }} {{ item.message }}。
            </span>
          </div>
        </div>
        <div class="edu-actions" style="margin-top: 11px;">
          <button class="edu-btn is-primary" type="button" :disabled="batch.busy || !batch.selected.length" @click="submitOffers">
            {{ batch.busy ? '提交中…' : `批量录取（${batch.selected.length}）` }}
          </button>
          <span class="edu-hint">批量操作影响 {{ batch.selected.length }} 名考生，名额以计划剩余为准。</span>
        </div>
      </div>
    </section>

    <section class="edu-card">
      <div class="edu-card-head">
        <div>
          <h2>录取通知</h2>
          <p>缴费确认可在线等待支付回调，也可登记线下缴费凭证人工确认</p>
        </div>
        <div class="edu-actions">
          <button class="edu-btn is-ghost is-small" type="button" :disabled="state.loading" @click="load">刷新</button>
        </div>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="offerId"
          :loading="state.loading"
          dense
          empty-text="当前没有录取通知"
          empty-hint="选择审核通过考生批量发放录取。"
        >
          <template #cell-applicantName="{ row }">
            <div><strong>{{ appOf(row)?.applicantName || row.applicationId }}</strong></div>
            <div class="edu-hint">{{ appOf(row)?.applicationNo }}</div>
          </template>
          <template #cell-majorCode="{ row }">
            {{ edu.meta.majors.find(item => item.value === row.majorCode)?.label || row.majorCode }}
          </template>
          <template #cell-depositAmount="{ row }">{{ money(row.depositAmount, 2) }}</template>
          <template #cell-paidAmount="{ row }">
            <span :class="{ 'edu-warn-text': row.paidAmount < row.depositAmount }">{{ money(row.paidAmount, 2) }}</span>
          </template>
          <template #cell-acceptDeadline="{ row }">{{ dateText(row.acceptDeadline) }}</template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-actions="{ row }">
            <div class="edu-actions">
              <button
                v-if="offerActionState(row, edu.can).confirm.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openConfirm(row)"
              >确认</button>
              <button
                v-if="offerActionState(row, edu.can).decline.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openReason(row, 'decline')"
              >放弃</button>
              <button
                v-if="offerActionState(row, edu.can).revoke.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openReason(row, 'revoke')"
              >撤回</button>
              <button
                v-if="row.status === 'ACCEPTED' && !enrolledOfferIds.has(row.offerId) && canConfirm"
                class="edu-btn is-text is-small"
                type="button"
                @click="openEnroll(row)"
              >报到</button>
              <span v-if="enrolledOfferIds.has(row.offerId)" class="edu-tag is-pine">已报到</span>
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

    <ModalDialog
      :open="confirmDialog.open"
      title="缴费确认"
      :subtitle="confirmDialog.item ? `${confirmDialog.item.offerNo} · ${appOf(confirmDialog.item)?.applicantName || ''}` : ''"
      width="560px"
      :busy="confirmDialog.busy"
      confirm-text="确认录取"
      @close="confirmDialog.open = false"
      @confirm="submitConfirm"
    >
      <div v-if="confirmDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ confirmDialog.error }}</div>
      <div class="edu-note">
        在线支付确认由支付回调驱动；线下窗口缴费须填写凭证号，系统同步生成缴费流水。
      </div>
      <label class="edu-check" style="margin-top: 12px;">
        <input v-model="confirmDialog.offline" type="checkbox" />
        线下缴费人工确认
      </label>
      <div v-if="confirmDialog.offline" class="edu-form-grid" style="margin-top: 10px;">
        <div class="edu-field">
          <label>缴费凭证号 <span class="edu-required">*</span></label>
          <input v-model="confirmForm.manualPaymentNo" class="edu-input" />
        </div>
        <div class="edu-field">
          <label>实收金额</label>
          <input v-model.number="confirmForm.manualAmount" class="edu-input" type="number" min="0" />
        </div>
        <div class="edu-field is-span-2">
          <label>备注</label>
          <input v-model="confirmForm.remark" class="edu-input" maxlength="200" />
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="reasonDialog.open"
      :title="reasonDialog.mode === 'decline' ? '登记考生放弃' : '撤回录取'"
      :subtitle="reasonDialog.item?.offerNo || ''"
      width="500px"
      :busy="reasonDialog.busy"
      confirm-text="确认提交"
      @close="reasonDialog.open = false"
      @confirm="submitReason"
    >
      <div v-if="reasonDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ reasonDialog.error }}</div>
      <div class="edu-note is-warn">
        {{ reasonDialog.mode === 'decline'
          ? '放弃后报名置为取消，计划名额回退。'
          : '撤回仅适用于已发放或已接受录取，名额回退并保留留痕。' }}
      </div>
      <div class="edu-field" style="margin-top: 10px;">
        <label>原因 <span class="edu-required">*</span></label>
        <textarea v-model="reasonDialog.reason" class="edu-textarea" maxlength="200"></textarea>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="enrollDialog.open"
      title="报到注册"
      :subtitle="enrollDialog.item ? `${enrollDialog.item.offerNo} · ${enrollDialog.item.application?.applicantName || ''}` : ''"
      width="600px"
      :busy="enrollDialog.busy"
      confirm-text="确认报到并建学籍"
      @close="enrollDialog.open = false"
      @confirm="submitEnroll"
    >
      <div v-if="enrollDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ enrollDialog.error }}</div>
      <div class="edu-note">
        报到将在同一事务内生成报到单、学生档案与首学期学籍快照，不允许重复建档。
      </div>
      <div class="edu-form-grid" style="margin-top: 10px;">
        <div class="edu-field">
          <label>校区</label>
          <input class="edu-input" :value="edu.meta.campuses.find(item => item.value === enrollForm.campusId)?.label || enrollForm.campusId" disabled />
        </div>
        <div class="edu-field">
          <label>专业</label>
          <input class="edu-input" :value="edu.meta.majors.find(item => item.value === enrollForm.majorCode)?.label || enrollForm.majorCode" disabled />
        </div>
        <div class="edu-field">
          <label>行政班（可后分班）</label>
          <select v-model="enrollForm.classId" class="edu-select">
            <option value="">暂不分班</option>
            <option
              v-for="klass in state.classes.filter(item => item.campusId === enrollForm.campusId && item.majorCode === enrollForm.majorCode)"
              :key="klass.classId"
              :value="klass.classId"
            >{{ klass.className }}</option>
          </select>
          <span class="edu-hint">行政班由教务在「班级与名单」维护；报到后可再编班。</span>
        </div>
        <div class="edu-field">
          <label>报到时间</label>
          <input v-model="enrollForm.checkinAt" class="edu-input" type="datetime-local" />
        </div>
      </div>
    </ModalDialog>
  </div>
</template>
