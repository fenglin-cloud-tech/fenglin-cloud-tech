<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import RequisitionDetail from './RequisitionDetail.vue'
import RequisitionForm from './RequisitionForm.vue'
import { PAGE_SIZE, REQUISITION_STATUSES } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  departments: { type: Array, default: () => [] },
  positions: { type: Array, default: () => [] }
})

const emit = defineEmits(['changed', 'open-candidate'])

const list = reactive({ items: [], total: 0, page: 1, size: PAGE_SIZE, loading: true, error: '', summary: {} })
const filters = reactive({ keyword: '', status: 'ALL', departmentId: '' })
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')
const selectedId = ref('')
const formOpen = ref(false)
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.items.length > 0)

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load(page = list.page) {
  list.loading = true
  list.error = ''
  try {
    const data = await props.client.requisitions({
      keyword: filters.keyword,
      status: filters.status,
      departmentId: filters.departmentId,
      page,
      size: list.size
    })
    list.items = data?.items || []
    list.total = data?.total || 0
    list.page = data?.page || page
    list.summary = data?.summary || {}
  } catch (e) {
    list.error = e.message || '招聘需求加载失败'
  } finally {
    list.loading = false
  }
}

function search() {
  load(1)
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  filters.departmentId = ''
  load(1)
}

async function openDetail(id) {
  selectedId.value = id
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await props.client.requisition(id)
  } catch (e) {
    detail.value = null
    detailError.value = e.message || '招聘需求详情加载失败'
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  selectedId.value = ''
  detail.value = null
}

async function changeStatus(status) {
  if (!props.canWrite || !detail.value?.requisition?.id) {
    return
  }
  try {
    await props.client.updateRequisition(detail.value.requisition.id, { status })
    showToast(`招聘需求已${status === 'CLOSED' ? '关闭' : status === 'PAUSED' ? '暂停' : '开启'}`)
    await Promise.all([load(list.page), openDetail(selectedId.value)])
    emit('changed')
  } catch (e) {
    showToast(e.message || '状态更新失败')
  }
}

async function submitForm(payload) {
  return props.client.createRequisition(payload)
}

async function onCreated(item) {
  formOpen.value = false
  showToast(`招聘需求「${item?.title || ''}」已创建`)
  await load(1)
  emit('changed')
}

onMounted(() => load(1))

onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-requisitions">
    <section class="hcm-kpi-row">
      <div class="hcm-kpi">
        <span>在招需求</span>
        <b>{{ list.summary.open || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>暂停中</span>
        <b>{{ list.summary.paused || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>计划招聘</span>
        <b>{{ list.summary.headcount || 0 }} 人</b>
      </div>
      <div class="hcm-kpi">
        <span>在途候选人</span>
        <b>{{ list.summary.inPipeline || 0 }} 人</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="hcm-filter-grid recruit-filter">
        <label class="hcm-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="需求编号 / 岗位 / 部门" aria-label="搜索招聘需求" />
        </label>
        <label class="hcm-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按需求状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in REQUISITION_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>用人部门</span>
          <select v-model="filters.departmentId" aria-label="按用人部门筛选">
            <option value="">全部部门</option>
            <option v-for="item in departments" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
        <div class="hcm-filter-actions">
          <button class="hcm-btn" type="button" @click="search">查询</button>
          <button class="hcm-btn ghost" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="hcm-toolbar-right" style="margin-top: 12px;">
        <button class="hcm-btn primary" type="button" :disabled="!canWrite" :title="canWrite ? '' : '缺少 hcm:recruit:write 权限'" @click="formOpen = true">
          新建招聘需求
        </button>
      </div>
      <p v-if="!canWrite" class="hcm-perm-hint">新建与状态调整已禁用：缺少 <code>hcm:recruit:write</code> 权限。</p>
    </section>

    <section class="hcm-card hcm-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载招聘需求…" />
      <StatusState v-else-if="list.error" state="error" title="招聘需求加载失败" :description="list.error" @retry="load(list.page)" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="暂无招聘需求"
        description="调整筛选条件，或新建一条招聘需求后开始收简历。"
      >
        <template #action>
          <button class="hcm-btn" type="button" :disabled="!canWrite" @click="formOpen = true">新建招聘需求</button>
        </template>
      </StatusState>

      <template v-else>
        <div class="hcm-table-wrap">
          <table class="hcm-table recruit-table">
            <thead>
              <tr>
                <th>需求编号</th>
                <th>招聘岗位</th>
                <th>用人部门</th>
                <th class="right">招聘进度</th>
                <th>优先级</th>
                <th>状态</th>
                <th>负责人</th>
                <th>目标完成</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in list.items" :key="item.id">
                <td>
                  <span class="hcm-cell-main">{{ item.code }}</span>
                  <span class="hcm-cell-sub hcm-muted">{{ item.channel }}</span>
                </td>
                <td>
                  <span class="hcm-cell-main">{{ item.title }}</span>
                  <span class="hcm-cell-sub hcm-muted">{{ item.location }} · {{ item.salaryRange }}</span>
                </td>
                <td>{{ item.departmentName }}</td>
                <td class="right">
                  <b>{{ item.hired }}/{{ item.headcount }}</b>
                  <span class="hcm-cell-sub hcm-muted">在途 {{ item.inPipeline }}</span>
                </td>
                <td><span class="hcm-badge" :class="`tone-${item.priority === 'HIGH' ? 'warn' : 'gray'}`">{{ item.priority === 'HIGH' ? '高' : item.priority === 'MEDIUM' ? '中' : '低' }}</span></td>
                <td>
                  <span class="hcm-badge" :class="`tone-${item.status === 'OPEN' ? 'ok' : item.status === 'PAUSED' ? 'warn' : 'gray'}`">
                    {{ item.status === 'OPEN' ? '招聘中' : item.status === 'PAUSED' ? '已暂停' : item.status === 'CLOSED' ? '已关闭' : '草稿' }}
                  </span>
                </td>
                <td>{{ item.owner }}</td>
                <td>{{ item.targetDate }}</td>
                <td class="right">
                  <button class="hcm-btn small ghost" type="button" @click="openDetail(item.id)">查看详情</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="hcm-pagination">
          <span class="hcm-muted">共 {{ list.total }} 条 · 第 {{ list.page }} 页</span>
          <div class="hcm-page-buttons">
            <button class="hcm-btn small" type="button" :disabled="list.page <= 1" @click="load(list.page - 1)">上一页</button>
            <button
              class="hcm-btn small"
              type="button"
              :disabled="list.page * list.size >= list.total"
              @click="load(list.page + 1)"
            >
              下一页
            </button>
          </div>
        </div>
      </template>
    </section>

    <RequisitionDetail
      v-if="selectedId"
      :detail="detail"
      :loading="detailLoading"
      :error="detailError"
      :can-write="canWrite"
      :can-approve="canApprove"
      @close="closeDetail"
      @retry="openDetail(selectedId)"
      @status-change="changeStatus"
      @open-candidate="emit('open-candidate', $event)"
    />

    <RequisitionForm
      v-if="formOpen"
      :departments="departments"
      :positions="positions"
      :submit-handler="submitForm"
      @close="formOpen = false"
      @created="onCreated"
    />

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
