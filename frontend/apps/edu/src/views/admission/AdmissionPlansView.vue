<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, schoolYearsOf } from '../../composables'
import { schoolYearOfTerm, money, dateText } from '../../format'
import { EDU_PERMISSIONS, LEVELS, optionLabel } from '../../constants'
import { planActionState } from '../../permissions'

const edu = useEdu()
const canWrite = computed(() => edu.can(EDU_PERMISSIONS.ADMISSION_WRITE))

const filters = reactive({
  schoolYear: schoolYearOfTerm(edu.filters.term),
  campusId: edu.filters.campusId,
  majorCode: '',
  status: ''
})
const state = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 20,
  pages: 1,
  loading: false,
  error: ''
})
const feeItems = ref([])
const dialog = reactive({ open: false, mode: 'create', busy: false, error: '' })
const form = reactive({})
const detail = ref(null)

const columns = [
  { key: 'planNo', label: '计划号', width: '142px' },
  { key: 'majorName', label: '专业 / 批次' },
  { key: 'campusId', label: '校区', width: '96px' },
  { key: 'level', label: '层次', width: '74px' },
  { key: 'planCount', label: '计划', width: '62px', align: 'right', mono: true },
  { key: 'issuedCount', label: '已录取', width: '70px', align: 'right', mono: true },
  { key: 'enrollCount', label: '已报到', width: '70px', align: 'right', mono: true },
  { key: 'remaining', label: '剩余', width: '62px', align: 'right', mono: true },
  { key: 'depositAmount', label: '定金', width: '94px', align: 'right', mono: true },
  { key: 'status', label: '状态', width: '82px' },
  { key: 'actions', label: '操作', width: '130px' }
]

const schoolYears = computed(() => schoolYearsOf(edu.meta.terms))
const stats = computed(() => ({
  total: state.total,
  published: state.items.filter(item => item.status === 'PUBLISHED').length,
  capacity: state.items.reduce((sum, item) => sum + (item.planCount || 0), 0),
  remaining: state.items.reduce((sum, item) => sum + (item.remaining || 0), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.admissionPlans({
      schoolYear: filters.schoolYear,
      campusId: filters.campusId,
      majorCode: filters.majorCode,
      status: filters.status,
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ plans: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

async function loadFeeItems() {
  try {
    const page = await edu.api.feeItems({ term: edu.filters.term, size: 100 })
    feeItems.value = page.items
  } catch {
    feeItems.value = []
  }
}

function resetForm() {
  Object.assign(form, {
    planId: '',
    schoolYear: filters.schoolYear || schoolYearOfTerm(edu.filters.term),
    batchCode: 'FALL',
    campusId: filters.campusId || edu.meta.campuses[0]?.value || '',
    departmentId: edu.meta.departments[0]?.value || '',
    majorCode: edu.meta.majors[0]?.value || '',
    majorName: edu.meta.majors[0]?.label || '',
    level: 'HIGHER_VOCATIONAL',
    planCount: 60,
    feeStandardItemId: feeItems.value[0]?.itemId || '',
    depositAmount: 4000,
    applicationStartAt: '',
    applicationEndAt: '',
    examRequired: false,
    minScore: 0,
    version: 1
  })
}

function openCreate() {
  resetForm()
  dialog.mode = 'create'
  dialog.error = ''
  detail.value = null
  dialog.open = true
}

function openEdit(plan) {
  const start = plan.applicationStartAt ? String(plan.applicationStartAt).slice(0, 16) : ''
  const end = plan.applicationEndAt ? String(plan.applicationEndAt).slice(0, 16) : ''
  Object.assign(form, {
    planId: plan.planId,
    schoolYear: plan.schoolYear,
    batchCode: plan.batchCode,
    campusId: plan.campusId,
    departmentId: plan.departmentId,
    majorCode: plan.majorCode,
    majorName: plan.majorName,
    level: plan.level,
    planCount: plan.planCount,
    feeStandardItemId: plan.feeStandardItemId,
    depositAmount: plan.depositAmount,
    applicationStartAt: start,
    applicationEndAt: end,
    examRequired: Boolean(plan.examRequired),
    minScore: plan.minScore,
    version: plan.version
  })
  dialog.mode = 'edit'
  dialog.error = ''
  detail.value = null
  dialog.open = true
}

function changeMajor() {
  const major = edu.meta.majors.find(item => item.value === form.majorCode)
  if (major) {
    form.majorName = major.label
    const matched = edu.meta.majors.find(item => item.value === form.majorCode)
    if (matched?.departmentId) {
      form.departmentId = matched.departmentId
    }
  }
  const standard = feeItems.value.find(item => item.majorCode === form.majorCode)
  if (standard) {
    form.feeStandardItemId = standard.itemId
  }
}

const REQUIRED_LABELS = {
  schoolYear: '学年',
  batchCode: '招生批次',
  campusId: '校区',
  departmentId: '院系',
  majorCode: '专业',
  majorName: '专业名称',
  level: '培养层次',
  planCount: '计划人数',
  feeStandardItemId: '收费项目',
  applicationStartAt: '报名开始时间',
  applicationEndAt: '报名截止时间'
}

async function submit() {
  const required = ['schoolYear', 'batchCode', 'campusId', 'departmentId', 'majorCode',
    'majorName', 'level', 'planCount', 'feeStandardItemId', 'applicationStartAt', 'applicationEndAt']
  const missing = required
    .filter(key => form[key] === '' || form[key] === null || form[key] === undefined)
    .map(key => REQUIRED_LABELS[key] || key)
  if (missing.length) {
    dialog.error = `请填写：${missing.join('、')}`
    return
  }
  dialog.busy = true
  dialog.error = ''
  try {
    const body = {
      ...form,
      planCount: Number(form.planCount),
      depositAmount: Number(form.depositAmount),
      minScore: Number(form.minScore),
      applicationStartAt: new Date(form.applicationStartAt).toISOString(),
      applicationEndAt: new Date(form.applicationEndAt).toISOString()
    }
    delete body.planId
    if (dialog.mode === 'create') {
      delete body.version
      const created = await edu.api.createAdmissionPlan(body)
      edu.notify(`招生计划 ${created.planNo} 已创建（草稿）`)
    } else {
      await edu.api.updateAdmissionPlan(form.planId, body)
      edu.notify('招生计划已更新')
    }
    dialog.open = false
    await load()
  } catch (error) {
    dialog.error = edu.describeError(error)
  } finally {
    dialog.busy = false
  }
}

async function publish(plan) {
  const gate = planActionState(plan, edu.can).publish
  if (!gate.allowed) {
    edu.notify(gate.reason, 'error')
    return
  }
  try {
    await edu.api.publishAdmissionPlan(plan.planId)
    edu.notify(`计划 ${plan.planNo} 已发布，开放报名`)
    await load()
  } catch (error) {
    edu.failToast(error)
  }
}

async function close(plan) {
  const gate = planActionState(plan, edu.can).close
  if (!gate.allowed) {
    edu.notify(gate.reason, 'error')
    return
  }
  try {
    await edu.api.closeAdmissionPlan(plan.planId)
    edu.notify(`计划 ${plan.planNo} 已关闭招生`)
    await load()
  } catch (error) {
    edu.failToast(error)
  }
}

function openDetail(plan) {
  detail.value = Object.assign({}, plan)
  dialog.open = false
}

function changePage(page) {
  state.page = page
  load()
}

onMounted(async () => {
  await loadFeeItems()
  await load()
})
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="计划数" :value="stats.total" hint="当前筛选集合" />
      <StatTile label="已发布" :value="stats.published" hint="开放报名中" tone="brass" />
      <StatTile label="计划总量" :value="stats.capacity" hint="全部计划数之和" />
      <StatTile label="剩余名额" :value="stats.remaining" hint="计划 − 已录 − 已接受" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>学年</label>
        <select v-model="filters.schoolYear" class="edu-select" @change="state.page = 1; load()">
          <option v-for="year in schoolYears" :key="year" :value="year">{{ year }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>校区</label>
        <select v-model="filters.campusId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>专业</label>
        <select v-model="filters.majorCode" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部专业</option>
          <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>状态</label>
        <select v-model="filters.status" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部状态</option>
          <option value="DRAFT">草稿</option>
          <option value="PUBLISHED">已发布</option>
          <option value="CLOSED">已关闭</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button v-if="canWrite" class="edu-btn is-primary" type="button" @click="openCreate">新建计划</button>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">刷新</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">
      <div>招生计划加载失败：{{ state.error }}</div>
    </div>

    <div class="edu-grid-main">
      <section class="edu-card">
        <div class="edu-card-head">
          <div>
            <h2>计划台账</h2>
            <p>名额占用 = 已录取 + 已接受，超出计划数时禁止继续发放录取</p>
          </div>
          <div class="edu-actions">
            <span class="edu-tag">{{ filters.schoolYear }} 学年</span>
          </div>
        </div>
        <div class="edu-card-body is-flush">
          <DataTable
            :columns="columns"
            :rows="state.items"
            row-key="planId"
            :loading="state.loading"
            dense
            empty-text="当前条件下没有招生计划"
            empty-hint="新建计划并发布后，考生即可报名。"
          >
            <template #cell-majorName="{ row }">
              <div><strong>{{ row.majorName }}</strong></div>
              <div class="edu-hint">{{ row.batchCode }} · {{ optionLabel(LEVELS, row.level) }}</div>
            </template>
            <template #cell-campusId="{ row }">
              {{ edu.meta.campuses.find(item => item.value === row.campusId)?.label || row.campusId }}
            </template>
            <template #cell-level="{ row }">{{ optionLabel(LEVELS, row.level) }}</template>
            <template #cell-remaining="{ row }">
              <span :class="{ 'edu-danger-text': row.remaining <= 5 }">{{ row.remaining }}</span>
            </template>
            <template #cell-depositAmount="{ row }">{{ money(row.depositAmount, 2) }}</template>
            <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
            <template #cell-actions="{ row }">
              <div class="edu-actions">
                <button class="edu-btn is-text is-small" type="button" @click="openDetail(row)">详情</button>
                <button
                  v-if="canWrite && planActionState(row, edu.can).publish.allowed"
                  class="edu-btn is-text is-small"
                  type="button"
                  @click="publish(row)"
                >发布</button>
                <button
                  v-if="canWrite && planActionState(row, edu.can).close.allowed"
                  class="edu-btn is-text is-small"
                  type="button"
                  @click="close(row)"
                >关闭</button>
                <button
                  v-if="canWrite && row.status !== 'CLOSED'"
                  class="edu-btn is-text is-small"
                  type="button"
                  @click="openEdit(row)"
                >编辑</button>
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

      <aside class="edu-stack">
        <section v-if="detail" class="edu-card">
          <div class="edu-card-head">
            <div><h3>计划详情</h3><p>{{ detail.planNo }}</p></div>
            <button class="edu-btn is-text is-small" type="button" @click="detail = null">收起</button>
          </div>
          <div class="edu-card-body">
            <div class="edu-detail-head">
              <div>
                <div class="edu-detail-title">{{ detail.majorName }}</div>
                <div class="edu-detail-sub">{{ detail.schoolYear }} · {{ detail.batchCode }} · {{ optionLabel(LEVELS, detail.level) }}</div>
              </div>
              <StatusPill :status="detail.status" />
            </div>
            <dl class="edu-kv">
              <dt>校区</dt><dd>{{ edu.meta.campuses.find(item => item.value === detail.campusId)?.label || detail.campusId }}</dd>
              <dt>院系</dt><dd>{{ edu.meta.departments.find(item => item.value === detail.departmentId)?.label || detail.departmentId }}</dd>
              <dt>报名起止</dt><dd>{{ dateText(detail.applicationStartAt) }} → {{ dateText(detail.applicationEndAt) }}</dd>
              <dt>考试要求</dt><dd>{{ detail.examRequired ? `需考试，分数线 ${detail.minScore}` : '无需考试' }}</dd>
              <dt>收费项目</dt><dd>{{ feeItems.find(item => item.itemId === detail.feeStandardItemId)?.name || detail.feeStandardItemId }}</dd>
            </dl>
            <div class="edu-section-title" style="margin-top: 14px;">名额进度</div>
            <div class="edu-deflist">
              <div class="edu-deflist-row"><span>计划数</span><strong>{{ detail.planCount }}</strong></div>
              <div class="edu-deflist-row"><span>已发放录取</span><strong>{{ detail.issuedCount }}</strong></div>
              <div class="edu-deflist-row"><span>已接受</span><strong>{{ detail.acceptedCount }}</strong></div>
              <div class="edu-deflist-row"><span>已报到</span><strong>{{ detail.enrollCount }}</strong></div>
              <div class="edu-deflist-row"><span>剩余名额</span><strong class="edu-danger-text">{{ detail.remaining }}</strong></div>
            </div>
            <div class="edu-drawer-actions">
              <button class="edu-btn is-ghost is-small" type="button" @click="edu.navigate('admission-applications')">查看报名</button>
              <button
                v-if="canWrite && detail.status !== 'CLOSED'"
                class="edu-btn is-ghost is-small"
                type="button"
                @click="openEdit(detail)"
              >编辑计划</button>
            </div>
          </div>
        </section>

        <section class="edu-card">
          <div class="edu-card-head"><div><h3>编制口径</h3><p>发布前检查</p></div></div>
          <div class="edu-card-body">
            <div class="edu-note">
              <div>
                同校区、同学年、同批次、同专业与层次只能有一个有效计划；
                计划计数由录取与报到回写，不允许手工改写剩余名额。
              </div>
            </div>
            <div class="edu-hint" style="margin-top: 10px;">
              校区与学年选项来自工作台注入或主数据接口，未配置时不会生成默认值。
            </div>
          </div>
        </section>
      </aside>
    </div>

    <ModalDialog
      :open="dialog.open"
      :title="dialog.mode === 'create' ? '新建招生计划' : '编辑招生计划'"
      subtitle="计划发布后开放报名；名额与收费项目需与 FIN 教育扩展包一致。"
      width="780px"
      :busy="dialog.busy"
      confirm-text="保存"
      @close="dialog.open = false"
      @confirm="submit"
    >
      <div v-if="dialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ dialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>学年 <span class="edu-required">*</span></label>
          <select v-model="form.schoolYear" class="edu-select">
            <option v-for="year in schoolYears" :key="year" :value="year">{{ year }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>批次 <span class="edu-required">*</span></label>
          <select v-model="form.batchCode" class="edu-select">
            <option value="FALL">秋季 FALL</option>
            <option value="SPRING">春季 SPRING</option>
            <option value="SUMMER">暑期 SUMMER</option>
          </select>
        </div>
        <div class="edu-field">
          <label>校区 <span class="edu-required">*</span></label>
          <select v-model="form.campusId" class="edu-select">
            <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>院系 <span class="edu-required">*</span></label>
          <select v-model="form.departmentId" class="edu-select">
            <option v-for="item in edu.meta.departments" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>专业 <span class="edu-required">*</span></label>
          <select v-model="form.majorCode" class="edu-select" @change="changeMajor">
            <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>专业名称 <span class="edu-required">*</span></label>
          <input v-model="form.majorName" class="edu-input" placeholder="与专业主数据一致" />
        </div>
        <div class="edu-field">
          <label>层次 <span class="edu-required">*</span></label>
          <select v-model="form.level" class="edu-select">
            <option v-for="item in LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>计划数 <span class="edu-required">*</span></label>
          <input v-model.number="form.planCount" class="edu-input" type="number" min="1" />
        </div>
        <div class="edu-field">
          <label>收费项目 <span class="edu-required">*</span></label>
          <select v-model="form.feeStandardItemId" class="edu-select">
            <option v-for="item in feeItems" :key="item.itemId" :value="item.itemId">
              {{ item.name }} · {{ money(item.amount, 2) }}
            </option>
          </select>
          <span class="edu-hint">
            来源于 FIN 教育收费项目，学期切换后需重新选择。
            <template v-if="!feeItems.length">
              当前学期暂无收费项目，请先到「收费项目」新建（含生效日期）后再建计划。
            </template>
          </span>
        </div>
        <div class="edu-field">
          <label>录取定金</label>
          <input v-model.number="form.depositAmount" class="edu-input" type="number" min="0" step="100" />
        </div>
        <div class="edu-field">
          <label>报名开始 <span class="edu-required">*</span></label>
          <input v-model="form.applicationStartAt" class="edu-input" type="datetime-local" />
        </div>
        <div class="edu-field">
          <label>报名截止 <span class="edu-required">*</span></label>
          <input v-model="form.applicationEndAt" class="edu-input" type="datetime-local" />
        </div>
        <div class="edu-field">
          <label>最低分数线</label>
          <input v-model.number="form.minScore" class="edu-input" type="number" min="0" />
          <span class="edu-hint">总分 = 笔试 + 面试，达到分数线才标记入围。</span>
        </div>
        <div class="edu-field">
          <label>考试要求</label>
          <label class="edu-check">
            <input v-model="form.examRequired" type="checkbox" />
            需要入学考试 / 面试
          </label>
        </div>
      </div>
    </ModalDialog>
  </div>
</template>
