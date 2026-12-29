<template>
  <view>
    <view class="l-sticky msg__bar">
      <l-segmented v-model="tab" :options="tabs" class="msg__seg" @change="paged.refresh()" />
      <view class="msg__all" @click="readAll"><l-icon name="circle-check" :size="32" color="#1677ff" /><text class="msg__all-text">{{ t('common.message.readAll') }}</text></view>
    </view>
    <!-- 通知公告：有未读时提示，点击进入公告列表 -->
    <view v-if="noticeUnread" class="msg__notice" @click="openNotices">
      <l-icon name="megaphone" :size="40" color="#b56200" />
      <text class="msg__notice-title">{{ t('notice.title') }}</text>
      <text class="msg__notice-count">{{ t('notice.unreadN', { n: noticeUnread }) }}</text>
      <l-icon name="chevron-right" :size="32" color="#b56200" />
    </view>
    <l-skeleton v-if="!paged.loaded" />
    <view v-for="m in paged.list" :key="m.id" class="l-item msg__item" @click="open(m)">
      <view class="msg__icon" :class="{ 'msg__icon--read': m.readFlag }"><l-icon :name="ICONS[m.category] || 'bell'" :size="40" :color="m.readFlag ? '#8893a5' : '#1677ff'" /></view>
      <view class="msg__main">
        <view class="l-item__head">
          <text class="l-item__title" :class="{ 'msg__title--read': m.readFlag }">{{ m.title }}</text>
          <text class="msg__time">{{ shortTime(m.createTime) }}</text>
        </view>
        <view v-if="m.content" class="l-item__desc msg__content">{{ m.content }}</view>
      </view>
    </view>
    <l-empty :failed="paged.failed" v-if="paged.loaded && !paged.list.length" icon="bell" />
    <l-load-more v-else-if="paged.list.length" :status="paged.status" />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { pageMessages, readMessages, unreadCount } from '@/api/message'
import { noticeUnreadCount } from '@/api/notice'
import { usePaged } from '@/composables/usePaged'
import { runAction } from '@/composables/useAction'
import { useTitle } from '@/composables/useTitle'
import { ensureLogin } from '@/utils/session'
import { setMessageBadge } from '@/utils/tabbar'
import { shortTime } from '@/utils/format'
import { entryOfLink, openEntry } from '@/config/entries'

const { t } = useI18n()
useTitle('common.tab.message')
/** 消息分类的图标 */
const ICONS = { APPROVAL: 'clipboard-check', NOTICE: 'megaphone', ALERT: 'triangle-alert', REMIND: 'clock', SYSTEM: 'info' }
const tab = ref('unread')
const tabs = computed(() => [
  { label: t('common.message.unread'), value: 'unread' },
  { label: t('common.message.all'), value: 'all' }
])
const paged = usePaged((p) => pageMessages({ ...p, unread: tab.value === 'unread' ? true : undefined }))

const noticeUnread = ref(0)
const refreshBadge = () => {
  unreadCount().then(setMessageBadge).catch(() => {})
  noticeUnreadCount().then((n) => (noticeUnread.value = n)).catch(() => {})
}
const openNotices = () => uni.navigateTo({ url: '/pkg-notice/index' })

onShow(async () => {
  if (await ensureLogin()) {
    paged.refresh()
    refreshBadge()
  }
})
onPullDownRefresh(() => {
  paged.refresh()
  refreshBadge()
})
onReachBottom(() => paged.more())

async function open(m) {
  if (!m.readFlag) {
    await readMessages([m.id]).catch(() => {})
    m.readFlag = 1
    refreshBadge()
  }
  const entry = entryOfLink(m.link)
  if (entry) openEntry(entry, m.link)
  else if (m.link) uni.showToast({ title: t('common.onlyOnPc'), icon: 'none' })
}

function readAll() {
  runAction(() => readMessages(), {
    confirm: t('common.message.readAllConfirm'),
    then: () => {
      paged.refresh()
      refreshBadge()
    }
  })
}
</script>

<style lang="scss">
.msg {
  &__bar {
    display: flex;
    align-items: center;
  }
  &__seg {
    flex: 1;
  }
  &__all {
    display: flex;
    align-items: center;
    padding: 20rpx 28rpx 0 0;
  }
  &__all-text {
    margin-left: 8rpx;
    font-size: 26rpx;
    color: $l-primary;
  }
  &__notice {
    display: flex;
    align-items: center;
    margin: 20rpx 24rpx 0;
    padding: 24rpx 28rpx;
    border-radius: $l-radius;
    background: $l-warning-soft;
  }
  &__notice-title {
    flex: 1;
    margin-left: 20rpx;
    font-weight: 600;
    color: #b56200;
  }
  &__notice-count {
    margin-right: 8rpx;
    font-size: 26rpx;
    color: #b56200;
  }
  &__item {
    display: flex;
  }
  &__icon {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    width: 80rpx;
    height: 80rpx;
    margin-right: 24rpx;
    border-radius: $l-radius-m;
    background: $l-primary-soft;
    &--read {
      background: $l-fill;
    }
  }
  &__main {
    flex: 1;
    min-width: 0;
  }
  &__title--read {
    font-weight: 400;
    color: $l-text-2;
  }
  &__time {
    flex-shrink: 0;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__content {
    display: -webkit-box;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    overflow: hidden;
  }
}
</style>
