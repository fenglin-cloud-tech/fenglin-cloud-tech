<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import ModalShell from '../ModalShell.vue'
import { DOWNTIME_REASONS } from '../../constants'
import { integer, percent, timeText } from '../../format'

const { client, showToast } = inject('mom')

const oee = reactive({ loading: true, error: '', rows: [], summary: {} })
const downtime = reactive({ loading: true, error: '', items: [], total: 0, summary: {} })
const reasonFilter = ref('')
const assets = reactive({ items: [] })
const registering = ref(false)
const busy = ref(false)
const formError = ref('')
const form = reactive({ equipmentCode: '', reasonType: 'FAULT', minutes: 30, reason: '' })

const reasonRows = computed(() => {
  const byReason = downtime.summary?.byReason || {}
  const total = Object.values(byReason).reduce((sum, value) => sum + value, 0) || 1
  return DOWNTIME_REASONS.map(item => ({
    ...item,
    minutes: byReason[item.value] || 0,
    ratio: (byReason[item.value] || 0) / total
  })).filter(item => item.minutes > 0).sort((left, right) => right.minutes - left.minutes)
})

const filteredDowntime = computed(() => (reasonFilter.value
  ? downtime.items.filter(item => item.reasonType === reasonFilter.value)
  : downtime.items))

const maxLoss = computed(() => Math.max(1,
  ...(oee.rows.map(item => item.downtimeMinutes + item.setupMinutes + item.speedLossMinutes))))

async function loadOee() {
  oee.loading = true
  oee.error = ''
  try {
    const data = await client.value.oee()
    oee.rows = data.rows || []
    oee.summary = data.summary || {}
  } catch (error) {
    oee.error = error.message || 'OEE 数据加载失败'
    oee.rows = []
  } finally {
    oee.loading = false
  }
}

async function loadDowntime() {
  downtime.loading = true
  downtime.error = ''
  try {
    const data = await client.value.downtimeRecords({})
    downtime.items = data.items || []
    downtime.total = data.total || 0
    downtime.summary = data.summary || {}
  } catch (error) {
    downtime.error = error.message || '停机记录加载失败'
    downtime.items = []
  } finally {
    downtime.loading = false
  }
}

async function loadAssets() {
  try {
    const data = await client.value.equipmentAssets({})
    assets.items = data.items || []
  } catch {
    assets.items = []
  }
}

function openRegister() {
  form.equipmentCode = assets.items[0]?.code || ''
  form.reasonType = 'FAULT'
  form.minutes = 30
  form.reason = ''
  formError.value = ''
  registering.value = true
}

async function submitRegister() {
  if (!form.equipmentCode) {
    formError.value = '请选择停机设备'
    return
  }
  if (!(Number(form.minutes) > 0)) {
    formError.value = '停机时长必须大于 0 分钟'
    return
  }
  busy.value = true
  try {
    await client.value.recordDowntime({ ...form, minutes: Number(form.minutes) })
    showToast(`${form.equipmentCode} 停机 ${form.minutes} 分钟已登记，OEE 可用率同步刷新`)
    registering.value = false
    await Promise.all([loadOee(), loadDowntime()])
  } catch (error) {
    formError.value = error.message || '停机登记失败'
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  loadOee()
  loadDowntime()
  loadAssets()
})
</script>

<template>
  <section class="mom-stack">
    <StatusState v-if="oee.loading" title="正在计算设备 OEE…" />
    <StatusState v-else-if="oee.error" state="error" title="OEE 数据加载失败" :description="oee.error" @retry="loadOee" />
    <template v-else>
      <div class="mom-metric-grid">
        <div class="mom-metric">
          <span>综合 OEE</span>
          <strong :class="oee.summary.oee >= 0.8 ? 'is-ok' : 'is-warn'">{{ percent(oee.summary.oee) }}</strong>
          <em>可用率 × 性能 × 质量</em>
        </div>
        <div class="mom-metric">
          <span>可用率</span>
          <strong>{{ percent(oee.summary.availability) }}</strong>
          <em>停机 {{ integer(oee.summary.downtimeMinutes) }} 分钟</em>
        </div>
        <div class="mom-metric">
          <span>性能率</span>
          <strong>{{ percent(oee.summary.performance) }}</strong>
          <em>速度损失 {{ integer(oee.summary.speedLossMinutes) }} 分钟</em>
        </div>
        <div class="mom-metric">
          <span>质量率</span>
          <strong>{{ percent(oee.summary.quality) }}</strong>
          <em>换型 {{ integer(oee.summary.setupMinutes) }} 分钟</em>
        </div>
      </div>

      <div class="mom-board-layout">
        <div class="mom-card">
          <div class="mom-panel-head">
            <h3>设备 OEE 分解</h3>
            <span class="mom-muted" style="font-size: 10.5px;">最低：{{ oee.summary.worstEquipment }}</span>
          </div>
          <div class="mom-oee-list">
            <div v-for="row in oee.rows" :key="row.equipmentCode" class="mom-oee-row">
              <div class="mom-oee-head">
                <div class="mom-cell-title">
                  <strong>{{ row.equipmentName }}</strong>
                  <code class="mom-cell-no">{{ row.equipmentCode }} · {{ row.workCenterName }}</code>
                </div>
                <span class="mom-badge" :class="row.oee >= 0.8 ? 'ok' : (row.oee >= 0.7 ? 'warn' : 'danger')">
                  OEE {{ percent(row.oee) }}
                </span>
              </div>
              <div class="mom-oee-bars">
                <div class="mom-oee-bar">
                  <span>可用</span>
                  <div class="mom-progress"><span :style="{ width: `${Math.round(row.availability * 100)}%` }"></span></div>
                  <b>{{ percent(row.availability) }}</b>
                </div>
                <div class="mom-oee-bar">
                  <span>性能</span>
                  <div class="mom-progress"><span :style="{ width: `${Math.round(row.performance * 100)}%` }"></span></div>
                  <b>{{ percent(row.performance) }}</b>
                </div>
                <div class="mom-oee-bar">
                  <span>质量</span>
                  <div class="mom-progress"><span :style="{ width: `${Math.round(row.quality * 100)}%` }"></span></div>
                  <b>{{ percent(row.quality) }}</b>
                </div>
              </div>
              <div class="mom-oee-loss">
                <span>停机 {{ integer(row.downtimeMinutes) }}m</span>
                <span>换型 {{ integer(row.setupMinutes) }}m</span>
                <span>速度损失 {{ integer(row.speedLossMinutes) }}m</span>
                <span>不良 {{ integer(row.defectQty) }} 件</span>
              </div>
            </div>
          </div>
        </div>

        <div class="mom-card">
          <div class="mom-panel-head">
            <h3>停机损失结构</h3>
            <span class="mom-muted" style="font-size: 10.5px;">合计 {{ integer(downtime.summary.minutes) }} 分钟</span>
          </div>
          <StatusState v-if="downtime.loading" title="正在加载停机记录…" />
          <StatusState v-else-if="downtime.error" state="error" title="停机记录加载失败" :description="downtime.error" @retry="loadDowntime" />
          <StatusState v-else-if="!reasonRows.length" state="empty" title="暂无停机记录" />
          <div v-else class="mom-loss-list">
            <div v-for="row in reasonRows" :key="row.value" class="mom-loss-row">
              <div class="mom-loss-head">
                <StatusBadge kind="downtime" :value="row.value" />
                <b>{{ integer(row.minutes) }} 分钟</b>
                <span class="mom-muted">{{ percent(row.ratio) }}</span>
              </div>
              <div class="mom-loss-track">
                <span :style="{ width: `${Math.round((row.minutes / reasonRows[0].minutes) * 100)}%` }"></span>
              </div>
            </div>
          </div>
          <div class="mom-panel-head" style="border-top: 1px solid var(--mom-line-soft);">
            <span class="mom-muted" style="font-size: 10.5px;">损失时长上限</span>
            <span class="mom-num">{{ integer(maxLoss) }} 分钟 / 台</span>
          </div>
        </div>
      </div>

      <div class="mom-card">
        <div class="mom-panel-head">
          <h3>停机记录</h3>
          <div class="mom-toolbar-group">
            <label class="mom-field">
              <span>原因</span>
              <select v-model="reasonFilter" aria-label="按停机原因筛选">
                <option value="">全部原因</option>
                <option v-for="item in DOWNTIME_REASONS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <button class="mom-btn small" type="button" @click="openRegister">登记停机</button>
            <button class="mom-btn small" type="button" @click="loadDowntime">刷新</button>
          </div>
        </div>
        <StatusState v-if="downtime.loading" title="正在加载停机记录…" />
        <StatusState v-else-if="downtime.error" state="error" title="停机记录加载失败" :description="downtime.error" @retry="loadDowntime" />
        <StatusState v-else-if="!filteredDowntime.length" state="empty" title="没有匹配的停机记录" description="调整原因筛选。" />
        <div v-else class="mom-table-wrap">
          <table class="mom-table">
            <thead>
              <tr>
                <th>记录号</th>
                <th>设备</th>
                <th>原因类型</th>
                <th>停机说明</th>
                <th>开始</th>
                <th class="mom-hide-md">结束</th>
                <th>时长</th>
                <th class="mom-hide-sm">关联工单</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in filteredDowntime" :key="row.id">
                <td><code class="mom-cell-no">{{ row.recordNo }}</code></td>
                <td>
                  <div class="mom-cell-title">
                    <span>{{ row.equipmentName }}</span>
                    <code class="mom-cell-no">{{ row.equipmentCode }}</code>
                  </div>
                </td>
                <td><StatusBadge kind="downtime" :value="row.reasonType" /></td>
                <td style="max-width: 300px;">
                  <div>{{ row.reason }}</div>
                  <span class="mom-cell-sub">{{ row.remark }}</span>
                </td>
                <td class="mom-muted">{{ timeText(row.start) }}</td>
                <td class="mom-hide-md mom-muted">{{ timeText(row.end) }}</td>
                <td class="mom-num mom-strong">{{ integer(row.minutes) }} min</td>
                <td class="mom-hide-sm mom-muted">{{ row.orderNo || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="mom-table-foot">
          <span>共 {{ integer(downtime.total) }} 条停机记录，停机时长直接影响 OEE 可用率</span>
          <span class="mom-muted">故障停机需关联维修工单闭环</span>
        </div>
      </div>
    </template>
    <ModalShell
      v-if="registering"
      title="登记停机"
      subtitle="停机记录直接扣减 OEE 可用率，并投递设备停机事件"
      width="560px"
      @close="registering = false"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>设备</span>
          <select v-model="form.equipmentCode" aria-label="选择停机设备">
            <option value="">请选择设备</option>
            <option v-for="item in assets.items" :key="item.code" :value="item.code">
              {{ item.code }} · {{ item.name }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>原因类型</span>
          <select v-model="form.reasonType" aria-label="停机原因">
            <option v-for="item in DOWNTIME_REASONS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>停机时长（分钟）</span>
          <input v-model="form.minutes" type="number" min="1" />
        </label>
        <label class="mom-field mom-field-full">
          <span>停机说明</span>
          <textarea v-model="form.reason" rows="3" placeholder="描述停机现象、影响与处置进展"></textarea>
        </label>
      </div>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="registering = false">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busy" @click="submitRegister">
          {{ busy ? '提交中…' : '确认登记' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
