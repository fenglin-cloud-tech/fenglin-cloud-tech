<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { CERTIFICATE_STATUSES, certificateStatusMeta, expiryText } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canManage: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const filters = reactive({ status: 'ALL', keyword: '', expiring: false })
const busyId = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)
const reminderCount = computed(() => (data.summary.expiring || 0) + (data.summary.expired || 0))

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.trainingCertificates({
      status: filters.status,
      keyword: filters.keyword,
      expiring: filters.expiring ? '1' : ''
    })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '证书与到期提醒加载失败'
  } finally {
    data.loading = false
  }
}

async function renew(item) {
  if (!props.canManage || busyId.value) {
    return
  }
  busyId.value = item.id
  try {
    await props.client.renewTrainingCertificate(item.id, {})
    flash(`「${item.employeeName}」的「${item.certificateName}」已续期一年`)
    emit('changed', '证书已续期')
    await load()
  } catch (e) {
    flash(e.message || '证书续期失败')
  } finally {
    busyId.value = ''
  }
}

async function remind(item) {
  if (!props.canManage || busyId.value) {
    return
  }
  busyId.value = item.id
  try {
    await props.client.remindTrainingCertificate(item.id, {})
    flash(`已向「${item.employeeName}」发送「${item.certificateName}」到期提醒`)
    emit('changed', '到期提醒已发送')
    await load()
  } catch (e) {
    flash(e.message || '提醒发送失败')
  } finally {
    busyId.value = ''
  }
}

function reset() {
  filters.status = 'ALL'
  filters.keyword = ''
  filters.expiring = false
  load()
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training-certificates">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>证书总数</span>
        <b>{{ data.summary.total || data.items.length }}</b>
      </div>
      <div class="hcm-kpi">
        <span>有效</span>
        <b>{{ data.summary.valid || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>即将到期</span>
        <b>{{ data.summary.expiring || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已过期</span>
        <b>{{ data.summary.expired || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>待处理提醒</span>
        <b>{{ reminderCount }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>证书状态</span>
          <select v-model="filters.status" aria-label="按证书状态筛选" @change="load">
            <option value="ALL">全部状态</option>
            <option v-for="item in CERTIFICATE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="员工 / 证书 / 编号" aria-label="搜索证书" @keyup.enter="load" />
        </label>
        <label class="hcm-checkbox hcm-training-checkbox">
          <input v-model="filters.expiring" type="checkbox" @change="load" />
          <span>只看到期提醒</span>
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <button class="hcm-btn small ghost" type="button" @click="reset">重置</button>
        <button class="hcm-btn small" type="button" @click="load">查询</button>
      </div>
    </section>
    <p v-if="!canManage" class="hcm-perm-hint">证书续期与到期提醒已禁用：缺少 <code>hcm:training:publish</code> 权限。</p>

    <StatusState v-if="data.loading" state="loading" title="正在加载证书…" />
    <StatusState v-else-if="data.error" state="error" title="证书加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无证书" description="完成必修课程与考试后自动发放证书，并可设置到期提醒。" />

    <section v-else class="hcm-card hcm-table-wrap">
      <table class="hcm-table">
        <thead>
          <tr>
            <th>持证人</th>
            <th>证书</th>
            <th>发证机构</th>
            <th>发证日期</th>
            <th>到期日期</th>
            <th>剩余期限</th>
            <th>状态</th>
            <th>最近提醒</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in data.items" :key="item.id">
            <td>
              <p class="hcm-cell-main">{{ item.employeeName }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ item.departmentName }}</p>
            </td>
            <td>
              <p class="hcm-cell-main">{{ item.certificateName }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ item.certificateNo }} · {{ item.courseTitle }}</p>
            </td>
            <td>{{ item.issuer }}</td>
            <td>{{ item.issuedAt }}</td>
            <td>{{ item.expireAt }}</td>
            <td>
              <span :class="{ 'hcm-training-danger': item.status === 'EXPIRED' }">{{ expiryText(item.expireAt) }}</span>
            </td>
            <td>
              <span class="hcm-badge" :class="`tone-${certificateStatusMeta(item.status).tone}`">
                {{ certificateStatusMeta(item.status).label }}
              </span>
            </td>
            <td class="hcm-muted hcm-cell-sub">{{ item.remindedAt || '未提醒' }}</td>
            <td>
              <div class="hcm-actions">
                <button
                  class="hcm-btn small ghost"
                  type="button"
                  :disabled="!canManage || busyId === item.id || item.status === 'REVOKED'"
                  :title="canManage ? '' : '缺少 hcm:training:publish 权限'"
                  @click="renew(item)"
                >
                  续期
                </button>
                <button
                  class="hcm-btn small ghost"
                  type="button"
                  :disabled="!canManage || busyId === item.id || item.status === 'VALID'"
                  :title="canManage ? '' : '缺少 hcm:training:publish 权限'"
                  @click="remind(item)"
                >
                  提醒
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
