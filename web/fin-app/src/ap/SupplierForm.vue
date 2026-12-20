<script setup>
import { computed, reactive, ref } from 'vue'
import { AP_SUPPLIER_CATEGORIES } from './constants'

const props = defineProps({
  supplier: { type: Object, default: null },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'saved'])

const form = reactive({
  name: props.supplier?.name || '',
  shortName: props.supplier?.shortName || '',
  category: props.supplier?.category || 'MATERIAL',
  contact: props.supplier?.contact || '',
  phone: props.supplier?.phone || '',
  email: props.supplier?.email || '',
  taxNo: props.supplier?.taxNo || '',
  bankAccount: props.supplier?.bankAccount || '',
  paymentTerms: props.supplier?.paymentTerms ?? 30,
  status: props.supplier?.status || 'ACTIVE'
})

const localError = ref('')
const isEdit = computed(() => Boolean(props.supplier?.id))

async function submit() {
  localError.value = ''
  if (!form.name.trim()) {
    localError.value = '供应商名称不能为空'
    return
  }
  try {
    const saved = await props.submitHandler({
      ...form,
      name: form.name.trim(),
      paymentTerms: Number(form.paymentTerms) || 30
    })
    emit('saved', saved)
  } catch (e) {
    localError.value = e.message || '供应商保存失败'
  }
}
</script>

<template>
  <div class="fin-mask" @click.self="emit('close')">
    <div class="fin-modal" role="dialog" aria-modal="true" aria-label="供应商信息">
      <div class="fin-modal-head">
        <div>
          <h3>{{ isEdit ? '编辑供应商' : '新建供应商' }}</h3>
          <p class="fin-muted fin-modal-sub">供应商主数据用于采购发票、付款核销与预付款管理。</p>
        </div>
        <button class="fin-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>
      <div class="fin-modal-body">
        <div class="fin-form-grid">
          <label class="fin-field">
            <span>供应商名称</span>
            <input v-model="form.name" type="text" placeholder="请输入供应商全称" :disabled="isEdit" />
          </label>
          <label class="fin-field">
            <span>供应商简称</span>
            <input v-model="form.shortName" type="text" placeholder="用于列表展示" />
          </label>
          <label class="fin-field">
            <span>供应商类别</span>
            <select v-model="form.category">
              <option v-for="item in AP_SUPPLIER_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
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
            <span>收款账户</span>
            <input v-model="form.bankAccount" type="text" placeholder="开户行与账号" />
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
        </div>
        <p class="fin-muted" style="margin-top: 12px; font-size: 12px;">
          冻结供应商不可登记付款与核销，需解除冻结后恢复。
        </p>
        <p v-if="localError || error" class="fin-form-error">{{ localError || error }}</p>
      </div>
      <div class="fin-modal-foot">
        <button class="fin-btn" type="button" @click="emit('close')">取消</button>
        <button class="fin-btn primary" type="button" :disabled="saving" @click="submit">
          {{ saving ? '保存中…' : (isEdit ? '保存修改' : '创建供应商') }}
        </button>
      </div>
    </div>
  </div>
</template>
