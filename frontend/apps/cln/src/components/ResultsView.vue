<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import { CLN_PERMISSIONS } from '../permissions'
import { ABNORMAL_FLAGS } from '../constants'
import { dateTimeText } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  can: { type: Function, required: true },
  focus: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['notify', 'navigate'])

const canLisWrite = computed(() => props.can(CLN_PERMISSIONS.LIS_WRITE))
const canPacsWrite = computed(() => props.can(CLN_PERMISSIONS.PACS_WRITE))
const canLisRead = computed(() => props.can(CLN_PERMISSIONS.LIS_READ))
const canPacsRead = computed(() => props.can(CLN_PERMISSIONS.PACS_READ))

const search = reactive({
  keyword: '',
  patients: [],
  loading: false,
  error: ''
})

const patient = ref(null)
const data = reactive({
  loading: false,
  error: '',
  lis: [],
  pacs: [],
  timeline: [],
  hint: ''
})

const lisDialog = reactive({
  open: false,
  submitting: false,
  error: '',
  form: {
    specimenNo: '',
    resultNo: '',
    visitId: '',
    orderId: '',
    reportedAt: '',
    criticalFlag: false,
    items: [{ code: '', name: '', value: '', unit: '', refRange: '', abnormalFlag: 'N' }]
  }
})

const pacsDialog = reactive({
  open: false,
  submitting: false,
  error: '',
  form: {
    studyInstanceUid: '',
    visitId: '',
    orderId: '',
    modality: 'DR',
    reportVersion: 1,
    conclusion: '',
    reportUrl: ''
  }
})

const lisReady = computed(() => canLisRead.value)
const pacsReady = computed(() => canPacsRead.value)

async function searchPatients() {
  if (!search.keyword.trim()) {
    return
  }
  search.loading = true
  search.error = ''
  try {
    const page = await props.client.listPatients({ keyword: search.keyword, size: 8 })
    search.patients = page.items
    if (!page.items.length) {
      search.error = '未找到患者'
    }
  } catch (error) {
    search.error = error.message || '患者检索失败'
  } finally {
    search.loading = false
  }
}

async function selectPatient(row) {
  patient.value = row
  search.patients = []
  await loadResults(row.patientId)
}

async function loadById(patientId) {
  if (!patientId) {
    return
  }
  try {
    patient.value = await props.client.getPatient(patientId)
    await loadResults(patientId)
  } catch (error) {
    data.error = error.message || '患者加载失败'
  }
}

async function loadResults(patientId) {
  data.loading = true
  data.error = ''
  data.hint = ''
  data.lis = []
  data.pacs = []
  data.timeline = []
  try {
    const timeline = await props.client.patientTimeline(patientId, { page: 1, size: 50 })
    data.timeline = timeline.items
    if (props.client.mock) {
      const [lis, pacs] = await Promise.all([
        props.client.supplement.lisResults({ patientId }),
        props.client.supplement.pacsReports({ patientId })
      ])
      data.lis = lis
      data.pacs = pacs
    } else {
      data.hint =
        'LIS/PACS 明细查询接口不在 OpenAPI 契约内：真实模式展示患者时间线索引，连接器回写结果由后端在时间线中返回。'
    }
  } catch (error) {
    data.error = error.message || '结果加载失败'
  } finally {
    data.loading = false
  }
}

function openLis() {
  lisDialog.open = true
  lisDialog.error = ''
  lisDialog.form = {
    specimenNo: '',
    resultNo: `LR${Date.now().toString().slice(-8)}`,
    visitId: '',
    orderId: '',
    reportedAt: '',
    criticalFlag: false,
    items: [{ code: '', name: '', value: '', unit: '', refRange: '', abnormalFlag: 'N' }]
  }
}

function addLisItem() {
  lisDialog.form.items.push({ code: '', name: '', value: '', unit: '', refRange: '', abnormalFlag: 'N' })
}

function removeLisItem(index) {
  lisDialog.form.items.splice(index, 1)
  if (!lisDialog.form.items.length) {
    addLisItem()
  }
}

async function submitLis() {
  if (!patient.value) {
    lisDialog.error = '请先选择患者'
    return
  }
  if (!lisDialog.form.specimenNo) {
    lisDialog.error = '标本号必填'
    return
  }
  lisDialog.submitting = true
  lisDialog.error = ''
  try {
    const ack = await props.client.receiveLisResult({
      ...lisDialog.form,
      patientId: patient.value.patientId,
      items: lisDialog.form.items.filter(item => item.code || item.name)
    })
    emit(
      'notify',
      ack.duplicated ? '检验结果已存在，按幂等返回' : `检验结果已接收：${ack.resultId}`
    )
    lisDialog.open = false
    await loadResults(patient.value.patientId)
  } catch (error) {
    lisDialog.error = error.message || '检验结果回写失败'
  } finally {
    lisDialog.submitting = false
  }
}

function openPacs() {
  pacsDialog.open = true
  pacsDialog.error = ''
  pacsDialog.form = {
    studyInstanceUid: '',
    visitId: '',
    orderId: '',
    modality: 'DR',
    reportVersion: 1,
    conclusion: '',
    reportUrl: ''
  }
}

async function submitPacs() {
  if (!pacsDialog.form.studyInstanceUid) {
    pacsDialog.error = '检查号（StudyInstanceUID）必填'
    return
  }
  if (!pacsDialog.form.visitId) {
    pacsDialog.error = '影像报告需关联就诊标识，便于患者时间线归集'
    return
  }
  pacsDialog.submitting = true
  pacsDialog.error = ''
  try {
    const ack = await props.client.receivePacsReport({ ...pacsDialog.form })
    emit(
      'notify',
      ack.duplicated ? '影像报告版本已存在，按幂等返回' : `影像报告已接收：${ack.resultId}`
    )
    pacsDialog.open = false
    if (patient.value) {
      await loadResults(patient.value.patientId)
    }
  } catch (error) {
    pacsDialog.error = error.message || '影像报告回写失败'
  } finally {
    pacsDialog.submitting = false
  }
}

function abnormalTone(flag) {
  return ABNORMAL_FLAGS.find(item => item.value === flag)?.tone || 'gray'
}

function abnormalText(flag) {
  return ABNORMAL_FLAGS.find(item => item.value === flag)?.label || flag
}

watch(
  () => props.focus,
  focus => {
    if (focus?.tab === 'results' && focus.patientId) {
      loadById(focus.patientId)
    }
  },
  { deep: true }
)

onMounted(() => {
  if (props.focus?.patientId) {
    loadById(props.focus.patientId)
  }
})
</script>

<template>
  <section class="cln-view">
    <article class="cln-card">
      <header class="cln-card-head">
        <div>
          <h3>患者结果检索</h3>
          <p class="cln-muted">按患者查看检验与影像结果；异常值按 H / L / HH / LL 高亮。</p>
        </div>
        <div class="cln-inline">
          <button v-if="canLisWrite" class="cln-btn small" type="button" @click="openLis">检验结果回写</button>
          <button v-if="canPacsWrite" class="cln-btn small" type="button" @click="openPacs">影像报告回写</button>
        </div>
      </header>
      <form class="cln-filter" @submit.prevent="searchPatients">
        <label class="cln-field" style="flex: 1;">
          <span>患者关键字</span>
          <input v-model="search.keyword" type="search" placeholder="姓名 / 患者号 / 手机号" />
        </label>
        <button class="cln-btn small primary" type="submit">检索</button>
      </form>
      <div v-if="search.error" class="cln-alert danger">{{ search.error }}</div>
      <div v-if="search.loading" class="cln-empty">检索中…</div>
      <ul v-if="search.patients.length" class="cln-candidate-list selectable">
        <li v-for="row in search.patients" :key="row.patientId">
          <button class="cln-link-btn" type="button" @click="selectPatient(row)">
            <strong>{{ row.patientNo }} · {{ row.name }}</strong>
            <small class="cln-muted">{{ row.idNoMasked || '无证件号' }} · {{ row.insuranceType }}</small>
          </button>
        </li>
      </ul>
      <div v-if="patient" class="cln-selected-patient">
        <div>
          <strong>{{ patient.name }}</strong>
          <p class="cln-muted">{{ patient.patientNo }} · {{ patient.idNoMasked || '无证件号' }}</p>
        </div>
        <button class="cln-btn tiny" type="button" @click="patient = null; data.lis = []; data.pacs = []; data.timeline = []">
          清除
        </button>
      </div>
    </article>

    <div v-if="data.error" class="cln-alert danger">{{ data.error }}</div>
    <div v-if="data.hint" class="cln-alert info">{{ data.hint }}</div>
    <div v-if="data.loading" class="cln-empty">结果加载中…</div>
    <div v-else-if="!patient" class="cln-empty">选择患者后查看检验与影像结果。</div>
    <template v-else>
      <div class="cln-split">
        <div class="cln-pane">
          <article v-if="lisReady" class="cln-card">
            <header class="cln-card-head">
              <div>
                <h3>检验结果（LIS）</h3>
                <p class="cln-muted">{{ data.lis.length }} 份报告</p>
              </div>
            </header>
            <div v-if="!data.lis.length" class="cln-empty">
              暂无检验结果。可点击「检验结果回写」由连接器或手工补录。
            </div>
            <div v-for="result in data.lis" :key="result.resultId" class="cln-result-block">
              <header>
                <div>
                  <strong>{{ result.resultNo }}</strong>
                  <p class="cln-muted">
                    标本 {{ result.specimenNo }} · {{ dateTimeText(result.reportedAt) }}
                  </p>
                </div>
                <span v-if="result.criticalFlag" class="cln-tag danger">危急值</span>
              </header>
              <table class="cln-table compact">
                <thead>
                  <tr><th>项目</th><th class="num">结果</th><th>单位</th><th>参考范围</th><th>标记</th></tr>
                </thead>
                <tbody>
                  <tr v-for="item in result.items" :key="item.code">
                    <td>{{ item.name }} <span class="cln-muted mono">{{ item.code }}</span></td>
                    <td class="num" :class="{ 'cln-danger-text': ['H', 'HH'].includes(item.abnormalFlag), 'cln-warn-text': item.abnormalFlag === 'L' || item.abnormalFlag === 'LL' }">
                      {{ item.value }}
                    </td>
                    <td>{{ item.unit }}</td>
                    <td class="mono">{{ item.refRange }}</td>
                    <td><span class="cln-tag" :class="abnormalTone(item.abnormalFlag)">{{ abnormalText(item.abnormalFlag) }}</span></td>
                  </tr>
                </tbody>
              </table>
            </div>
          </article>
        </div>

        <div class="cln-pane">
          <article v-if="pacsReady" class="cln-card">
            <header class="cln-card-head">
              <div>
                <h3>影像报告（PACS）</h3>
                <p class="cln-muted">{{ data.pacs.length }} 份报告</p>
              </div>
            </header>
            <div v-if="!data.pacs.length" class="cln-empty">
              暂无影像报告。可点击「影像报告回写」由连接器或手工补录。
            </div>
            <article v-for="report in data.pacs" :key="report.reportId" class="cln-pacs-card">
              <header>
                <strong>{{ report.modality }} · 版本 {{ report.reportVersion }}</strong>
                <span class="cln-muted">{{ dateTimeText(report.releasedAt) }}</span>
              </header>
              <p>{{ report.conclusion }}</p>
              <p class="cln-muted mono">StudyInstanceUID：{{ report.studyInstanceUid }}</p>
              <a v-if="report.reportUrl" :href="report.reportUrl" target="_blank" rel="noreferrer" class="cln-link">
                打开影像报告
              </a>
            </article>
          </article>
        </div>
      </div>

      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>患者结果时间线</h3>
            <p class="cln-muted">来自 /api/cln/patients/{patientId}/timeline 的事件索引。</p>
          </div>
        </header>
        <div v-if="!data.timeline.length" class="cln-empty">暂无时间线事件。</div>
        <ul v-else class="cln-timeline">
          <li v-for="item in data.timeline" :key="item.id">
            <span class="cln-timeline-dot" :class="item.kind.toLowerCase()"></span>
            <div class="cln-timeline-body">
              <strong>{{ item.title }}</strong>
              <p>{{ item.detail }}</p>
              <span class="cln-muted">{{ dateTimeText(item.at) }} · {{ item.kind }}</span>
            </div>
          </li>
        </ul>
      </article>
    </template>

    <div v-if="lisDialog.open" class="cln-modal-mask" @click.self="lisDialog.open = false">
      <div class="cln-modal wide" role="dialog" aria-label="检验结果回写">
        <header class="cln-modal-head">
          <h3>检验结果回写</h3>
          <button class="cln-btn tiny" type="button" @click="lisDialog.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <div class="cln-form grid-2">
            <label class="cln-field"><span>标本号 *</span><input v-model="lisDialog.form.specimenNo" type="text" /></label>
            <label class="cln-field"><span>结果号 *</span><input v-model="lisDialog.form.resultNo" type="text" /></label>
            <label class="cln-field"><span>就诊标识</span><input v-model="lisDialog.form.visitId" type="text" /></label>
            <label class="cln-field"><span>医嘱标识</span><input v-model="lisDialog.form.orderId" type="text" /></label>
            <label class="cln-field"><span>报告时间</span><input v-model="lisDialog.form.reportedAt" type="datetime-local" /></label>
            <label class="cln-check"><input v-model="lisDialog.form.criticalFlag" type="checkbox" />危急值</label>
          </div>
          <h4 class="cln-sub-title">结果明细</h4>
          <table class="cln-table compact">
            <thead><tr><th>编码</th><th>项目</th><th>结果</th><th>单位</th><th>参考范围</th><th>标记</th><th></th></tr></thead>
            <tbody>
              <tr v-for="(item, index) in lisDialog.form.items" :key="index">
                <td><input v-model="item.code" class="cln-cell-input" type="text" /></td>
                <td><input v-model="item.name" class="cln-cell-input" type="text" /></td>
                <td><input v-model="item.value" class="cln-cell-input" type="text" /></td>
                <td><input v-model="item.unit" class="cln-cell-input" type="text" /></td>
                <td><input v-model="item.refRange" class="cln-cell-input" type="text" /></td>
                <td>
                  <select v-model="item.abnormalFlag" class="cln-cell-input">
                    <option v-for="flag in ABNORMAL_FLAGS" :key="flag.value" :value="flag.value">{{ flag.value }}</option>
                  </select>
                </td>
                <td><button class="cln-btn tiny" type="button" @click="removeLisItem(index)">删除</button></td>
              </tr>
            </tbody>
          </table>
          <button class="cln-btn tiny" type="button" style="margin-top: 8px;" @click="addLisItem">添加项目</button>
          <div v-if="lisDialog.error" class="cln-alert danger" style="margin-top: 10px;">{{ lisDialog.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="lisDialog.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="lisDialog.submitting" @click="submitLis">
            {{ lisDialog.submitting ? '提交中…' : '提交回写' }}
          </button>
        </footer>
      </div>
    </div>

    <div v-if="pacsDialog.open" class="cln-modal-mask" @click.self="pacsDialog.open = false">
      <div class="cln-modal" role="dialog" aria-label="影像报告回写">
        <header class="cln-modal-head">
          <h3>影像报告回写</h3>
          <button class="cln-btn tiny" type="button" @click="pacsDialog.open = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form grid-2">
          <label class="cln-field span-2"><span>StudyInstanceUID *</span><input v-model="pacsDialog.form.studyInstanceUid" type="text" /></label>
          <label class="cln-field"><span>就诊标识</span><input v-model="pacsDialog.form.visitId" type="text" /></label>
          <label class="cln-field"><span>医嘱标识</span><input v-model="pacsDialog.form.orderId" type="text" /></label>
          <label class="cln-field"><span>检查模态</span><input v-model="pacsDialog.form.modality" type="text" /></label>
          <label class="cln-field"><span>报告版本 *</span><input v-model.number="pacsDialog.form.reportVersion" type="number" min="1" /></label>
          <label class="cln-field span-2"><span>报告结论</span><textarea v-model="pacsDialog.form.conclusion" rows="4"></textarea></label>
          <label class="cln-field span-2"><span>报告地址</span><input v-model="pacsDialog.form.reportUrl" type="url" /></label>
          <div v-if="pacsDialog.error" class="cln-alert danger span-2">{{ pacsDialog.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="pacsDialog.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="pacsDialog.submitting" @click="submitPacs">
            {{ pacsDialog.submitting ? '提交中…' : '提交回写' }}
          </button>
        </footer>
      </div>
    </div>
  </section>
</template>
