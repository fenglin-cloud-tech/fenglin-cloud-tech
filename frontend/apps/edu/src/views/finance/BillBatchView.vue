<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatTile from '../../components/StatTile.vue'
import StatusPill from '../../components/StatusPill.vue'
import { useEdu, dateLocal } from '../../composables'
import { money } from '../../format'
import { EDU_PERMISSIONS } from '../../constants'

const edu = useEdu()
const canBill = computed(() => edu.can(EDU_PERMISSIONS.FIN_BILL))

const form = reactive({
  term: edu.filters.term,
  campusId: edu.filters.campusId,
  grades: [],
  majorCodes: [],
  feeItemIds: [],
  includeStatuses: ['ENROLLED'],
  dueDate: dateLocal(15),
  batchNo: '',
  ignoreExisting: false
})
const state = reactive({
  loading: false,
  error: '',
  feeItems: [],
  students: [],
  submitting: false,
  result: null
})
const lookup = reactive({ batchNo: '', busy: false, error: '', batch: null })

const applicableItems = computed(() => state.feeItems.filter(item =>
  form.feeItemIds.includes(item.itemId)
))
const targetStudents = computed(() => state.students.filter(student =>
  form.includeStatuses.includes(student.status)
  && (!form.campusId || student.campusId === form.campusId)
  && (!form.grades.length || form.grades.includes(student.grade))
  && (!form.majorCodes.length || form.majorCodes.includes(student.majorCode))
))
const preview = computed(() => {
  let amount = 0
  let withItems = 0
  targetStudents.value.forEach(student => {
    const items = applicableItems.value.filter(item => !item.majorCode || item.majorCode === student.majorCode)
    if (items.length) {
      withItems += 1
      amount += items.reduce((sum, item) => sum + item.amount, 0)
    }
  })
  return { count: targetStudents.value.length, withItems, amount }
})

async function loadFeeItems() {
  try {
    const page = await edu.api.feeItems({ term: form.term, status: 'ACTIVE', size: 100 })
    state.feeItems = page.items
    if (!form.feeItemIds.length) {
      form.feeItemIds = page.items
        .filter(item => item.feeType === 'TUITION' || item.feeType === 'ACCOMMODATION')
        .map(item => item.itemId)
    }
    edu.absorb({ feeItems: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  }
}

async function loadStudents() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.students({
      campusId: form.campusId,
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

function toggle(list, value) {
  const index = list.indexOf(value)
  if (index >= 0) {
    list.splice(index, 1)
  } else {
    list.push(value)
  }
}

function toggleStatus(value) {
  toggle(form.includeStatuses, value)
}

async function submit() {
  if (!canBill.value) {
    edu.notify('缺少权限 fin:education:bill', 'error')
    return
  }
  if (!form.feeItemIds.length) {
    edu.notify('请选择至少一个收费项目', 'error')
    return
  }
  if (!preview.value.count) {
    edu.notify('当前筛选没有目标学生', 'error')
    return
  }
  state.submitting = true
  state.error = ''
  state.result = null
  try {
    state.result = await edu.api.batchCreateBills({
      term: form.term,
      campusIds: form.campusId ? [form.campusId] : [],
      grades: form.grades,
      majorCodes: form.majorCodes,
      feeItemIds: form.feeItemIds,
      includeStatuses: form.includeStatuses,
      dueDate: form.dueDate,
      batchNo: form.batchNo || undefined
    })
    edu.notify(`出账完成：成功 ${state.result.succeeded} 人，跳过 ${state.result.skipped} 人`)
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.submitting = false
  }
}

async function queryBatch() {
  if (!lookup.batchNo) {
    lookup.error = '请输入批次号'
    return
  }
  lookup.busy = true
  lookup.error = ''
  try {
    lookup.batch = await edu.api.billBatch(lookup.batchNo)
  } catch (error) {
    lookup.error = edu.describeError(error)
  } finally {
    lookup.busy = false
  }
}

onMounted(async () => {
  await loadFeeItems()
  await loadStudents()
})
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="目标学生" :value="preview.count" hint="按校区 / 年级 / 专业" />
      <StatTile label="适用收费项目" :value="applicableItems.length" hint="已勾选且启用" />
      <StatTile label="预计出账" :value="preview.withItems" hint="至少命中一个项目" />
      <StatTile label="预计金额" :value="money(preview.amount, 2)" hint="客户端试算，不代替服务端" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>学期</label>
        <select v-model="form.term" class="edu-select" @change="loadFeeItems">
          <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>校区</label>
        <select v-model="form.campusId" class="edu-select" @change="loadStudents">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>到期日</label>
        <input v-model="form.dueDate" class="edu-input" type="date" />
      </div>
      <div class="edu-field">
        <label>批次号（幂等）</label>
        <input v-model="form.batchNo" class="edu-input" placeholder="留空自动生成" />
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" @click="loadStudents">刷新学生</button>
      <button
        v-if="canBill"
        class="edu-btn is-primary"
        type="button"
        :disabled="state.submitting || !form.feeItemIds.length"
        @click="submit"
      >{{ state.submitting ? '出账中…' : '提交出账' }}</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <div v-if="state.result" class="edu-card">
      <div class="edu-card-head">
        <div><h2>出账结果</h2><p>批次 {{ state.result.batchNo }}</p></div>
        <StatusPill :status="state.result.status" />
      </div>
      <div class="edu-card-body">
        <div class="edu-stats" style="margin-bottom: 8px;">
          <StatTile label="目标" :value="state.result.total" />
          <StatTile label="成功" :value="state.result.succeeded" tone="brass" />
          <StatTile label="跳过" :value="state.result.skipped" hint="重复或未命中项目" />
          <StatTile label="失败" :value="state.result.failed" tone="accent" />
          <StatTile label="金额" :value="money(state.result.totalAmount, 2)" />
          <StatTile label="耗时" :value="`${state.result.elapsedMs} ms`" />
        </div>
        <div v-if="state.result.failedItems?.length" class="edu-note is-danger">
          <div>
            失败明细：
            <span v-for="item in state.result.failedItems" :key="item.studentNo">
              {{ item.studentNo }} {{ item.code }} {{ item.message }}；
            </span>
          </div>
        </div>
        <div v-else class="edu-note is-ok">本批次没有失败项；相同批次号重复提交会返回首次结果，不会重复出账。</div>
      </div>
    </div>

    <div class="edu-grid-main">
      <section class="edu-card">
        <div class="edu-card-head">
          <div><h2>出账范围</h2><p>年级、专业、收费项目多选；行政班可在后续按班级操作</p></div>
        </div>
        <div class="edu-card-body">
          <div class="edu-form-section">学生范围</div>
          <div class="edu-form-grid">
            <div class="edu-field is-span-2">
              <label>年级（不选为全部）</label>
              <div class="edu-inline" style="gap: 10px;">
                <label v-for="item in edu.meta.grades" :key="item.value" class="edu-check">
                  <input
                    type="checkbox"
                    :checked="form.grades.includes(item.value)"
                    @change="toggle(form.grades, item.value)"
                  />
                  {{ item.label }}
                </label>
              </div>
            </div>
            <div class="edu-field is-span-2">
              <label>专业（不选为全部）</label>
              <div class="edu-inline" style="gap: 10px;">
                <label v-for="item in edu.meta.majors" :key="item.value" class="edu-check">
                  <input
                    type="checkbox"
                    :checked="form.majorCodes.includes(item.value)"
                    @change="toggle(form.majorCodes, item.value)"
                  />
                  {{ item.label }}
                </label>
              </div>
            </div>
            <div class="edu-field">
              <label>学籍状态</label>
              <div class="edu-inline" style="gap: 10px;">
                <label v-for="status in ['ENROLLED', 'SUSPENDED']" :key="status" class="edu-check">
                  <input
                    type="checkbox"
                    :checked="form.includeStatuses.includes(status)"
                    @change="toggleStatus(status)"
                  />
                  {{ status === 'ENROLLED' ? '在籍' : '休学' }}
                </label>
              </div>
            </div>
          </div>

          <div class="edu-form-section">收费项目</div>
          <div class="edu-table-scroll">
            <table class="edu-table is-dense">
              <thead><tr><th style="width: 34px;"></th><th>项目</th><th>类型</th><th>适用专业</th><th style="text-align: right;">金额</th></tr></thead>
              <tbody>
                <tr v-for="item in state.feeItems" :key="item.itemId">
                  <td>
                    <input
                      type="checkbox"
                      :checked="form.feeItemIds.includes(item.itemId)"
                      @change="toggle(form.feeItemIds, item.itemId)"
                    />
                  </td>
                  <td>{{ item.name }}</td>
                  <td>{{ item.feeType }}</td>
                  <td>{{ item.majorCode ? edu.meta.majors.find(entry => entry.value === item.majorCode)?.label : '全部' }}</td>
                  <td class="is-mono" style="text-align: right;">{{ money(item.amount, 2) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="edu-hint" style="margin-top: 8px;">
            已出账学生按批次号跳过，不重复生成账单；试算金额仅用于确认人数与量级。
          </div>
        </div>
      </section>

      <aside class="edu-stack">
        <section class="edu-card">
          <div class="edu-card-head"><div><h3>批次查询</h3><p>按批次号查看首次结果</p></div></div>
          <div class="edu-card-body">
            <div class="edu-field">
              <label>批次号</label>
              <input v-model="lookup.batchNo" class="edu-input" placeholder="BB2026..." @keyup.enter="queryBatch" />
            </div>
            <div v-if="lookup.error" class="edu-note is-danger" style="margin-top: 8px;">{{ lookup.error }}</div>
            <button class="edu-btn is-ghost is-small" style="margin-top: 8px;" type="button" :disabled="lookup.busy" @click="queryBatch">
              {{ lookup.busy ? '查询中…' : '查询批次' }}
            </button>
            <div v-if="lookup.batch" class="edu-deflist" style="margin-top: 10px;">
              <div class="edu-deflist-row"><span>批次</span><strong>{{ lookup.batch.batchNo }}</strong></div>
              <div class="edu-deflist-row"><span>目标 / 成功</span><strong>{{ lookup.batch.total }} / {{ lookup.batch.succeeded }}</strong></div>
              <div class="edu-deflist-row"><span>金额</span><strong>{{ money(lookup.batch.totalAmount, 2) }}</strong></div>
              <div class="edu-deflist-row"><span>状态</span><strong>{{ lookup.batch.status }}</strong></div>
            </div>
          </div>
        </section>

        <section class="edu-card">
          <div class="edu-card-head"><div><h3>目标学生抽样</h3><p>前 8 人</p></div></div>
          <div class="edu-card-body">
            <div v-if="state.loading" class="edu-loading"><span class="edu-spin"></span>加载学生…</div>
            <div v-else-if="!targetStudents.length" class="edu-hint">当前范围没有目标学生。</div>
            <div v-for="student in targetStudents.slice(0, 8)" :key="student.studentId" class="edu-deflist-row">
              <span>{{ student.name }} · {{ student.studentNo }}</span>
              <strong>{{ student.feeStatus }}</strong>
            </div>
          </div>
        </section>
      </aside>
    </div>
  </div>
</template>
