<script setup lang="ts">
import { computed, ref } from 'vue'
import { onReachBottom, onShow } from '@dcloudio/uni-app'
import { fetchMessages, markAllMessagesRead, markMessageRead } from '../../api/message/message'
import type { Message } from '../../api/message/types'
import { friendlyTime, splitMessageSummary } from '../../utils/format'
import NavBar from '../../components/NavBar.vue'
import AppTabBar from '../../components/AppTabBar.vue'
import AppIcon from '../../components/AppIcon.vue'
import EmptyState from '../../components/EmptyState.vue'

const messages = ref<Message[]>([])
const loading = ref(false)
const typeFilter = ref('all')
/** 上拉分页（契约 10.1 PageResult，按时间倒序追加） */
const PAGE_SIZE = 20
const page = ref(1)
const total = ref(0)
const hasMore = computed(() => messages.value.length < total.value)

const FILTERS = ['all', '积分变动', '兑换审核', '礼品动态', '任务审核', '任务发布', '积分申请', '申诉结果', '投票', '规则']

/** 筛选组 → 服务端 type 参数（契约 10.1 v4.9 逗号多选；all/undefined=不过滤。「礼品动态」=上架+兑换动态+库存变动三类型合并组；「规则」=rule_update，原「其他」兜底组在全枚举下不存在改设规则组） */
const FILTER_TYPE_MAP: Record<string, string | undefined> = {
  all: undefined,
  积分变动: 'point_changed',
  兑换审核: 'order_status',
  礼品动态: 'gift_published,order_approved,gift_stock_adjusted',
  任务审核: 'task_review',
  任务发布: 'task_published',
  积分申请: 'application_review',
  申诉结果: 'appeal_result',
  投票: 'vote_invitation',
  规则: 'rule_update'
}

const unreadCount = computed(() => messages.value.filter((item) => !item.isRead).length)

/** 消息类型映射（契约附录 E 枚举；正文关键词仅作容错兜底） */
const TYPE_META: Record<string, { label: string; icon: string; tile: string }> = {
  point_changed: { label: '积分变动', icon: 'activity', tile: 'green' },
  order_status: { label: '兑换审核', icon: 'shopping-bag', tile: 'blue' },
  gift_published: { label: '礼品动态', icon: 'shopping-bag', tile: 'blue' },
  task_review: { label: '任务审核', icon: 'clipboard', tile: 'amber' },
  task_published: { label: '任务发布', icon: 'clipboard', tile: 'amber' },
  order_approved: { label: '礼品动态', icon: 'gift', tile: 'green' },
  gift_stock_adjusted: { label: '礼品动态', icon: 'shopping-bag', tile: 'blue' },
  application_review: { label: '积分申请', icon: 'file-text', tile: 'purple' },
  appeal_result: { label: '申诉结果', icon: 'shield', tile: 'green' },
  vote_invitation: { label: '投票', icon: 'check-square', tile: 'purple' },
  rule_update: { label: '规则', icon: 'book-open', tile: 'gray' }
}

function typeMeta(item: Message) {
  const byType = TYPE_META[item?.type || '']
  if (byType) return byType
  const text = `${item?.title || ''} ${item?.summary || ''}`
  if (/投票/.test(text)) return TYPE_META.vote_invitation
  if (/兑换|订单/.test(text)) return TYPE_META.order_status
  if (/任务/.test(text)) return TYPE_META.task_review
  if (/申诉/.test(text)) return TYPE_META.appeal_result
  if (/申请/.test(text)) return TYPE_META.application_review
  if (/积分/.test(text)) return TYPE_META.point_changed
  return { label: '其他', icon: 'bell', tile: 'blue' }
}

onShow(() => loadPage(1))
onReachBottom(() => {
  if (hasMore.value) loadPage(page.value + 1)
})

async function loadPage(target: number) {
  loading.value = true
  try {
    const paged = await fetchMessages({ page: target, pageSize: PAGE_SIZE, type: FILTER_TYPE_MAP[typeFilter.value] })
    total.value = paged.meta.total
    page.value = target
    messages.value = target === 1 ? paged.data : [...messages.value, ...paged.data]
  } catch (error) {
    uni.showToast({ title: (error as Error)?.message || '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function isVote(item: Message) {
  return typeMeta(item).label === '投票'
}

/** 本会话已提交过已读的消息（防返回列表旧渲染时重复提交；后端对重复标已读会 404「消息不存在」） */
const readSubmitted = new Set<string>()

async function openMessage(item: Message) {
  const key = String(item.id)
  if (!item?.isRead && !readSubmitted.has(key)) {
    readSubmitted.add(key)
    try {
      await markMessageRead(item.id)
      item.isRead = true
    } catch (error) {
      // 后端口径：已读过的消息再标会 404「消息不存在」，等价于已读，静默置为已读
      if (String((error as Error)?.message || '').includes('消息不存在')) {
        item.isRead = true
      }
    }
  }
  // v4.4/v4.6 全员广播深链：任务发布→任务大厅，礼品上架/兑换动态/礼品库存变动→积分商城（switchTab 不能带参，列表页自取数据）
  if (item.type === 'task_published') {
    uni.switchTab({ url: '/pages/tasks/index' })
    return
  }
  if (item.type === 'gift_published' || item.type === 'order_approved' || item.type === 'gift_stock_adjusted') {
    uni.switchTab({ url: '/pages/mall/index' })
    return
  }
  if (isVote(item)) {
    // 顶层 voteId 深链（契约 10.1/R8），直达投票详情
    uni.navigateTo({ url: item.voteId ? `/pages/vote/index?id=${encodeURIComponent(String(item.voteId))}` : '/pages/votes/index' })
    return
  }
  // 深链业务 ID 透传（后端在消息行带出后，详情页可直达申诉表单/规则中心——反馈清单 #3）
  const deepLinkIds = (['applicationId', 'orderId', 'claimId', 'pointRecordId', 'ruleId'] as const)
    .filter((key) => item[key] != null && item[key] !== '')
    .map((key) => `${key}=${item[key]}`)
  const query = [
    `id=${item.id}`,
    `title=${encodeURIComponent(item.title || '')}`,
    `summary=${encodeURIComponent(item.summary || '')}`,
    `type=${encodeURIComponent(item.type || '')}`,
    `createdAt=${encodeURIComponent(item.createdAt || '')}`,
    ...deepLinkIds
  ].join('&')
  uni.navigateTo({ url: `/pages/message/index?${query}` })
}

/** 全部已读（契约 10.3 read-all；后端 failed 口径修复后批量接口与单条已读一致，可一次清零） */
async function markAllRead() {
  if (!unreadCount.value) return
  try {
    await markAllMessagesRead()
    messages.value.forEach((item) => {
      item.isRead = true
    })
    uni.showToast({ title: '已全部标记为已读', icon: 'none' })
  } catch (error) {
    uni.showToast({ title: (error as Error)?.message || '操作失败', icon: 'none' })
  }
}

function pickType() {
  uni.showActionSheet({
    itemList: FILTERS.map((label) => (label === 'all' ? '全部类型' : label)),
    success(res) {
      const next = FILTERS[res.tapIndex]
      if (next === typeFilter.value) return
      typeFilter.value = next
      loadPage(1) // v4.9 服务端筛选：切换类型重置回第一页重新拉取（筛选/分页都在服务端，不再本地过滤）
    }
  })
}

function displayTitle(item: Message) {
  if (isVote(item) && (!item.title || item.title === '系统通知')) return '有新的投票待你参与'
  return item.title || ''
}

/** 列表摘要按主题分行展示，3 段封顶（完整信息进详情页看） */
const SUMMARY_MAX_SEGMENTS = 3

function summarySegments(summary?: string) {
  return splitMessageSummary(summary).slice(0, SUMMARY_MAX_SEGMENTS)
}
</script>

<template>
  <view class="page page-nav">
    <NavBar title="通知中心" />

    <view class="list-head">
      <text class="list-head-text">{{ unreadCount > 0 ? `${unreadCount} 条未读消息` : '消息已全部已读' }}</text>
      <view class="list-head-actions">
        <text v-if="unreadCount > 0" class="list-head-read" @tap="markAllRead">全部已读</text>
        <view class="list-head-filter" @tap="pickType">
          <AppIcon name="list" :size="26" color="brand" />
          <text>{{ typeFilter === 'all' ? '全部类型' : typeFilter }}</text>
        </view>
      </view>
    </view>

    <!-- 加载骨架：行式（圆点 + 两行文字），布局与消息行一致 -->
    <template v-if="loading">
      <view v-for="n in 4" :key="`sk-${n}`" class="msg">
        <view class="sk sk-icon" />
        <view class="sk-lines">
          <view class="sk sk-line w64" />
          <view class="sk sk-line w40" />
        </view>
      </view>
    </template>

    <view
      v-for="item in messages"
      :key="item.id"
      class="msg press"
      :class="{ 'msg-read': item.isRead }"
      @tap="openMessage(item)"
    >
      <view class="icon-tile msg-icon" :class="typeMeta(item).tile">
        <AppIcon :name="typeMeta(item).icon" :size="36" :color="typeMeta(item).tile === 'blue' ? 'brand' : typeMeta(item).tile" />
        <view v-if="!item.isRead" class="msg-dot" />
      </view>
      <view class="msg-main">
        <view class="row between">
          <text class="msg-title" :class="{ 'msg-title-read': item.isRead }">{{ displayTitle(item) }}</text>
          <text class="msg-time">{{ friendlyTime(item.createdAt, 'date') }}</text>
        </view>
        <view class="msg-summary" :class="{ 'msg-summary-read': item.isRead }">
          <text v-for="seg in summarySegments(item.summary)" :key="seg" class="msg-summary-line">{{ seg }}</text>
        </view>
        <text class="msg-tag" :class="`tag-${typeMeta(item).tile}`">{{ typeMeta(item).label }}</text>
      </view>
    </view>

    <view v-if="!loading && messages.length === 0" class="card card-empty">
      <EmptyState icon="bell" title="暂无通知" />
    </view>
    <view v-if="messages.length > 0" class="list-footer">{{ hasMore ? "上拉加载更多" : "已展示全部消息" }}</view>

    <AppTabBar />
  </view>
</template>

<style scoped>
.list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: -8rpx 4rpx 20rpx;
}

.list-head-text {
  font-size: 24rpx;
  color: var(--muted);
}

.list-head-actions {
  display: flex;
  align-items: center;
  gap: 24rpx;
}

.list-head-read {
  font-size: 24rpx;
  color: var(--brand);
  font-weight: 500;
}

.list-head-read:active {
  opacity: 0.6;
}

.list-head-filter {
  display: inline-flex;
  align-items: center;
  gap: 6rpx;
  font-size: 24rpx;
  color: var(--ink-3);
}

.list-head-filter:active {
  opacity: 0.6;
}

.msg {
  display: flex;
  gap: 20rpx;
  padding: 26rpx 28rpx;
  margin-bottom: 16rpx;
  border-radius: 20rpx;
  background: var(--surface);
  box-shadow: 0 1rpx 2rpx rgba(23, 26, 31, 0.03), 0 8rpx 24rpx rgba(23, 26, 31, 0.04);
}

.msg:active {
  opacity: 0.9;
}

.msg-read {
  background: #fafbfc;
  box-shadow: none;
}

.msg-icon {
  position: relative;
  width: 80rpx;
  height: 80rpx;
  font-size: 36rpx;
}

.msg-dot {
  position: absolute;
  top: -4rpx;
  right: -4rpx;
  width: 16rpx;
  height: 16rpx;
  border-radius: 999rpx;
  background: var(--red);
  border: 3rpx solid var(--surface);
  box-sizing: content-box;
}

.msg-main {
  flex: 1;
  min-width: 0;
}

.msg-title {
  flex: 1;
  min-width: 0;
  margin-right: 16rpx;
  font-size: 28rpx;
  font-weight: 700;
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.msg-title-read {
  font-weight: 500;
  color: var(--ink-3);
}

.msg-time {
  flex-shrink: 0;
  font-size: 22rpx;
  color: var(--faint);
}

.msg-summary {
  /* 摘要按主题逐行展示（splitMessageSummary），每段单行省略，3 段封顶 */
  display: block;
  margin-top: 8rpx;
}

.msg-summary-line {
  display: block;
  font-size: 24rpx;
  line-height: 1.5;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.msg-summary-read .msg-summary-line {
  color: var(--muted);
}

.msg-tag {
  display: inline-block;
  margin-top: 12rpx;
  font-size: 22rpx;
}

.tag-blue { color: var(--brand); }
.tag-green { color: var(--green); }
.tag-amber { color: var(--amber); }
.tag-purple { color: var(--purple); }
.tag-red { color: var(--red); }

.list-footer {
  text-align: center;
  padding: 16rpx 0 8rpx;
  font-size: 22rpx;
  color: var(--faint);
}

/* ── 加载骨架尺寸 ── */
.sk-icon {
  width: 80rpx;
  height: 80rpx;
  border-radius: var(--r-full);
}

.sk-line {
  height: 28rpx;
}

.sk-lines {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 12rpx;
}

.w40 { width: 40%; }
.w64 { width: 64%; }
</style>
