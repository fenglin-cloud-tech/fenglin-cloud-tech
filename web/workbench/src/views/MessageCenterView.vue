<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../api'
import { session } from '../store'
import { refreshSummary } from '../workbench-store'
import AppShell from '../components/AppShell.vue'
import StatusState from '../components/StatusState.vue'
import MessageRow from '../components/MessageRow.vue'
import { MESSAGE_CATEGORIES } from '../constants'

const category = ref('ALL')
const unreadOnly = ref(false)
const items = ref([])
const counts = ref({ total: 0, unread: 0, byCategory: {} })
const loading = ref(true)
const error = ref('')
const expandedId = ref('')
const busy = ref(false)
const notice = ref('')
let noticeTimer = null

const unreadCount = computed(() => counts.value.unread || 0)

function showNotice(text) {
  notice.value = text
  clearTimeout(noticeTimer)
  noticeTimer = setTimeout(() => {
    notice.value = ''
  }, 3200)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await api.messages(session.token, {
      category: category.value,
      status: unreadOnly.value ? 'UNREAD' : 'ALL',
      size: 50
    })
    items.value = data.items || []
    counts.value = data.counts || counts.value
    if (!items.value.some(item => item.id === expandedId.value)) {
      expandedId.value = ''
    }
  } catch (e) {
    error.value = e.message || '消息加载失败'
  } finally {
    loading.value = false
  }
}

function switchCategory(value) {
  category.value = value
  expandedId.value = ''
  load()
}

function toggleUnreadOnly() {
  unreadOnly.value = !unreadOnly.value
  load()
}

function resetFilter() {
  category.value = 'ALL'
  unreadOnly.value = false
  load()
}

async function open(message) {
  if (expandedId.value === message.id) {
    expandedId.value = ''
    return
  }
  expandedId.value = message.id
  if (!message.read) {
    try {
      await api.readMessage(session.token, message.id)
      const target = items.value.find(item => item.id === message.id)
      if (target) {
        target.read = true
      }
      counts.value = {
        ...counts.value,
        unread: Math.max(0, unreadCount.value - 1),
        byCategory: { ...counts.value.byCategory }
      }
      refreshSummary({ silent: true }).catch(() => {})
    } catch {
      // 标记已读失败不阻断阅读
    }
  }
}

async function markAllRead() {
  if (!unreadCount.value || busy.value) {
    return
  }
  busy.value = true
  try {
    await api.readAllMessages(session.token, category.value)
    await load()
    refreshSummary({ silent: true }).catch(() => {})
    showNotice(category.value === 'ALL' ? '已全部标记为已读' : '当前分类已全部标记为已读')
  } catch (e) {
    error.value = e.message || '全部已读操作失败'
  } finally {
    busy.value = false
  }
}

onMounted(load)
</script>

<template>
  <AppShell
    active="messages"
    title="消息中心"
    :subtitle="`未读 ${unreadCount} 条，共 ${counts.total} 条消息；按业务分类集中处理，避免在多套系统间切换`"
  >
    <template #actions>
      <button class="btn primary" type="button" :disabled="!unreadCount || busy" @click="markAllRead">
        {{ busy ? '处理中…' : '全部已读' }}
      </button>
    </template>

    <section class="toolbar card">
      <div class="tabs" role="tablist" aria-label="消息分类">
        <button
          v-for="item in MESSAGE_CATEGORIES"
          :key="item.value"
          type="button"
          class="tab"
          :class="{ active: category === item.value }"
          role="tab"
          :aria-selected="category === item.value"
          @click="switchCategory(item.value)"
        >
          {{ item.label }}
          <span v-if="item.value === 'ALL' && counts.unread" class="tab-badge">{{ counts.unread }}</span>
          <span v-else-if="item.value !== 'ALL' && counts.byCategory?.[item.value]" class="tab-count">
            {{ counts.byCategory[item.value] }}
          </span>
        </button>
      </div>
      <div class="toolbar-row">
        <button class="btn small" type="button" :class="{ 'is-on': unreadOnly }" @click="toggleUnreadOnly">
          {{ unreadOnly ? '只看未读（已开启）' : '只看未读' }}
        </button>
        <span class="muted">点击消息展开详情，展开即视为已读</span>
      </div>
    </section>

    <section class="list-card card">
      <div class="section-head">
        <h2>{{ MESSAGE_CATEGORIES.find(item => item.value === category)?.label }}</h2>
        <span class="muted">{{ items.length }} 条</span>
      </div>

      <StatusState v-if="loading" state="loading" title="正在加载消息…" />
      <StatusState
        v-else-if="error"
        state="error"
        title="消息加载失败"
        :description="error"
        @retry="load"
      />
      <StatusState
        v-else-if="!items.length"
        state="empty"
        :title="unreadOnly ? '没有未读消息' : '当前分类暂无消息'"
        :description="unreadOnly ? '所有消息均已阅读，可关闭「只看未读」查看历史消息。' : '新的审批提醒与平台公告会出现在这里。'"
      >
        <template #action>
          <button v-if="unreadOnly" class="btn" type="button" @click="toggleUnreadOnly">查看全部消息</button>
          <button v-else-if="category !== 'ALL'" class="btn" type="button" @click="resetFilter">
            查看全部消息
          </button>
        </template>
      </StatusState>

      <div v-else class="message-list">
        <MessageRow
          v-for="message in items"
          :key="message.id"
          :message="message"
          :expanded="expandedId === message.id"
          @open="open"
        />
      </div>
    </section>

    <div v-if="notice" class="toast" role="status" aria-live="polite">{{ notice }}</div>
  </AppShell>
</template>
