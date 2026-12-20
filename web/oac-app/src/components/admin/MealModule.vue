<script setup>
import { computed, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { MEAL_ORDER_STATUS_MAP, MEAL_TYPES, MEAL_TYPE_MAP } from '../../constants'
import { relativeDay, todayISO, weekdayLabel, weekDates } from '../../format'

const props = defineProps({
  menus: { type: Array, default: () => [] },
  orders: { type: Array, default: () => [] },
  date: { type: String, default: '' },
  weekStart: { type: String, default: '' },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canApply: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['date-change', 'week-change', 'retry', 'order', 'cancel'])

const pendingMenuId = ref('')

const weekDays = computed(() => weekDates(props.weekStart || todayISO()))
const weekLabel = computed(() =>
  weekDays.value.length ? `${weekDays.value[0].slice(5)} 至 ${weekDays.value[6].slice(5)}` : '')

const dayMenus = computed(() => {
  const list = props.menus.filter(item => item.date === props.date)
  return MEAL_TYPES.map(type => ({
    ...type,
    menu: list.find(item => item.mealType === type.value) || null
  }))
})

const stats = computed(() => ({
  reserved: props.orders.filter(item => item.status === 'RESERVED').length,
  served: props.orders.filter(item => item.status === 'SERVED').length,
  cancelled: props.orders.filter(item => item.status === 'CANCELLED').length,
  mine: props.orders.filter(item => item.applicant === props.userName && item.status === 'RESERVED').length
}))

function statusOf(item) {
  return MEAL_ORDER_STATUS_MAP[item.status] || MEAL_ORDER_STATUS_MAP.RESERVED
}

function mealLabel(value) {
  return MEAL_TYPE_MAP[value]?.label || value
}

function isMine(menu) {
  return props.orders.some(item =>
    item.menuId === menu.id && item.applicant === props.userName && item.status === 'RESERVED')
}

// 契约菜单不返回配额与已订份数（remaining 为 null），按“不限量”降级处理
function isFull(menu) {
  return menu.remaining !== null && menu.remaining !== undefined && menu.remaining <= 0
}

function quotaLabel(menu) {
  if (isFull(menu)) {
    return '已订满'
  }
  return menu.remaining === null || menu.remaining === undefined
    ? '可订餐'
    : `余 ${menu.remaining} 份`
}

function order(menu) {
  pendingMenuId.value = menu.id
  emit('order', {
    menuId: menu.id,
    date: menu.date,
    mealType: menu.mealType,
    note: ''
  })
  window.setTimeout(() => {
    if (pendingMenuId.value === menu.id) {
      pendingMenuId.value = ''
    }
  }, 1200)
}
</script>

<template>
  <section class="oac-card oac-admin-panel" aria-label="食堂订餐">
    <header class="oac-admin-toolbar">
      <div class="oac-admin-week">
        <button class="oac-btn small ghost" type="button" @click="emit('week-change', -1)">上一周</button>
        <div>
          <span class="oac-kicker">WEEKLY MENU</span>
          <strong class="oac-num">{{ weekLabel }}</strong>
        </div>
        <button class="oac-btn small ghost" type="button" @click="emit('week-change', 1)">下一周</button>
      </div>
      <div class="oac-toolbar-right">
        <span v-if="!canApply" class="oac-readonly-chip" title="缺少 oac:admin:write 权限">
          仅可查看菜单，缺少 oac:admin:write
        </span>
        <button class="oac-btn small" type="button" @click="emit('retry')">刷新</button>
      </div>
    </header>

    <div class="oac-admin-days">
      <button
        v-for="day in weekDays"
        :key="day"
        class="oac-admin-day"
        :class="{ active: date === day, today: day === todayISO() }"
        type="button"
        @click="emit('date-change', day)"
      >
        <span>{{ weekdayLabel(day) }}</span>
        <strong class="oac-num">{{ day.slice(5) }}</strong>
        <small>{{ relativeDay(day) }}</small>
      </button>
    </div>

    <div class="oac-admin-stats">
      <div class="oac-admin-stat is-ok">
        <span>已订餐</span>
        <strong class="oac-num">{{ stats.reserved }}</strong>
      </div>
      <div class="oac-admin-stat is-info">
        <span>已用餐</span>
        <strong class="oac-num">{{ stats.served }}</strong>
      </div>
      <div class="oac-admin-stat">
        <span>已取消</span>
        <strong class="oac-num">{{ stats.cancelled }}</strong>
      </div>
      <div class="oac-admin-stat is-brass">
        <span>我的待用餐</span>
        <strong class="oac-num">{{ stats.mine }}</strong>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载本周菜单与订餐记录…" compact />
    <StatusState
      v-else-if="error"
      state="error"
      title="食堂订餐加载失败"
      :description="error"
      compact
      @retry="emit('retry')"
    />
    <template v-else>
      <div class="oac-meal-grid">
        <article v-for="slot in dayMenus" :key="slot.value" class="oac-meal-card">
          <header class="oac-meal-head">
            <div>
              <span class="oac-kicker">{{ slot.time }}</span>
              <h3>{{ slot.label }}</h3>
            </div>
            <StatusBadge
              v-if="slot.menu"
              :label="quotaLabel(slot.menu)"
              :tone="isFull(slot.menu) ? 'danger' : 'ok'"
            />
          </header>
          <template v-if="slot.menu">
            <p class="oac-meal-title">{{ slot.menu.title }}</p>
            <ul class="oac-meal-dishes">
              <li v-for="dish in slot.menu.dishes" :key="dish">{{ dish }}</li>
            </ul>
            <footer class="oac-meal-foot">
              <span class="oac-num">¥{{ slot.menu.price }}</span>
              <span v-if="isMine(slot.menu)" class="oac-chip is-ok">已订</span>
              <button
                v-else
                class="oac-btn small primary"
                type="button"
                :disabled="!canApply || actionLoading || isFull(slot.menu) || pendingMenuId === slot.menu.id"
                :title="canApply ? '订餐' : '缺少 oac:admin:write 权限'"
                @click="order(slot.menu)"
              >
                {{ pendingMenuId === slot.menu.id ? '提交中…' : '订餐' }}
              </button>
            </footer>
          </template>
          <p v-else class="oac-muted">当日未排餐</p>
        </article>
      </div>

      <section class="oac-admin-subpanel" aria-label="当日订餐记录">
        <header class="oac-admin-subhead">
          <div>
            <span class="oac-kicker">MEAL ORDERS</span>
            <h3>{{ date }} 订餐记录</h3>
          </div>
          <span class="oac-muted">{{ orders.length }} 条</span>
        </header>
        <StatusState
          v-if="!orders.length"
          state="empty"
          title="当天暂无订餐记录"
          description="选择上方餐次完成订餐，记录将在此处列出。"
          compact
        />
        <div v-else class="oac-admin-table-wrap">
          <table class="oac-table oac-admin-table">
            <thead>
              <tr>
                <th>订餐单</th>
                <th>餐次 / 菜单</th>
                <th>订餐人</th>
                <th>状态</th>
                <th>备注</th>
                <th class="is-actions">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in orders" :key="item.id">
                <td><strong class="oac-num">{{ item.code }}</strong></td>
                <td>
                  {{ mealLabel(item.mealType) }}
                  <div class="oac-muted">{{ item.menuTitle }}</div>
                </td>
                <td>
                  {{ item.applicant }}
                  <div class="oac-muted">{{ item.department }}</div>
                </td>
                <td><StatusBadge :label="statusOf(item).label" :tone="statusOf(item).tone" /></td>
                <td class="oac-muted">{{ item.note || '—' }}</td>
                <td class="is-actions">
                  <button
                    v-if="item.status === 'RESERVED' && item.applicant === userName"
                    class="oac-btn small ghost"
                    type="button"
                    :disabled="actionLoading"
                    @click="emit('cancel', item.id)"
                  >
                    取消订餐
                  </button>
                  <span v-else class="oac-muted">—</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <p class="oac-hint">
      订餐截止时间为用餐日前一天 17:00；取消后名额立即释放，已用餐记录不可撤销。
    </p>
  </section>
</template>
