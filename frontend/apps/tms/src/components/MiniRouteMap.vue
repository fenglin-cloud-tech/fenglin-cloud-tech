<script setup>
import { computed } from 'vue'

const props = defineProps({
  points: { type: Array, default: () => [] },
  stops: { type: Array, default: () => [] },
  height: { type: Number, default: 260 },
  showAxis: { type: Boolean, default: true }
})

const WIDTH = 720

const geometry = computed(() => {
  const points = (props.points || [])
    .filter(point => Number.isFinite(Number(point.lat)) && Number.isFinite(Number(point.lng)))
    .map(point => ({ lat: Number(point.lat), lng: Number(point.lng) }))
  const stops = (props.stops || [])
    .filter(point => Number.isFinite(Number(point.lat)) && Number.isFinite(Number(point.lng)))
    .map(point => ({ lat: Number(point.lat), lng: Number(point.lng), type: point.stopType }))
  const all = [...points, ...stops]
  if (!all.length) {
    return null
  }
  const lats = all.map(item => item.lat)
  const lngs = all.map(item => item.lng)
  const minLat = Math.min(...lats)
  const maxLat = Math.max(...lats)
  const minLng = Math.min(...lngs)
  const maxLng = Math.max(...lngs)
  const spanLat = Math.max(0.02, maxLat - minLat)
  const spanLng = Math.max(0.02, maxLng - minLng)
  const padX = 42
  const padY = 28
  const innerW = WIDTH - padX * 2
  const innerH = props.height - padY * 2
  const project = item => ({
    x: padX + ((item.lng - minLng) / spanLng) * innerW,
    y: padY + (1 - (item.lat - minLat) / spanLat) * innerH
  })
  const projectedPoints = points.map(project)
  const projectedStops = stops.map(item => ({ ...project(item), type: item.type }))
  const path = projectedPoints.map((point, index) =>
    `${index === 0 ? 'M' : 'L'}${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ')
  return {
    points: projectedPoints,
    stops: projectedStops,
    path,
    last: projectedPoints[projectedPoints.length - 1],
    first: projectedPoints[0]
  }
})
</script>

<template>
  <div class="tms-map" :style="{ height: `${height}px` }">
    <svg :viewBox="`0 0 ${WIDTH} ${height}`" preserveAspectRatio="none" role="img" aria-label="运输轨迹示意">
      <defs>
        <pattern id="tms-map-grid" width="36" height="36" patternUnits="userSpaceOnUse">
          <path d="M36 0H0V36" fill="none" stroke="rgba(148, 180, 175, 0.16)" stroke-width="1" />
        </pattern>
      </defs>
      <rect :width="WIDTH" :height="height" fill="url(#tms-map-grid)" />
      <line :x1="0" :y1="height - 34" :x2="WIDTH" :y2="height - 34" stroke="rgba(148, 180, 175, 0.12)" />
      <line :x1="54" :y1="0" :x2="54" :y2="height" stroke="rgba(148, 180, 175, 0.12)" />

      <template v-if="geometry">
        <path :d="geometry.path" fill="none" stroke="rgba(28, 122, 108, 0.22)" stroke-width="9" stroke-linecap="round" />
        <path :d="geometry.path" fill="none" stroke="#1c7a6c" stroke-width="2.4" stroke-linecap="round" stroke-dasharray="7 5" />
        <circle
          v-for="(point, index) in geometry.points"
          :key="`p-${index}`"
          :cx="point.x"
          :cy="point.y"
          r="2.6"
          fill="#1c7a6c"
          opacity="0.55"
        />
        <g v-for="(stop, index) in geometry.stops" :key="`s-${index}`">
          <circle :cx="stop.x" :cy="stop.y" r="8" fill="#f5f7f4" stroke="#0f2b27" stroke-width="2" />
          <circle :cx="stop.x" :cy="stop.y" r="3" :fill="stop.type === 'PICKUP' ? '#c07a1e' : '#1c7a6c'" />
        </g>
        <g v-if="geometry.last">
          <circle :cx="geometry.last.x" :cy="geometry.last.y" r="15" fill="rgba(193, 60, 45, 0.12)" />
          <circle :cx="geometry.last.x" :cy="geometry.last.y" r="7" fill="rgba(193, 60, 45, 0.22)" />
          <circle :cx="geometry.last.x" :cy="geometry.last.y" r="3.4" fill="#c13c2d" />
        </g>
      </template>

      <g v-else>
        <text x="50%" y="46%" text-anchor="middle" fill="#7b8f88" font-size="13">暂无 GPS 点位</text>
        <text x="50%" y="56%" text-anchor="middle" fill="#9aaba5" font-size="11">等待终端上报或司机端补录</text>
      </g>
    </svg>
    <div class="tms-map-legend">
      <span><i class="pickup"></i>提货点</span>
      <span><i class="delivery"></i>交付点</span>
      <span><i class="live"></i>当前位置</span>
      <em>坐标归一化示意 · 非地理底图</em>
    </div>
  </div>
</template>
