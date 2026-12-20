<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { AR_COLLECTION_LEVELS, AR_COLLECTION_STATUSES, arCollectionLevelMeta, arCollectionStatusMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = reactive({ items: [], summary: {}, loading: true, error: '' })
const filters = reactive({ level: 'ALL', status: 'ALL' })
const remindTarget = ref(null)
const remindForm = reactive({ channel: '电话', note: '', promiseDate: '', status: 'PROMISED' })
const reminding = ref(false)
const remindError = ref('')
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

async function load() {
  list.loading = true
  list.error = ''
  try {
    const data = await props.client.arCollections({ ...filters })
    list.items = data?.items || []
    list.summary = data?.summary || {}
  } catch (e) {
    list.error = e.message || '催收提醒加载失败'
  } finally {
    list.loading = false
  }
}

function search() {
  load()
}

function reset() {
  filters.level = 'ALL'
  filters.status = 'ALL'
  load()
}

function openRemind(item) {
  if (!props.canWrite) {
    showToast('登记催收记录需要 fin:ar:write 权限')
    return
  }
  remindTarget.value = item
  remindError.value = ''
  remindForm.channel = '电话'
  remindForm.note = ''
  remindForm.promiseDate = item.promiseDate || ''
  remindForm.status = item.status === 'ESCALATED' ? 'ESCALATED' : 'PROMISED'
}

async function submitRemind() {
  reminding.value = true
  remindError.value = ''
  try {
    await props.client.remindArCollection(remindTarget.value.id, { ...remindForm })
    showToast(`已登记对「${remindTarget.value.customerName}」的催收记录`)
    remindTarget.value = null
    await load()
    emit('changed')
  } catch (e) {
    remindError.value = e.message || '催收记录登记失败'
  } finally {
    reminding.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-collection">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>催收级别</span>
          <select v-model="filters.level" aria-label="按催收级别筛选">
            <option value="ALL">全部级别</option>
            <option v-for="item in AR_COLLECTION_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>跟进状态</span>
          <select v-model="filters.status" aria-label="按跟进状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in AR_COLLECTION_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          待跟进 <b>{{ list.summary.open || 0 }}</b> 笔 · 已承诺回款 <b>{{ list.summary.promised || 0 }}</b> 笔 · 已升级 <b class="fin-danger-text">{{ list.summary.escalated || 0 }}</b> 笔 · 涉及金额 <b>{{ money(list.summary.amount) }}</b>
        </div>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">登记催收记录已禁用：缺少 <code>fin:ar:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载催收提醒…" />
      <StatusState v-else-if="list.error" state="error" title="催收提醒加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="暂无催收提醒"
        description="当前没有逾期发票，或筛选条件下没有匹配记录。"
      />

      <template v-else>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>客户</th>
                <th>发票号</th>
                <th>到期日</th>
                <th class="right">逾期天数</th>
                <th class="right">未收金额</th>
                <th>催收级别</th>
                <th>跟进状态</th>
                <th>最近联系</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in list.items" :key="item.id">
                <td>
                  <span class="fin-cell-main">{{ item.customerName }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.owner }}</span>
                </td>
                <td>{{ item.invoiceNo }}</td>
                <td>{{ item.dueDate }}</td>
                <td class="right fin-num fin-danger-text">{{ item.overdueDays }}</td>
                <td class="right fin-num">{{ money(item.outstanding) }}</td>
                <td><StatusBadge :label="arCollectionLevelMeta(item.level).label" :tone="arCollectionLevelMeta(item.level).tone" /></td>
                <td>
                  <StatusBadge :label="arCollectionStatusMeta(item.status).label" :tone="arCollectionStatusMeta(item.status).tone" outline />
                  <span v-if="item.promiseDate" class="fin-cell-sub fin-muted">承诺 {{ item.promiseDate }}</span>
                </td>
                <td class="fin-muted">{{ item.lastContact || '—' }}</td>
                <td class="right">
                  <button
                    class="fin-btn small"
                    type="button"
                    :disabled="!canWrite"
                    :title="canWrite ? '' : '缺少 fin:ar:write 权限'"
                    @click="openRemind(item)"
                  >
                    登记催收
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
    </section>

    <div v-if="remindTarget" class="fin-mask" @click.self="remindTarget = null">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="登记催收记录">
        <div class="fin-modal-head">
          <div>
            <h3>登记催收记录</h3>
            <p class="fin-muted fin-modal-sub">
              {{ remindTarget.customerName }} · {{ remindTarget.invoiceNo }} · 逾期 {{ remindTarget.overdueDays }} 天
            </p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="remindTarget = null">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field">
              <span>沟通方式</span>
              <select v-model="remindForm.channel">
                <option value="电话">电话</option>
                <option value="邮件">邮件</option>
                <option value="微信">微信</option>
                <option value="上门">上门</option>
              </select>
            </label>
            <label class="fin-field">
              <span>跟进状态</span>
              <select v-model="remindForm.status">
                <option value="OPEN">待跟进</option>
                <option value="PROMISED">已承诺回款</option>
                <option value="ESCALATED">已升级</option>
                <option value="CLOSED">已关闭</option>
              </select>
            </label>
            <label class="fin-field">
              <span>承诺回款日期</span>
              <input v-model="remindForm.promiseDate" type="date" />
            </label>
            <label class="fin-field fin-field-wide">
              <span>跟进记录</span>
              <textarea v-model="remindForm.note" rows="3" placeholder="记录客户反馈、承诺付款安排等"></textarea>
            </label>
          </div>
          <p v-if="remindError" class="fin-form-error">{{ remindError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="remindTarget = null">取消</button>
          <button class="fin-btn primary" type="button" :disabled="reminding" @click="submitRemind">
            {{ reminding ? '保存中…' : '保存催收记录' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
