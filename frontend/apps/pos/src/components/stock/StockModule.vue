<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StockListView from './StockListView.vue'
import ReconListView from './ReconListView.vue'
import StockAdjustDialog from './StockAdjustDialog.vue'
import ReconCreateDialog from './ReconCreateDialog.vue'
import ReconDetail from './ReconDetail.vue'
import DrawerShell from '../DrawerShell.vue'
import PermissionNote from '../PermissionNote.vue'
import { POS_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, stockActionStates } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'stocks' },
  storeId: { type: String, default: '' }
})

const { client, permissionSet, showToast, stores } = inject('pos')

const stocks = reactive({ items: [], loading: false, error: '' })
const recons = reactive({ items: [], loading: false, error: '' })
const catalog = reactive({ items: [], loading: false })
const adjust = reactive({ open: false, stock: null, submitting: false, error: '' })
const createRecon = reactive({ open: false, submitting: false, error: '' })
const detail = reactive({ open: false, loading: false, error: '', recon: null })

const store = computed(() => stores.items.find(item => item.id === props.storeId) || null)
const actions = computed(() => stockActionStates({ permissionSet: permissionSet.value }))
const permissionNotes = computed(() => missingPermissionNotes(permissionSet.value, [
  POS_PERMISSIONS.INVENTORY_WRITE,
  POS_PERMISSIONS.INVENTORY_RECONCILE
]))

async function loadStocks() {
  if (!props.storeId) {
    stocks.items = []
    return
  }
  stocks.loading = true
  stocks.error = ''
  try {
    stocks.items = await client.value.stocks({ storeId: props.storeId }) || []
  } catch (error) {
    stocks.items = []
    stocks.error = error.message
  } finally {
    stocks.loading = false
  }
}

async function loadRecons() {
  if (!props.storeId) {
    recons.items = []
    return
  }
  recons.loading = true
  recons.error = ''
  try {
    recons.items = await client.value.recons({ storeId: props.storeId }) || []
  } catch (error) {
    recons.items = []
    recons.error = error.message
  } finally {
    recons.loading = false
  }
}

async function loadCatalog() {
  catalog.loading = true
  try {
    catalog.items = await client.value.catalog({ storeId: props.storeId }) || []
  } catch {
    catalog.items = []
  } finally {
    catalog.loading = false
  }
}

function refresh() {
  loadStocks()
  loadRecons()
}

onMounted(() => {
  refresh()
  loadCatalog()
})

watch(() => props.storeId, () => {
  refresh()
  loadCatalog()
})

function openAdjust(stock) {
  adjust.stock = stock
  adjust.error = ''
  adjust.open = true
}

async function submitAdjust(body) {
  adjust.submitting = true
  adjust.error = ''
  try {
    const saved = await client.value.upsertStock({ ...body, storeId: props.storeId })
    adjust.open = false
    await loadStocks()
    showToast(`库存已更新：${saved.skuName} 在手 ${saved.onHandQuantity}，可用 ${saved.availableQuantity}`)
  } catch (error) {
    adjust.error = error.message
  } finally {
    adjust.submitting = false
  }
}

function openCreateRecon() {
  createRecon.error = ''
  createRecon.open = true
}

async function submitRecon(body) {
  createRecon.submitting = true
  createRecon.error = ''
  try {
    const recon = await client.value.reconcile({ ...body, storeId: props.storeId })
    createRecon.open = false
    await Promise.all([loadStocks(), loadRecons()])
    detail.recon = recon
    detail.open = true
    showToast(`对账单 ${recon.reconNo} 已生成，差异 ${recon.diffQuantity} 件 / ${recon.diffAmount} 元`)
  } catch (error) {
    createRecon.error = error.message
  } finally {
    createRecon.submitting = false
  }
}

async function openDetail(item) {
  detail.open = true
  detail.loading = true
  detail.error = ''
  detail.recon = item
  try {
    detail.recon = await client.value.recon(item.id)
  } catch (error) {
    detail.error = error.message
  } finally {
    detail.loading = false
  }
}

async function confirmRecon(recon) {
  const target = recon || detail.recon
  if (!target) {
    return
  }
  try {
    const updated = await client.value.confirmRecon(target.id)
    detail.recon = updated
    await Promise.all([loadStocks(), loadRecons()])
    showToast(`对账单 ${updated.reconNo} 已确认并回写在手库存`)
  } catch (error) {
    showToast(`确认失败：${error.message}`)
  }
}
</script>

<template>
  <div v-if="!storeId" class="pos-card pos-denied">
    <h3>请选择营业门店</h3>
    <p class="pos-muted">门店库存与渠道对账按门店维度加载，请在顶部选择门店。</p>
  </div>

  <div v-else>
    <PermissionNote
      :notes="permissionNotes"
      title="库存维护动作已按权限收起"
      description="当前角色可查看库存与对账单，调整库存与对账确认入口已隐藏："
    />

    <StockListView
      v-if="sub === 'stocks'"
      :items="stocks.items"
      :loading="stocks.loading"
      :error="stocks.error"
      :actions="actions"
      :store-name="store?.name || '当前门店'"
      @adjust="openAdjust"
      @retry="loadStocks"
    />

    <ReconListView
      v-else
      :items="recons.items"
      :loading="recons.loading"
      :error="recons.error"
      :actions="actions"
      :store-name="store?.name || '当前门店'"
      @create="openCreateRecon"
      @open="openDetail"
      @confirm="confirmRecon"
      @retry="loadRecons"
    />

    <StockAdjustDialog
      v-if="adjust.open"
      :stock="adjust.stock"
      :store-name="store?.name || '当前门店'"
      :catalog="catalog.items"
      :submitting="adjust.submitting"
      :error="adjust.error"
      @close="adjust.open = false"
      @submit="submitAdjust"
    />

    <ReconCreateDialog
      v-if="createRecon.open"
      :store-name="store?.name || '当前门店'"
      :stocks="stocks.items"
      :submitting="createRecon.submitting"
      :error="createRecon.error"
      @close="createRecon.open = false"
      @submit="submitRecon"
    />

    <DrawerShell
      v-if="detail.open"
      :title="detail.recon?.reconNo || '库存对账单'"
      :subtitle="detail.recon ? `${detail.recon.storeName} · ${detail.recon.businessDate}` : ''"
      wide
      @close="detail.open = false"
    >
      <ReconDetail
        :recon="detail.recon"
        :loading="detail.loading"
        :error="detail.error"
        :actions="actions"
        @retry="detail.recon && openDetail(detail.recon)"
        @confirm="confirmRecon(detail.recon)"
      />
    </DrawerShell>
  </div>
</template>
