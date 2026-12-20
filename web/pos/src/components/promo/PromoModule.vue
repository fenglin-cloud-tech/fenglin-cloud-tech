<script setup>
import { inject, onMounted, reactive, ref, watch } from 'vue'
import PromotionList from './PromotionList.vue'
import PromotionFormDialog from './PromotionFormDialog.vue'
import PricingPreview from './PricingPreview.vue'
import { promoActionStates } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'promotions' },
  storeId: { type: String, default: '' }
})

const { client, permissionSet, showToast, stores } = inject('pos')

const promotions = reactive({ items: [], loading: false, error: '' })
const catalog = reactive({ items: [], loading: false })
const form = reactive({ open: false, submitting: false, error: '' })

const actions = () => promoActionStates({ permissionSet: permissionSet.value })

async function loadPromotions() {
  promotions.loading = true
  promotions.error = ''
  try {
    promotions.items = await client.value.promotions({}) || []
  } catch (error) {
    promotions.items = []
    promotions.error = error.message
  } finally {
    promotions.loading = false
  }
}

async function loadCatalog() {
  catalog.loading = true
  try {
    catalog.items = await client.value.catalog({}) || []
  } catch {
    catalog.items = []
  } finally {
    catalog.loading = false
  }
}

async function submitCreate(body) {
  form.submitting = true
  form.error = ''
  try {
    const created = await client.value.createPromotion(body)
    form.open = false
    await loadPromotions()
    showToast(`促销活动 ${created.name} 已保存为草稿，发布后生效`)
  } catch (error) {
    form.error = error.message
  } finally {
    form.submitting = false
  }
}

async function publish(item) {
  try {
    const updated = await client.value.publishPromotion(item.id)
    await loadPromotions()
    showToast(`${updated.name} 已发布，命中活动将在试算与收银时生效`)
  } catch (error) {
    showToast(`发布失败：${error.message}`)
  }
}

onMounted(() => {
  loadPromotions()
  loadCatalog()
})

watch(() => props.sub, () => {
  if (props.sub === 'promotions') {
    loadPromotions()
  }
})
</script>

<template>
  <div>
    <PromotionList
      v-if="sub === 'promotions'"
      :items="promotions.items"
      :loading="promotions.loading"
      :error="promotions.error"
      :actions="actions()"
      :permission-set="permissionSet"
      :stores="stores.items"
      @create="form.error = ''; form.open = true"
      @publish="publish"
      @retry="loadPromotions"
    />

    <PricingPreview
      v-else
      :store-id="storeId"
      :client="client"
    />

    <PromotionFormDialog
      v-if="form.open"
      :stores="stores.items"
      :store-id="storeId"
      :catalog="catalog.items"
      :submitting="form.submitting"
      :error="form.error"
      @close="form.open = false"
      @submit="submitCreate"
    />
  </div>
</template>
