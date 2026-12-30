<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import ModalShell from '../ModalShell.vue'
import { quantity as formatQuantity, round2 } from '../../format'

const props = defineProps({
  order: { type: Object, required: true },
  stores: { type: Array, default: () => [] },
  client: { type: Object, required: true },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const selected = ref([])
const allocation = reactive({})
const stockMaps = reactive({})
const loadingStock = ref(false)
const localError = ref('')

const activeStores = computed(() => props.stores.filter(store => store.status === 'ACTIVE'))

const selectedStores = computed(() =>
  activeStores.value.filter(store => selected.value.includes(store.id)))

const allAllocations = computed(() => props.order.lines.flatMap(line =>
  selectedStores.value.map(store => Number(allocation[line.id]?.[store.id]) || 0)))

const totalAllocated = computed(() => round2(allAllocations.value.reduce((sum, value) => sum + value, 0)))

function ensure() {
  props.order.lines.forEach(line => {
    if (!allocation[line.id]) {
      allocation[line.id] = {}
    }
    selected.value.forEach(id => {
      if (allocation[line.id][id] === undefined) {
        allocation[line.id][id] = 0
      }
    })
  })
}

function remainingOf(line) {
  return round2(line.quantity - line.fulfilledQuantity)
}

function allocatedOf(line) {
  return round2(selectedStores.value.reduce((sum, store) =>
    sum + (Number(allocation[line.id]?.[store.id]) || 0), 0))
}

function unallocatedOf(line) {
  return round2(remainingOf(line) - allocatedOf(line))
}

function availableOf(line, storeId) {
  const map = stockMaps[storeId]
  const value = map ? map[line.skuCode] : undefined
  return value === undefined ? null : Number(value)
}

async function loadStocks() {
  loadingStock.value = true
  try {
    await Promise.all(selected.value.map(async storeId => {
      const stocks = await props.client.stocks({ storeId }) || []
      stockMaps[storeId] = Object.fromEntries(stocks.map(item => [item.skuCode, Number(item.availableQuantity)]))
    }))
  } finally {
    loadingStock.value = false
  }
}

async function autoAllocate() {
  localError.value = ''
  if (!selected.value.length) {
    localError.value = '请先选择拆单门店'
    return
  }
  await loadStocks()
  props.order.lines.forEach(line => {
    selected.value.forEach(id => { allocation[line.id][id] = 0 })
    let left = remainingOf(line)
    selected.value
      .slice()
      .sort((leftId, rightId) =>
        (availableOf(line, rightId) ?? 0) - (availableOf(line, leftId) ?? 0))
      .forEach(storeId => {
        if (left <= 0) {
          return
        }
        const available = availableOf(line, storeId)
        const capacity = available === null ? left : Math.max(0, available)
        const take = Math.min(left, capacity)
        allocation[line.id][storeId] = round2(take)
        left = round2(left - take)
      })
  })
}

function toggleStore(storeId) {
  if (selected.value.includes(storeId)) {
    selected.value = selected.value.filter(id => id !== storeId)
  } else {
    selected.value = [...selected.value, storeId]
  }
  ensure()
}

function submit() {
  localError.value = ''
  if (!selected.value.length) {
    localError.value = '请至少选择一个拆单门店'
    return
  }
  const overflow = props.order.lines.find(line => allocatedOf(line) > remainingOf(line) + 0.001)
  if (overflow) {
    localError.value = `${overflow.skuName} 的分组数量合计超过可履约数量`
    return
  }
  if (totalAllocated.value <= 0) {
    localError.value = '请为至少一行商品分配拆单数量'
    return
  }
  const splits = selectedStores.value
    .map(store => ({
      storeId: store.id,
      lines: props.order.lines
        .map(line => ({ orderLineId: line.id, quantity: Number(allocation[line.id]?.[store.id]) || 0 }))
        .filter(line => line.quantity > 0)
    }))
    .filter(group => group.lines.length)
  emit('submit', { splits })
}

watch(selected, ensure, { deep: true })

onMounted(async () => {
  selected.value = activeStores.value.slice(0, 2).map(store => store.id)
  ensure()
  await autoAllocate()
})
</script>

<template>
  <ModalShell
    title="多门店拆单"
    :subtitle="`${order.omniNo} · 仅已接单订单可拆单，任一门店锁库失败整单回滚`"
    width="860px"
    @close="emit('close')"
  >
    <div class="pos-split-stores">
      <span class="pos-field-label">拆单门店</span>
      <label v-for="store in activeStores" :key="store.id" class="pos-check pos-split-store">
        <input type="checkbox" :checked="selected.includes(store.id)" @change="toggleStore(store.id)" />
        {{ store.name }} <em>{{ store.storeNo }}</em>
      </label>
      <button class="pos-btn small" type="button" :disabled="loadingStock" @click="autoAllocate">
        {{ loadingStock ? '读取库存…' : '按可用库存智能分配' }}
      </button>
    </div>

    <div class="pos-table-wrap" style="box-shadow: none; margin-top: 12px;">
      <table class="pos-table" :style="{ minWidth: `${520 + selectedStores.length * 150}px` }">
        <thead>
          <tr>
            <th>商品</th>
            <th class="is-right">可履约</th>
            <th v-for="store in selectedStores" :key="store.id" class="is-right">
              {{ store.name }}
              <span class="pos-cell-sub">可用库存随分配校验</span>
            </th>
            <th class="is-right">未分配</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="line in order.lines" :key="line.id">
            <td>
              <span class="pos-cell-main">{{ line.skuName }}</span>
              <span class="pos-cell-sub">{{ line.skuCode }}</span>
            </td>
            <td class="is-right pos-num">{{ formatQuantity(remainingOf(line)) }}</td>
            <td v-for="store in selectedStores" :key="store.id" class="is-right">
              <input
                v-model.number="allocation[line.id][store.id]"
                class="pos-input pos-qty-input"
                type="number"
                min="0"
                :max="remainingOf(line)"
                step="1"
                :aria-label="`${line.skuName} 在 ${store.name} 的拆单数量`"
              />
              <span class="pos-cell-sub">
                可用 {{ availableOf(line, store.id) === null ? '—' : formatQuantity(availableOf(line, store.id)) }}
              </span>
            </td>
            <td class="is-right pos-num" :class="unallocatedOf(line) > 0 ? 'pos-warn-text' : 'pos-ok-text'">
              {{ formatQuantity(unallocatedOf(line)) }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <p class="pos-hint">
      已分配 {{ formatQuantity(totalAllocated) }} 件；提交后各门店分别锁库并生成履约单，可用量不足将整单回滚。
    </p>
    <p v-if="localError" class="pos-error">{{ localError }}</p>
    <p v-if="error" class="pos-error">{{ error }}</p>

    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">拆单后订单状态置为已拆单，按门店分别发货或自提</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '拆单中…' : '确认拆单' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
