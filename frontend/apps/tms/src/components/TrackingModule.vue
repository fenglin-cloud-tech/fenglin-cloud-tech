<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from './StatusBadge.vue'
import Pager from './Pager.vue'
import EmptyState from './EmptyState.vue'
import ModalDialog from './ModalDialog.vue'
import MiniRouteMap from './MiniRouteMap.vue'
import TemperatureChart from './TemperatureChart.vue'
import {
  ALERT_SEVERITY,
  ALERT_STATUS,
  ALERT_TYPE,
  GEOFENCE_PURPOSE,
  TMS_PERMISSIONS
} from '../constants'
import { durationText, km, timeText } from '../format'

const props = defineProps({
  sub: { type: String, default: 'monitor' },
  meta: { type: Object, required: true }
})

const { client, can, showToast, refreshOverview } = inject('tms')

const orders = ref([])
const shipmentId = ref('')
const track = ref(null)
const temperature = ref(null)
const loading = ref(false)
const error = ref('')

const geofences = ref([])
const geofenceFilter = reactive({ siteId: '' })
const alerts = ref([])
const alertTotal = ref(0)
const alertFilters = reactive({ status: 'OPEN', alertType: '', page: 1, size: 10 })
const dialog = ref('')
const busy = ref(false)
const activeAlert = ref(null)
const alertNote = ref('')
const escalateForm = reactive({ exceptionType: 'TRANSPORT_DELAY', description: '', claimAmount: 0 })
const geofenceForm = reactive({
  code: '', name: '', siteId: '', fenceType: 'CIRCLE', purpose: 'WAREHOUSE',
  centerLat: 0, centerLng: 0, radiusM: 500, polygonText: '', priority: 100,
  alertOnEnter: true, alertOnExit: true, debounceMinutes: 5
})

const shipmentOptions = computed(() => {
  const map = new Map()
  orders.value.filter(order => order.shipmentId).forEach(order => {
    if (!map.has(order.shipmentId)) {
      map.set(order.shipmentId, {
        id: order.shipmentId,
        shipmentNo: order.shipmentNo,
        orderNo: order.orderNo,
        customerName: order.customerName,
        status: order.status,
        tempControlled: order.isTempControlled,
        origin: order.origin,
        destination: order.destination
      })
    }
  })
  return [...map.values()]
})

const selectedShipment = computed(() =>
  shipmentOptions.value.find(item => item.id === shipmentId.value) || null)

const routeStops = computed(() => {
  const order = orders.value.find(item => item.shipmentId === shipmentId.value)
  if (!order) {
    return []
  }
  return [
    { stopType: 'PICKUP', lat: order.origin?.lat, lng: order.origin?.lng },
    { stopType: 'DELIVERY', lat: order.destination?.lat, lng: order.destination?.lng }
  ]
})

function siteName(id) {
  return props.meta.sites.find(item => item.id === id)?.name || id || '—'
}

function loadingText() {
  return props.sub === 'temperature' ? '温度曲线加载中…' : '轨迹加载中…'
}

async function loadShipments() {
  const data = await client.value.orders.list({ page: 1, size: 100 })
  orders.value = data.items || []
  const preferred = props.sub === 'temperature'
    ? orders.value.find(order => order.shipmentId && order.isTempControlled)
    : (orders.value.find(order =>
        order.shipmentId && ['IN_TRANSIT', 'DISPATCHED'].includes(order.status))
      || orders.value.find(order => order.shipmentId && order.isTempControlled)
      || orders.value.find(order => order.shipmentId))
  if (preferred) {
    shipmentId.value = preferred.shipmentId
  }
}

async function loadTrack() {
  if (!shipmentId.value) {
    return
  }
  loading.value = true
  error.value = ''
  try {
    track.value = await client.value.tracking.track(shipmentId.value)
  } catch (e) {
    error.value = e?.message || '轨迹加载失败'
    track.value = null
  } finally {
    loading.value = false
  }
}

async function loadTemperature() {
  if (!shipmentId.value) {
    return
  }
  loading.value = true
  error.value = ''
  try {
    temperature.value = await client.value.tracking.temperatures(shipmentId.value)
  } catch (e) {
    error.value = e?.message || '温度曲线加载失败'
    temperature.value = null
  } finally {
    loading.value = false
  }
}

function changeShipment() {
  if (props.sub === 'temperature') {
    loadTemperature()
  } else {
    loadTrack()
  }
}

async function exportTemperature() {
  if (!shipmentId.value) {
    return
  }
  try {
    const data = await client.value.tracking.exportTemperatures(shipmentId.value)
    const blob = data.blob || new Blob([data.text], { type: 'text/csv;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = data.filename
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
    showToast('温度曲线 CSV 已导出')
  } catch (e) {
    showToast(e?.message || '导出失败')
  }
}

async function loadGeofences() {
  try {
    geofences.value = await client.value.tracking.geofences.list(geofenceFilter)
  } catch (e) {
    showToast(e?.message || '围栏加载失败')
  }
}

async function loadAlerts() {
  try {
    const data = await client.value.tracking.alerts.list(alertFilters)
    alerts.value = data.items || []
    alertTotal.value = data.total || 0
  } catch (e) {
    showToast(e?.message || '告警加载失败')
  }
}

function openCreateGeofence() {
  const site = props.meta.sites[0]
  Object.assign(geofenceForm, {
    code: '', name: '', siteId: site?.id || '', fenceType: 'CIRCLE', purpose: 'WAREHOUSE',
    centerLat: site?.lat || 0, centerLng: site?.lng || 0, radiusM: 500, polygonText: '',
    priority: 100, alertOnEnter: true, alertOnExit: true, debounceMinutes: 5
  })
  dialog.value = 'geofence'
}

function applyGeofenceSite() {
  const site = props.meta.sites.find(item => item.id === geofenceForm.siteId)
  if (site) {
    geofenceForm.centerLat = site.lat
    geofenceForm.centerLng = site.lng
  }
}

function parsePolygon(text) {
  return String(text || '')
    .split(/[\n;]+/)
    .map(row => row.split(',').map(item => Number(item.trim())))
    .filter(pair => pair.length === 2 && pair.every(Number.isFinite))
}

async function doCreateGeofence() {
  if (!geofenceForm.code.trim() || !geofenceForm.name.trim() || !geofenceForm.siteId) {
    showToast('请填写围栏编码、名称与所属网点')
    return
  }
  busy.value = true
  try {
    const polygon = parsePolygon(geofenceForm.polygonText)
    if (geofenceForm.fenceType === 'POLYGON' && polygon.length < 3) {
      throw new Error('多边形围栏至少需要 3 个顶点，每行 lat,lng')
    }
    await client.value.tracking.geofences.create({
      code: geofenceForm.code.trim(),
      name: geofenceForm.name.trim(),
      siteId: geofenceForm.siteId,
      fenceType: geofenceForm.fenceType,
      purpose: geofenceForm.purpose,
      centerLat: geofenceForm.fenceType === 'CIRCLE' ? Number(geofenceForm.centerLat) : null,
      centerLng: geofenceForm.fenceType === 'CIRCLE' ? Number(geofenceForm.centerLng) : null,
      radiusM: geofenceForm.fenceType === 'CIRCLE' ? Number(geofenceForm.radiusM) : null,
      polygon: geofenceForm.fenceType === 'POLYGON' ? polygon : [],
      priority: Number(geofenceForm.priority),
      alertOnEnter: geofenceForm.alertOnEnter,
      alertOnExit: geofenceForm.alertOnExit,
      debounceMinutes: Number(geofenceForm.debounceMinutes),
      status: 'ACTIVE'
    })
    dialog.value = ''
    await loadGeofences()
    showToast('电子围栏已创建并生效')
  } catch (e) {
    showToast(e?.message || '围栏创建失败')
  } finally {
    busy.value = false
  }
}

async function disableGeofence(geofence) {
  busy.value = true
  try {
    await client.value.tracking.geofences.disable(geofence.id, geofence.version)
    await loadGeofences()
    showToast(`围栏「${geofence.name}」已停用`)
  } catch (e) {
    showToast(e?.message || '停用失败')
  } finally {
    busy.value = false
  }
}

function openAck(alert) {
  activeAlert.value = alert
  alertNote.value = ''
  dialog.value = 'ack'
}

async function doAck() {
  if (!activeAlert.value) {
    return
  }
  busy.value = true
  try {
    await client.value.tracking.alerts.ack(activeAlert.value.id, alertNote.value || null)
    dialog.value = ''
    await Promise.all([loadAlerts(), refreshOverview()])
    showToast('告警已响应')
  } catch (e) {
    showToast(e?.message || '响应失败')
  } finally {
    busy.value = false
  }
}

async function closeAlert(alert) {
  busy.value = true
  try {
    await client.value.tracking.alerts.close(alert.id, '控制塔关闭')
    await Promise.all([loadAlerts(), refreshOverview()])
    showToast('告警已关闭')
  } catch (e) {
    showToast(e?.message || '关闭失败')
  } finally {
    busy.value = false
  }
}

function openEscalate(alert) {
  activeAlert.value = alert
  Object.assign(escalateForm, {
    exceptionType: alert.alertType === 'TEMP_EXCURSION' ? 'TEMP_DAMAGE' : 'TRANSPORT_DELAY',
    description: `${ALERT_TYPE[alert.alertType] || alert.alertType} · ${alert.shipmentNo || ''}`,
    claimAmount: 0
  })
  dialog.value = 'escalate'
}

async function doEscalate() {
  if (!activeAlert.value || !escalateForm.description.trim()) {
    showToast('请填写异常描述')
    return
  }
  busy.value = true
  try {
    await client.value.tracking.alerts.escalate(activeAlert.value.id, {
      exceptionType: escalateForm.exceptionType,
      description: escalateForm.description.trim(),
      claimAmount: Number(escalateForm.claimAmount || 0)
    })
    dialog.value = ''
    await Promise.all([loadAlerts(), refreshOverview()])
    showToast('告警已升级为运输异常，等待理赔/异常处理')
  } catch (e) {
    showToast(e?.message || '升级失败')
  } finally {
    busy.value = false
  }
}

onMounted(async () => {
  try {
    await loadShipments()
  } catch (e) {
    error.value = e?.message || '运单加载失败'
  }
  if (props.sub === 'geofence') {
    await Promise.all([loadGeofences(), loadAlerts()])
  } else if (props.sub === 'temperature') {
    await loadTemperature()
  } else {
    await loadTrack()
  }
})
</script>

<template>
  <section class="tms-module">
    <template v-if="sub === 'monitor'">
      <div class="tms-toolbar">
        <div class="tms-filter">
          <select v-model="shipmentId" class="tms-select wide" @change="changeShipment">
            <option v-for="item in shipmentOptions" :key="item.id" :value="item.id">
              {{ item.shipmentNo }} · {{ item.customerName }} · {{ item.orderNo }}
            </option>
          </select>
          <span v-if="selectedShipment?.tempControlled" class="tms-temp-tag">冷链运单</span>
        </div>
        <div class="tms-toolbar-right">
          <button class="tms-btn" type="button" @click="loadTrack">刷新轨迹</button>
        </div>
      </div>

      <div v-if="error" class="tms-inline-error">{{ error }}</div>
      <div v-if="loading" class="tms-card"><div class="tms-loading">{{ loadingText() }}</div></div>
      <template v-else-if="track">
        <div class="tms-stat-grid">
          <div class="tms-stat"><span>运输里程</span><strong>{{ km(track.summary.distanceKm) }}</strong><em>GPS 累计</em></div>
          <div class="tms-stat"><span>运输时长</span><strong>{{ durationText(track.summary.durationMinutes) }}</strong><em>含停靠</em></div>
          <div class="tms-stat"><span>最高车速</span><strong>{{ track.summary.maxSpeedKph || 0 }} km/h</strong><em>终端上报</em></div>
          <div class="tms-stat"><span>停靠</span><strong>{{ track.summary.stopCount }} 次</strong><em>{{ durationText(track.summary.stopMinutes) }}</em></div>
          <div class="tms-stat" :class="{ danger: track.summary.excursionCount }">
            <span>温度越界</span><strong>{{ track.summary.excursionCount }} 段</strong>
            <em>{{ track.summary.gpsLostWindows?.length || 0 }} 段 GPS 丢失</em>
          </div>
        </div>

        <div class="tms-card">
          <div class="tms-card-head">
            <h3>{{ track.shipmentNo }} · {{ track.vehicleNo || '未绑定车辆' }}</h3>
            <span>司机 {{ track.driverName || '—' }} · {{ track.points.length }} 个 GPS 点</span>
          </div>
          <MiniRouteMap :points="track.points" :stops="routeStops" :height="300" />
        </div>

        <div class="tms-detail-columns">
          <div class="tms-detail-main">
            <section class="tms-card">
              <div class="tms-card-head"><h3>运输节点</h3><span>节点写 SCM-04 唯一运单</span></div>
              <ul class="tms-timeline horizontal">
                <li v-for="(node, index) in track.nodes" :key="index">
                  <i aria-hidden="true"></i>
                  <div>
                    <strong>{{ node.nodeTypeLabel || node.nodeType }}</strong>
                    <span>{{ timeText(node.nodeTime) }}</span>
                    <p>{{ node.location }} · {{ node.description || '—' }}</p>
                    <em>操作人 {{ node.operator || '系统' }}</em>
                  </div>
                </li>
                <li v-if="!track.nodes.length" class="empty">暂无运输节点</li>
              </ul>
            </section>
          </div>
          <aside class="tms-detail-side">
            <section class="tms-card">
              <div class="tms-card-head"><h3>GPS 点位</h3><span>最近 8 条</span></div>
              <div class="tms-point-list">
                <div v-for="(point, index) in track.points.slice(-8).reverse()" :key="index" class="tms-point">
                  <span>{{ timeText(point.eventTime) }}</span>
                  <strong>{{ point.speedKph || 0 }} km/h</strong>
                  <em>{{ point.lat.toFixed(4) }}, {{ point.lng.toFixed(4) }}</em>
                  <i>{{ point.source }}{{ point.isBackfill ? ' / 补录' : '' }}</i>
                </div>
              </div>
            </section>
          </aside>
        </div>
      </template>
      <div v-else class="tms-card">
        <EmptyState title="暂无轨迹数据" desc="该运单尚未收到 GPS 点位，或终端未上报。" icon="轨" />
      </div>
    </template>

    <template v-else-if="sub === 'temperature'">
      <div class="tms-toolbar">
        <div class="tms-filter">
          <select v-model="shipmentId" class="tms-select wide" @change="changeShipment">
            <option v-for="item in shipmentOptions.filter(option => option.tempControlled)" :key="item.id" :value="item.id">
              {{ item.shipmentNo }} · {{ item.customerName }} · {{ item.orderNo }}
            </option>
          </select>
          <span class="tms-filter-note">仅展示温控运单</span>
        </div>
        <div class="tms-toolbar-right">
          <button class="tms-btn" type="button" :disabled="!shipmentId" @click="exportTemperature">导出温度 CSV</button>
        </div>
      </div>

      <div v-if="error" class="tms-inline-error">{{ error }}</div>
      <div v-if="loading" class="tms-card"><div class="tms-loading">{{ loadingText() }}</div></div>
      <template v-else-if="temperature">
        <div class="tms-stat-grid">
          <div class="tms-stat"><span>温度区间</span><strong>{{ temperature.tempMinC }} ~ {{ temperature.tempMaxC }} ℃</strong><em>订单要求</em></div>
          <div class="tms-stat"><span>实测最低</span><strong>{{ temperature.minC ?? '—' }} ℃</strong><em>采样点</em></div>
          <div class="tms-stat"><span>实测最高</span><strong>{{ temperature.maxC ?? '—' }} ℃</strong><em>采样点</em></div>
          <div class="tms-stat"><span>平均温度</span><strong>{{ temperature.avgC ?? '—' }} ℃</strong><em>{{ temperature.points.length }} 点</em></div>
          <div class="tms-stat" :class="{ danger: temperature.excursionCount }">
            <span>越界段</span><strong>{{ temperature.excursionCount }} 段</strong><em>阈值告警 + 留证</em>
          </div>
        </div>

        <div class="tms-card">
          <div class="tms-card-head">
            <h3>{{ temperature.shipmentNo }} · 温度曲线</h3>
            <span>绿色区间为合规温度带；红点为越界采样</span>
          </div>
          <TemperatureChart
            :points="temperature.points"
            :min-c="temperature.tempMinC"
            :max-c="temperature.tempMaxC"
            :height="290"
          />
        </div>

        <div class="tms-detail-columns">
          <div class="tms-detail-main">
            <section class="tms-card">
              <div class="tms-card-head"><h3>温度越界窗口</h3><span>用于质量追溯与理赔举证</span></div>
              <div v-if="temperature.excursionWindows.length" class="tms-excursion-list">
                <div v-for="(window, index) in temperature.excursionWindows" :key="index" class="tms-excursion">
                  <span class="tms-excursion-index">{{ index + 1 }}</span>
                  <div>
                    <strong>{{ timeText(window.startedAt) }} → {{ window.endedAt ? timeText(window.endedAt) : '持续中' }}</strong>
                    <span>{{ window.minC }} ~ {{ window.maxC }} ℃ · {{ durationText(window.durationMinutes) }}</span>
                  </div>
                  <StatusBadge value="HIGH" :dict="ALERT_SEVERITY" label="越界" />
                </div>
              </div>
              <EmptyState v-else title="无温度越界" desc="曲线全程处于订单要求区间内。" icon="温" />
            </section>
          </div>
          <aside class="tms-detail-side">
            <section class="tms-card">
              <div class="tms-card-head"><h3>温度采样点</h3><span>{{ temperature.points.length }} 条</span></div>
              <div class="tms-point-list">
                <div v-for="(point, index) in temperature.points.slice(-8).reverse()" :key="index" class="tms-point">
                  <span>{{ timeText(point.eventTime) }}</span>
                  <strong :class="{ 'tms-danger-text': point.isExcursion }">{{ point.temperatureC }} ℃</strong>
                  <em>{{ point.isSampled ? '抽样点' : '原始点' }}</em>
                  <i>{{ point.isExcursion ? '越界' : '合规' }}</i>
                </div>
              </div>
            </section>
          </aside>
        </div>
      </template>
      <div v-else class="tms-card">
        <EmptyState title="暂无温度传感器数据" desc="该温控运单尚未接入温度探头，或终端未上报。" icon="温" />
      </div>
    </template>

    <template v-else>
      <div class="tms-toolbar">
        <div class="tms-filter">
          <select v-model="geofenceFilter.siteId" class="tms-select" @change="loadGeofences">
            <option value="">全部网点</option>
            <option v-for="site in meta.sites" :key="site.id" :value="site.id">{{ site.name }}</option>
          </select>
          <select v-model="alertFilters.status" class="tms-select" @change="loadAlerts">
            <option value="">全部告警状态</option>
            <option v-for="(item, key) in ALERT_STATUS" :key="key" :value="key">{{ item.label }}</option>
          </select>
          <select v-model="alertFilters.alertType" class="tms-select" @change="loadAlerts">
            <option value="">全部告警类型</option>
            <option v-for="(text, key) in ALERT_TYPE" :key="key" :value="key">{{ text }}</option>
          </select>
        </div>
        <div class="tms-toolbar-right">
          <button
            v-if="can(TMS_PERMISSIONS.GEOFENCE_WRITE)"
            class="tms-btn primary"
            type="button"
            @click="openCreateGeofence"
          >+ 新建围栏</button>
        </div>
      </div>

      <div class="tms-geofence-layout">
        <div class="tms-geofence-side">
          <div class="tms-card-head">
            <h3>电子围栏</h3>
            <span>{{ geofences.length }} 个</span>
          </div>
          <div class="tms-geofence-list">
            <article v-for="fence in geofences" :key="fence.id" class="tms-geofence">
              <div class="tms-geofence-head">
                <div>
                  <strong>{{ fence.name }}</strong>
                  <span class="tms-cell-no">{{ fence.code }}</span>
                </div>
                <span class="tms-badge" :class="fence.status === 'ACTIVE' ? 'tone-ok' : 'tone-muted'">
                  <i></i>{{ fence.status === 'ACTIVE' ? '生效' : '停用' }}
                </span>
              </div>
              <p>
                {{ GEOFENCE_PURPOSE[fence.purpose] || fence.purpose }} · {{ siteName(fence.siteId) }} ·
                {{ fence.fenceType === 'CIRCLE' ? `半径 ${fence.radiusM}m` : `${fence.polygon?.length || 0} 边形` }}
              </p>
              <div class="tms-geofence-foot">
                <span>进入告警 {{ fence.alertOnEnter ? '开' : '关' }} · 驶出告警 {{ fence.alertOnExit ? '开' : '关' }}</span>
                <button
                  v-if="fence.status === 'ACTIVE' && can(TMS_PERMISSIONS.GEOFENCE_WRITE)"
                  class="tms-link-btn danger"
                  type="button"
                  :disabled="busy"
                  @click="disableGeofence(fence)"
                >停用</button>
              </div>
            </article>
            <EmptyState v-if="!geofences.length" title="暂无围栏" icon="围" />
          </div>
        </div>

        <div class="tms-alert-side">
          <div class="tms-card-head">
            <h3>轨迹告警</h3>
            <span>{{ alertTotal }} 条 · 待处理优先</span>
          </div>
          <div class="tms-alert-list">
            <article
              v-for="alert in alerts"
              :key="alert.id"
              class="tms-alert"
              :class="[`severity-${alert.severity.toLowerCase()}`, `status-${alert.status.toLowerCase()}`]"
            >
              <div class="tms-alert-top">
                <div>
                  <StatusBadge :value="alert.severity" :dict="ALERT_SEVERITY" />
                  <strong>{{ alert.alertTypeLabel || ALERT_TYPE[alert.alertType] || alert.alertType }}</strong>
                </div>
                <span>{{ timeText(alert.occurredAt) }}</span>
              </div>
              <p>
                {{ alert.shipmentNo || '—' }} · {{ alert.vehicleNo || '未绑定车辆' }} ·
                {{ alert.driverName || '—' }}
                <template v-if="alert.geofenceName"> · {{ alert.geofenceName }}</template>
              </p>
              <div v-if="alert.thresholdValue !== null || alert.actualValue !== null" class="tms-alert-values">
                <span>阈值 {{ alert.thresholdValue ?? '—' }}</span>
                <span>实测 {{ alert.actualValue ?? '—' }}</span>
              </div>
              <div class="tms-alert-foot">
                <StatusBadge :value="alert.status" :dict="ALERT_STATUS" />
                <div>
                  <button
                    v-if="alert.status === 'OPEN'"
                    class="tms-link-btn"
                    type="button"
                    :disabled="busy"
                    @click="openAck(alert)"
                  >响应</button>
                  <button
                    v-if="alert.status !== 'CLOSED'"
                    class="tms-link-btn"
                    type="button"
                    :disabled="busy"
                    @click="closeAlert(alert)"
                  >关闭</button>
                  <button
                    v-if="alert.status !== 'CLOSED'"
                    class="tms-link-btn danger"
                    type="button"
                    :disabled="busy"
                    @click="openEscalate(alert)"
                  >升级异常</button>
                </div>
              </div>
            </article>
            <EmptyState v-if="!alerts.length" title="暂无告警" desc="当前筛选条件下没有轨迹或温控告警。" icon="警" />
          </div>
          <Pager
            :total="alertTotal"
            :page="alertFilters.page"
            :size="alertFilters.size"
            @change="page => { alertFilters.page = page; loadAlerts() }"
          />
        </div>
      </div>
    </template>

    <ModalDialog v-if="dialog === 'geofence'" title="新建电子围栏" width="720px" :busy="busy" @close="dialog = ''">
      <div class="tms-form-grid cols-3">
        <label class="tms-field"><span>围栏编码</span><input v-model.trim="geofenceForm.code" class="tms-input" placeholder="SH-HUB-DOCK" /></label>
        <label class="tms-field"><span>围栏名称</span><input v-model.trim="geofenceForm.name" class="tms-input" /></label>
        <label class="tms-field">
          <span>所属网点</span>
          <select v-model="geofenceForm.siteId" class="tms-select" @change="applyGeofenceSite">
            <option v-for="site in meta.sites" :key="site.id" :value="site.id">{{ site.name }}</option>
          </select>
        </label>
        <label class="tms-field">
          <span>围栏类型</span>
          <select v-model="geofenceForm.fenceType" class="tms-select">
            <option value="CIRCLE">圆形</option>
            <option value="POLYGON">多边形</option>
          </select>
        </label>
        <label class="tms-field">
          <span>用途</span>
          <select v-model="geofenceForm.purpose" class="tms-select">
            <option v-for="(text, value) in GEOFENCE_PURPOSE" :key="value" :value="value">{{ text }}</option>
          </select>
        </label>
        <label class="tms-field"><span>优先级</span><input v-model.number="geofenceForm.priority" type="number" class="tms-input" /></label>
        <template v-if="geofenceForm.fenceType === 'CIRCLE'">
          <label class="tms-field"><span>中心纬度</span><input v-model.number="geofenceForm.centerLat" type="number" step="0.0001" class="tms-input" /></label>
          <label class="tms-field"><span>中心经度</span><input v-model.number="geofenceForm.centerLng" type="number" step="0.0001" class="tms-input" /></label>
          <label class="tms-field"><span>半径 m</span><input v-model.number="geofenceForm.radiusM" type="number" class="tms-input" /></label>
        </template>
        <label v-else class="tms-field span-3">
          <span>多边形顶点（每行 lat,lng，至少 3 行）</span>
          <textarea v-model="geofenceForm.polygonText" class="tms-input" rows="4" placeholder="30.86,120.62&#10;30.87,120.92&#10;30.66,120.94"></textarea>
        </label>
        <label class="tms-field"><span>防抖分钟</span><input v-model.number="geofenceForm.debounceMinutes" type="number" class="tms-input" /></label>
        <label class="tms-field checkbox-field"><span>进入告警</span><label class="tms-check"><input v-model="geofenceForm.alertOnEnter" type="checkbox" />开启</label></label>
        <label class="tms-field checkbox-field"><span>驶出告警</span><label class="tms-check"><input v-model="geofenceForm.alertOnExit" type="checkbox" />开启</label></label>
      </div>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = ''">取消</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doCreateGeofence">保存围栏</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'ack'" title="响应告警" width="480px" :busy="busy" @close="dialog = ''">
      <p class="tms-muted">{{ activeAlert?.alertTypeLabel }} · {{ activeAlert?.shipmentNo }}</p>
      <label class="tms-field">
        <span>响应说明</span>
        <textarea v-model.trim="alertNote" class="tms-input" rows="3" placeholder="处置动作、联系结果等"></textarea>
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = ''">取消</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doAck">确认响应</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'escalate'" title="升级为运输异常" width="560px" :busy="busy" @close="dialog = ''">
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>异常类型</span>
          <select v-model="escalateForm.exceptionType" class="tms-select">
            <option value="TRANSPORT_DELAY">运输延误</option>
            <option value="TEMP_DAMAGE">温控/货损</option>
            <option value="GEOFENCE_VIOLATION">围栏违规</option>
            <option value="OTHER">其他</option>
          </select>
        </label>
        <label class="tms-field"><span>预估赔付</span><input v-model.number="escalateForm.claimAmount" type="number" class="tms-input" /></label>
      </div>
      <label class="tms-field" style="margin-top: 12px;">
        <span>异常描述</span>
        <textarea v-model.trim="escalateForm.description" class="tms-input" rows="3"></textarea>
      </label>
      <p class="tms-hint">升级后在 SCM-04 生成运输异常，供质量/理赔与客服跟进。</p>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = ''">取消</button>
        <button class="tms-btn danger" type="button" :disabled="busy" @click="doEscalate">确认升级</button>
      </template>
    </ModalDialog>
  </section>
</template>
