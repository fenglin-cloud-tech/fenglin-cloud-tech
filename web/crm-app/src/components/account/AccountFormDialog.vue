<script setup>
import { reactive } from 'vue'
import { ACCOUNT_LEVELS, ACCOUNT_STATUSES, INDUSTRIES } from '../../constants'

const props = defineProps({
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' },
  owners: { type: Array, default: () => [] }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: '',
  shortName: '',
  industry: 'IT',
  level: 'C',
  status: 'POTENTIAL',
  owner: props.owners[0] || '',
  region: '',
  phone: '',
  email: '',
  website: '',
  address: '',
  taxNo: '',
  creditLimit: 0,
  annualRevenue: 0,
  source: '手工创建',
  tagsText: '',
  remark: '',
  contactName: '',
  contactTitle: '',
  contactPhone: '',
  contactEmail: ''
})

function submit() {
  if (!form.name.trim()) {
    return
  }
  const body = {
    name: form.name,
    shortName: form.shortName,
    industry: form.industry,
    level: form.level,
    status: form.status,
    owner: form.owner,
    region: form.region,
    phone: form.phone,
    email: form.email,
    website: form.website,
    address: form.address,
    taxNo: form.taxNo,
    creditLimit: Number(form.creditLimit || 0),
    annualRevenue: Number(form.annualRevenue || 0),
    source: form.source,
    tags: form.tagsText.split(/[,，]/).map(item => item.trim()).filter(Boolean),
    remark: form.remark,
    contacts: form.contactName.trim()
      ? [{ name: form.contactName, title: form.contactTitle, phone: form.contactPhone, email: form.contactEmail, primary: true }]
      : []
  }
  emit('submit', body)
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" role="dialog" aria-modal="true" aria-label="新建客户">
      <header class="crm-drawer-head">
        <div>
          <h2>新建客户</h2>
          <p class="crm-drawer-sub">客户编码由后端按租户序列生成；同名客户将被拒绝。</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">客户名称 *</span>
            <input v-model="form.name" class="crm-input" placeholder="与营业执照一致的全称" aria-label="客户名称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">客户简称</span>
            <input v-model="form.shortName" class="crm-input" aria-label="客户简称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">所属行业</span>
            <select v-model="form.industry" class="crm-select" aria-label="所属行业">
              <option v-for="item in INDUSTRIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">客户等级</span>
            <select v-model="form.level" class="crm-select" aria-label="客户等级">
              <option v-for="item in ACCOUNT_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">客户状态</span>
            <select v-model="form.status" class="crm-select" aria-label="客户状态">
              <option v-for="item in ACCOUNT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">负责人</span>
            <input v-model="form.owner" class="crm-input" aria-label="负责人" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">区域</span>
            <input v-model="form.region" class="crm-input" placeholder="如：华东 · 上海" aria-label="区域" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">联系电话</span>
            <input v-model="form.phone" class="crm-input" aria-label="联系电话" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">邮箱</span>
            <input v-model="form.email" class="crm-input" type="email" aria-label="邮箱" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">官网</span>
            <input v-model="form.website" class="crm-input" aria-label="官网" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">税号</span>
            <input v-model="form.taxNo" class="crm-input" aria-label="税号" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">信用额度（元）</span>
            <input v-model.number="form.creditLimit" class="crm-input" type="number" min="0" aria-label="信用额度" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">年营业额（元）</span>
            <input v-model.number="form.annualRevenue" class="crm-input" type="number" min="0" aria-label="年营业额" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">地址</span>
            <input v-model="form.address" class="crm-input" aria-label="地址" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">标签（逗号分隔）</span>
            <input v-model="form.tagsText" class="crm-input" placeholder="战略客户, 上市公司" aria-label="标签" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">备注</span>
            <textarea v-model="form.remark" class="crm-textarea" aria-label="备注"></textarea>
          </label>
        </div>

        <div class="crm-card" style="margin-top: 16px; padding: 13px; box-shadow: none;">
          <div class="crm-card-title" style="margin-bottom: 10px;">首要联系人（可选）</div>
          <div class="crm-form-grid">
            <label class="crm-field">
              <span class="crm-field-label">姓名</span>
              <input v-model="form.contactName" class="crm-input" aria-label="首要联系人姓名" />
            </label>
            <label class="crm-field">
              <span class="crm-field-label">职位</span>
              <input v-model="form.contactTitle" class="crm-input" aria-label="首要联系人职位" />
            </label>
            <label class="crm-field">
              <span class="crm-field-label">电话</span>
              <input v-model="form.contactPhone" class="crm-input" aria-label="首要联系人电话" />
            </label>
            <label class="crm-field">
              <span class="crm-field-label">邮箱</span>
              <input v-model="form.contactEmail" class="crm-input" aria-label="首要联系人邮箱" />
            </label>
          </div>
        </div>

        <p v-if="error" class="crm-error">{{ error }}</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn copper" type="button" :disabled="submitting || !form.name.trim()" @click="submit">
          {{ submitting ? '保存中…' : '创建客户' }}
        </button>
      </footer>
    </div>
  </div>
</template>
