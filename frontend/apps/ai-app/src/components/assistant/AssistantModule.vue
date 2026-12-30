<script setup>
import { inject, nextTick, onMounted, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import { ANSWER_SOURCE_TYPES, ASSISTANT_STARTERS } from '../../constants'
import { formatRelative, formatTime } from '../../format'

const props = defineProps({
  refreshToken: { type: Number, default: 0 },
  initialSession: { type: String, default: '' }
})

const { client, showToast } = inject('ai')

const sessions = ref([])
const sessionsLoading = ref(false)
const sessionsError = ref('')

const activeId = ref('')
const session = ref(null)
const messages = ref([])
const sessionLoading = ref(false)
const sessionError = ref('')

const question = ref('')
const asking = ref(false)
const askError = ref('')
const messagesRef = ref(null)

function scrollToBottom() {
  nextTick(() => {
    if (messagesRef.value) {
      messagesRef.value.scrollTop = messagesRef.value.scrollHeight
    }
  })
}

async function loadSessions() {
  sessionsLoading.value = true
  sessionsError.value = ''
  try {
    const data = await client.value.assistantSessions()
    sessions.value = data.items || []
  } catch (e) {
    sessionsError.value = e.message || '历史会话加载失败'
  } finally {
    sessionsLoading.value = false
  }
}

async function openSession(id) {
  if (asking.value) {
    return
  }
  activeId.value = id
  session.value = null
  sessionLoading.value = true
  sessionError.value = ''
  try {
    session.value = await client.value.assistantSession(id)
    messages.value = session.value.messages || []
    scrollToBottom()
  } catch (e) {
    sessionError.value = e.message || '会话加载失败'
  } finally {
    sessionLoading.value = false
  }
}

function newSession() {
  activeId.value = ''
  session.value = null
  messages.value = []
  question.value = ''
  askError.value = ''
  sessionError.value = ''
}

async function send(text, options = {}) {
  const content = String(text ?? question.value).trim()
  if (!content || asking.value) {
    return
  }
  askError.value = ''
  asking.value = true
  question.value = ''

  const optimistic = {
    id: `local_${Date.now()}`,
    role: 'user',
    text: content,
    at: new Date().toISOString()
  }
  messages.value = [...messages.value, optimistic]
  scrollToBottom()

  try {
    const result = await client.value.ask({
      sessionId: activeId.value || undefined,
      question: content,
      followUpOf: options.followUpOf || ''
    })
    if (!activeId.value) {
      activeId.value = result.sessionId || result.session?.id || ''
    }
    const rows = messages.value.filter(item => item.id !== optimistic.id)
    if (result.userMessage) {
      rows.push(result.userMessage)
    } else {
      rows.push(optimistic)
    }
    if (result.answer) {
      rows.push(result.answer)
    }
    messages.value = rows
    if (result.session?.title) {
      if (session.value) {
        session.value.title = result.session.title
      }
    }
    // 真实模式下每次提问即一条独立问答记录：用本次记录刷新会话视图，避免挂到上一条会话
    if (result.session && !client.value.mock) {
      session.value = { ...result.session, messages: rows }
    }
    await loadSessions()
    scrollToBottom()
  } catch (e) {
    messages.value = messages.value.filter(item => item.id !== optimistic.id)
    question.value = content
    askError.value = e.message || '提问失败，请稍后重试'
  } finally {
    asking.value = false
  }
}

function askStarter(text) {
  send(text)
}

function askFollowUp(text, message) {
  send(text, { followUpOf: message?.id || '' })
}

function onComposerKeydown(event) {
  if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault()
    send()
  }
}

function retryAsk() {
  if (question.value.trim()) {
    send()
  }
}

function refresh() {
  loadSessions()
  if (activeId.value) {
    openSession(activeId.value)
  }
}

watch(() => props.refreshToken, refresh)

onMounted(async () => {
  await loadSessions()
  const target = props.initialSession || sessions.value[0]?.id
  if (target) {
    openSession(target)
  } else {
    showToast('还没有历史会话，直接输入问题开始第一次提问')
  }
})
</script>

<template>
  <div class="ai-assistant">
    <aside class="ai-panel ai-session-panel">
      <header class="ai-panel-head">
        <div>
          <h2>历史会话</h2>
          <p class="ai-muted">{{ sessions.length }} 个会话</p>
        </div>
        <button class="ai-btn small primary" type="button" data-test="assistant-new" @click="newSession">
          新建
        </button>
      </header>

      <StatusState v-if="sessionsLoading && !sessions.length" state="loading" title="正在加载会话…" />
      <StatusState
        v-else-if="sessionsError && !sessions.length"
        state="error"
        title="会话加载失败"
        :description="sessionsError"
        @retry="loadSessions"
      />
      <div v-else class="ai-session-list">
        <button
          v-for="item in sessions"
          :key="item.id"
          class="ai-session"
          :class="{ active: activeId === item.id }"
          type="button"
          @click="openSession(item.id)"
        >
          <span class="ai-session-title">
            <span v-if="item.pinned" class="ai-session-pin" aria-label="已置顶">★</span>
            {{ item.title }}
          </span>
          <span class="ai-session-meta">
            {{ item.messageCount }} 条消息 · {{ formatRelative(item.updatedAt) }}
          </span>
        </button>
        <p v-if="!sessions.length" class="ai-muted ai-session-empty">暂无历史会话</p>
      </div>
      <p class="ai-session-note">
        会话保留 {{ sessions.length }} 个 · 提问与答案按租户隔离，仅本人可见
      </p>
    </aside>

    <section class="ai-panel ai-chat">
      <header class="ai-chat-head">
        <div>
          <span class="ai-kicker">ASK FENGLIN · 智能问答</span>
          <h2>{{ session?.title || '新的对话' }}</h2>
          <p class="ai-muted">答案附带指标、数据表与口径引用；可连续追问并回溯历史会话</p>
        </div>
        <span class="ai-chip">集团口径 · 2026-12</span>
      </header>

      <div ref="messagesRef" class="ai-messages">
        <StatusState v-if="sessionLoading" state="loading" title="正在加载会话消息…" />
        <StatusState
          v-else-if="sessionError"
          state="error"
          title="会话加载失败"
          :description="sessionError"
          @retry="openSession(activeId)"
        />
        <div v-else-if="!messages.length" class="ai-chat-empty">
          <div class="ai-chat-empty-mark" aria-hidden="true">AI</div>
          <h3>用一句话查询经营数据</h3>
          <p class="ai-muted">
            智能问答基于统一指标口径检索数据，命中指标、数据表与口径后会附在答案下方，便于核对与追溯。
          </p>
          <div class="ai-starter-grid">
            <button
              v-for="starter in ASSISTANT_STARTERS"
              :key="starter"
              class="ai-starter"
              type="button"
              @click="askStarter(starter)"
            >
              {{ starter }}
            </button>
          </div>
        </div>

        <template v-else>
          <div
            v-for="message in messages"
            :key="message.id"
            class="ai-message"
            :class="message.role === 'user' ? 'is-user' : 'is-assistant'"
          >
            <template v-if="message.role === 'user'">
              <div class="ai-bubble">
                <p>{{ message.text }}</p>
                <span class="ai-bubble-time">{{ formatTime(message.at) }}</span>
              </div>
              <span class="ai-avatar is-user" aria-hidden="true">我</span>
            </template>
            <template v-else>
              <span class="ai-avatar is-ai" aria-hidden="true">AI</span>
              <div class="ai-answer">
                <div class="ai-answer-text">
                  <p v-for="(paragraph, index) in message.text.split('\n\n')" :key="index">{{ paragraph }}</p>
                </div>

                <div v-if="message.points?.length" class="ai-answer-points">
                  <div v-for="point in message.points" :key="point.label" class="ai-answer-point">
                    <span>{{ point.label }}</span>
                    <strong>{{ point.value }}</strong>
                    <em>{{ point.note }}</em>
                  </div>
                </div>

                <details v-if="message.citations?.length" class="ai-citations" open>
                  <summary>数据来源与口径 · {{ message.citations.length }} 项</summary>
                  <div class="ai-citation-list">
                    <details v-for="citation in message.citations" :key="citation.id || citation.name" class="ai-citation">
                      <summary>
                        <span class="ai-citation-type">{{ ANSWER_SOURCE_TYPES[citation.type] || citation.type }}</span>
                        <strong>{{ citation.name }}</strong>
                        <code>{{ citation.ref }}</code>
                        <span class="ai-muted">{{ citation.period }}</span>
                      </summary>
                      <p>{{ citation.detail }}</p>
                      <p v-if="citation.owner" class="ai-muted">口径负责人：{{ citation.owner }}</p>
                    </details>
                  </div>
                </details>

                <div v-if="message.followUps?.length" class="ai-followups">
                  <span class="ai-muted">继续追问</span>
                  <button
                    v-for="followUp in message.followUps"
                    :key="followUp"
                    class="ai-followup"
                    type="button"
                    @click="askFollowUp(followUp, message)"
                  >
                    {{ followUp }}
                  </button>
                </div>

                <span class="ai-answer-meta">
                  生成于 {{ formatTime(message.at) }}
                  <template v-if="message.latencyMs"> · 耗时 {{ (message.latencyMs / 1000).toFixed(1) }}s</template>
                  <template v-if="message.followUpOf"> · 追问</template>
                </span>
              </div>
            </template>
          </div>

          <div v-if="asking" class="ai-message is-assistant">
            <span class="ai-avatar is-ai" aria-hidden="true">AI</span>
            <div class="ai-answer ai-answer-loading">
              <span class="ai-spinner" aria-hidden="true"></span>
              正在检索指标、口径与数据表…
            </div>
          </div>
        </template>
      </div>

      <div v-if="askError" class="ai-inline-error ai-chat-error" role="alert">
        <span>{{ askError }}</span>
        <button class="ai-btn small" type="button" @click="retryAsk">重试</button>
      </div>

      <form class="ai-composer" @submit.prevent="send()">
        <textarea
          v-model="question"
          data-test="assistant-input"
          rows="2"
          placeholder="输入问题，例如「本月销售收入完成情况如何？」，Enter 发送，Shift + Enter 换行"
          :disabled="asking"
          @keydown="onComposerKeydown"
        ></textarea>
        <div class="ai-composer-foot">
          <span class="ai-muted">答案由智能域生成，引用指标口径后可回到原始报表核对</span>
          <button
            class="ai-btn primary"
            type="submit"
            data-test="assistant-send"
            :disabled="asking || !question.trim()"
          >
            {{ asking ? '思考中…' : '发送' }}
          </button>
        </div>
      </form>
    </section>
  </div>
</template>
