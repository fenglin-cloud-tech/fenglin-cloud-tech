<script setup>
import { computed, onMounted, reactive } from 'vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import { useEdu, dateLocal } from '../../composables'
import { dateText, money } from '../../format'
import { EDU_PERMISSIONS } from '../../constants'

const edu = useEdu()
const canBill = computed(() => edu.can(EDU_PERMISSIONS.FIN_BILL))

const filters = reactive({ campusId: edu.filters.campusId, grade: '' })
const form = reactive({ deductDate: dateLocal(0), batchNo: '' })
const state = reactive({ loading: false, error: '', bills: [], selected: [], submitting: false, result: null })
const retry = reactive({ busy: false, error: '' })

const visibleBills = computed(() => state.bills.filter(item =>
  (!filters.campusId || item.campusId === filters.campusId)
  && (!filters.grade || item.grade === filters.grade)
))
const selectedBills = computed(() => visibleBills.value.filter(item => state.selected.includes(item.billId)))
const totalAmount = computed(() => selectedBills.value.reduce((sum, item) => sum + item.arrearsAmount, 0))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.bills({ term: edu.filters.term, campusId: filters.campusId, size: 100 })
    state.bills = page.items.filter(item =>
      !['CANCELLED', 'PAID', 'REFUNDED'].includes(item.status) && item.arrearsAmount > 0
    )
    edu.absorb({ bills: state.bills })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function toggle(billId) {
  const index = state.selected.indexOf(billId)
  if (index >= 0) {
    state.selected.splice(index, 1)
  } else {
    state.selected.push(billId)
  }
}

function selectAll() {
  state.selected = visibleBills.value.map(item => item.billId)
}

function clearAll() {
  state.selected = []
}

async function submit() {
  if (!canBill.value) {
    edu.notify('缺少权限 fin:education:bill', 'error')
    return
  }
  if (!state.selected.length) {
    edu.notify('请选择至少一张未缴账单', 'error')
    return
  }
  state.submitting = true
  state.error = ''
  state.result = null
  try {
    state.result = await edu.api.batchDeduct({
      term: edu.filters.term,
      deductDate: form.deductDate,
      billIds: state.selected,
      batchNo: form.batchNo || undefined
    })
    edu.notify(`代扣完成：成功 ${state.result.succeeded} 笔，失败 ${state.result.failed} 笔`)
    state.selected = []
    await load()
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.submitting = false
  }
}

async function retryFailed() {
  if (!state.result?.batchNo) {
    return
  }
  retry.busy = true
  retry.error = ''
  try {
    state.result = await edu.api.retryBatchDeduct(state.result.batchNo)
    edu.notify('失败笔已重试，全部成功入账')
    await load()
  } catch (error) {
    retry.error = edu.describeError(error)
  } finally {
    retry.busy = false
  }
}

onMounted(load)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="未缴账单" :value="visibleBills.length" hint="当前学期与校区" />
      <StatTile label="已选账单" :value="selectedBills.length" hint="本批代扣范围" />
      <StatTile label="代扣金额" :value="money(totalAmount, 2)" hint="按欠费余额合计" tone="brass" />
      <StatTile label="最近成功率" :value="state.result ? `${Math.round(state.result.successRate * 100)}%` : '—'" hint="本批提交结果" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>校区</label>
        <select v-model="filters.campusId" class="edu-select" @change="load">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>年级</label>
        <select v-model="filters.grade" class="edu-select">
          <option value="">全部年级</option>
          <option v-for="item in edu.meta.grades" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>扣款日期</label>
        <input v-model="form.deductDate" class="edu-input" type="date" />
      </div>
      <div class="edu-field">
        <label>批次号（幂等）</label>
        <input v-model="form.batchNo" class="edu-input" placeholder="留空自动生成" />
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" @click="selectAll">全选</button>
      <button class="edu-btn is-ghost" type="button" @click="clearAll">清空</button>
      <button
        v-if="canBill"
        class="edu-btn is-primary"
        type="button"
        :disabled="state.submitting || !selectedBills.length"
        @click="submit"
      >{{ state.submitting ? '提交中…' : `提交代扣（${selectedBills.length}）` }}</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <div v-if="state.result" class="edu-card">
      <div class="edu-card-head">
        <div><h2>代扣结果</h2><p>批次 {{ state.result.batchNo }}</p></div>
        <StatusPill :status="state.result.status" />
      </div>
      <div class="edu-card-body">
        <div class="edu-stats" style="margin-bottom: 8px;">
          <StatTile label="提交" :value="state.result.total" />
          <StatTile label="成功" :value="state.result.succeeded" tone="brass" />
          <StatTile label="失败" :value="state.result.failed" tone="accent" />
          <StatTile label="金额" :value="money(state.result.totalAmount, 2)" />
        </div>
        <div v-if="state.result.failedItems?.length" class="edu-note is-warn">
          <div>
            <strong>失败明细：</strong>
            <span v-for="item in state.result.failedItems" :key="item.billId">
              {{ item.studentNo }} · {{ item.failReason }}；
            </span>
            <button class="edu-link" type="button" :disabled="retry.busy" @click="retryFailed">
              {{ retry.busy ? '重试中…' : '重试失败笔' }}
            </button>
          </div>
        </div>
        <div v-else class="edu-note is-ok">本批全部成功，失败笔可单独重试且不会重复入账。</div>
        <div v-if="retry.error" class="edu-note is-danger" style="margin-top: 8px;">{{ retry.error }}</div>
      </div>
    </div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>代扣清单</h2><p>仅展示未缴清账单；已缴、已作废与已退费不进入代扣</p></div>
        <span class="edu-tag">{{ visibleBills.length }} 张</span>
      </div>
      <div class="edu-card-body is-flush">
        <div v-if="state.loading" class="edu-loading"><span class="edu-spin"></span>加载未缴账单…</div>
        <div v-else-if="!visibleBills.length" class="edu-empty">
          <span class="edu-empty-mark">空</span>
          <div><strong>当前范围没有未缴账单</strong><p>可切换校区或学期后重试。</p></div>
        </div>
        <table v-else class="edu-table">
          <thead>
            <tr>
              <th style="width: 34px;"></th>
              <th>学生</th>
              <th>账单号</th>
              <th>年级 / 专业</th>
              <th style="text-align: right;">欠费</th>
              <th>到期</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="bill in visibleBills" :key="bill.billId">
              <td>
                <input
                  type="checkbox"
                  :checked="state.selected.includes(bill.billId)"
                  @change="toggle(bill.billId)"
                />
              </td>
              <td>
                <strong>{{ bill.studentName }}</strong>
                <div class="edu-hint">{{ bill.studentNo }}</div>
              </td>
              <td class="is-mono">{{ bill.billNo }}</td>
              <td>
                {{ bill.grade }} 级
                <div class="edu-hint">{{ edu.meta.majors.find(item => item.value === bill.majorCode)?.label }}</div>
              </td>
              <td class="is-mono" style="text-align: right;">{{ money(bill.arrearsAmount, 2) }}</td>
              <td>{{ dateText(bill.dueDate) }}</td>
              <td><StatusPill :status="bill.status" /></td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>
