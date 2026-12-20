<script setup>
import { computed, inject } from 'vue'
import WorkstationView from './WorkstationView.vue'
import StoreShiftView from './StoreShiftView.vue'
import PosOrderList from './PosOrderList.vue'

const props = defineProps({
  sub: { type: String, default: 'workstation' },
  storeId: { type: String, default: '' },
  store: { type: Object, default: null }
})

const emit = defineEmits(['sub-change'])

const { client, permissionSet, showToast } = inject('pos')

const currentStore = computed(() => props.store)
</script>

<template>
  <div>
    <WorkstationView
      v-if="sub === 'workstation'"
      :store-id="storeId"
      :store="currentStore"
      :client="client"
      :permission-set="permissionSet"
      @open-orders="emit('sub-change', 'orders')"
      @toast="showToast"
    />

    <StoreShiftView
      v-else-if="sub === 'stores'"
      :store-id="storeId"
      :store="currentStore"
      :client="client"
      :permission-set="permissionSet"
      @toast="showToast"
    />

    <PosOrderList
      v-else
      :store-id="storeId"
      :client="client"
      :permission-set="permissionSet"
      @toast="showToast"
    />
  </div>
</template>
