<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import ModalShell from '../ModalShell.vue'
import { BARCODE_STATUSES } from '../../constants'
import { integer, timeText } from '../../format'

const { client } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, inProcess: 0, finished: 0, hold: 0, qty: 0 })
const filters = reactive({ keyword: '', status: '' })
const selected = ref(null)

// 条码视觉：按字符码生成等宽竖条，仅用于标签预览
const bars = computed(() => {
  const text = String(selected.value?.barcode || 'FLMOM')
  const widths = []
  for (let index = 0; index < text.length; index += 1) {
    const code = text.charCodeAt(index)
    widths.push(1 + (code % 3))
    widths.push(1 + ((code >> 2) % 2))
    widths.push(1 + ((code >> 4) % 3))
  }
  return widths.map((width, index) => ({
    width: `${width}px`,
    ink: index % 2 === 0
  }))
})

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.barcodes({
      keyword: filters.keyword.trim(),
      status: filters.status,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '条码信息加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

let searchTimer = null
function onKeywordInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}

function resetFilters() {
  filters.keyword = ''
  filters.status = ''
  load()
}

function open(row) {
  selected.value = row
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索条码</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索条码、批次、工单或物料" @input="onKeywordInput" />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按条码状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in BARCODE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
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
        <span>条码数量</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>工单级 / 批次级标签</em>
      </div>
      <div class="mom-metric">
        <span>在制条码</span>
        <strong class="is-warn">{{ integer(summary.inProcess) }}</strong>
        <em>已过站未完工</em>
      </div>
      <div class="mom-metric">
        <span>已完工</span>
        <strong class="is-ok">{{ integer(summary.finished) }}</strong>
        <em>可进入成品追溯</em>
      </div>
      <div class="mom-metric">
        <span>标签承载数量</span>
        <strong>{{ integer(summary.qty) }}</strong>
        <em>冻结 {{ integer(summary.hold) }} 张，需质量放行</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载条码信息…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="条码信息加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的条码"
      description="调整筛选条件，或确认工单已在车间打印条码标签。"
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
              <th>条码</th>
              <th>批次</th>
              <th>工单 / 物料</th>
              <th>数量</th>
              <th>工作中心</th>
              <th class="mom-hide-md">打印时间</th>
              <th class="mom-hide-sm">操作工</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id" class="mom-row-clickable" @click="open(row)">
              <td><code class="mom-cell-no">{{ row.barcode }}</code></td>
              <td><code class="mom-cell-no">{{ row.batchNo }}</code></td>
              <td>
                <div class="mom-cell-title">
                  <span>{{ row.orderNo }}</span>
                  <span class="mom-cell-sub">{{ row.materialCode }} · {{ row.materialName }}</span>
                </div>
              </td>
              <td class="mom-num">{{ integer(row.qty) }} {{ row.unit }}</td>
              <td>{{ row.workCenterName }}</td>
              <td class="mom-hide-md mom-muted">{{ timeText(row.printedAt) }}</td>
              <td class="mom-hide-sm">{{ row.operator }}</td>
              <td><StatusBadge kind="barcode" :value="row.status" /></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>点击任意行查看条码标签与批次信息</span>
        <span class="mom-muted">条码承载工单、批次与过站信息，是批次追溯的主键</span>
      </div>
    </div>

    <ModalShell
      v-if="selected"
      title="条码标签"
      :subtitle="`${selected.orderNo} · ${selected.materialName}`"
      width="560px"
      @close="selected = null"
    >
      <div class="mom-barcode-card">
        <div class="mom-barcode-bars" aria-hidden="true">
          <span
            v-for="(bar, index) in bars"
            :key="index"
            :style="{ width: bar.width, background: bar.ink ? '#0b1720' : 'transparent' }"
          ></span>
        </div>
        <div class="mom-barcode-text">{{ selected.barcode }}</div>
        <div class="mom-barcode-meta">
          <span>{{ selected.batchNo }}</span>
          <span>{{ integer(selected.qty) }} {{ selected.unit }}</span>
          <StatusBadge kind="barcode" :value="selected.status" />
        </div>
      </div>

      <div class="mom-detail-grid" style="margin-top: 14px;">
        <div>
          <span>工单</span>
          <strong>{{ selected.orderNo }}</strong>
          <em>{{ selected.materialCode }}</em>
        </div>
        <div>
          <span>工作中心</span>
          <strong>{{ selected.workCenterName }}</strong>
          <em>{{ selected.workCenterCode }}</em>
        </div>
        <div>
          <span>打印时间</span>
          <strong>{{ timeText(selected.printedAt) }}</strong>
          <em>{{ selected.operator }}</em>
        </div>
      </div>
      <p class="mom-form-hint">
        该条码在过站时写入工序与设备信息；冻结条码需质量放行后才能继续流转。
        可在「质量管理 · 批次追溯」中输入批次号查看完整链路。
      </p>
      <template #footer>
        <button class="mom-btn primary" type="button" @click="selected = null">关闭</button>
      </template>
    </ModalShell>
  </section>
</template>
