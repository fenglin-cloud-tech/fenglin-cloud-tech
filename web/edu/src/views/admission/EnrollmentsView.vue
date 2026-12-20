<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, dateLocal } from '../../composables'
import { dateText, dateTimeText } from '../../format'
import { EDU_PERMISSIONS } from '../../constants'
import { enrollmentActionState } from '../../permissions'

const edu = useEdu()
const canConfirm = computed(() => edu.can(EDU_PERMISSIONS.ADMISSION_CONFIRM))

const filters = reactive({ campusId: edu.filters.campusId, status: '' })
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '',
  offers: [], applications: [], classes: []
})
const enrollDialog = reactive({ open: false, busy: false, error: '', offer: null })
const enrollForm = reactive({})
const deferDialog = reactive({ open: false, busy: false, error: '', item: null, deferToYear: '', reason: '' })

const columns = [
  { key: 'enrollmentNo', label: '报到单号', width: '138px' },
  { key: 'studentName', label: '新生' },
  { key: 'studentNo', label: '学号', width: '124px' },
  { key: 'campusId', label: '校区', width: '92px' },
  { key: 'majorCode', label: '专业', width: '118px' },
  { key: 'checkinAt', label: '报到时间', width: '106px' },
  { key: 'status', label: '状态', width: '86px' },
  { key: 'actions', label: '操作', width: '130px' }
]

const offerMap = computed(() => Object.fromEntries(state.offers.map(item => [item.offerId, item])))
const applicationMap = computed(() => Object.fromEntries(state.applications.map(item => [item.applicationId, item])))
const enrolledOfferIds = computed(() => new Set(state.items.map(item => item.offerId)))
const pendingOffers = computed(() => state.offers.filter(item =>
  item.status === 'ACCEPTED' && !enrolledOfferIds.value.has(item.offerId)
))
const stats = computed(() => ({
  total: state.total,
  checkedIn: state.items.filter(item => item.status === 'CHECKED_IN').length,
  pending: state.items.filter(item => item.status === 'PENDING').length,
  deferred: state.items.filter(item => item.status === 'DEFERRED').length
}))

function applicantOf(row) {
  const application = applicationMap.value[row.applicationId]
  return application?.applicantName || row.studentNo || '—'
}

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [enrollments, offers, applications, classes] = await Promise.all([
      edu.api.enrollments({
        campusId: filters.campusId,
        status: filters.status,
        page: state.page,
        size: state.size
      }),
      edu.api.offers({ size: 100 }),
      edu.api.applications({ size: 100 }),
      edu.api.classes({ classType: 'ADMIN', term: edu.filters.term, size: 100 })
    ])
    Object.assign(state, enrollments)
    state.offers = offers.items
    state.applications = applications.items
    state.classes = classes.items
    edu.absorb({
      enrollments: enrollments.items,
      offers: offers.items,
      applications: applications.items,
      classes: classes.items
    })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function openEnroll(offer) {
  const application = applicationMap.value[offer.applicationId]
  enrollDialog.offer = { ...offer, applicantName: application?.applicantName || '' }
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
    edu.notify(`报到完成：学号 ${enrollment.studentNo}，学籍已建档`)
    enrollDialog.open = false
    await load()
  } catch (error) {
    enrollDialog.error = edu.describeError(error)
  } finally {
    enrollDialog.busy = false
  }
}

function openDefer(row) {
  deferDialog.item = row
  deferDialog.deferToYear = String(new Date().getFullYear() + 1)
  deferDialog.reason = ''
  deferDialog.error = ''
  deferDialog.open = true
}

async function submitDefer() {
  if (!deferDialog.deferToYear || !deferDialog.reason) {
    deferDialog.error = '保留入学资格需填写延期年份与原因'
    return
  }
  deferDialog.busy = true
  deferDialog.error = ''
  try {
    await edu.api.deferEnrollment(deferDialog.item.enrollmentId, {
      deferToYear: deferDialog.deferToYear,
      reason: deferDialog.reason
    })
    edu.notify('已保留入学资格，名额转入延期计数')
    deferDialog.open = false
    await load()
  } catch (error) {
    deferDialog.error = edu.describeError(error)
  } finally {
    deferDialog.busy = false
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
      <StatTile label="报到单" :value="stats.total" hint="当前筛选条件" />
      <StatTile label="已报到" :value="stats.checkedIn" hint="已生成学籍" />
      <StatTile label="待报到" :value="stats.pending" hint="缴费确认后可办理" tone="brass" />
      <StatTile label="保留资格" :value="stats.deferred" hint="延期入学" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>校区</label>
        <select v-model="filters.campusId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>状态</label>
        <select v-model="filters.status" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部状态</option>
          <option value="PENDING">待报到</option>
          <option value="CHECKED_IN">已报到</option>
          <option value="DEFERRED">保留资格</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">刷新</button>
      <button class="edu-btn is-ghost" type="button" @click="edu.navigate('student-roster')">学籍花名册</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">
      <div>报到数据加载失败：{{ state.error }}</div>
    </div>

    <section v-if="canConfirm && pendingOffers.length" class="edu-card">
      <div class="edu-card-head">
        <div>
          <h2>待报到录取</h2>
          <p>已缴费确认且尚未建学籍的录取，可直接发起报到</p>
        </div>
        <span class="edu-tag is-brass">{{ pendingOffers.length }} 人</span>
      </div>
      <div class="edu-card-body">
        <div class="edu-table-scroll">
          <table class="edu-table is-dense">
            <thead>
              <tr><th>录取号</th><th>新生</th><th>专业</th><th>已缴定金</th><th>确认时间</th><th>操作</th></tr>
            </thead>
            <tbody>
              <tr v-for="offer in pendingOffers" :key="offer.offerId">
                <td class="is-mono">{{ offer.offerNo }}</td>
                <td>{{ applicationMap[offer.applicationId]?.applicantName || '—' }}</td>
                <td>{{ edu.meta.majors.find(item => item.value === offer.majorCode)?.label || offer.majorCode }}</td>
                <td class="is-mono">{{ offer.paidAmount }}</td>
                <td>{{ dateTimeText(offer.acceptedAt) }}</td>
                <td><button class="edu-btn is-text is-small" type="button" @click="openEnroll(offer)">办理报到</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>

    <section class="edu-card">
      <div class="edu-card-head">
        <div>
          <h2>报到台账</h2>
          <p>报到成功即生成学号与学籍；延期保留资格单独计数</p>
        </div>
        <span class="edu-tag">{{ state.total }} 条</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="enrollmentId"
          :loading="state.loading"
          empty-text="当前条件下没有报到记录"
          empty-hint="缴费确认后可在上方发起报到。"
        >
          <template #cell-studentName="{ row }">{{ applicantOf(row) }}</template>
          <template #cell-studentNo="{ row }">
            <span class="edu-num">{{ row.studentNo || '待生成' }}</span>
          </template>
          <template #cell-campusId="{ row }">
            {{ edu.meta.campuses.find(item => item.value === row.campusId)?.label || row.campusId }}
          </template>
          <template #cell-majorCode="{ row }">
            {{ edu.meta.majors.find(item => item.value === row.majorCode)?.label || row.majorCode }}
          </template>
          <template #cell-checkinAt="{ row }">{{ dateTimeText(row.checkinAt) }}</template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-actions="{ row }">
            <div class="edu-actions">
              <button
                v-if="enrollmentActionState(row, edu.can).defer.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openDefer(row)"
              >保留资格</button>
              <button
                v-if="row.studentId"
                class="edu-btn is-text is-small"
                type="button"
                @click="edu.navigate('student-roster')"
              >查看学籍</button>
              <span v-if="row.status === 'DEFERRED'" class="edu-tag is-brass">延至 {{ row.deferToYear }} 年</span>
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
      :open="enrollDialog.open"
      title="报到注册"
      :subtitle="enrollDialog.offer ? `${enrollDialog.offer.offerNo} · ${enrollDialog.offer.applicantName}` : ''"
      width="600px"
      :busy="enrollDialog.busy"
      confirm-text="确认报到并建学籍"
      @close="enrollDialog.open = false"
      @confirm="submitEnroll"
    >
      <div v-if="enrollDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ enrollDialog.error }}</div>
      <div class="edu-note">
        报到单、学生档案、首学期学籍快照在同一事务内生成；同一录取不可重复报到。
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
        </div>
        <div class="edu-field">
          <label>报到时间</label>
          <input v-model="enrollForm.checkinAt" class="edu-input" type="datetime-local" />
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="deferDialog.open"
      title="保留入学资格"
      :subtitle="deferDialog.item?.enrollmentNo || ''"
      width="500px"
      :busy="deferDialog.busy"
      confirm-text="确认延期"
      @close="deferDialog.open = false"
      @confirm="submitDefer"
    >
      <div v-if="deferDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ deferDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>延期至年份</label>
          <select v-model="deferDialog.deferToYear" class="edu-select">
            <option v-for="offset in 4" :key="offset" :value="String(new Date().getFullYear() + offset)">
              {{ new Date().getFullYear() + offset }} 年
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>原因</label>
          <textarea v-model="deferDialog.reason" class="edu-textarea" maxlength="200"></textarea>
        </div>
      </div>
    </ModalDialog>
  </div>
</template>
