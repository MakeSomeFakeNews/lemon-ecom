<template>
  <view>
    <view class="l-sticky">
      <l-segmented v-if="tabs.length" v-model="tab" :options="tabs" @change="switchTab" />
      <l-search v-model="keyword" :placeholder="t('approval.searchPh')" @search="paged.refresh()">
        <view v-if="canStart" class="ap__start" hover-class="ap__start--hover" @click="start">
          <l-icon name="plus" :size="32" color="#1677ff" />
          <text class="ap__start-text">{{ t('approval.startBtn') }}</text>
        </view>
      </l-search>
    </view>
    <l-skeleton v-if="tabs.length && !paged.loaded" />

    <view v-for="r in items" :key="r.key" class="l-item" @click="open(r.instanceId)">
      <view class="l-item__head">
        <text class="l-item__title">{{ r.title }}</text>
        <l-tag v-if="r.tag" :text="r.tag.text" :color="r.tag.color" />
      </view>
      <view v-if="r.node" class="ap__node">
        <l-icon :name="r.active ? 'clock' : 'clipboard-check'" :size="30" :color="r.active ? '#f08c00' : '#8893a5'" />
        <text class="ap__node-text">{{ r.node }}</text>
      </view>
      <view class="l-item__foot">
        <view class="ap__who">
          <view v-if="r.user" class="ap__avatar">{{ r.initial }}</view>
          <text v-if="r.user" class="ap__name">{{ r.user }}</text>
          <text class="ap__time">{{ r.time }}</text>
        </view>
        <text v-if="r.extra" class="ap__extra">{{ r.extra }}</text>
      </view>
    </view>

    <l-empty v-if="noTabs" icon="lock" :text="t('approval.empty.noPerm')" />
    <l-empty :failed="paged.failed" v-else-if="tabs.length && paged.loaded && !paged.list.length" :icon="emptyIcon" :text="emptyText">
      <button v-if="tab === 'mine' && canStart && !searched" class="l-btn l-btn--ghost ap__empty-btn" @click="start">{{ t('approval.start.entry') }}</button>
    </l-empty>
    <l-load-more v-else-if="paged.list.length" :status="paged.status" />
  </view>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { takeTabLink } from '@/config/entries'
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { FlowStatus } from '@web/constants/enums'
import { pageCopy, pageDone, pageMine, pageTodo } from '@/api/workflow'
import { usePaged } from '@/composables/usePaged'
import { useTitle } from '@/composables/useTitle'
import { dictColor, dictText, useDict } from '@/store/dict'
import { hasPerm, userState } from '@/store/user'
import { ensureLogin } from '@/utils/session'
import { shortTime } from '@/utils/format'

const { t } = useI18n()
useTitle('approval.title')
const dict = useDict('wf_status', 'wf_task_action')

const TABS = [
  { value: 'todo', perm: 'wf:task:todo', fetch: pageTodo },
  { value: 'done', perm: 'wf:task:done', fetch: pageDone },
  { value: 'mine', perm: 'wf:instance:mine', fetch: pageMine },
  { value: 'copy', perm: 'wf:copy:list', fetch: pageCopy }
]
const LINK_TABS = [
  ['/workflow/done', 'done'],
  ['/workflow/mine', 'mine'],
  ['/workflow/copy', 'copy']
]
const tab = ref('todo')
const keyword = ref('')
const todoCount = ref(0)
/** 当前列表使用的关键字（输入中还没有搜索的不算） */
const searched = ref('')

const tabs = computed(() =>
  userState.loaded
    ? TABS.filter((x) => hasPerm(x.perm)).map((x) => ({
        label: t('approval.tab.' + x.value),
        value: x.value,
        badge: x.value === 'todo' ? todoCount.value : 0
      }))
    : []
)

const noTabs = computed(() => userState.loaded && !tabs.value.length)
const canStart = computed(() => hasPerm('wf:start:list'))

// 没有当前分段的权限时切到第一个有权限的分段
watch(tabs, (list) => {
  if (list.length && !list.some((x) => x.value === tab.value)) tab.value = list[0].value
})

const paged = usePaged((p) => {
  const current = TABS.find((x) => x.value === tab.value)
  if (!hasPerm(current.perm)) return Promise.resolve({ records: [], total: 0 })
  const name = keyword.value.trim()
  return current.fetch({ ...p, name: name || undefined }).then((res) => {
    // 返回前已切换到其他分段：丢弃结果，由新分段的请求更新列表
    if (current.value !== tab.value) return new Promise(() => {})
    searched.value = name
    // 角标是全部待办的数量，不受搜索影响
    if (current.value === 'todo' && p.current === 1 && !name) todoCount.value = res?.total || 0
    return res
  })
})

/** 各分段的数据结构不同，切换时先清空，不用旧数据渲染新分段 */
function switchTab() {
  paged.list = []
  paged.loaded = false
  paged.refresh()
}

/** 待办已等待多久：超过 1 天提醒，超过 3 天标红 */
const HOUR = 3600000
function waited(time) {
  if (!time) return null
  const ms = Math.max(0, Date.now() - new Date(time.replace(/-/g, '/')).getTime())
  const hours = Math.floor(ms / HOUR)
  if (hours >= 24) return { text: t('approval.wait.days', { n: Math.floor(hours / 24) }), color: hours >= 72 ? 'danger' : 'warning' }
  if (hours >= 1) return { text: t('approval.wait.hours', { n: hours }), color: '' }
  const minutes = Math.floor(ms / 60000)
  return { text: minutes >= 1 ? t('approval.wait.minutes', { n: minutes }) : t('approval.wait.now'), color: '' }
}

const dictTag = (type, value) => (value ? { text: dictText(dict[type], value), color: dictColor(dict[type], value) } : null)

/** 各分段的记录整理成同一种卡片：标题、右上标签、所在节点、发起人与时间 */
const CARDS = {
  todo: (r) => ({
    key: r.taskId,
    instanceId: r.processInstanceId,
    title: r.processName,
    tag: waited(r.createTime),
    node: r.taskName,
    active: true,
    user: r.startUserName,
    time: t('approval.startedAt', { time: shortTime(r.startTime) })
  }),
  done: (r) => ({
    key: r.taskId,
    instanceId: r.processInstanceId,
    title: r.processName,
    tag: dictTag('wf_task_action', r.action),
    node: r.taskName,
    user: r.startUserName,
    time: t('approval.handledAt', { time: shortTime(r.endTime) }),
    extra: r.status ? t('approval.flowStatus', { status: dictText(dict.wf_status, r.status) }) : ''
  }),
  mine: (r) => ({
    key: r.id,
    instanceId: r.id,
    title: r.name,
    tag: dictTag('wf_status', r.status),
    node: r.status === FlowStatus.RUNNING ? r.currentNodes : '',
    active: true,
    time: t('approval.startedAt', { time: shortTime(r.startTime) }),
    extra: r.endTime ? `${t('approval.endTime')} ${shortTime(r.endTime)}` : ''
  }),
  copy: (r) => ({
    key: r.id,
    instanceId: r.processInstanceId,
    title: r.processName,
    tag: dictTag('wf_status', r.status),
    node: r.nodeName,
    user: r.startUserName,
    time: t('approval.copiedAt', { time: shortTime(r.createTime) })
  })
}
const items = computed(() => paged.list.map(CARDS[tab.value]).map((c) => ({ ...c, initial: (c.user || '').slice(0, 1).toUpperCase() })))

const EMPTY_ICONS = { todo: 'circle-check', done: 'history', mine: 'send', copy: 'mail' }
const emptyIcon = computed(() => (searched.value ? 'search' : EMPTY_ICONS[tab.value]))
const emptyText = computed(() => (searched.value ? t('approval.empty.search', { keyword: searched.value }) : t('approval.empty.' + tab.value)))

function refreshTodoCount() {
  if ((tab.value === 'todo' && !keyword.value.trim()) || !hasPerm('wf:task:todo')) return
  pageTodo({ current: 1, size: 1 })
    .then((res) => (todoCount.value = res?.total || 0))
    .catch(() => {})
}

// 从详情返回时刷新（审批后待办减少）
onShow(async () => {
  if (!(await ensureLogin())) return
  // 从待办、消息的链接进入时切到对应分段（/workflow/done、/workflow/mine、/workflow/copy，其余为待办）；发起申请后进入「我发起的」
  const previous = tab.value
  const link = takeTabLink('/pages/approval/index')
  if (link) tab.value = LINK_TABS.find(([prefix]) => link.startsWith(prefix))?.[1] || 'todo'
  if (tabs.value.length && !tabs.value.some((x) => x.value === tab.value)) tab.value = tabs.value[0].value
  if (tab.value === previous) paged.refresh()
  else switchTab()
  refreshTodoCount()
})
onPullDownRefresh(() => {
  paged.refresh()
  refreshTodoCount()
})
onReachBottom(() => paged.more())

function open(id) {
  uni.navigateTo({ url: `/pkg-approval/detail?id=${encodeURIComponent(id)}` })
}

function start() {
  uni.navigateTo({ url: '/pkg-approval/start/index' })
}
</script>

<style lang="scss">
.ap {
  &__start {
    display: flex;
    align-items: center;
    height: 76rpx;
    padding: 0 24rpx 0 20rpx;
    border-radius: $l-radius-m;
    background: $l-primary-soft;
    &--hover {
      opacity: 0.7;
    }
  }
  &__start-text {
    margin-left: 8rpx;
    font-size: 28rpx;
    font-weight: 600;
    color: $l-primary;
  }
  &__node {
    display: flex;
    align-items: center;
    margin-top: 14rpx;
  }
  &__node-text {
    flex: 1;
    min-width: 0;
    margin-left: 12rpx;
    font-size: 26rpx;
    color: $l-text-2;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__who {
    flex: 1;
    min-width: 0;
    display: flex;
    align-items: center;
  }
  &__avatar {
    flex-shrink: 0;
    width: 40rpx;
    height: 40rpx;
    margin-right: 12rpx;
    border-radius: 50%;
    font-size: 20rpx;
    font-weight: 600;
    line-height: 40rpx;
    text-align: center;
    color: $l-purple;
    background: $l-purple-soft;
  }
  &__name {
    margin-right: 16rpx;
    color: $l-text-2;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__time {
    flex-shrink: 0;
  }
  &__extra {
    flex-shrink: 0;
    margin-left: 16rpx;
  }
  &__empty-btn {
    padding: 0 64rpx;
  }
}
</style>
