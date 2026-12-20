<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { CAMPAIGN_CHANNELS } from '../../constants'
import { currency, dateText, timeText } from '../../format'

const props = defineProps({
  member: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'edit', 'points'])

const points = computed(() => {
  if (Array.isArray(props.member?.pointsLedger)) {
    return props.member.pointsLedger
  }
  return Array.isArray(props.member?.points) ? props.member.points : []
})
const campaigns = computed(() => props.member?.campaigns || [])
const coupons = computed(() => props.member?.coupons || [])

function channelText(value) {
  return CAMPAIGN_CHANNELS.find(item => item.value === value)?.label || value || '—'
}
</script>

<template>
  <div class="crm-page-stack">
    <StatusState v-if="loading" state="loading" title="正在加载会员档案…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="member">
      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ member.name }}
            <StatusBadge kind="memberLevel" :value="member.level" />
            <StatusBadge kind="member" :value="member.status" />
          </div>
          <span class="crm-cell-no">{{ member.no }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-stat-grid" style="margin-bottom: 14px;">
            <div class="crm-stat is-accent">
              <span class="crm-stat-label">积分余额</span>
              <strong class="crm-stat-value">{{ Number(member.points || 0).toLocaleString() }}</strong>
              <div class="crm-stat-foot"><span>可兑换权益</span><span class="crm-muted">实时</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">累计消费</span>
              <strong class="crm-stat-value is-currency">{{ currency(member.totalSpend) }}</strong>
              <div class="crm-stat-foot"><span>订单数</span><span class="crm-muted">{{ member.orderCount }} 单</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">活动参与</span>
              <strong class="crm-stat-value">{{ member.campaignCount || campaigns.length }}</strong>
              <div class="crm-stat-foot"><span>已转化</span><span class="crm-ok-text">{{ member.convertedCampaignCount || 0 }} 次</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">可用优惠券</span>
              <strong class="crm-stat-value">{{ coupons.length }}</strong>
              <div class="crm-stat-foot"><span>按等级匹配</span><span class="crm-muted">权益</span></div>
            </div>
          </div>

          <dl class="crm-facts">
            <div class="crm-fact"><dt>手机号</dt><dd>{{ member.phone || '—' }}</dd></div>
            <div class="crm-fact"><dt>邮箱</dt><dd>{{ member.email || '—' }}</dd></div>
            <div class="crm-fact"><dt>所在区域</dt><dd>{{ member.region || '—' }}</dd></div>
            <div class="crm-fact"><dt>负责人</dt><dd>{{ member.owner || '—' }}</dd></div>
            <div class="crm-fact"><dt>加入日期</dt><dd>{{ dateText(member.joinDate) }}</dd></div>
            <div class="crm-fact"><dt>生日</dt><dd>{{ dateText(member.birthday) }}</dd></div>
            <div class="crm-fact"><dt>偏好渠道</dt><dd>{{ channelText(member.preferredChannel) }}</dd></div>
            <div class="crm-fact"><dt>最近活跃</dt><dd>{{ timeText(member.lastActiveAt) }}</dd></div>
            <div v-if="member.remark" class="crm-fact span-2"><dt>备注</dt><dd>{{ member.remark }}</dd></div>
          </dl>

          <div v-if="member.tags?.length" class="crm-tags" style="margin-top: 12px;">
            <span v-for="tag in member.tags" :key="tag" class="crm-tag">{{ tag }}</span>
          </div>

          <div class="crm-actions" style="justify-content: flex-start; margin-top: 16px;">
            <button
              v-if="actions.edit?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.edit.allowed"
              :title="actions.edit.reason"
              @click="emit('edit')"
            >
              编辑会员
            </button>
            <button
              v-if="actions.points?.visible"
              class="crm-btn copper small"
              type="button"
              :disabled="!actions.points.allowed"
              :title="actions.points.reason"
              @click="emit('points')"
            >
              调整积分
            </button>
            <span v-if="!actions.edit?.visible" class="crm-muted" style="font-size: 11.5px;">
              {{ actions.edit?.reason }}，仅可查看会员档案。
            </span>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">积分台账 <em>{{ points.length }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">获得 / 抵扣 / 调整 / 过期</span>
        </div>
        <div class="crm-card-body">
          <div v-if="points.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 620px;">
              <thead>
                <tr>
                  <th>时间</th>
                  <th>类型</th>
                  <th class="is-right">积分变动</th>
                  <th class="is-right">余额</th>
                  <th>来源 / 单号</th>
                  <th>备注</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="entry in points" :key="entry.id">
                  <td>{{ timeText(entry.at) }}</td>
                  <td><StatusBadge kind="points" :value="entry.type" /></td>
                  <td class="is-right crm-num" :class="Number(entry.points) >= 0 ? 'crm-ok-text' : 'crm-danger-text'">
                    {{ Number(entry.points) >= 0 ? '+' : '' }}{{ Number(entry.points).toLocaleString() }}
                  </td>
                  <td class="is-right crm-num">{{ Number(entry.balance || 0).toLocaleString() }}</td>
                  <td>
                    <span class="crm-cell-main" style="font-weight: 500;">{{ entry.source || '—' }}</span>
                    <span class="crm-cell-sub">{{ entry.refNo || '—' }}</span>
                  </td>
                  <td class="crm-muted">{{ entry.note || '—' }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无积分变动记录。</p>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">营销活动参与 <em>{{ campaigns.length }} 个</em></div>
          <span class="crm-muted" style="font-size: 11px;">触达 / 转化 / 贡献收入</span>
        </div>
        <div class="crm-card-body">
          <div v-if="campaigns.length" class="crm-version-list">
            <div v-for="item in campaigns" :key="item.id" class="crm-version">
              <div>
                <strong>{{ item.campaignName }}</strong>
                <StatusBadge kind="campaignMember" :value="item.status" style="margin-left: 6px;" />
                <div class="crm-version-note">
                  {{ item.campaignNo }} · {{ channelText(item.channel) }} · 加入 {{ dateText(item.joinedAt) }}
                </div>
              </div>
              <div style="text-align: right;">
                <div class="crm-num">{{ currency(item.revenue) }}</div>
                <div class="crm-version-note">
                  {{ item.status === 'CONVERTED' ? `转化 ${dateText(item.convertedAt)}` : '未转化' }}
                </div>
              </div>
            </div>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂未参与营销活动。</p>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">可用优惠券 <em>{{ coupons.length }} 张</em></div>
          <span class="crm-muted" style="font-size: 11px;">按会员等级匹配</span>
        </div>
        <div class="crm-card-body">
          <div v-if="coupons.length" class="crm-version-list">
            <div v-for="item in coupons" :key="item.id" class="crm-version">
              <div>
                <strong>{{ item.name }}</strong>
                <StatusBadge kind="coupon" :value="item.status" style="margin-left: 6px;" />
                <div class="crm-version-note">{{ item.code }} · 门槛 {{ currency(item.threshold) }}</div>
              </div>
              <div style="text-align: right;">
                <div class="crm-num">{{ item.type === 'DISCOUNT' ? `${(Number(item.value) * 10).toFixed(1)} 折` : item.type === 'GIFT' ? '赠品' : currency(item.value) }}</div>
                <div class="crm-version-note">有效期至 {{ dateText(item.validTo) }}</div>
              </div>
            </div>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无匹配优惠券。</p>
        </div>
      </section>
    </template>
  </div>
</template>
