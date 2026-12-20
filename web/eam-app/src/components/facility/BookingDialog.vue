<script setup>
import { computed, reactive, ref } from 'vue'
import FacilityDialog from './FacilityDialog.vue'
import { conflictBookingsFor } from '../../facility'
import { today } from '../../format'

const props = defineProps({
  rooms: { type: Array, default: () => [] },
  bookings: { type: Array, default: () => [] },
  defaults: { type: Object, default: () => ({}) },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const form = reactive({
  roomId: props.defaults.roomId || props.rooms[0]?.id || '',
  date: props.defaults.date || today(),
  startTime: props.defaults.startTime || '13:00',
  endTime: props.defaults.endTime || '14:00',
  title: '',
  organizer: '',
  department: '',
  attendees: 6,
  remark: ''
})

const saving = ref(false)
const error = ref('')

const selectedRoom = computed(() => props.rooms.find(item => item.id === form.roomId) || null)

const conflicts = computed(() => {
  if (!form.roomId || !form.date || !form.startTime || !form.endTime) {
    return []
  }
  if (form.endTime <= form.startTime) {
    return []
  }
  return conflictBookingsFor(
    {
      roomId: form.roomId,
      date: form.date,
      startTime: form.startTime,
      endTime: form.endTime
    },
    props.bookings
  )
})

async function submit() {
  if (!form.roomId) {
    error.value = '请选择会议室'
    return
  }
  if (!form.title.trim()) {
    error.value = '请填写会议主题'
    return
  }
  if (form.endTime <= form.startTime) {
    error.value = '结束时间需晚于开始时间'
    return
  }
  if (conflicts.value.length) {
    error.value = `该时段与「${conflicts.value[0].title}」冲突，请调整时间或会议室`
    return
  }
  saving.value = true
  error.value = ''
  try {
    const result = await props.submitHandler({ ...form, title: form.title.trim() })
    emit('submitted', result)
  } catch (e) {
    error.value = e.message || '会议室预约失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <FacilityDialog
    title="预约会议室"
    subtitle="系统按会议室与时间段实时校验冲突，冲突时不可提交"
    submit-text="提交预约"
    :submitting="saving"
    :submit-disabled="conflicts.length > 0"
    :error="error"
    @close="emit('close')"
    @submit="submit"
  >
    <div class="eam-form-grid">
      <label class="eam-field span-2">
        <span class="eam-field-label eam-required">会议室</span>
        <select v-model="form.roomId" class="eam-select">
          <option v-for="room in rooms" :key="room.id" :value="room.id">
            {{ room.name }} · {{ room.buildingName }} {{ room.floorName }} · {{ room.capacity }} 人
          </option>
        </select>
      </label>

      <label class="eam-field">
        <span class="eam-field-label eam-required">日期</span>
        <input v-model="form.date" class="eam-input" type="date" />
      </label>
      <div class="eam-field">
        <span class="eam-field-label eam-required">时间段</span>
        <div style="display: flex; align-items: center; gap: 6px;">
          <input v-model="form.startTime" class="eam-input" type="time" step="1800" />
          <span class="eam-muted">至</span>
          <input v-model="form.endTime" class="eam-input" type="time" step="1800" />
        </div>
      </div>

      <label class="eam-field span-2">
        <span class="eam-field-label eam-required">会议主题</span>
        <input v-model="form.title" class="eam-input" type="text" placeholder="如：产品月度评审" />
      </label>

      <label class="eam-field">
        <span class="eam-field-label">组织人</span>
        <input v-model="form.organizer" class="eam-input" type="text" placeholder="如：林清" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">所属部门</span>
        <input v-model="form.department" class="eam-input" type="text" placeholder="如：产品设计部" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">参会人数</span>
        <input v-model.number="form.attendees" class="eam-input" type="number" min="1" :max="selectedRoom?.capacity || 99" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">备注</span>
        <input v-model="form.remark" class="eam-input" type="text" placeholder="如：需准备投屏与茶歇" />
      </label>

      <div v-if="conflicts.length" class="eam-conflict-alert span-2" role="alert">
        <strong>时段冲突</strong>
        <ul>
          <li v-for="item in conflicts" :key="item.id">
            {{ item.startTime }}–{{ item.endTime }} · {{ item.title }}（{{ item.organizer || '—' }}）
          </li>
        </ul>
      </div>
    </div>
  </FacilityDialog>
</template>
