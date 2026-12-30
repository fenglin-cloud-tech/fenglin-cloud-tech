<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import AccountListView from './AccountListView.vue'
import AccountDetail from './AccountDetail.vue'
import AccountFormDialog from './AccountFormDialog.vue'
import AccountTimelineView from './AccountTimelineView.vue'
import DrawerShell from '../DrawerShell.vue'
import { CRM_PERMISSIONS } from '../../constants'
import { accountActionStates, missingPermissionNotes } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'list' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['open-opportunity', 'open-quote', 'open-contract', 'sub-change'])

const { client, showToast } = inject('crm')

const filters = reactive({
  keyword: '',
  status: 'ALL',
  level: 'ALL',
  industry: 'ALL',
  owner: 'ALL'
})
const page = ref(1)
const size = ref(10)

const list = reactive({
  items: [],
  total: 0,
  summary: null,
  loading: false,
  error: ''
})

const detail = reactive({
  open: false,
  loading: false,
  error: '',
  account: null,
  aggregate: null,
  timeline: [],
  submitting: false
})

const createState = reactive({
  open: false,
  submitting: false,
  error: ''
})

const activities = reactive({
  items: [],
  loading: false,
  error: ''
})

const canWrite = computed(() => props.permissionSet.has(CRM_PERMISSIONS.ACCOUNT_WRITE))
const actionStates = computed(() => accountActionStates(detail.account, { permissionSet: props.permissionSet }))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.ACCOUNT_WRITE
]))

async function loadList() {
  list.loading = true
  list.error = ''
  try {
    const data = await client.value.accounts({
      ...filters,
      page: page.value,
      size: size.value
    })
    list.items = data.items || []
    list.total = data.total || 0
    list.summary = data.summary || null
  } catch (error) {
    list.error = error.message
    list.items = []
  } finally {
    list.loading = false
  }
}

async function loadActivities() {
  activities.loading = true
  activities.error = ''
  try {
    activities.items = await client.value.activities({ limit: 60 })
  } catch (error) {
    activities.error = error.message
    activities.items = []
  } finally {
    activities.loading = false
  }
}

async function loadDetail(accountId) {
  detail.loading = true
  detail.error = ''
  try {
    const [account, aggregate, timeline] = await Promise.all([
      client.value.account(accountId),
      client.value.account360(accountId),
      client.value.timeline(accountId)
    ])
    detail.account = account
    detail.aggregate = aggregate
    detail.timeline = timeline || []
  } catch (error) {
    detail.error = error.message
  } finally {
    detail.loading = false
  }
}

function search(values) {
  Object.assign(filters, values)
  page.value = 1
  loadList()
}

function reset() {
  Object.assign(filters, { keyword: '', status: 'ALL', level: 'ALL', industry: 'ALL', owner: 'ALL' })
  page.value = 1
  loadList()
}

function changePage(value) {
  page.value = value
  loadList()
}

function changeSize(value) {
  size.value = value
  page.value = 1
  loadList()
}

async function openDetail(item) {
  detail.open = true
  detail.account = item
  detail.aggregate = null
  detail.timeline = []
  await loadDetail(item.id)
}

async function openDetailById(accountId) {
  detail.open = true
  await loadDetail(accountId)
}

function closeDetail() {
  detail.open = false
  detail.account = null
  detail.aggregate = null
  detail.timeline = []
}

async function submitCreate(body) {
  createState.submitting = true
  createState.error = ''
  try {
    const created = await client.value.createAccount(body)
    createState.open = false
    showToast(`客户「${created.name}」已创建`)
    await loadList()
    await openDetail(created)
  } catch (error) {
    createState.error = error.message
  } finally {
    createState.submitting = false
  }
}

async function addContact(body) {
  try {
    await client.value.createContact(detail.account.id, body)
    showToast('联系人已新增')
    await loadDetail(detail.account.id)
    await loadList()
  } catch (error) {
    showToast(`联系人新增失败：${error.message}`)
  }
}

async function updateTags(tags) {
  try {
    const next = await client.value.updateTags(detail.account.id, tags)
    detail.account = { ...detail.account, tags: next }
    showToast('客户标签已更新')
    await loadList()
  } catch (error) {
    showToast(`标签更新失败：${error.message}`)
  }
}

function addTag(tag) {
  const tags = [...(detail.account.tags || [])]
  if (!tags.includes(tag)) {
    tags.push(tag)
  }
  updateTags(tags)
}

function removeTag(tag) {
  updateTags((detail.account.tags || []).filter(item => item !== tag))
}

async function addActivity(body) {
  try {
    await client.value.createActivity(detail.account.id, body)
    showToast('活动记录已保存')
    await loadDetail(detail.account.id)
    if (props.sub === 'timeline') {
      await loadActivities()
    }
  } catch (error) {
    showToast(`活动保存失败：${error.message}`)
  }
}

watch(() => props.sub, value => {
  if (value === 'timeline') {
    loadActivities()
  } else if (!list.items.length) {
    loadList()
  }
})

onMounted(() => {
  if (props.sub === 'timeline') {
    loadActivities()
  } else {
    loadList()
  }
})
</script>

<template>
  <div>
    <AccountListView
      v-if="sub === 'list'"
      :items="list.items"
      :total="list.total"
      :page="page"
      :size="size"
      :loading="list.loading"
      :error="list.error"
      :filters="filters"
      :summary="list.summary"
      :can-write="canWrite"
      :permission-notes="permissionNotes"
      @search="search"
      @reset="reset"
      @page-change="changePage"
      @size-change="changeSize"
      @view="openDetail"
      @create="createState.open = true"
      @retry="loadList"
    />

    <AccountTimelineView
      v-else
      :items="activities.items"
      :loading="activities.loading"
      :error="activities.error"
      @retry="loadActivities"
      @open-account="openDetailById"
    />

    <DrawerShell
      v-if="detail.open"
      :title="detail.account?.name || '客户 360'"
      :subtitle="`${detail.account?.no || ''} · ${detail.account?.owner || ''} · ${detail.account?.region || ''}`"
      wide
      @close="closeDetail"
    >
      <AccountDetail
        :account="detail.account"
        :aggregate="detail.aggregate"
        :timeline="detail.timeline"
        :loading="detail.loading"
        :error="detail.error"
        :can-write="canWrite && actionStates.contact.allowed"
        @retry="detail.account && loadDetail(detail.account.id)"
        @add-contact="addContact"
        @add-tag="addTag"
        @remove-tag="removeTag"
        @add-activity="addActivity"
        @open-opportunity="item => emit('open-opportunity', item)"
        @open-quote="item => emit('open-quote', item)"
        @open-contract="item => emit('open-contract', item)"
      />
    </DrawerShell>

    <AccountFormDialog
      v-if="createState.open"
      :submitting="createState.submitting"
      :error="createState.error"
      :owners="meta.owners || []"
      @close="createState.open = false"
      @submit="submitCreate"
    />
  </div>
</template>
