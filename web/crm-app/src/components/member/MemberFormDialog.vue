<script setup>
import { reactive } from 'vue'
import { MEMBER_LEVELS, MEMBER_STATUSES } from '../../constants'

const props = defineProps({
  member: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: props.member?.name || '',
  phone: props.member?.phone || '',
  email: props.member?.email || '',
  level: props.member?.level || 'BRONZE',
  status: props.member?.status || 'ACTIVE',
  region: props.member?.region || '',
  owner: props.member?.owner || '',
  birthday: props.member?.birthday || '',
  preferredChannel: props.member?.preferredChannel || 'WECHAT',
  tags: (props.member?.tags || []).join('，'),
  remark: props.member?.remark || ''
})

function submit() {
  if (!form.name.trim() || !form.phone.trim()) {
    return
  }
  emit('submit', {
    ...form,
    tags: form.tags.split(/[,，]/).map(item => item.trim()).filter(Boolean)
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(640px, 96vw);" role="dialog" aria-modal="true" aria-label="会员档案">
      <header class="crm-drawer-head">
        <div>
          <h2>{{ member ? '编辑会员档案' : '新建会员' }}</h2>
          <p class="crm-drawer-sub">会员手机号唯一，等级与状态影响积分与优惠券权益。</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field">
            <span class="crm-field-label">会员姓名 *</span>
            <input v-model="form.name" class="crm-input" aria-label="会员姓名" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">手机号 *</span>
            <input v-model="form.phone" class="crm-input" aria-label="手机号" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">邮箱</span>
            <input v-model="form.email" class="crm-input" aria-label="邮箱" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">生日</span>
            <input v-model="form.birthday" class="crm-input" type="date" aria-label="生日" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">会员等级</span>
            <select v-model="form.level" class="crm-select" aria-label="会员等级">
              <option v-for="item in MEMBER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">会员状态</span>
            <select v-model="form.status" class="crm-select" aria-label="会员状态">
              <option v-for="item in MEMBER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">所在区域</span>
            <input v-model="form.region" class="crm-input" aria-label="所在区域" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">负责人</span>
            <input v-model="form.owner" class="crm-input" aria-label="负责人" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">偏好渠道</span>
            <select v-model="form.preferredChannel" class="crm-select" aria-label="偏好渠道">
              <option value="WECHAT">企业微信</option>
              <option value="SMS">短信</option>
              <option value="EMAIL">邮件</option>
              <option value="PHONE">电话</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">会员标签</span>
            <input v-model="form.tags" class="crm-input" placeholder="逗号分隔，如：高复购，母婴" aria-label="会员标签" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">备注</span>
            <textarea v-model="form.remark" class="crm-textarea" aria-label="备注"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.name.trim() || !form.phone.trim()"
          @click="submit"
        >
          {{ submitting ? '保存中…' : (member ? '保存修改' : '创建会员') }}
        </button>
      </footer>
    </div>
  </div>
</template>
