<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import MemberListView from './MemberListView.vue'
import MemberDetail from './MemberDetail.vue'
import MemberFormDialog from './MemberFormDialog.vue'
import PointsLedgerView from './PointsLedgerView.vue'
import PointsAdjustDialog from './PointsAdjustDialog.vue'
import CouponListView from './CouponListView.vue'
import CouponFormDialog from './CouponFormDialog.vue'
import CampaignListView from './CampaignListView.vue'
import CampaignDetail from './CampaignDetail.vue'
import CampaignFormDialog from './CampaignFormDialog.vue'
import SegmentListView from './SegmentListView.vue'
import SegmentFormDialog from './SegmentFormDialog.vue'
import DrawerShell from '../DrawerShell.vue'
import { CAMPAIGN_CHANNELS, CRM_PERMISSIONS, MEMBER_LEVELS } from '../../constants'
import {
  marketingActionStates,
  memberActionStates,
  missingPermissionNotes
} from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'members' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('crm')

const memberFilters = reactive({ keyword: '', level: 'ALL', status: 'ALL' })
const memberPage = ref(1)
const memberSize = ref(10)
const members = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })

const memberDetail = reactive({ open: false, loading: false, error: '', member: null })
const memberForm = reactive({ open: false, editing: null, submitting: false, error: '' })

const pointsFilters = reactive({ keyword: '', type: 'ALL' })
const pointsPage = ref(1)
const pointsSize = ref(10)
const points = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const pointsForm = reactive({ open: false, member: null, submitting: false, error: '' })
const memberOptions = ref([])

const couponFilters = reactive({ keyword: '', status: 'ALL', type: 'ALL' })
const couponPage = ref(1)
const couponSize = ref(10)
const coupons = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const couponForm = reactive({ open: false, submitting: false, error: '' })

const campaignFilters = reactive({ keyword: '', status: 'ALL', type: 'ALL' })
const campaignPage = ref(1)
const campaignSize = ref(10)
const campaigns = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const campaignDetail = reactive({ open: false, loading: false, error: '', campaign: null })
const campaignForm = reactive({ open: false, submitting: false, error: '' })

const segmentFilters = reactive({ keyword: '', status: 'ALL' })
const segments = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const segmentForm = reactive({ open: false, submitting: false, error: '' })

const createMemberAction = computed(() => memberActionStates(null, { permissionSet: props.permissionSet }).create)
const detailMemberActions = computed(() => memberActionStates(memberDetail.member || {}, { permissionSet: props.permissionSet }))
const marketingActions = computed(() => marketingActionStates({ permissionSet: props.permissionSet }))

const memberPermissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.MEMBER_WRITE
]))
const campaignPermissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.CAMPAIGN_WRITE
]))

function levelText(value) {
  return MEMBER_LEVELS.find(item => item.value === value)?.label || value || ''
}

function channelText(value) {
  return CAMPAIGN_CHANNELS.find(item => item.value === value)?.label || value || ''
}

async function loadMembers() {
  members.loading = true
  members.error = ''
  try {
    const data = await client.value.members({ ...memberFilters, page: memberPage.value, size: memberSize.value })
    members.items = data.items || []
    members.total = data.total || 0
    members.summary = data.summary || null
  } catch (error) {
    members.error = error.message
    members.items = []
  } finally {
    members.loading = false
  }
}

async function loadMemberOptions() {
  try {
    const data = await client.value.members({ page: 1, size: 100 })
    memberOptions.value = data.items || []
  } catch {
    memberOptions.value = []
  }
}

async function loadPoints() {
  points.loading = true
  points.error = ''
  try {
    const data = await client.value.points({ ...pointsFilters, page: pointsPage.value, size: pointsSize.value })
    points.items = data.items || []
    points.total = data.total || 0
    points.summary = data.summary || null
  } catch (error) {
    points.error = error.message
    points.items = []
  } finally {
    points.loading = false
  }
}

async function loadCoupons() {
  coupons.loading = true
  coupons.error = ''
  try {
    const data = await client.value.coupons({ ...couponFilters, page: couponPage.value, size: couponSize.value })
    coupons.items = data.items || []
    coupons.total = data.total || 0
    coupons.summary = data.summary || null
  } catch (error) {
    coupons.error = error.message
    coupons.items = []
  } finally {
    coupons.loading = false
  }
}

async function loadCampaigns() {
  campaigns.loading = true
  campaigns.error = ''
  try {
    const data = await client.value.campaigns({ ...campaignFilters, page: campaignPage.value, size: campaignSize.value })
    campaigns.items = data.items || []
    campaigns.total = data.total || 0
    campaigns.summary = data.summary || null
  } catch (error) {
    campaigns.error = error.message
    campaigns.items = []
  } finally {
    campaigns.loading = false
  }
}

async function loadSegments() {
  segments.loading = true
  segments.error = ''
  try {
    const data = await client.value.segments({ ...segmentFilters })
    segments.items = data.items || []
    segments.total = data.total || 0
    segments.summary = data.summary || null
  } catch (error) {
    segments.error = error.message
    segments.items = []
  } finally {
    segments.loading = false
  }
}

function ensureLoaded(sub) {
  if (sub === 'members' && !members.items.length) {
    loadMembers()
  } else if (sub === 'points' && !points.items.length) {
    loadPoints()
  } else if (sub === 'coupons' && !coupons.items.length) {
    loadCoupons()
  } else if (sub === 'campaigns' && !campaigns.items.length) {
    loadCampaigns()
  } else if (sub === 'segments' && !segments.items.length) {
    loadSegments()
  }
}

async function openMember(item) {
  memberDetail.open = true
  memberDetail.loading = true
  memberDetail.error = ''
  memberDetail.member = item
  try {
    const detail = await client.value.member(item.id)
    if (client.value.mock) {
      memberDetail.member = detail
    } else {
      // 契约将积分台账、会员优惠券拆为独立子资源，详情并行聚合
      const [ledger, couponPage] = await Promise.all([
        client.value.memberPointsLedger(item.id).catch(() => []),
        client.value.coupons({ memberId: item.id, page: 1, size: 50 }).catch(() => null)
      ])
      memberDetail.member = {
        ...detail,
        pointsLedger: ledger,
        coupons: couponPage?.items || []
      }
    }
  } catch (error) {
    memberDetail.error = error.message
  } finally {
    memberDetail.loading = false
  }
}

function openCreateMember() {
  memberForm.editing = null
  memberForm.error = ''
  memberForm.open = true
}

function openEditMember() {
  memberForm.editing = memberDetail.member
  memberForm.error = ''
  memberForm.open = true
}

async function submitMember(body) {
  memberForm.submitting = true
  memberForm.error = ''
  try {
    if (memberForm.editing) {
      const updated = await client.value.updateMember(memberForm.editing.id, body)
      memberForm.open = false
      showToast(`会员 ${updated.name} 资料已更新`)
      if (memberDetail.member?.id === updated.id) {
        memberDetail.member = await client.value.member(updated.id)
      }
    } else {
      const created = await client.value.createMember(body)
      memberForm.open = false
      showToast(`会员 ${created.name} 已创建`)
      await openMember(created)
    }
    await loadMembers()
  } catch (error) {
    memberForm.error = error.message
  } finally {
    memberForm.submitting = false
  }
}

function openPoints(member = null) {
  pointsForm.member = member
  pointsForm.error = ''
  pointsForm.open = true
  if (!member) {
    loadMemberOptions()
  }
}

async function submitPoints({ memberId, ...body }) {
  pointsForm.submitting = true
  pointsForm.error = ''
  try {
    const result = await client.value.adjustMemberPoints(memberId, body)
    pointsForm.open = false
    showToast(`积分已调整，最新余额 ${Number(result.member?.points || 0).toLocaleString()}`)
    if (memberDetail.member?.id === memberId) {
      memberDetail.member = await client.value.member(memberId)
    }
    await Promise.all([loadPoints(), loadMembers()])
  } catch (error) {
    pointsForm.error = error.message
  } finally {
    pointsForm.submitting = false
  }
}

function openCoupon() {
  couponForm.error = ''
  couponForm.open = true
}

async function submitCoupon(body) {
  couponForm.submitting = true
  couponForm.error = ''
  try {
    const created = await client.value.createCoupon(body)
    couponForm.open = false
    showToast(`优惠券 ${created.code} 已创建`)
    await loadCoupons()
  } catch (error) {
    couponForm.error = error.message
  } finally {
    couponForm.submitting = false
  }
}

async function openCampaign(item) {
  campaignDetail.open = true
  campaignDetail.loading = true
  campaignDetail.error = ''
  campaignDetail.campaign = item
  try {
    const detail = await client.value.campaign(item.id)
    if (client.value.mock) {
      campaignDetail.campaign = detail
    } else {
      // 契约将活动成员、ROI 拆为独立子资源，详情并行聚合
      const [members, roi] = await Promise.all([
        client.value.campaignMembers(item.id).catch(() => []),
        client.value.campaignRoi(item.id).catch(() => null)
      ])
      campaignDetail.campaign = { ...detail, members, metrics: roi || detail.metrics }
    }
  } catch (error) {
    campaignDetail.error = error.message
  } finally {
    campaignDetail.loading = false
  }
  if (!memberOptions.value.length) {
    loadMemberOptions()
  }
}

async function refreshCampaign() {
  if (campaignDetail.campaign) {
    await openCampaign(campaignDetail.campaign)
  }
  await loadCampaigns()
}

async function addCampaignMember(memberId) {
  try {
    await client.value.addCampaignMember(campaignDetail.campaign.id, { memberId })
    showToast('会员已加入活动')
    await refreshCampaign()
  } catch (error) {
    showToast(`加入活动失败：${error.message}`)
  }
}

async function recordCampaignMetric(body) {
  try {
    await client.value.recordCampaignMetric(campaignDetail.campaign.id, body)
    showToast('活动指标已登记，ROI 已刷新')
    await refreshCampaign()
  } catch (error) {
    showToast(`指标登记失败：${error.message}`)
  }
}

function openCampaignForm() {
  campaignForm.error = ''
  campaignForm.open = true
  if (!segments.items.length) {
    loadSegments()
  }
}

async function submitCampaign(body) {
  campaignForm.submitting = true
  campaignForm.error = ''
  try {
    const created = await client.value.createCampaign(body)
    campaignForm.open = false
    showToast(`营销活动 ${created.name} 已创建（草稿）`)
    await loadCampaigns()
    await openCampaign(created)
  } catch (error) {
    campaignForm.error = error.message
  } finally {
    campaignForm.submitting = false
  }
}

async function changeCampaignStatus(status) {
  try {
    campaignDetail.campaign = await client.value.updateCampaignStatus(campaignDetail.campaign.id, status)
    const label = { LAUNCHED: '已启动', COMPLETED: '已完成', CANCELLED: '已取消' }[status] || '已更新'
    showToast(`营销活动${label}`)
    await loadCampaigns()
  } catch (error) {
    showToast(`状态更新失败：${error.message}`)
  }
}

function openSegmentForm() {
  segmentForm.error = ''
  segmentForm.open = true
}

async function submitSegment(body) {
  segmentForm.submitting = true
  segmentForm.error = ''
  try {
    const created = await client.value.createSegment(body)
    segmentForm.open = false
    showToast(`客群 ${created.name} 已创建`)
    await loadSegments()
  } catch (error) {
    segmentForm.error = error.message
  } finally {
    segmentForm.submitting = false
  }
}

function memberSearch(values) {
  Object.assign(memberFilters, values)
  memberPage.value = 1
  loadMembers()
}

function memberReset() {
  Object.assign(memberFilters, { keyword: '', level: 'ALL', status: 'ALL' })
  memberPage.value = 1
  loadMembers()
}

function memberPageChange(value) {
  memberPage.value = value
  loadMembers()
}

function memberSizeChange(value) {
  memberSize.value = value
  memberPage.value = 1
  loadMembers()
}

function pointsSearch(values) {
  Object.assign(pointsFilters, values)
  pointsPage.value = 1
  loadPoints()
}

function pointsReset() {
  Object.assign(pointsFilters, { keyword: '', type: 'ALL' })
  pointsPage.value = 1
  loadPoints()
}

function pointsPageChange(value) {
  pointsPage.value = value
  loadPoints()
}

function pointsSizeChange(value) {
  pointsSize.value = value
  pointsPage.value = 1
  loadPoints()
}

function couponSearch(values) {
  Object.assign(couponFilters, values)
  couponPage.value = 1
  loadCoupons()
}

function couponReset() {
  Object.assign(couponFilters, { keyword: '', status: 'ALL', type: 'ALL' })
  couponPage.value = 1
  loadCoupons()
}

function couponPageChange(value) {
  couponPage.value = value
  loadCoupons()
}

function couponSizeChange(value) {
  couponSize.value = value
  couponPage.value = 1
  loadCoupons()
}

function campaignSearch(values) {
  Object.assign(campaignFilters, values)
  campaignPage.value = 1
  loadCampaigns()
}

function campaignReset() {
  Object.assign(campaignFilters, { keyword: '', status: 'ALL', type: 'ALL' })
  campaignPage.value = 1
  loadCampaigns()
}

function campaignPageChange(value) {
  campaignPage.value = value
  loadCampaigns()
}

function campaignSizeChange(value) {
  campaignSize.value = value
  campaignPage.value = 1
  loadCampaigns()
}

function segmentSearch(values) {
  Object.assign(segmentFilters, values)
  loadSegments()
}

function segmentReset() {
  Object.assign(segmentFilters, { keyword: '', status: 'ALL' })
  loadSegments()
}

watch(() => props.sub, value => ensureLoaded(value))
onMounted(() => ensureLoaded(props.sub))
</script>

<template>
  <div>
    <MemberListView
      v-if="sub === 'members'"
      :items="members.items"
      :total="members.total"
      :page="memberPage"
      :size="memberSize"
      :loading="members.loading"
      :error="members.error"
      :filters="memberFilters"
      :summary="members.summary"
      :actions="{ create: createMemberAction }"
      :permission-notes="memberPermissionNotes"
      @search="memberSearch"
      @reset="memberReset"
      @page-change="memberPageChange"
      @size-change="memberSizeChange"
      @view="openMember"
      @create="openCreateMember"
      @retry="loadMembers"
    />

    <PointsLedgerView
      v-else-if="sub === 'points'"
      :items="points.items"
      :total="points.total"
      :page="pointsPage"
      :size="pointsSize"
      :loading="points.loading"
      :error="points.error"
      :filters="pointsFilters"
      :summary="points.summary"
      :actions="{ points: detailMemberActions.points }"
      :permission-notes="memberPermissionNotes"
      @search="pointsSearch"
      @reset="pointsReset"
      @page-change="pointsPageChange"
      @size-change="pointsSizeChange"
      @adjust="openPoints()"
      @retry="loadPoints"
    />

    <CouponListView
      v-else-if="sub === 'coupons'"
      :items="coupons.items"
      :total="coupons.total"
      :page="couponPage"
      :size="couponSize"
      :loading="coupons.loading"
      :error="coupons.error"
      :filters="couponFilters"
      :summary="coupons.summary"
      :actions="marketingActions"
      :permission-notes="campaignPermissionNotes"
      @search="couponSearch"
      @reset="couponReset"
      @page-change="couponPageChange"
      @size-change="couponSizeChange"
      @create="openCoupon"
      @retry="loadCoupons"
    />

    <CampaignListView
      v-else-if="sub === 'campaigns'"
      :items="campaigns.items"
      :total="campaigns.total"
      :page="campaignPage"
      :size="campaignSize"
      :loading="campaigns.loading"
      :error="campaigns.error"
      :filters="campaignFilters"
      :summary="campaigns.summary"
      :actions="marketingActions"
      :permission-notes="campaignPermissionNotes"
      @search="campaignSearch"
      @reset="campaignReset"
      @page-change="campaignPageChange"
      @size-change="campaignSizeChange"
      @view="openCampaign"
      @create="openCampaignForm"
      @retry="loadCampaigns"
    />

    <SegmentListView
      v-else
      :items="segments.items"
      :total="segments.total"
      :loading="segments.loading"
      :error="segments.error"
      :filters="segmentFilters"
      :summary="segments.summary"
      :actions="marketingActions"
      :permission-notes="campaignPermissionNotes"
      @search="segmentSearch"
      @reset="segmentReset"
      @create="openSegmentForm"
      @retry="loadSegments"
    />

    <DrawerShell
      v-if="memberDetail.open"
      :title="memberDetail.member?.name || '会员档案'"
      :subtitle="`${memberDetail.member?.no || ''} · ${levelText(memberDetail.member?.level)}`"
      wide
      @close="memberDetail.open = false"
    >
      <MemberDetail
        :member="memberDetail.member"
        :loading="memberDetail.loading"
        :error="memberDetail.error"
        :actions="detailMemberActions"
        @retry="memberDetail.member && openMember(memberDetail.member)"
        @edit="openEditMember"
        @points="openPoints(memberDetail.member)"
      />
    </DrawerShell>

    <DrawerShell
      v-if="campaignDetail.open"
      :title="campaignDetail.campaign?.name || '营销活动'"
      :subtitle="`${campaignDetail.campaign?.no || ''} · ${channelText(campaignDetail.campaign?.channel)}`"
      wide
      @close="campaignDetail.open = false"
    >
      <CampaignDetail
        :campaign="campaignDetail.campaign"
        :loading="campaignDetail.loading"
        :error="campaignDetail.error"
        :actions="marketingActions"
        :member-options="memberOptions"
        @retry="campaignDetail.campaign && openCampaign(campaignDetail.campaign)"
        @status-change="changeCampaignStatus"
        @add-member="addCampaignMember"
        @record-metric="recordCampaignMetric"
      />
    </DrawerShell>

    <MemberFormDialog
      v-if="memberForm.open"
      :member="memberForm.editing"
      :submitting="memberForm.submitting"
      :error="memberForm.error"
      @close="memberForm.open = false"
      @submit="submitMember"
    />

    <PointsAdjustDialog
      v-if="pointsForm.open"
      :member="pointsForm.member"
      :members="memberOptions"
      :submitting="pointsForm.submitting"
      :error="pointsForm.error"
      @close="pointsForm.open = false"
      @submit="submitPoints"
    />

    <CouponFormDialog
      v-if="couponForm.open"
      :submitting="couponForm.submitting"
      :error="couponForm.error"
      @close="couponForm.open = false"
      @submit="submitCoupon"
    />

    <CampaignFormDialog
      v-if="campaignForm.open"
      :segments="segments.items"
      :submitting="campaignForm.submitting"
      :error="campaignForm.error"
      @close="campaignForm.open = false"
      @submit="submitCampaign"
    />

    <SegmentFormDialog
      v-if="segmentForm.open"
      :submitting="segmentForm.submitting"
      :error="segmentForm.error"
      @close="segmentForm.open = false"
      @submit="submitSegment"
    />
  </div>
</template>
