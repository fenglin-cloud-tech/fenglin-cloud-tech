<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import { CLN_PERMISSIONS } from '../permissions'
import {
  GENDERS,
  ID_TYPES,
  INSURANCE_TYPES,
  PATIENT_STATUSES
} from '../constants'
import { ageFrom, dateText, dateTimeText, today } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  can: { type: Function, required: true },
  org: { type: Object, required: true },
  focus: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['navigate', 'notify', 'refresh-org'])

const canWrite = computed(() => props.can(CLN_PERMISSIONS.PATIENT_WRITE))
const canMerge = computed(() => props.can(CLN_PERMISSIONS.PATIENT_MERGE))

const list = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  filters: { keyword: '', status: 'ALL' }
})

const detail = reactive({
  patientId: '',
  patient: null,
  timeline: [],
  loading: false,
  error: ''
})

const mode = ref('detail')

const form = reactive({
  name: '',
  gender: 'MALE',
  birthDate: '',
  idType: 'ID_CARD',
  idNo: '',
  phone: '',
  insuranceType: 'URBAN_EMPLOYEE',
  insuranceNo: '',
  primaryCampusId: '',
  guardianName: '',
  guardianPhone: '',
  privacyConsent: false,
  address: { province: '', city: '', district: '', detail: '' }
})

const match = reactive({
  checking: false,
  matchType: '',
  candidates: [],
  error: ''
})

const merge = reactive({
  open: false,
  source: null,
  targetPatientId: '',
  reason: '',
  confirmed: false,
  candidates: [],
  loading: false,
  submitting: false,
  error: ''
})

const split = reactive({
  open: false,
  patient: null,
  reason: '',
  restoreIdentifiers: true,
  submitting: false,
  error: ''
})

const identifier = reactive({
  open: false,
  patient: null,
  idType: 'MEDICAL_CARD',
  idNo: '',
  issuer: '',
  isPrimary: false,
  submitting: false,
  error: ''
})

const campusOptions = computed(() => props.org.campuses || [])
const currentPatient = computed(() => detail.patient)

async function loadList(page = list.page) {
  list.loading = true
  list.error = ''
  try {
    const data = await props.client.listPatients({
      keyword: list.filters.keyword,
      status: list.filters.status === 'ALL' ? '' : list.filters.status,
      page,
      size: list.size
    })
    list.items = data.items
    list.total = data.total
    list.page = data.page
  } catch (error) {
    list.error = error.message || '患者检索失败'
  } finally {
    list.loading = false
  }
}

async function openPatient(patientId) {
  if (!patientId) {
    return
  }
  detail.patientId = patientId
  detail.loading = true
  detail.error = ''
  mode.value = 'detail'
  try {
    const [patient, timeline] = await Promise.all([
      props.client.getPatient(patientId),
      props.client.patientTimeline(patientId, { page: 1, size: 20 })
    ])
    detail.patient = patient
    detail.timeline = timeline.items
  } catch (error) {
    detail.patient = null
    detail.timeline = []
    detail.error = error.message || '患者详情加载失败'
  } finally {
    detail.loading = false
  }
}

function startCreate() {
  mode.value = 'create'
  match.matchType = ''
  match.candidates = []
  match.error = ''
}

function resetForm() {
  Object.assign(form, {
    name: '',
    gender: 'MALE',
    birthDate: '',
    idType: 'ID_CARD',
    idNo: '',
    phone: '',
    insuranceType: 'URBAN_EMPLOYEE',
    insuranceNo: '',
    primaryCampusId: '',
    guardianName: '',
    guardianPhone: '',
    privacyConsent: false,
    address: { province: '', city: '', district: '', detail: '' }
  })
}

function matchPayload() {
  return {
    idType: form.idType,
    idNo: form.idNo,
    name: form.name,
    gender: form.gender,
    birthDate: form.birthDate,
    phone: form.phone
  }
}

async function checkDuplicate() {
  if (!form.name && !form.idNo && !form.phone) {
    match.error = '请先填写姓名、证件号或手机号'
    return
  }
  match.checking = true
  match.error = ''
  try {
    const result = await props.client.matchPatient(matchPayload())
    match.matchType = result.matchType
    match.candidates = result.candidates || []
    if (result.matchType === 'EXACT' && result.patient) {
      emit('notify', `命中既有主索引 ${result.patient.patientNo}，建议直接使用`)
    } else if (result.matchType === 'NONE') {
      emit('notify', '未发现重复主索引，可继续建档')
    }
  } catch (error) {
    match.error = error.message || '查重失败'
  } finally {
    match.checking = false
  }
}

function useCandidate(candidate) {
  openPatient(candidate.patientId)
  emit('notify', `已选择既有患者 ${candidate.patientNo}`)
}

/** 建档前本地校验证件：必填 + 身份证 18 位（末位可为 X），其余 4-64 位字母数字 */
const ID_HINT = {
  ID_CARD: '居民身份证 18 位，末位可为 X',
  PASSPORT: '护照号 4-64 位字母或数字',
  HK_MACAO: '港澳居民来往内地通行证号 4-64 位',
  TAIWAN: '台湾居民来往大陆通行证号 4-64 位',
  MILITARY: '军官证号 4-64 位',
  MEDICAL_CARD: '就诊卡号 4-64 位字母或数字',
  INSURANCE: '医保号 4-64 位字母或数字',
  OTHER: '其他证件号 4-64 位字母或数字'
}

const ID_PATTERNS = {
  ID_CARD: /^\d{17}[\dXx]$/,
  DEFAULT: /^[A-Za-z0-9-]{4,64}$/
}

function validateIdentifier() {
  if (!form.idType) {
    return '请选择证件类型'
  }
  const value = String(form.idNo || '').trim()
  if (!value) {
    return `请填写证件号码（${ID_HINT[form.idType] || '4-64 位字母或数字'}）`
  }
  const pattern = ID_PATTERNS[form.idType] || ID_PATTERNS.DEFAULT
  if (!pattern.test(value)) {
    return `证件号码格式不正确（${ID_HINT[form.idType] || '4-64 位字母或数字'}）`
  }
  return ''
}

async function submitCreate() {
  if (!form.name || !form.birthDate) {
    match.error = '姓名与出生日期为必填项'
    return
  }
  const idError = validateIdentifier()
  if (idError) {
    match.error = idError
    return
  }
  if (!form.privacyConsent) {
    match.error = '需取得患者隐私授权后才能建档'
    return
  }
  match.checking = true
  match.error = ''
  try {
    const patient = await props.client.createPatient({ ...form })
    emit('notify', `建档成功：${patient.patientNo} ${patient.name}`)
    resetForm()
    await loadList(1)
    openPatient(patient.patientId)
  } catch (error) {
    match.error = error.message || '建档失败'
    if (error.status === 409) {
      await checkDuplicate()
    }
  } finally {
    match.checking = false
  }
}

async function openMerge() {
  if (!currentPatient.value) {
    return
  }
  merge.open = true
  merge.source = currentPatient.value
  merge.targetPatientId = ''
  merge.reason = ''
  merge.confirmed = false
  merge.candidates = []
  merge.error = ''
  merge.loading = true
  try {
    const result = await props.client.matchPatient({
      idType: 'ID_CARD',
      name: currentPatient.value.name,
      gender: currentPatient.value.gender,
      birthDate: currentPatient.value.birthDate
    })
    merge.candidates = (result.candidates || []).filter(
      item => item.patientId !== currentPatient.value.patientId
    )
    if (!merge.candidates.length) {
      const page = await props.client.listPatients({ keyword: currentPatient.value.name, size: 20 })
      merge.candidates = page.items
        .filter(item => item.patientId !== currentPatient.value.patientId && item.status === 'ACTIVE')
        .map(item => ({ ...item, matchScore: 0, matchedFields: [] }))
    }
  } catch (error) {
    merge.error = error.message || '候选主索引加载失败'
  } finally {
    merge.loading = false
  }
}

async function submitMerge() {
  if (!merge.targetPatientId) {
    merge.error = '请选择目标主索引'
    return
  }
  if (!merge.confirmed) {
    merge.error = '请勾选确认合并影响'
    return
  }
  merge.submitting = true
  merge.error = ''
  try {
    const result = await props.client.mergePatient(merge.source.patientId, {
      targetPatientId: merge.targetPatientId,
      reason: merge.reason,
      confirmed: true
    })
    emit(
      'notify',
      `已合并：就诊 ${result.affected.visits} / 医嘱 ${result.affected.orders} / 收费 ${result.affected.charges}`
    )
    merge.open = false
    await loadList(list.page)
    openPatient(result.targetPatientId)
  } catch (error) {
    merge.error = error.message || '合并失败'
  } finally {
    merge.submitting = false
  }
}

function openSplit() {
  if (!currentPatient.value) {
    return
  }
  split.open = true
  split.patient = currentPatient.value
  split.reason = ''
  split.restoreIdentifiers = true
  split.error = ''
}

async function submitSplit() {
  if (!split.reason.trim()) {
    split.error = '请填写拆分原因'
    return
  }
  split.submitting = true
  split.error = ''
  try {
    await props.client.splitPatient(split.patient.patientId, {
      reason: split.reason,
      restoreIdentifiers: split.restoreIdentifiers
    })
    emit('notify', `已拆分主索引 ${split.patient.patientNo}`)
    split.open = false
    await loadList(list.page)
    openPatient(split.patient.patientId)
  } catch (error) {
    split.error = error.message || '拆分失败'
  } finally {
    split.submitting = false
  }
}

function openIdentifier() {
  identifier.open = true
  identifier.patient = currentPatient.value
  identifier.idType = 'MEDICAL_CARD'
  identifier.idNo = ''
  identifier.issuer = ''
  identifier.isPrimary = false
  identifier.error = ''
}

async function submitIdentifier() {
  if (!identifier.idNo.trim()) {
    identifier.error = '请填写标识号'
    return
  }
  identifier.submitting = true
  identifier.error = ''
  try {
    await props.client.addPatientIdentifier(identifier.patient.patientId, {
      idType: identifier.idType,
      idNo: identifier.idNo,
      issuer: identifier.issuer,
      isPrimary: identifier.isPrimary
    })
    emit('notify', '患者标识已追加')
    identifier.open = false
    openPatient(identifier.patient.patientId)
  } catch (error) {
    identifier.error = error.message || '追加标识失败'
  } finally {
    identifier.submitting = false
  }
}

function goVisit(visitId) {
  if (visitId) {
    emit('navigate', 'visit', { visitId, patientId: detail.patientId })
  }
}

watch(
  () => props.focus,
  focus => {
    if (focus?.tab === 'patient' && focus.patientId) {
      openPatient(focus.patientId)
    }
  },
  { deep: true }
)

onMounted(() => {
  loadList(1)
  if (props.focus?.patientId) {
    openPatient(props.focus.patientId)
  }
})
</script>

<template>
  <section class="cln-view">
    <div class="cln-split">
      <div class="cln-pane">
        <article class="cln-card">
          <header class="cln-card-head">
            <div>
              <h3>患者检索</h3>
              <p class="cln-muted">姓名、患者号或手机号；证件号仅显示脱敏结果。</p>
            </div>
            <button
              v-if="canWrite"
              class="cln-btn small primary"
              type="button"
              @click="startCreate"
            >
              新建建档
            </button>
          </header>

          <form class="cln-filter" @submit.prevent="loadList(1)">
            <label class="cln-field">
              <span>关键字</span>
              <input
                v-model="list.filters.keyword"
                type="search"
                placeholder="姓名 / 患者号 / 手机号"
                aria-label="患者关键字"
              />
            </label>
            <label class="cln-field">
              <span>主索引状态</span>
              <select v-model="list.filters.status" aria-label="患者状态">
                <option value="ALL">全部</option>
                <option v-for="item in PATIENT_STATUSES" :key="item.value" :value="item.value">
                  {{ item.label }}
                </option>
              </select>
            </label>
            <button class="cln-btn small primary" type="submit">查询</button>
            <button
              class="cln-btn small"
              type="button"
              @click="list.filters = { keyword: '', status: 'ALL' }; loadList(1)"
            >
              重置
            </button>
          </form>

          <div v-if="list.error" class="cln-alert danger">{{ list.error }}</div>
          <div v-if="list.loading" class="cln-empty">加载中…</div>
          <div v-else-if="!list.items.length" class="cln-empty">
            没有匹配的患者。可调整关键字，或使用「新建建档」并先查重。
          </div>
          <table v-else class="cln-table clickable">
            <thead>
              <tr>
                <th>患者号</th>
                <th>姓名</th>
                <th>性别 / 年龄</th>
                <th>证件号</th>
                <th>医保类型</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="patient in list.items"
                :key="patient.patientId"
                :class="{ selected: patient.patientId === detail.patientId }"
                @click="openPatient(patient.patientId)"
              >
                <td class="mono">{{ patient.patientNo }}</td>
                <td>{{ patient.name }}</td>
                <td>{{ GENDERS.find(g => g.value === patient.gender)?.label }} · {{ ageFrom(patient.birthDate) }}</td>
                <td class="mono">{{ patient.idNoMasked || '—' }}</td>
                <td>{{ INSURANCE_TYPES.find(t => t.value === patient.insuranceType)?.label }}</td>
                <td><StatusBadge :value="patient.status" kind="PATIENT_STATUSES" /></td>
              </tr>
            </tbody>
          </table>
          <footer v-if="list.total > list.size" class="cln-pager">
            <button class="cln-btn tiny" type="button" :disabled="list.page <= 1" @click="loadList(list.page - 1)">
              上一页
            </button>
            <span>第 {{ list.page }} 页 / 共 {{ Math.max(1, Math.ceil(list.total / list.size)) }} 页</span>
            <button
              class="cln-btn tiny"
              type="button"
              :disabled="list.page >= Math.ceil(list.total / list.size)"
              @click="loadList(list.page + 1)"
            >
              下一页
            </button>
          </footer>
        </article>
      </div>

      <div class="cln-pane">
        <article v-if="mode === 'create'" class="cln-card">
          <header class="cln-card-head">
            <div>
              <h3>患者建档</h3>
              <p class="cln-muted">保存前自动查重；命中相同身份时返回冲突并列出候选主索引。</p>
            </div>
            <button class="cln-btn tiny" type="button" @click="mode = 'detail'">返回详情</button>
          </header>

          <form class="cln-form grid-2" @submit.prevent="submitCreate">
            <label class="cln-field">
              <span>姓名 *</span>
              <input v-model="form.name" type="text" maxlength="64" required />
            </label>
            <label class="cln-field">
              <span>性别 *</span>
              <select v-model="form.gender">
                <option v-for="item in GENDERS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="cln-field">
              <span>出生日期 *</span>
              <input v-model="form.birthDate" type="date" :max="today()" required />
            </label>
            <label class="cln-field">
              <span>证件类型 *</span>
              <select v-model="form.idType">
                <option v-for="item in ID_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="cln-field">
              <span>证件号 *</span>
              <input v-model="form.idNo" type="text" autocomplete="off"
                     :placeholder="ID_HINT[form.idType] || '仅入不出，保存后脱敏'" />
              <small class="cln-muted">{{ ID_HINT[form.idType] || '录入后仅用于查重与主索引，保存即脱敏' }}</small>
            </label>
            <label class="cln-field">
              <span>手机号</span>
              <input v-model="form.phone" type="tel" placeholder="E.164，如 13800000000" />
            </label>
            <label class="cln-field">
              <span>医保类型 *</span>
              <select v-model="form.insuranceType">
                <option v-for="item in INSURANCE_TYPES" :key="item.value" :value="item.value">
                  {{ item.label }}
                </option>
              </select>
            </label>
            <label class="cln-field">
              <span>医保号</span>
              <input v-model="form.insuranceNo" type="text" />
            </label>
            <label class="cln-field">
              <span>主院区</span>
              <select v-model="form.primaryCampusId">
                <option value="">按工作台数据范围</option>
                <option v-for="item in campusOptions" :key="item.id" :value="item.id">
                  {{ item.name }}
                </option>
              </select>
            </label>
            <label class="cln-field">
              <span>监护人姓名</span>
              <input v-model="form.guardianName" type="text" />
            </label>
            <label class="cln-field">
              <span>监护人电话</span>
              <input v-model="form.guardianPhone" type="tel" />
            </label>
            <label class="cln-field">
              <span>详细地址</span>
              <input v-model="form.address.detail" type="text" placeholder="省 / 市 / 区 / 详细地址" />
            </label>
            <label class="cln-check span-2">
              <input v-model="form.privacyConsent" type="checkbox" />
              已向患者说明隐私政策并取得授权（必需）
            </label>

            <div class="cln-form-actions span-2">
              <button class="cln-btn small" type="button" :disabled="match.checking" @click="checkDuplicate">
                {{ match.checking ? '查重中…' : '查重' }}
              </button>
              <button class="cln-btn small primary" type="submit" :disabled="match.checking">保存建档</button>
            </div>
          </form>

          <div v-if="match.error" class="cln-alert danger" style="margin-top: 12px;">{{ match.error }}</div>
          <div v-if="match.matchType" class="cln-match-panel">
            <div class="cln-match-head">
              <strong>查重结果：{{ match.matchType }}</strong>
              <span class="cln-muted">EXACT 命中时应直接使用既有主索引或发起合并</span>
            </div>
            <div v-if="!match.candidates.length" class="cln-empty">未发现候选主索引。</div>
            <ul v-else class="cln-candidate-list">
              <li v-for="candidate in match.candidates" :key="candidate.patientId">
                <div>
                  <strong>{{ candidate.patientNo }} · {{ candidate.name }}</strong>
                  <p class="cln-muted">
                    {{ candidate.idNoMasked || '无证件号' }} · 匹配度
                    {{ Math.round((candidate.matchScore || 0)) }}%
                  </p>
                </div>
                <button class="cln-btn tiny" type="button" @click="useCandidate(candidate)">使用该患者</button>
              </li>
            </ul>
          </div>
        </article>

        <article v-else class="cln-card">
          <header class="cln-card-head">
            <div>
              <h3>患者详情</h3>
              <p class="cln-muted">证件与手机号默认脱敏展示，明文导出需独立权限与审计。</p>
            </div>
            <div v-if="currentPatient" class="cln-inline">
              <button v-if="canMerge" class="cln-btn tiny" type="button" @click="openMerge">合并</button>
              <button v-if="canMerge" class="cln-btn tiny" type="button" @click="openSplit">拆分</button>
              <button v-if="canWrite" class="cln-btn tiny" type="button" @click="openIdentifier">追加标识</button>
            </div>
          </header>

          <div v-if="detail.error" class="cln-alert danger">{{ detail.error }}</div>
          <div v-if="detail.loading" class="cln-empty">加载中…</div>
          <div v-else-if="!currentPatient" class="cln-empty">
            从左侧选择患者查看主索引、标识与就诊时间线。
          </div>
          <template v-else>
            <div class="cln-patient-head">
              <div class="cln-avatar" aria-hidden="true">{{ currentPatient.name.slice(0, 1) }}</div>
              <div class="cln-patient-title">
                <h4>
                  {{ currentPatient.name }}
                  <StatusBadge :value="currentPatient.status" kind="PATIENT_STATUSES" />
                </h4>
                <p class="cln-muted">
                  {{ currentPatient.patientNo }} · {{ GENDERS.find(g => g.value === currentPatient.gender)?.label }}
                  · {{ ageFrom(currentPatient.birthDate) }} · 版本 {{ currentPatient.version }}
                </p>
              </div>
            </div>

            <dl class="cln-detail-grid">
              <div><dt>证件号</dt><dd class="mono">{{ currentPatient.idNoMasked || '—' }}</dd></div>
              <div><dt>手机号</dt><dd class="mono">{{ currentPatient.phoneMasked || '—' }}</dd></div>
              <div><dt>出生日期</dt><dd>{{ dateText(currentPatient.birthDate) }}</dd></div>
              <div>
                <dt>医保类型</dt>
                <dd>{{ INSURANCE_TYPES.find(t => t.value === currentPatient.insuranceType)?.label }}</dd>
              </div>
              <div><dt>主院区</dt><dd>{{ campusOptions.find(c => c.id === currentPatient.campusId)?.name || currentPatient.campusId || '—' }}</dd></div>
              <div><dt>合并指向</dt><dd>{{ currentPatient.mergedInto || '—' }}</dd></div>
            </dl>

            <h4 class="cln-sub-title">就诊时间线</h4>
            <div v-if="!detail.timeline.length" class="cln-empty">暂无就诊记录。</div>
            <ul v-else class="cln-timeline">
              <li v-for="item in detail.timeline" :key="item.id">
                <span class="cln-timeline-dot" :class="item.kind.toLowerCase()"></span>
                <div class="cln-timeline-body">
                  <strong>{{ item.title }}</strong>
                  <p>{{ item.detail }}</p>
                  <span class="cln-muted">{{ dateTimeText(item.at) }} · {{ item.kind }}</span>
                </div>
                <button
                  v-if="item.kind === 'VISIT' && item.refId"
                  class="cln-btn tiny"
                  type="button"
                  @click="goVisit(item.refId)"
                >
                  查看就诊
                </button>
              </li>
            </ul>

            <div v-if="currentPatient.duplicateCandidates?.length" class="cln-match-panel">
              <strong>疑似重复主索引</strong>
              <ul class="cln-candidate-list">
                <li v-for="candidate in currentPatient.duplicateCandidates" :key="candidate.patientId">
                  <div>
                    <strong>{{ candidate.patientNo }} · {{ candidate.name }}</strong>
                    <p class="cln-muted">匹配度 {{ Math.round(candidate.matchScore || 0) }}% · {{ (candidate.matchedFields || []).join('、') }}</p>
                  </div>
                  <button class="cln-btn tiny" type="button" @click="openPatient(candidate.patientId)">查看</button>
                </li>
              </ul>
            </div>
          </template>
        </article>
      </div>
    </div>

    <div v-if="merge.open" class="cln-modal-mask" @click.self="merge.open = false">
      <div class="cln-modal" role="dialog" aria-label="合并患者">
        <header class="cln-modal-head">
          <h3>合并主索引</h3>
          <button class="cln-btn tiny" type="button" @click="merge.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <p class="cln-muted">
            源：{{ merge.source?.patientNo }} {{ merge.source?.name }}；合并后源记录转为 MERGED，就诊、医嘱与收费归入目标主索引。
          </p>
          <div v-if="merge.loading" class="cln-empty">候选主索引加载中…</div>
          <div v-else-if="!merge.candidates.length" class="cln-empty">没有可合并的候选主索引。</div>
          <ul v-else class="cln-candidate-list selectable">
            <li v-for="candidate in merge.candidates" :key="candidate.patientId">
              <label class="cln-check">
                <input v-model="merge.targetPatientId" type="radio" :value="candidate.patientId" />
                <span>
                  <strong>{{ candidate.patientNo }} · {{ candidate.name }}</strong>
                  <small class="cln-muted">{{ candidate.idNoMasked || '无证件号' }} · {{ candidate.matchedFields?.join('、') || '同姓名' }}</small>
                </span>
              </label>
            </li>
          </ul>
          <label class="cln-field">
            <span>合并原因</span>
            <textarea v-model="merge.reason" rows="2" maxlength="200" placeholder="如：同一患者重复建档"></textarea>
          </label>
          <label class="cln-check">
            <input v-model="merge.confirmed" type="checkbox" />
            我已知晓合并不可直接逆向，需通过拆分回滚
          </label>
          <div v-if="merge.error" class="cln-alert danger">{{ merge.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="merge.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="merge.submitting" @click="submitMerge">
            {{ merge.submitting ? '合并中…' : '确认合并' }}
          </button>
        </footer>
      </div>
    </div>

    <div v-if="split.open" class="cln-modal-mask" @click.self="split.open = false">
      <div class="cln-modal" role="dialog" aria-label="拆分主索引">
        <header class="cln-modal-head">
          <h3>拆分主索引</h3>
          <button class="cln-btn tiny" type="button" @click="split.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <p class="cln-muted">
            将对 {{ split.patient?.patientNo }} {{ split.patient?.name }} 最近的合并记录执行拆分，恢复源主索引为 ACTIVE。
          </p>
          <label class="cln-field">
            <span>拆分原因 *</span>
            <input v-model="split.reason" type="text" maxlength="200" placeholder="如：误合并回滚" />
          </label>
          <label class="cln-check">
            <input v-model="split.restoreIdentifiers" type="checkbox" />
            恢复源主索引标识
          </label>
          <div v-if="split.error" class="cln-alert danger">{{ split.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="split.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="split.submitting" @click="submitSplit">
            {{ split.submitting ? '处理中…' : '确认拆分' }}
          </button>
        </footer>
      </div>
    </div>

    <div v-if="identifier.open" class="cln-modal-mask" @click.self="identifier.open = false">
      <div class="cln-modal" role="dialog" aria-label="追加患者标识">
        <header class="cln-modal-head">
          <h3>追加患者标识</h3>
          <button class="cln-btn tiny" type="button" @click="identifier.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <label class="cln-field">
            <span>标识类型 *</span>
            <select v-model="identifier.idType">
              <option v-for="item in ID_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field">
            <span>标识号 *</span>
            <input v-model="identifier.idNo" type="text" />
          </label>
          <label class="cln-field">
            <span>签发机构</span>
            <input v-model="identifier.issuer" type="text" />
          </label>
          <label class="cln-check">
            <input v-model="identifier.isPrimary" type="checkbox" />
            设为主标识
          </label>
          <div v-if="identifier.error" class="cln-alert danger">{{ identifier.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="identifier.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="identifier.submitting" @click="submitIdentifier">
            {{ identifier.submitting ? '保存中…' : '保存标识' }}
          </button>
        </footer>
      </div>
    </div>
  </section>
</template>
