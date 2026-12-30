<script setup>
import { inject, onMounted, reactive, ref, watch } from 'vue'
import OmniOrderList from './OmniOrderList.vue'
import ChannelView from './ChannelView.vue'
import ChannelFormDialog from './ChannelFormDialog.vue'
import { omniActionStates } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'orders' },
  storeId: { type: String, default: '' }
})

const { client, permissionSet, showToast, stores } = inject('pos')

const channels = reactive({ items: [], loading: false, error: '' })
const form = reactive({ open: false, submitting: false, error: '' })

const actions = () => omniActionStates({}, { permissionSet: permissionSet.value })

async function loadChannels() {
  channels.loading = true
  channels.error = ''
  try {
    channels.items = await client.value.omniChannels() || []
  } catch (error) {
    channels.items = []
    channels.error = error.message
  } finally {
    channels.loading = false
  }
}

async function submitChannel(body) {
  form.submitting = true
  form.error = ''
  try {
    const created = await client.value.createOmniChannel(body)
    form.open = false
    await loadChannels()
    showToast(`渠道 ${created.channelName} 已接入`)
  } catch (error) {
    form.error = error.message
  } finally {
    form.submitting = false
  }
}

onMounted(loadChannels)
watch(() => props.sub, () => {
  if (props.sub === 'channels') {
    loadChannels()
  }
})
</script>

<template>
  <div>
    <OmniOrderList
      v-if="sub === 'orders'"
      :client="client"
      :permission-set="permissionSet"
      :channels="channels.items"
      :store-id="storeId"
      :stores="stores.items"
      @toast="showToast"
    />

    <ChannelView
      v-else
      :items="channels.items"
      :loading="channels.loading"
      :error="channels.error"
      :actions="actions()"
      @create="form.error = ''; form.open = true"
      @retry="loadChannels"
    />

    <ChannelFormDialog
      v-if="form.open"
      :submitting="form.submitting"
      :error="form.error"
      @close="form.open = false"
      @submit="submitChannel"
    />
  </div>
</template>
