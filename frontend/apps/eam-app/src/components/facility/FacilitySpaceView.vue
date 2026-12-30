<script setup>
import { computed, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import {
  SEAT_STATUSES,
  SEAT_STATUS_MAP,
  ROOM_TYPE_MAP
} from '../../constants'
import {
  buildingOccupancy,
  facilityOccupancy,
  floorOccupancy,
  occupancyTone
} from '../../facility'
import { percent } from '../../format'
import { seatActionState } from '../../permissions'

const props = defineProps({
  buildings: { type: Array, default: () => [] },
  seats: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  can: { type: Function, default: () => false }
})

const emit = defineEmits(['assign', 'release', 'retry'])

const buildingId = ref('')
const floorId = ref('')
const roomId = ref('')
const status = ref('ALL')
const keyword = ref('')

watch(
  () => props.buildings,
  list => {
    if (!buildingId.value && list.length) {
      buildingId.value = list[0].id
    }
  },
  { immediate: true }
)

const building = computed(
  () => props.buildings.find(item => item.id === buildingId.value) || props.buildings[0] || null
)

const floors = computed(() => building.value?.floors || [])

const rooms = computed(() =>
  (floorId.value ? floors.value.filter(item => item.id === floorId.value) : floors.value).flatMap(
    floor => floor.rooms
  )
)

const overall = computed(() => facilityOccupancy(props.buildings))

const filteredSeats = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return props.seats.filter(seat => {
    if (buildingId.value && seat.buildingId !== buildingId.value) {
      return false
    }
    if (floorId.value && seat.floorId !== floorId.value) {
      return false
    }
    if (roomId.value && seat.roomId !== roomId.value) {
      return false
    }
    if (status.value !== 'ALL' && seat.status !== status.value) {
      return false
    }
    if (text) {
      return [seat.code, seat.roomName, seat.assignee, seat.employeeNo, seat.department]
        .join(' ')
        .toLowerCase()
        .includes(text)
    }
    return true
  })
})

function pickBuilding(id) {
  buildingId.value = id
  floorId.value = ''
  roomId.value = ''
}

function pickRoom(room) {
  roomId.value = roomId.value === room.id ? '' : room.id
  floorId.value = roomId.value ? room.floorId : floorId.value
}

function actionOf(seat) {
  return seatActionState(seat, { can: props.can })
}

function statusMeta(seat) {
  return SEAT_STATUS_MAP[seat.status] || { label: seat.status, tone: 'gray' }
}
</script>

<template>
  <StatusState v-if="error" state="error" title="空间与工位加载失败" :description="error" @retry="emit('retry')" />

  <div v-else class="eam-space-layout">
    <section class="eam-card">
      <header class="eam-card-head">
        <div>
          <h2>楼宇 · 楼层 · 房间 · 工位</h2>
          <span class="eam-head-note">
            {{ props.buildings.length }} 栋楼宇 · 整体占用率 {{ percent(overall.rate) }}
          </span>
        </div>
        <div class="eam-occupancy-legend">
          <span><i class="dot ok"></i>低于 75%</span>
          <span><i class="dot warn"></i>75%–90%</span>
          <span><i class="dot danger"></i>高于 90%</span>
        </div>
      </header>

      <div class="eam-card-body">
        <StatusState v-if="loading && !props.buildings.length" state="loading" title="正在加载楼宇与工位…" />
        <template v-else>
          <div class="eam-building-tabs" role="tablist" aria-label="楼宇">
            <button
              v-for="item in props.buildings"
              :key="item.id"
              class="eam-building-tab"
              :class="{ active: item.id === buildingId }"
              type="button"
              role="tab"
              :aria-selected="item.id === buildingId"
              @click="pickBuilding(item.id)"
            >
              <strong>{{ item.name }}</strong>
              <span>{{ item.city }} · {{ percent(buildingOccupancy(item).rate) }} 占用</span>
            </button>
          </div>

          <div v-if="building" class="eam-floor-list">
            <article v-for="floor in floors" :key="floor.id" class="eam-floor">
              <header class="eam-floor-head">
                <div>
                  <strong>{{ floor.name }}</strong>
                  <span class="eam-muted">{{ floor.area }} ㎡ · {{ floor.rooms.length }} 个房间</span>
                </div>
                <div class="eam-floor-rate">
                  <span :class="`eam-${occupancyTone(floorOccupancy(floor).rate)}-text`">
                    {{ percent(floorOccupancy(floor).rate) }}
                  </span>
                  <span class="eam-muted">
                    {{ floorOccupancy(floor).occupied }}/{{ floorOccupancy(floor).total }} 工位
                  </span>
                </div>
              </header>
              <div class="eam-room-grid">
                <button
                  v-for="room in floor.rooms"
                  :key="room.id"
                  class="eam-room-card"
                  :class="{ active: roomId === room.id }"
                  type="button"
                  @click="pickRoom(room)"
                >
                  <div class="eam-room-title">
                    <strong>{{ room.name }}</strong>
                    <span class="eam-room-type">{{ ROOM_TYPE_MAP[room.type]?.label || room.type }}</span>
                  </div>
                  <div class="eam-room-meta">
                    <span>{{ room.code }} · {{ room.area }} ㎡</span>
                    <span v-if="room.seatTotal">
                      空闲 {{ room.seatVacant }} / 共 {{ room.seatTotal }}
                    </span>
                    <span v-else class="eam-muted">非工位空间</span>
                  </div>
                  <div v-if="room.seatTotal" class="eam-room-progress">
                    <div class="eam-progress">
                      <div
                        class="eam-progress-fill"
                        :class="`is-${occupancyTone(room.seatOccupied / room.seatTotal)}`"
                        :style="{ width: `${Math.max(2, (room.seatOccupied / room.seatTotal) * 100)}%` }"
                      ></div>
                    </div>
                    <span class="eam-num">{{ percent(room.seatOccupied / room.seatTotal) }}</span>
                  </div>
                </button>
              </div>
            </article>
          </div>
        </template>
      </div>
    </section>

    <section class="eam-table-wrap">
      <div class="eam-seat-toolbar">
        <div>
          <h2>工位分配</h2>
          <span class="eam-muted">
            当前楼宇筛选 {{ filteredSeats.length }} 个工位
            <template v-if="roomId"> · 房间 {{ rooms.find(item => item.id === roomId)?.name }}</template>
          </span>
        </div>
        <div class="eam-filters">
          <label class="eam-field">
            <span class="eam-field-label">楼层</span>
            <select v-model="floorId" class="eam-select" @change="roomId = ''">
              <option value="">全部楼层</option>
              <option v-for="floor in floors" :key="floor.id" :value="floor.id">{{ floor.name }}</option>
            </select>
          </label>
          <label class="eam-field">
            <span class="eam-field-label">房间</span>
            <select v-model="roomId" class="eam-select">
              <option value="">全部房间</option>
              <option v-for="room in rooms" :key="room.id" :value="room.id">{{ room.name }}</option>
            </select>
          </label>
          <label class="eam-field">
            <span class="eam-field-label">状态</span>
            <select v-model="status" class="eam-select">
              <option value="ALL">全部状态</option>
              <option v-for="item in SEAT_STATUSES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <div class="eam-search">
            <input v-model="keyword" class="eam-input" type="search" placeholder="工位 / 使用人 / 工号" />
          </div>
          <button
            v-if="roomId || floorId || status !== 'ALL' || keyword"
            class="eam-btn small ghost"
            type="button"
            @click="floorId = ''; roomId = ''; status = 'ALL'; keyword = ''"
          >
            清空筛选
          </button>
        </div>
      </div>

      <table class="eam-table" aria-label="工位分配">
        <thead>
          <tr>
            <th style="width: 120px;">工位编号</th>
            <th>位置</th>
            <th style="width: 90px;">状态</th>
            <th style="width: 110px;">使用人</th>
            <th style="width: 120px;">部门</th>
            <th style="width: 108px;">分配日期</th>
            <th style="width: 150px;"></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="seat in filteredSeats" :key="seat.id">
            <td class="eam-cell-no">{{ seat.code }}</td>
            <td>
              <div class="eam-cell-main">
                <strong>{{ seat.roomName }}</strong>
                <span class="eam-cell-sub">{{ seat.buildingName }} · {{ seat.floorName }} · {{ seat.zone }}</span>
              </div>
            </td>
            <td>
              <StatusBadge :label="statusMeta(seat).label" :tone="statusMeta(seat).tone" />
            </td>
            <td>{{ seat.assignee || '—' }}</td>
            <td>{{ seat.department || '—' }}</td>
            <td class="eam-num">{{ seat.assignedAt || '—' }}</td>
            <td>
              <div class="eam-task-row-actions">
                <button
                  class="eam-btn small ghost"
                  type="button"
                  :disabled="!actionOf(seat).assign.allowed"
                  :title="actionOf(seat).assign.reason || '分配工位'"
                  @click="emit('assign', seat)"
                >
                  分配
                </button>
                <button
                  class="eam-btn small"
                  type="button"
                  :disabled="!actionOf(seat).release.allowed"
                  :title="actionOf(seat).release.reason || '释放工位'"
                  @click="emit('release', seat)"
                >
                  释放
                </button>
              </div>
            </td>
          </tr>
          <tr v-if="!filteredSeats.length">
            <td colspan="7" class="eam-muted" style="text-align: center; padding: 26px;">
              当前筛选条件下没有工位，请调整楼宇、房间或状态。
            </td>
          </tr>
        </tbody>
      </table>
    </section>
  </div>
</template>
