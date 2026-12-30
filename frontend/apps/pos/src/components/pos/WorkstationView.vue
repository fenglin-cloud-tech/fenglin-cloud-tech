<script setup>
import { computed, inject, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import OpenShiftDialog from './OpenShiftDialog.vue'
import CloseShiftDialog from './CloseShiftDialog.vue'
import DaycloseDialog from './DaycloseDialog.vue'
import CheckoutDialog from './CheckoutDialog.vue'
import ReceiptView from './ReceiptView.vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { POS_PERMISSIONS, PAYMENT_METHODS, SHIFT_STATUSES } from '../../constants'
import { cashierActionStates } from '../../permissions'
import { currency, nowText, quantity as formatQuantity, round2, timeText } from '../../format'

const props = defineProps({
  storeId: { type: String, default: '' },
  store: { type: Object, default: null },
  client: { type: Object, required: true },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['open-orders', 'toast'])

const { workspace, setRegister, userName } = inject('pos')

const registers = reactive({ items: [], loading: false, error: '' })
const shifts = reactive({ items: [], loading: false, error: '' })
const catalog = reactive({ items: [], loading: false, error: '' })
const stocks = reactive({ items: [], loading: false, error: '' })

const cart = ref([])
const scanText = ref('')
const scanError = ref('')
const catalogKeyword = ref('')
const memberName = ref('')
const manualDiscount = ref(0)
const offline = ref(false)
const clientOrderNo = ref('')

const pricing = reactive({ data: null, loading: false, error: '' })
const submitting = ref(false)
const checkoutError = ref('')
const checkoutSubmitting = ref(false)
const receipt = ref(null)
const holdResult = ref(null)

const dialogs = reactive({ open: false, close: false, dayclose: false, checkout: false, receipt: false })
const shiftError = ref('')
const daycloseError = ref('')

const activeRegister = computed(() =>
  registers.items.find(item => item.id === workspace.registerId)
  || registers.items.find(item => item.status === 'ACTIVE')
  || registers.items[0]
  || null)

const openShift = computed(() => shifts.items.find(item =>
  item.status === 'OPEN' && item.registerId === activeRegister.value?.id) || null)

const shiftActions = computed(() => cashierActionStates({
  shift: openShift.value,
  register: activeRegister.value,
  permissionSet: props.permissionSet
}))

const canCheckout = computed(() => props.permissionSet.has(POS_PERMISSIONS.POS_CHECKOUT))
const canHold = computed(() => props.permissionSet.has(POS_PERMISSIONS.POS_WRITE))

const stockMap = computed(() => {
  const map = new Map()
  stocks.items.forEach(item => map.set(item.skuCode, item))
  return map
})

const catalogItems = computed(() => catalog.items.map(item => {
  const stock = stockMap.value.get(item.skuCode)
  const available = stock ? Number(stock.availableQuantity) : Number(item.availableQuantity ?? 0)
  return {
    ...item,
    availableQuantity: Number.isFinite(available) ? available : 0,
    unitPrice: item.unitPrice === null || item.unitPrice === undefined
      ? null
      : Number(item.unitPrice)
  }
}))

const filteredCatalog = computed(() => {
  const keyword = catalogKeyword.value.trim().toLowerCase()
  if (!keyword) {
    return catalogItems.value
  }
  return catalogItems.value.filter(item =>
    `${item.skuCode}${item.barcode || ''}${item.skuName}${item.category || ''}`.toLowerCase().includes(keyword))
})

const cartCount = computed(() => round2(cart.value.reduce((sum, line) => sum + line.quantity, 0)))

const cartSubtotal = computed(() => round2(cart.value.reduce(
  (sum, line) => sum + line.quantity * line.unitPrice, 0)))

const pricingLineMap = computed(() => {
  const map = new Map()
  ;(pricing.data?.lines || []).forEach(line => map.set(line.skuCode, line))
  return map
})

const promotionNames = computed(() => {
  const map = new Map()
  ;(pricing.data?.lines || []).forEach(line => (line.allocations || []).forEach(item => {
    map.set(item.campaignId, {
      name: item.campaignName,
      amount: round2((map.get(item.campaignId)?.amount || 0) + item.discountAmount)
    })
  }))
  return [...map.entries()].map(([id, value]) => ({ id, ...value }))
})

const promotionDiscount = computed(() => round2(pricing.data?.discountAmount || 0))
const estimatedTotal = computed(() => Math.max(0, round2(
  (pricing.data?.totalAmount ?? cartSubtotal.value) - Number(manualDiscount.value || 0))))

const paymentHint = computed(() => PAYMENT_METHODS.map(item => item.label).join(' / '))

const hasUnpricedLine = computed(() => cart.value.some(line => !(line.unitPrice > 0)))

let pricingTimer = null
let loadToken = 0

function availableFor(skuCode) {
  const item = catalogItems.value.find(entry => entry.skuCode === skuCode)
  return item ? item.availableQuantity : 0
}

function clearCart() {
  cart.value = []
  pricing.data = null
  pricing.error = ''
  scanError.value = ''
}

async function loadRegisters() {
  registers.loading = true
  registers.error = ''
  try {
    const items = await props.client.registers(props.storeId)
    registers.items = items || []
    const preferred = registers.items.find(item => item.id === workspace.registerId && item.status === 'ACTIVE')
      || registers.items.find(item => item.status === 'ACTIVE')
      || registers.items[0]
    if (preferred) {
      setRegister(preferred.id)
    } else {
      setRegister('')
    }
  } catch (error) {
    registers.items = []
    registers.error = error.message
  } finally {
    registers.loading = false
  }
}

async function loadShifts() {
  if (!props.storeId) {
    shifts.items = []
    return
  }
  shifts.loading = true
  shifts.error = ''
  try {
    const items = await props.client.shifts({ storeId: props.storeId })
    shifts.items = (items || []).filter(item =>
      !activeRegister.value || item.registerId === activeRegister.value.id)
  } catch (error) {
    shifts.items = []
    shifts.error = error.message
  } finally {
    shifts.loading = false
  }
}

async function loadCatalog() {
  if (!props.storeId) {
    catalog.items = []
    stocks.items = []
    return
  }
  catalog.loading = true
  catalog.error = ''
  stocks.loading = true
  try {
    const [items, stockItems] = await Promise.all([
      props.client.catalog({ storeId: props.storeId }),
      props.client.stocks({ storeId: props.storeId })
    ])
    catalog.items = items || []
    stocks.items = stockItems || []
  } catch (error) {
    catalog.error = error.message
    catalog.items = []
  } finally {
    catalog.loading = false
    stocks.loading = false
  }
}

async function init() {
  loadToken += 1
  const token = loadToken
  clearCart()
  manualDiscount.value = 0
  memberName.value = ''
  offline.value = false
  clientOrderNo.value = ''
  if (!props.storeId) {
    registers.items = []
    shifts.items = []
    catalog.items = []
    stocks.items = []
    return
  }
  await loadRegisters()
  if (token !== loadToken) {
    return
  }
  await Promise.all([loadShifts(), loadCatalog()])
}

async function refreshPricing() {
  if (!cart.value.length) {
    pricing.data = null
    pricing.error = ''
    return
  }
  if (cart.value.some(line => !(line.unitPrice > 0))) {
    pricing.error = '请先为购物车商品录入成交价，再确认优惠与应收'
    return
  }
  pricing.loading = true
  pricing.error = ''
  try {
    pricing.data = await props.client.priceCalc({
      storeId: props.storeId,
      memberId: memberName.value.trim(),
      at: nowText(),
      lines: cart.value.map(line => ({
        skuCode: line.skuCode,
        skuName: line.skuName,
        quantity: line.quantity,
        unitPrice: line.unitPrice,
        listPrice: line.listPrice
      }))
    })
  } catch (error) {
    pricing.data = null
    pricing.error = error.message
  } finally {
    pricing.loading = false
  }
}

watch(
  [() => props.storeId, () => cart.value.map(line => `${line.skuCode}|${line.quantity}|${line.unitPrice}`).join(','), memberName],
  () => {
    clearTimeout(pricingTimer)
    if (!cart.value.length) {
      pricing.data = null
      pricing.error = ''
      return
    }
    pricingTimer = setTimeout(refreshPricing, 160)
  }
)

watch(() => props.storeId, () => {
  init()
})

watch(activeRegister, (value, oldValue) => {
  if (oldValue && value?.id !== oldValue.id) {
    clearCart()
    loadShifts()
  }
})

onMounted(init)
onBeforeUnmount(() => clearTimeout(pricingTimer))

function addItem(item) {
  if (!item) {
    return
  }
  if (!(item.availableQuantity > 0)) {
    emit('toast', `${item.skuName} 在 ${props.store?.name || '当前门店'} 可用库存为 0，无法开单`)
    return
  }
  const existing = cart.value.find(line => line.skuCode === item.skuCode)
  const nextQuantity = (existing?.quantity || 0) + 1
  if (nextQuantity > item.availableQuantity) {
    emit('toast', `${item.skuName} 可用库存仅 ${formatQuantity(item.availableQuantity)}，已无法继续加购`)
    return
  }
  if (existing) {
    existing.quantity = nextQuantity
  } else {
    const price = item.unitPrice ?? item.listPrice
    cart.value.push({
      skuCode: item.skuCode,
      skuName: item.skuName,
      unit: item.unit || '件',
      listPrice: Number(item.listPrice ?? price ?? 0),
      unitPrice: Number(price ?? 0),
      quantity: 1
    })
    if (price === null || price === undefined) {
      emit('toast', '该商品未返回售价，请手动录入成交价后再收款')
    }
  }
  scanError.value = ''
}

function scan() {
  const keyword = scanText.value.trim()
  if (!keyword) {
    return
  }
  const exact = catalogItems.value.find(item =>
    String(item.skuCode).toLowerCase() === keyword.toLowerCase()
    || String(item.barcode || '').toLowerCase() === keyword.toLowerCase())
  if (exact) {
    addItem(exact)
    if (cart.value.some(line => line.skuCode === exact.skuCode)) {
      scanText.value = ''
    }
    return
  }
  const matches = catalogItems.value.filter(item =>
    `${item.skuCode}${item.barcode || ''}${item.skuName}`.toLowerCase().includes(keyword.toLowerCase()))
  if (matches.length === 1) {
    addItem(matches[0])
    scanText.value = ''
    return
  }
  if (matches.length > 1) {
    catalogKeyword.value = keyword
    scanError.value = `匹配到 ${matches.length} 个商品，请从商品列表中选择`
    return
  }
  scanError.value = `未找到商品「${keyword}」，请确认 SKU 或条码`
}

function setQuantity(line, value) {
  const number = Number(value)
  if (!Number.isFinite(number) || number <= 0) {
    removeLine(line)
    return
  }
  const available = availableFor(line.skuCode)
  if (number > available) {
    emit('toast', `${line.skuName} 可用库存仅 ${formatQuantity(available)}`)
    line.quantity = available
    return
  }
  line.quantity = round2(number)
}

function stepQuantity(line, delta) {
  setQuantity(line, round2(line.quantity + delta))
}

function removeLine(line) {
  cart.value = cart.value.filter(item => item.skuCode !== line.skuCode)
}

function discountFor(line) {
  return pricingLineMap.value.get(line.skuCode)?.discountAmount || 0
}

function netFor(line) {
  const data = pricingLineMap.value.get(line.skuCode)
  return data ? data.netAmount : round2(line.quantity * line.unitPrice)
}

function makeClientOrderNo() {
  const storeNo = (props.store?.storeNo || 'STORE').replace(/\s+/g, '')
  return `OFF-${storeNo}-${Date.now().toString(36).toUpperCase()}`
}

function toggleOffline(value) {
  offline.value = value
  if (value && !clientOrderNo.value) {
    clientOrderNo.value = makeClientOrderNo()
  }
}

function buildOrderBody() {
  return {
    storeId: props.storeId,
    registerId: activeRegister.value?.id || '',
    shiftId: openShift.value?.id || '',
    memberName: memberName.value.trim(),
    salesChannel: 'STORE',
    occurredAt: nowText(),
    discountAmount: Number(manualDiscount.value) > 0 ? round2(manualDiscount.value) : undefined,
    autoPricing: true,
    lines: cart.value.map(line => ({
      skuCode: line.skuCode,
      skuName: line.skuName,
      unit: line.unit,
      quantity: line.quantity,
      listPrice: line.listPrice,
      unitPrice: line.unitPrice
    }))
  }
}

function validateBeforeCheckout() {
  if (!cart.value.length) {
    emit('toast', '请先扫码或从商品列表加购')
    return false
  }
  if (!activeRegister.value) {
    emit('toast', '当前门店没有可用收银台，请先在「门店与班次」新增收银台')
    return false
  }
  if (!openShift.value) {
    emit('toast', '请先开班后再收款')
    return false
  }
  if (hasUnpricedLine.value) {
    emit('toast', '请为购物车商品录入成交价')
    return false
  }
  const shortage = cart.value.find(line => line.quantity > availableFor(line.skuCode))
  if (shortage) {
    emit('toast', `${shortage.skuName} 超过可用库存，请调整数量`)
    return false
  }
  return true
}

function startCheckout() {
  if (!validateBeforeCheckout()) {
    return
  }
  if (pricing.error) {
    emit('toast', `促销试算未通过：${pricing.error}，请调整后重试`)
    return
  }
  checkoutError.value = ''
  dialogs.checkout = true
}

async function submitCheckout(payments) {
  checkoutSubmitting.value = true
  checkoutError.value = ''
  try {
    const body = buildOrderBody()
    let order = null
    if (offline.value) {
      if (!clientOrderNo.value) {
        clientOrderNo.value = makeClientOrderNo()
      }
      order = await props.client.createOrder({
        ...body,
        offline: true,
        clientOrderNo: clientOrderNo.value,
        payments
      })
    } else {
      order = await props.client.createOrder(body)
      try {
        order = await props.client.checkout(order.id, payments)
      } catch (error) {
        checkoutError.value = `订单已生成但收款失败：${error.message}。可在「订单与退货」中继续收款。`
        emit('toast', '订单已挂起为待支付，可在订单列表继续收款')
        await loadCatalog()
        return
      }
    }
    receipt.value = order
    dialogs.checkout = false
    dialogs.receipt = true
    clearCart()
    manualDiscount.value = 0
    memberName.value = ''
    offline.value = false
    clientOrderNo.value = ''
    await loadCatalog()
    emit('toast', `收款成功：${order.orderNo} · ${currency(order.totalAmount)}`)
  } catch (error) {
    checkoutError.value = error.message
  } finally {
    checkoutSubmitting.value = false
  }
}

async function holdOrder() {
  if (!validateBeforeCheckout()) {
    return
  }
  submitting.value = true
  try {
    const order = await props.client.createOrder(buildOrderBody())
    holdResult.value = order
    clearCart()
    manualDiscount.value = 0
    memberName.value = ''
    emit('toast', `已挂单 ${order.orderNo}，待支付 ${currency(order.totalAmount)}`)
    await loadCatalog()
  } catch (error) {
    emit('toast', `挂单失败：${error.message}`)
  } finally {
    submitting.value = false
  }
}

async function submitOpenShift(body) {
  shiftError.value = ''
  const registerId = body.registerId || activeRegister.value?.id
  try {
    await props.client.openShift({
      ...body,
      storeId: props.storeId,
      registerId,
      cashierName: body.cashierName || userName
    })
    dialogs.open = false
    if (registerId && registerId !== workspace.registerId) {
      setRegister(registerId)
    }
    await loadShifts()
    emit('toast', `${activeRegister.value?.name || '收银台'} 开班成功`)
  } catch (error) {
    shiftError.value = error.message
  }
}

async function submitCloseShift(body) {
  if (!openShift.value) {
    return
  }
  shiftError.value = ''
  try {
    const result = await props.client.closeShift({ ...body, shiftId: openShift.value.id })
    dialogs.close = false
    await loadShifts()
    emit('toast', `交班完成，长短款 ${currency(result.differenceAmount)}`)
  } catch (error) {
    shiftError.value = error.message
  }
}

async function submitDayclose(body) {
  daycloseError.value = ''
  try {
    const result = await props.client.dayclose({ ...body, storeId: props.storeId })
    dialogs.dayclose = false
    emit('toast', `日结完成：${result.daycloseNo}，实收 ${currency(result.netAmount)}，长短款 ${currency(result.differenceAmount)}`)
  } catch (error) {
    daycloseError.value = error.message
  }
}

function closeReceipt() {
  dialogs.receipt = false
}

function viewReceiptOrder() {
  dialogs.receipt = false
  emit('open-orders')
}
</script>

<template>
  <div v-if="!storeId" class="pos-card pos-denied">
    <h3>请选择营业门店</h3>
    <p class="pos-muted">门店列表由 <code>/api/crm/retail/stores</code> 动态加载，请先在顶部选择门店或新建门店。</p>
  </div>

  <div v-else class="pos-workstation">
    <section class="pos-panel pos-scan-panel">
      <div class="pos-panel-head">
        <div>
          <strong>扫码开单</strong>
          <span class="pos-muted">{{ store?.name }} · {{ activeRegister?.name || '未选择收银台' }}</span>
        </div>
        <label class="pos-field pos-register-field">
          <span class="pos-field-label">收银台</span>
          <select
            class="pos-select"
            :value="activeRegister?.id || ''"
            :disabled="registers.loading || !registers.items.length"
            aria-label="选择收银台"
            @change="setRegister($event.target.value)"
          >
            <option v-if="!registers.items.length" value="">暂无收银台</option>
            <option v-for="item in registers.items" :key="item.id" :value="item.id">
              {{ item.name }} · {{ item.registerNo }}{{ item.status !== 'ACTIVE' ? '（停用）' : '' }}
            </option>
          </select>
        </label>
      </div>

      <div class="pos-scan-box">
        <label class="pos-scan-label" for="pos-scan-input">扫码枪 / 手工输入 SKU 或条码</label>
        <div class="pos-scan-row">
          <input
            id="pos-scan-input"
            v-model="scanText"
            class="pos-input pos-scan-input"
            type="text"
            autocomplete="off"
            placeholder="扫描条码或输入 SKU-1001 后回车"
            @keyup.enter="scan"
          />
          <button class="pos-btn primary" type="button" @click="scan">加入购物车</button>
        </div>
        <p v-if="scanError" class="pos-scan-error">{{ scanError }}</p>
        <p v-else class="pos-hint">支持商品编码与条码精确匹配；文本检索可匹配商品名称与品类。</p>
      </div>

      <div class="pos-catalog-head">
        <strong>门店商品</strong>
        <span class="pos-muted">{{ filteredCatalog.length }} 个 SKU · 可用库存实时来自门店库存</span>
        <input v-model="catalogKeyword" class="pos-input pos-catalog-search" type="search" placeholder="搜索商品 / 品类" />
      </div>

      <StatusState v-if="catalog.loading" state="loading" title="正在加载门店商品与库存…" />
      <StatusState
        v-else-if="catalog.error"
        state="error"
        :description="catalog.error"
        @retry="loadCatalog"
      />
      <StatusState
        v-else-if="!filteredCatalog.length"
        state="empty"
        title="没有匹配的商品"
        description="请调整搜索关键词，或先在「门店库存」中初始化 SKU。"
      />
      <div v-else class="pos-catalog-grid">
        <button
          v-for="item in filteredCatalog"
          :key="item.skuCode"
          class="pos-product"
          :class="{ 'is-out': !(item.availableQuantity > 0) }"
          type="button"
          :disabled="!(item.availableQuantity > 0)"
          @click="addItem(item)"
        >
          <span class="pos-product-top">
            <strong>{{ item.skuName }}</strong>
            <em>{{ item.unit }}</em>
          </span>
          <span class="pos-product-meta">{{ item.category || '未分类' }} · {{ item.skuCode }}</span>
          <span class="pos-product-foot">
            <b>{{ item.unitPrice === null ? '待定价' : currency(item.unitPrice) }}</b>
            <span :class="item.availableQuantity > 0 ? 'pos-ok-text' : 'pos-danger-text'">
              可用 {{ formatQuantity(item.availableQuantity) }}
            </span>
          </span>
        </button>
      </div>
    </section>

    <section class="pos-panel pos-cart-panel">
      <div class="pos-panel-head">
        <div>
          <strong>购物车</strong>
          <span class="pos-muted">{{ cart.length }} 行 · 共 {{ formatQuantity(cartCount) }} 件</span>
        </div>
        <button class="pos-btn small" type="button" :disabled="!cart.length" @click="clearCart">清空</button>
      </div>

      <StatusState
        v-if="!cart.length"
        state="empty"
        title="购物车为空"
        description="扫码或点击左侧商品加入购物车，促销与优惠分摊将自动试算。"
      />

      <div v-else class="pos-cart-table-wrap">
        <table class="pos-table pos-cart-table">
          <thead>
            <tr>
              <th>商品</th>
              <th class="is-right">成交价</th>
              <th class="is-right">数量</th>
              <th class="is-right">优惠</th>
              <th class="is-right">小计</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="line in cart" :key="line.skuCode">
              <td>
                <span class="pos-cell-main">{{ line.skuName }}</span>
                <span class="pos-cell-sub">{{ line.skuCode }} · 可用 {{ formatQuantity(availableFor(line.skuCode)) }}</span>
              </td>
              <td class="is-right">
                <input
                  v-model.number="line.unitPrice"
                  class="pos-input pos-price-input"
                  type="number"
                  min="0"
                  step="0.01"
                  :aria-label="`${line.skuName} 成交价`"
                />
              </td>
              <td class="is-right">
                <div class="pos-stepper">
                  <button type="button" aria-label="减少数量" @click="stepQuantity(line, -1)">−</button>
                  <input
                    :value="line.quantity"
                    type="number"
                    min="1"
                    step="1"
                    :aria-label="`${line.skuName} 数量`"
                    @change="setQuantity(line, $event.target.value)"
                  />
                  <button type="button" aria-label="增加数量" @click="stepQuantity(line, 1)">＋</button>
                </div>
              </td>
              <td class="is-right pos-num">
                <span v-if="discountFor(line) > 0" class="pos-warn-text">-{{ currency(discountFor(line)) }}</span>
                <span v-else class="pos-muted">—</span>
              </td>
              <td class="is-right pos-num">{{ currency(netFor(line)) }}</td>
              <td class="is-right">
                <button class="pos-link-btn" type="button" @click="removeLine(line)">移除</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="promotionNames.length" class="pos-promo-chips">
        <span class="pos-promo-label">已命中活动</span>
        <span v-for="promo in promotionNames" :key="promo.id" class="pos-chip">
          {{ promo.name }} <em>-{{ currency(promo.amount) }}</em>
        </span>
      </div>
      <p v-else-if="cart.length && !pricing.loading" class="pos-hint">
        当前门店与商品组合未命中促销活动，可按需录入手工优惠。
      </p>
      <p v-if="pricing.error" class="pos-warn-text pos-hint">{{ pricing.error }}</p>
    </section>

    <aside class="pos-panel pos-summary-panel">
      <div class="pos-shift-card">
        <div class="pos-shift-head">
          <div>
            <span class="pos-shift-label">当前班次</span>
            <strong>{{ openShift ? openShift.shiftNo : '未开班' }}</strong>
          </div>
          <StatusBadge
            :status="openShift ? 'OPEN' : 'CLOSED'"
            :label="openShift ? '当班中' : '未开班'"
            :dictionary="SHIFT_STATUSES"
          />
        </div>
        <div v-if="openShift" class="pos-shift-grid">
          <span>收银员<b>{{ openShift.cashierName || '—' }}</b></span>
          <span>备用金<b>{{ currency(openShift.openingCash) }}</b></span>
          <span>现金销售<b>{{ currency(openShift.cashSales) }}</b></span>
          <span>现金退款<b>{{ currency(openShift.cashRefunds) }}</b></span>
          <span>开班时间<b>{{ timeText(openShift.openedAt) }}</b></span>
          <span>订单数<b>{{ openShift.orderCount }}</b></span>
        </div>
        <p v-else class="pos-hint">收款前需先在当前收银台开班，班次与现金清点会随日结汇总。</p>
        <div class="pos-shift-actions">
          <button
            v-if="!openShift && shiftActions.openShift.visible"
            class="pos-btn primary small"
            type="button"
            :disabled="!shiftActions.openShift.allowed"
            :title="shiftActions.openShift.reason"
            @click="shiftError = ''; dialogs.open = true"
          >开班</button>
          <button
            v-if="openShift && shiftActions.closeShift.visible"
            class="pos-btn small"
            type="button"
            @click="shiftError = ''; dialogs.close = true"
          >交班</button>
          <button
            v-if="shiftActions.dayclose.visible"
            class="pos-btn small"
            type="button"
            @click="daycloseError = ''; dialogs.dayclose = true"
          >门店日结</button>
        </div>
      </div>

      <div class="pos-summary-body">
        <label class="pos-field">
          <span class="pos-field-label">会员（可选，姓名或手机号）</span>
          <input v-model="memberName" class="pos-input" type="text" placeholder="输入会员标识" />
        </label>

        <div class="pos-total-rows">
          <div class="pos-total-row">
            <span>商品金额</span>
            <b>{{ currency(cartSubtotal) }}</b>
          </div>
          <div class="pos-total-row">
            <span>促销优惠</span>
            <b class="pos-warn-text">-{{ currency(promotionDiscount) }}</b>
          </div>
          <div class="pos-total-row">
            <span>手工优惠</span>
            <input
              v-model.number="manualDiscount"
              class="pos-input pos-discount-input"
              type="number"
              min="0"
              step="0.01"
              aria-label="手工优惠金额"
            />
          </div>
          <div class="pos-total-row is-grand">
            <span>应收合计</span>
            <b>{{ currency(estimatedTotal) }}</b>
          </div>
        </div>

        <div class="pos-offline-box">
          <label class="pos-check">
            <input type="checkbox" :checked="offline" @change="toggleOffline($event.target.checked)" />
            离线开单（clientOrderNo 幂等补传）
          </label>
          <code v-if="offline" class="pos-client-no">{{ clientOrderNo }}</code>
          <p class="pos-hint">
            {{ offline
              ? '离线单将在恢复网络后按 clientOrderNo 补传，重复提交返回原单、不重复扣库存。'
              : '正常在线开单，订单与支付实时写入 /api/crm/pos/**。' }}
          </p>
        </div>

        <div class="pos-summary-actions">
          <button
            class="pos-btn"
            type="button"
            :disabled="!canHold || submitting || !cart.length"
            @click="holdOrder"
          >{{ submitting ? '挂单中…' : '挂单待支付' }}</button>
          <button
            class="pos-btn primary pos-pay-btn"
            type="button"
            :disabled="!canCheckout || !cart.length || pricing.loading || Boolean(pricing.error)"
            @click="startCheckout"
          >
            {{ pricing.loading ? '试算中…' : `收款 ${currency(estimatedTotal)}` }}
          </button>
        </div>
        <p class="pos-hint">
          支付方式：{{ paymentHint }}。收款前自动校验支付合计等于应收与渠道流水唯一。
        </p>
        <p v-if="holdResult" class="pos-hint">
          最近挂单：<code>{{ holdResult.orderNo }}</code>
          · <button class="pos-link-btn" type="button" @click="emit('open-orders')">前往订单列表收款</button>
        </p>
      </div>
    </aside>
  </div>

  <OpenShiftDialog
    v-if="dialogs.open"
    :registers="registers.items"
    :default-register-id="activeRegister?.id || ''"
    :store-name="store?.name || '当前门店'"
    :error="shiftError"
    @close="dialogs.open = false"
    @submit="submitOpenShift"
  />

  <CloseShiftDialog
    v-if="dialogs.close && openShift"
    :shift="openShift"
    :error="shiftError"
    @close="dialogs.close = false"
    @submit="submitCloseShift"
  />

  <DaycloseDialog
    v-if="dialogs.dayclose"
    :store-name="store?.name || '当前门店'"
    :error="daycloseError"
    @close="dialogs.dayclose = false"
    @submit="submitDayclose"
  />

  <CheckoutDialog
    v-if="dialogs.checkout"
    :total="estimatedTotal"
    :offline="offline"
    :submitting="checkoutSubmitting"
    :error="checkoutError"
    @close="dialogs.checkout = false"
    @submit="submitCheckout"
  />

  <ReceiptView
    v-if="dialogs.receipt && receipt"
    :order="receipt"
    @close="closeReceipt"
    @continue="closeReceipt"
    @view-order="viewReceiptOrder"
  />
</template>
