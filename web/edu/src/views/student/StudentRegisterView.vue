<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import { useEdu } from '../../composables'
import { dateTimeText } from '../../format'
import { EDU_PERMISSIONS, statusLabel } from '../../constants'

const edu = useEdu()
const canRegister = computed(() => edu.can(EDU_PERMISSIONS.STUDENT_STATUS))

const filters = reactive({
  term: edu.filters.term,
  campusId: edu.filters.campusId,
  grade: '',
  majorCode: '',
  classId: '',
  ignoreFeeGate: false
})
const state = reactive({
  loading: false,
  error: '',
  students: [],
  classes: [],
  submitting: false,
  result: null
})

const columns = [
  { key: 'studentNo', label: '学号', width: '126px' },
  { key: 'name', label: '姓名', width: '92px' },
  { key: 'majorCode', label: '专业 / 班级' },
  { key: 'grade', label: '年级', width: '64px' },
  { key: 'feeStatus', label: '缴费', width: '84px' },
  { key: 'registrationStatus', label: '注册', width: '84px' }
]

const classOptions = computed(() => state.classes.filter(item =>
  (!filters.campusId || item.campusId === filters.campusId)
  && (!filters.majorCode || item.majorCode === filters.majorCode)
))
const candidates = computed(() => state.students.filter(item => item.status === 'ENROLLED'))
const registerable = computed(() => candidates.value.filter(item =>
  item.registrationStatus !== 'REGISTERED'
  && (filters.ignoreFeeGate || item.feeStatus !== 'ARREARS')
))
const blocked = computed(() => candidates.value.filter(item =>
  item.registrationStatus !== 'REGISTERED' && item.feeStatus === 'ARREARS' && !filters.ignoreFeeGate
))
const already = computed(() => candidates.value.filter(item => item.registrationStatus === 'REGISTERED'))

async function loadClasses() {
  try {
    const page = await edu.api.classes({ classType: 'ADMIN', term: filters.term, size: 100 })
    state.classes = page.items
    edu.absorb({ classes: page.items })
  } catch {
    state.classes = []
  }
}

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.students({
      campusId: filters.campusId,
      grade: filters.grade,
      majorCode: filters.majorCode,
      classId: filters.classId,
      size: 100
    })
    state.students = page.items
    edu.absorb({ students: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

async function submit() {
  if (!canRegister.value) {
    edu.notify('缺少权限 edu:student:status', 'error')
    return
  }
  if (!filters.term) {
    edu.notify('请选择目标学期', 'error')
    return
  }
  if (!registerable.value.length) {
    edu.notify('当前筛选下没有可注册学生', 'error')
    return
  }
  state.submitting = true
  state.result = null
  try {
    const result = await edu.api.batchRegisterStudents({
      term: filters.term,
      campusIds: filters.campusId ? [filters.campusId] : [],
      grades: filters.grade ? [filters.grade] : [],
      majorCodes: filters.majorCode ? [filters.majorCode] : [],
      classIds: filters.classId ? [filters.classId] : [],
      includeStatuses: ['ENROLLED'],
      ignoreFeeGate: filters.ignoreFeeGate
    })
    state.result = result
    edu.notify(`学期注册完成：成功 ${result.succeeded} 人，失败 ${result.failed} 人`)
    await load()
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.submitting = false
  }
}

onMounted(async () => {
  await loadClasses()
  await load()
})
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="目标学生" :value="candidates.length" hint="当前筛选在籍学生" />
      <StatTile label="可注册" :value="registerable.length" hint="未注册且无欠费拦截" />
      <StatTile label="欠费拦截" :value="blocked.length" hint="需缴清或特批豁免" tone="brass" />
      <StatTile label="已完成" :value="already.length" hint="本学期已注册" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>目标学期</label>
        <select v-model="filters.term" class="edu-select" @change="loadClasses(); load()">
          <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>校区</label>
        <select v-model="filters.campusId" class="edu-select" @change="filters.classId = ''; load()">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>年级</label>
        <select v-model="filters.grade" class="edu-select" @change="load()">
          <option value="">全部年级</option>
          <option v-for="item in edu.meta.grades" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>专业</label>
        <select v-model="filters.majorCode" class="edu-select" @change="filters.classId = ''; load()">
          <option value="">全部专业</option>
          <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>班级</label>
        <select v-model="filters.classId" class="edu-select" @change="load()">
          <option value="">全部班级</option>
          <option v-for="item in classOptions" :key="item.classId" :value="item.classId">{{ item.className }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>收费门禁</label>
        <label class="edu-check">
          <input v-model="filters.ignoreFeeGate" type="checkbox" />
          豁免欠费拦截
        </label>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">刷新名单</button>
      <button
        v-if="canRegister"
        class="edu-btn is-primary"
        type="button"
        :disabled="state.submitting || !registerable.length"
        @click="submit"
      >{{ state.submitting ? '注册中…' : `批量注册（${registerable.length}）` }}</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">
      <div>{{ state.error }}</div>
    </div>

    <div v-if="state.result" class="edu-note is-ok">
      <div>
        批次完成：目标 {{ state.result.total }} 人，成功 {{ state.result.succeeded }} 人，
        失败 {{ state.result.failed }} 人，
        跳过 {{ Math.max(0, state.result.total - state.result.succeeded - state.result.failed) }} 人（已注册或不在注册范围）。
        <template v-if="state.result.failedItems?.length">
          失败明细：
          <span v-for="item in state.result.failedItems" :key="item.studentId">
            {{ item.studentNo }}（{{ item.code }} {{ item.message }}）；
          </span>
        </template>
      </div>
    </div>

    <div v-if="blocked.length" class="edu-note is-warn">
      <div>
        <strong>{{ blocked.length }} 名学生因欠费被拦截：</strong>
        {{ blocked.slice(0, 8).map(item => `${item.name}（${item.studentNo}）`).join('、') }}
        <template v-if="blocked.length > 8"> 等</template>。
        可先到收费台缴费，或由具备权限人员勾选「豁免欠费拦截」并留痕。
      </div>
    </div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div>
          <h2>注册名单预览</h2>
          <p>按当前筛选条件生成目标集合；已注册学生自动跳过，不重复写入</p>
        </div>
        <div class="edu-actions">
          <span class="edu-tag">{{ filters.term }}</span>
          <span class="edu-tag is-brass">{{ candidates.length }} 人</span>
        </div>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="candidates"
          row-key="studentId"
          :loading="state.loading"
          empty-text="当前筛选下没有在籍学生"
          empty-hint="调整校区、年级、专业或班级筛选。"
        >
          <template #cell-studentNo="{ row }"><span class="edu-num">{{ row.studentNo }}</span></template>
          <template #cell-name="{ row }"><strong>{{ row.name }}</strong></template>
          <template #cell-majorCode="{ row }">
            <div>{{ row.majorName || edu.meta.majors.find(item => item.value === row.majorCode)?.label }}</div>
            <div class="edu-hint">{{ row.className || '未分班' }}</div>
          </template>
          <template #cell-feeStatus="{ row }"><StatusPill :status="row.feeStatus" /></template>
          <template #cell-registrationStatus="{ row }"><StatusPill :status="row.registrationStatus" /></template>
        </DataTable>
      </div>
    </section>

    <section class="edu-card">
      <div class="edu-card-head"><div><h2>注册口径</h2><p>与 PRD EDU-V02 对齐</p></div></div>
      <div class="edu-card-body">
        <div class="edu-grid-3">
          <div class="edu-note">
            <div><strong>不重复注册</strong><br />已注册学生跳过并计入跳过数，不产生重复快照。</div>
          </div>
          <div class="edu-note is-warn">
            <div><strong>欠费拦截</strong><br />存在欠费的学生默认失败；豁免需显式勾选并记录操作人。</div>
          </div>
          <div class="edu-note is-ok">
            <div><strong>非在籍不放行</strong><br />休学、退学、毕业学生不进入目标集合，服务端二次校验。</div>
          </div>
        </div>
        <div class="edu-hint" style="margin-top: 10px;">
          目标学期来自学期字典；历史学期关闭后注册返回 409。批量结果逐人返回，部分失败不回滚成功项。
        </div>
      </div>
    </section>
  </div>
</template>
