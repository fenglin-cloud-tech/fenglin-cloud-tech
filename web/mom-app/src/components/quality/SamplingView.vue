<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import JudgeModal from './JudgeModal.vue'
import { AQL_LEVELS, MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, qualityActionStates } from '../../permissions'
import { integer } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const plans = reactive({ loading: true, error: '', items: [] })
const pending = reactive({ loading: true, error: '', items: [], summary: {} })
const level = ref('')
const judging = ref('')
const selected = ref(null)

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.QUALITY_WRITE]))
const filteredPlans = computed(() => (level.value
  ? plans.items.filter(item => item.level === level.value)
  : plans.items))

async function loadPlans() {
  plans.loading = true
  plans.error = ''
  try {
    const data = await client.value.samplingPlans()
    plans.items = data.items || []
  } catch (error) {
    plans.error = error.message || '抽样方案加载失败'
    plans.items = []
  } finally {
    plans.loading = false
  }
}

async function loadPending() {
  pending.loading = true
  pending.error = ''
  try {
    const data = await client.value.qualityInspections({ status: 'PENDING', size: 100 })
    pending.items = data.items || []
    pending.summary = data.summary || {}
  } catch (error) {
    pending.error = error.message || '待判定批次加载失败'
    pending.items = []
  } finally {
    pending.loading = false
  }
}

function planOf(row) {
  return plans.items
    .filter(item => row.lotSize >= item.lotFrom && row.lotSize <= item.lotTo)
    .filter(item => Math.abs(Number(item.aql) - Number(row.aql)) < 0.01)
    .sort((left, right) => left.sampleSize - right.sampleSize)[0] || null
}

function decisionOf(row) {
  return qualityActionStates(row, { permissionSet: props.permissionSet }).judge
}

function openJudge(row) {
  const action = decisionOf(row)
  if (!action.allowed) {
    showToast(action.reason || '当前检验单不可判定')
    return
  }
  selected.value = row
  judging.value = row.id
}

async function onJudged() {
  judging.value = ''
  selected.value = null
  await loadPending()
}

onMounted(() => {
  loadPlans()
  loadPending()
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>抽样方案</span>
        <strong>{{ integer(plans.items.length) }}</strong>
        <em>按检验水平与 AQL 维护</em>
      </div>
      <div class="mom-metric">
        <span>待判定批次</span>
        <strong class="is-warn">{{ integer(pending.items.length) }}</strong>
        <em>IQC / IPQC / OQC 待判定</em>
      </div>
      <div class="mom-metric">
        <span>本次抽样量</span>
        <strong>{{ integer(pending.items.reduce((total, item) => total + item.sampleSize, 0)) }}</strong>
        <em>按检验单抽样数合计</em>
      </div>
      <div class="mom-metric">
        <span>判定动作权限</span>
        <strong :class="notes.length ? 'is-warn' : 'is-ok'" style="font-size: 15px;">
          {{ notes.length ? '只读' : '可判定' }}
        </strong>
        <em><code>mom:quality:write</code></em>
      </div>
    </div>

    <div class="mom-plan-layout">
      <div class="mom-card">
        <div class="mom-panel-head">
          <h3>抽样方案（GB/T 2828.1 口径）</h3>
          <label class="mom-field">
            <span>检验水平</span>
            <select v-model="level" aria-label="按检验水平筛选">
              <option value="">全部水平</option>
              <option v-for="item in AQL_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
        </div>
        <StatusState v-if="plans.loading" title="正在加载抽样方案…" />
        <StatusState v-else-if="plans.error" state="error" title="抽样方案加载失败" :description="plans.error" @retry="loadPlans" />
        <StatusState v-else-if="!filteredPlans.length" state="empty" title="暂无匹配的抽样方案" />
        <div v-else class="mom-table-wrap">
          <table class="mom-table mom-table-compact">
            <thead>
              <tr>
                <th>检验水平</th>
                <th>批量区间</th>
                <th>抽样数</th>
                <th>AQL</th>
                <th>Ac</th>
                <th>Re</th>
                <th class="mom-hide-sm">适用场景</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in filteredPlans" :key="row.id">
                <td><span class="mom-badge info">{{ row.level }}</span></td>
                <td class="mom-num">{{ row.lotRange }}</td>
                <td class="mom-num mom-strong">{{ integer(row.sampleSize) }}</td>
                <td class="mom-num">{{ row.aql }}</td>
                <td class="mom-num">{{ integer(row.accept) }}</td>
                <td class="mom-num">{{ integer(row.reject) }}</td>
                <td class="mom-hide-sm mom-muted">{{ row.appliesTo }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="mom-card mom-run-card">
        <div class="mom-panel-head">
          <h3>待判定队列</h3>
          <span class="mom-muted" style="font-size: 10.5px;">先抽样后判定</span>
        </div>
        <StatusState v-if="pending.loading" title="正在加载待判定批次…" />
        <StatusState v-else-if="pending.error" state="error" title="待判定批次加载失败" :description="pending.error" @retry="loadPending" />
        <StatusState v-else-if="!pending.items.length" state="empty" title="暂无待判定批次" description="所有检验单均已完成判定。" />
        <div v-else class="mom-judge-list">
          <div v-for="row in pending.items" :key="row.id" class="mom-judge-item">
            <div class="mom-judge-head">
              <code class="mom-cell-no">{{ row.inspectionNo }}</code>
              <StatusBadge kind="inspection" :value="row.status" />
            </div>
            <strong>{{ row.materialName }}</strong>
            <div class="mom-judge-meta">
              <span>{{ row.type }} · {{ row.batchNo }}</span>
              <span>批量 {{ integer(row.lotSize) }} · 抽样 {{ integer(row.sampleSize) }} · AQL {{ row.aql }}</span>
              <span v-if="planOf(row)">方案 {{ planOf(row).lotRange }}：Ac {{ planOf(row).accept }} / Re {{ planOf(row).reject }}</span>
            </div>
            <button
              v-if="decisionOf(row).visible"
              class="mom-btn small primary"
              type="button"
              :disabled="!decisionOf(row).allowed"
              :title="decisionOf(row).allowed ? '填写抽样判定' : decisionOf(row).reason"
              @click="openJudge(row)"
            >
              抽样判定
            </button>
            <span v-else class="mom-muted" style="font-size: 11px;">只读角色不可判定</span>
          </div>
        </div>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="抽样判定入口已按权限收起"
      description="当前角色可查看抽样方案与待判定队列；提交判定需要以下授权："
    />

    <JudgeModal
      v-if="judging && selected"
      :inspection="selected"
      @close="judging = ''; selected = null"
      @judged="onJudged"
    />
  </section>
</template>
