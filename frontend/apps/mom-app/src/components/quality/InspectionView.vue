<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import JudgeModal from './JudgeModal.vue'
import { INSPECTION_STATUSES, INSPECTION_TYPES, MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, qualityActionStates } from '../../permissions'
import { integer, percentPoint, timeText } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({
  total: 0, pending: 0, pass: 0, fail: 0, concession: 0, passRate: 0, samples: 0
})
const filters = reactive({ keyword: '', type: '', status: '' })
const detail = reactive({ loading: false, error: '', data: null })
const judging = ref(false)

const tabs = computed(() => [
  { value: '', label: '全部检验单', count: summary.total },
  ...INSPECTION_TYPES.map(item => ({
    ...item,
    label: item.label,
    count: state.items.filter(row => row.type === item.value).length
  }))
])

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.QUALITY_WRITE]))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.qualityInspections({
      keyword: filters.keyword.trim(),
      type: filters.type,
      status: filters.status,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '检验单加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

async function openDetail(row) {
  detail.data = row
  detail.loading = true
  detail.error = ''
  try {
    detail.data = await client.value.qualityInspection(row.id)
  } catch (error) {
    detail.error = error.message || '检验单详情加载失败'
  } finally {
    detail.loading = false
  }
}

const judgeAction = computed(() =>
  qualityActionStates(detail.data || {}, { permissionSet: props.permissionSet }).judge)

function openJudge() {
  if (!judgeAction.value.allowed) {
    showToast(judgeAction.value.reason || '当前检验单不可判定')
    return
  }
  judging.value = true
}

async function onJudged() {
  judging.value = false
  await load()
  if (detail.data) {
    await openDetail(detail.data)
  }
}

let searchTimer = null
function onKeywordInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}

function resetFilters() {
  filters.keyword = ''
  filters.type = ''
  filters.status = ''
  load()
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索检验单</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索检验单号、物料、批次或供应商" @input="onKeywordInput" />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按检验状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in INSPECTION_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>检验单</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>IQC / IPQC / OQC 合计</em>
      </div>
      <div class="mom-metric">
        <span>待判定</span>
        <strong class="is-warn">{{ integer(summary.pending) }}</strong>
        <em>需 <code>mom:quality:write</code></em>
      </div>
      <div class="mom-metric">
        <span>合格 / 不合格</span>
        <strong>{{ integer(summary.pass) }} / {{ integer(summary.fail) }}</strong>
        <em>让步接收 {{ integer(summary.concession) }}</em>
      </div>
      <div class="mom-metric">
        <span>检验合格率</span>
        <strong :class="summary.passRate >= 0.95 ? 'is-ok' : 'is-warn'">{{ percentPoint(summary.passRate * 100) }}</strong>
        <em>累计抽样 {{ integer(summary.samples) }} 件</em>
      </div>
    </div>

    <div class="mom-tabs mom-card" style="padding: 8px 13px;">
      <button
        v-for="tab in tabs"
        :key="tab.value || 'ALL'"
        class="mom-tab"
        :class="{ active: filters.type === tab.value }"
        type="button"
        @click="filters.type = tab.value; load()"
      >
        {{ tab.label }}
        <em>{{ integer(tab.count) }}</em>
      </button>
      <span class="mom-tabs-note">点击行查看检验项与抽样判定</span>
    </div>

    <StatusState v-if="state.loading" title="正在加载检验单…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="检验单加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的检验单"
      description="调整筛选条件；检验单由来料、过程与出货检验任务生成。"
    >
      <template #action>
        <button class="mom-btn" type="button" @click="resetFilters">清空筛选</button>
      </template>
    </StatusState>

    <div v-else class="mom-card">
      <div class="mom-table-wrap">
        <table class="mom-table">
          <thead>
            <tr>
              <th>检验单</th>
              <th>类型</th>
              <th>物料 / 批次</th>
              <th>来源</th>
              <th>批量 / 抽样</th>
              <th class="mom-hide-md">AQL</th>
              <th>不良</th>
              <th class="mom-hide-sm">检验员</th>
              <th>状态</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id" class="mom-row-clickable" @click="openDetail(row)">
              <td><code class="mom-cell-no">{{ row.inspectionNo }}</code></td>
              <td><span class="mom-type-pill" :class="`is-${row.type.toLowerCase()}`">{{ row.type }}</span></td>
              <td>
                <div class="mom-cell-title">
                  <span>{{ row.materialName }}</span>
                  <code class="mom-cell-no">{{ row.batchNo }}</code>
                </div>
              </td>
              <td class="mom-muted">{{ row.supplier || row.orderNo || row.workCenterName || '—' }}</td>
              <td class="mom-num">{{ integer(row.lotSize) }} / {{ integer(row.sampleSize) }}</td>
              <td class="mom-hide-md mom-num">{{ row.aql }}</td>
              <td class="mom-num" :class="row.rejectQty ? 'mom-danger-text' : 'mom-muted'">{{ integer(row.rejectQty) }}</td>
              <td class="mom-hide-sm">{{ row.inspector }}</td>
              <td><StatusBadge kind="inspection" :value="row.status" /></td>
              <td class="mom-col-actions">
                <button
                  v-if="row.status === 'PENDING' && qualityActionStates(row, { permissionSet }).judge.visible"
                  class="mom-link"
                  type="button"
                  :disabled="!qualityActionStates(row, { permissionSet }).judge.allowed"
                  :title="qualityActionStates(row, { permissionSet }).judge.allowed ? '打开检验单进行判定' : qualityActionStates(row, { permissionSet }).judge.reason"
                  @click.stop="openDetail(row)"
                >
                  判定
                </button>
                <button v-else class="mom-link" type="button" @click.stop="openDetail(row)">查看</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 张检验单，点击行查看检验项、抽样方案与判定记录</span>
        <span class="mom-muted">判定动作需 <code>mom:quality:write</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="检验判定入口已按权限收起"
      description="当前角色可查看检验单与检验项；判定动作需要以下授权："
    />

    <div v-if="detail.data" class="mom-drawer-mask" @click.self="detail.data = null">
      <aside class="mom-drawer" aria-label="检验单详情">
        <header class="mom-drawer-head">
          <div class="mom-drawer-title">
            <span class="mom-kicker">{{ detail.data.type }} · 检验单</span>
            <h2>{{ detail.data.inspectionNo }}</h2>
            <div class="mom-inline-meta">
              <StatusBadge kind="inspection" :value="detail.data.status" />
              <code>{{ detail.data.batchNo }}</code>
              <span class="mom-muted">{{ detail.data.materialCode }} · {{ detail.data.materialName }}</span>
            </div>
          </div>
          <button class="mom-icon-btn" type="button" aria-label="关闭" @click="detail.data = null">×</button>
        </header>
        <div class="mom-drawer-body">
          <div class="mom-detail-actions">
            <button
              v-if="judgeAction.allowed"
              class="mom-btn primary"
              type="button"
              @click="openJudge"
            >
              抽样判定
            </button>
            <span v-else class="mom-muted">{{ judgeAction.reason }}</span>
          </div>

          <div v-if="detail.loading" class="mom-inline-empty">正在加载检验项…</div>
          <p v-else-if="detail.error" class="mom-form-error">{{ detail.error }}</p>

          <div class="mom-detail-grid">
            <div>
              <span>批量 / 抽样</span>
              <strong>{{ integer(detail.data.lotSize) }} / {{ integer(detail.data.sampleSize) }}</strong>
              <em>AQL {{ detail.data.aql }}</em>
            </div>
            <div>
              <span>合格 / 不良</span>
              <strong>{{ integer(detail.data.acceptQty) }} / {{ integer(detail.data.rejectQty) }}</strong>
              <em>Ac / Re 按抽样方案</em>
            </div>
            <div>
              <span>检验员</span>
              <strong>{{ detail.data.inspector }}</strong>
              <em>{{ timeText(detail.data.createdAt) }}</em>
            </div>
            <div>
              <span>来源</span>
              <strong>{{ detail.data.supplier || detail.data.orderNo || detail.data.workCenterName || '—' }}</strong>
              <em>{{ detail.data.workCenterCode || '检验区' }}</em>
            </div>
            <div>
              <span>判定时间</span>
              <strong>{{ timeText(detail.data.decidedAt) }}</strong>
              <em>判定后写入批次追溯</em>
            </div>
            <div>
              <span>物料</span>
              <strong>{{ detail.data.materialCode }}</strong>
              <em>{{ detail.data.materialName }}</em>
            </div>
          </div>

          <p v-if="detail.data.comment" class="mom-detail-desc">{{ detail.data.comment }}</p>

          <section class="mom-detail-section">
            <div class="mom-section-head">
              <h3>检验项</h3>
              <span class="mom-muted">共 {{ detail.data.items?.length || 0 }} 项</span>
            </div>
            <div class="mom-card">
              <div class="mom-table-wrap">
                <table class="mom-table mom-table-compact">
                  <thead>
                    <tr>
                      <th>检验项</th>
                      <th>标准</th>
                      <th>方法</th>
                      <th>实测值</th>
                      <th>结果</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="item in detail.data.items" :key="item.id">
                      <td>{{ item.name }}</td>
                      <td class="mom-muted">{{ item.standard }}</td>
                      <td class="mom-muted">{{ item.method }}</td>
                      <td class="mom-num">{{ item.measured }} {{ item.unit }}</td>
                      <td>
                        <span class="mom-badge" :class="item.result === 'PASS' ? 'ok' : (item.result === 'FAIL' ? 'danger' : 'gray')">
                          {{ item.result === 'PASS' ? '合格' : (item.result === 'FAIL' ? '不合格' : '不适用') }}
                        </span>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </section>
        </div>
      </aside>
    </div>

    <JudgeModal
      v-if="judging && detail.data"
      :inspection="detail.data"
      @close="judging = false"
      @judged="onJudged"
    />
  </section>
</template>
