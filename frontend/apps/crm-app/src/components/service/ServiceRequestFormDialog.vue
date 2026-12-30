<script setup>
import { computed, reactive } from 'vue'
import { SERVICE_ISSUE_TYPES, SERVICE_PRIORITIES, SERVICE_SOURCES } from '../../constants'

const props = defineProps({
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' },
  accounts: { type: Array, default: () => [] },
  contracts: { type: Array, default: () => [] }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  accountId: '',
  accountName: '',
  contactName: '',
  contactPhone: '',
  product: '丰麟云枢 · 企业综合管理操作系统',
  serialNo: '',
  contractId: '',
  issueType: 'INCIDENT',
  priority: 'P3',
  source: 'PHONE',
  description: '',
  owner: ''
})

const accountOptions = computed(() => props.accounts || [])

function pickAccount() {
  const account = accountOptions.value.find(item => item.id === form.accountId)
  form.accountName = account?.name || ''
  const contact = (account?.contacts || []).find(item => item.primary) || (account?.contacts || [])[0]
  form.contactName = contact?.name || ''
  form.contactPhone = contact?.phone || ''
}

function submit() {
  if (!form.accountName.trim() || !form.product.trim() || !form.description.trim()) {
    return
  }
  emit('submit', { ...form })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(680px, 96vw);" role="dialog" aria-modal="true" aria-label="受理服务请求">
      <header class="crm-drawer-head">
        <div>
          <h2>受理服务请求</h2>
          <p class="crm-drawer-sub">登记客户报障、咨询或安装需求，按优先级生成 SLA 计时</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">客户 *</span>
            <select v-model="form.accountId" class="crm-select" aria-label="客户" @change="pickAccount">
              <option value="">手工填写客户名称</option>
              <option v-for="item in accountOptions" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">客户名称 *</span>
            <input v-model="form.accountName" class="crm-input" aria-label="客户名称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">联系人</span>
            <input v-model="form.contactName" class="crm-input" aria-label="联系人" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">联系电话</span>
            <input v-model="form.contactPhone" class="crm-input" aria-label="联系电话" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">产品 / 模块 *</span>
            <input v-model="form.product" class="crm-input" aria-label="产品模块" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">设备序列号</span>
            <input v-model="form.serialNo" class="crm-input" aria-label="设备序列号" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">服务合同</span>
            <select v-model="form.contractId" class="crm-select" aria-label="服务合同">
              <option value="">无合同（按次服务）</option>
              <option v-for="item in contracts" :key="item.id" :value="item.id">{{ item.no }} · {{ item.name }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">问题类型</span>
            <select v-model="form.issueType" class="crm-select" aria-label="问题类型">
              <option v-for="item in SERVICE_ISSUE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">优先级</span>
            <select v-model="form.priority" class="crm-select" aria-label="优先级">
              <option v-for="item in SERVICE_PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">受理来源</span>
            <select v-model="form.source" class="crm-select" aria-label="受理来源">
              <option v-for="item in SERVICE_SOURCES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">服务负责人</span>
            <input v-model="form.owner" class="crm-input" aria-label="服务负责人" placeholder="默认当前用户" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">问题描述 *</span>
            <textarea v-model="form.description" class="crm-textarea" rows="3" aria-label="问题描述"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">
          优先级决定 SLA：P1 响应 30 分钟 / 解决 4 小时，P2 2 小时 / 8 小时，P3 4 小时 / 24 小时，P4 8 小时 / 48 小时。
        </p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.accountName.trim() || !form.product.trim() || !form.description.trim()"
          @click="submit"
        >
          {{ submitting ? '提交中…' : '受理并生成工单' }}
        </button>
      </footer>
    </div>
  </div>
</template>
