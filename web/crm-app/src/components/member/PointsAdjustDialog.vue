<script setup>
import { reactive } from 'vue'
import { POINT_TYPES } from '../../constants'

const props = defineProps({
  member: { type: Object, default: null },
  members: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  memberId: props.member?.id || props.members[0]?.id || '',
  type: 'EARN',
  points: 100,
  source: '人工调整',
  refNo: '',
  note: ''
})

function submit() {
  if (!form.memberId || !Number(form.points)) {
    return
  }
  emit('submit', {
    memberId: form.memberId,
    type: form.type,
    points: Number(form.points),
    source: form.source,
    refNo: form.refNo,
    note: form.note
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(540px, 96vw);" role="dialog" aria-modal="true" aria-label="调整会员积分">
      <header class="crm-drawer-head">
        <div>
          <h2>调整会员积分</h2>
          <p class="crm-drawer-sub">
            {{ member ? `${member.name} · 当前 ${Number(member.points || 0).toLocaleString()} 分` : '选择会员后登记积分变动，操作将写入台账。' }}
          </p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label v-if="!member" class="crm-field span-2">
            <span class="crm-field-label">会员 *</span>
            <select v-model="form.memberId" class="crm-select" aria-label="选择会员">
              <option value="">请选择会员</option>
              <option v-for="item in members" :key="item.id" :value="item.id">{{ item.name }} · {{ item.phone }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">变动类型</span>
            <select v-model="form.type" class="crm-select" aria-label="变动类型">
              <option v-for="item in POINT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">积分数量 *</span>
            <input v-model.number="form.points" class="crm-input" type="number" aria-label="积分数量" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">来源</span>
            <input v-model="form.source" class="crm-input" aria-label="积分来源" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">关联单号</span>
            <input v-model="form.refNo" class="crm-input" placeholder="订单 / 活动 / 券码" aria-label="关联单号" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">备注</span>
            <textarea v-model="form.note" class="crm-textarea" aria-label="积分备注"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">获得按正数入账，抵扣与过期按负数扣减；调整可正可负，余额不足时后端将拒绝。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.memberId || !Number(form.points)"
          @click="submit"
        >
          {{ submitting ? '提交中…' : '确认调整' }}
        </button>
      </footer>
    </div>
  </div>
</template>
