<script setup>
import { computed, reactive, ref } from 'vue'
import { AR_CUSTOMER_LEVELS } from './constants'

const props = defineProps({
  customer: { type: Object, default: null },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'saved'])

const form = reactive({
  name: props.customer?.name || '',
  shortName: props.customer?.shortName || '',
  level: props.customer?.level || 'B',
  industry: props.customer?.industry || '',
  contact: props.customer?.contact || '',
  phone: props.customer?.phone || '',
  email: props.customer?.email || '',
  taxNo: props.customer?.taxNo || '',
  address: props.customer?.address || '',
  creditLimit: props.customer?.creditLimit ?? 500000,
  paymentTerms: props.customer?.paymentTerms ?? 30,
  status: props.customer?.status || 'ACTIVE'
})

const localError = ref('')
const isEdit = computed(() => Boolean(props.customer?.id))

async function submit() {
  localError.value = ''
  if (!form.name.trim()) {
    localError.value = '客户名称不能为空'
    return
  }
  if (Number(form.creditLimit) < 0) {
    localError.value = '信用额度不能为负数'
    return
  }
  try {
    const saved = await props.submitHandler({
      ...form,
      name: form.name.trim(),
      creditLimit: Number(form.creditLimit) || 0,
      paymentTerms: Number(form.paymentTerms) || 30
    })
    emit('saved', saved)
  } catch (e) {
    localError.value = e.message || '客户保存失败'
  }
}
</script>

<template>
  <div class="fin-mask" @click.self="emit('close')">
    <div class="fin-modal" role="dialog" aria-modal="true" aria-label="客户信息">
      <div class="fin-modal-head">
        <div>
          <h3>{{ isEdit ? '编辑客户' : '新建客户' }}</h3>
          <p class="fin-muted fin-modal-sub">客户主数据用于销售发票、收款核销与信用额度控制。</p>
        </div>
        <button class="fin-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>
      <div class="fin-modal-body">
        <div class="fin-form-grid">
          <label class="fin-field">
            <span>客户名称</span>
            <input v-model="form.name" type="text" placeholder="请输入客户全称" :disabled="isEdit" />
          </label>
          <label class="fin-field">
            <span>客户简称</span>
            <input v-model="form.shortName" type="text" placeholder="用于列表展示" />
          </label>
          <label class="fin-field">
            <span>客户等级</span>
            <select v-model="form.level">
              <option v-for="item in AR_CUSTOMER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="fin-field">
            <span>所属行业</span>
            <input v-model="form.industry" type="text" placeholder="如 智能制造 / 金融科技" />
          </label>
          <label class="fin-field">
            <span>联系人</span>
            <input v-model="form.contact" type="text" placeholder="联系人姓名" />
          </label>
          <label class="fin-field">
            <span>联系电话</span>
            <input v-model="form.phone" type="text" placeholder="手机或座机" />
          </label>
          <label class="fin-field">
            <span>邮箱</span>
            <input v-model="form.email" type="email" placeholder="财务对接邮箱" />
          </label>
          <label class="fin-field">
            <span>税号</span>
            <input v-model="form.taxNo" type="text" placeholder="统一社会信用代码" />
          </label>
          <label class="fin-field">
            <span>信用额度（元）</span>
            <input v-model.number="form.creditLimit" type="number" min="0" step="1000" />
          </label>
          <label class="fin-field">
            <span>账期（天）</span>
            <input v-model.number="form.paymentTerms" type="number" min="0" step="1" />
          </label>
          <label class="fin-field">
            <span>合作状态</span>
            <select v-model="form.status">
              <option value="ACTIVE">合作中</option>
              <option value="FROZEN">已冻结</option>
            </select>
          </label>
          <label class="fin-field fin-field-wide">
            <span>地址</span>
            <input v-model="form.address" type="text" placeholder="注册地址或办公地址" />
          </label>
        </div>
        <p class="fin-muted" style="margin-top: 12px; font-size: 12px;">
          信用额度占用超过 80% 时，销售发票将提示额度预警；冻结客户不可开票。
        </p>
        <p v-if="localError || error" class="fin-form-error">{{ localError || error }}</p>
      </div>
      <div class="fin-modal-foot">
        <button class="fin-btn" type="button" @click="emit('close')">取消</button>
        <button class="fin-btn primary" type="button" :disabled="saving" @click="submit">
          {{ saving ? '保存中…' : (isEdit ? '保存修改' : '创建客户') }}
        </button>
      </div>
    </div>
  </div>
</template>
