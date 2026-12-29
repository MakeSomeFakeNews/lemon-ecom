<template>
  <view>
    <view class="l-sticky nt__bar">
      <l-segmented v-model="tab" :options="tabs" @change="paged.refresh()" />
    </view>
    <l-skeleton v-if="!paged.loaded" />
    <view v-for="n in paged.list" :key="n.id" class="l-item nt__item" @click="open(n)">
      <view class="nt__icon" :class="{ 'nt__icon--read': n.read }">
        <l-icon name="megaphone" :size="40" :color="n.read ? '#8893a5' : '#1677ff'" />
        <view v-if="!n.read" class="nt__dot" />
      </view>
      <view class="nt__main">
        <view class="nt__title" :class="{ 'nt__title--read': n.read }">{{ n.title }}</view>
        <view v-if="n.pinned || n.type" class="nt__tags">
          <l-tag v-if="n.pinned" :text="t('notice.pinned')" color="red" />
          <l-tag v-if="n.type" :text="dictText(dict.sys_notice_type, n.type)" :color="dictColor(dict.sys_notice_type, n.type)" />
        </view>
        <view class="nt__meta">{{ meta(n) }}</view>
      </view>
    </view>
    <l-empty :failed="paged.failed" v-if="paged.loaded && !paged.list.length" :icon="tab === 'unread' ? 'circle-check' : 'megaphone'" :text="tab === 'unread' ? t('notice.emptyUnread') : t('notice.emptyAll')" />
    <l-load-more v-else-if="paged.list.length" :status="paged.status" />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { noticeUnreadCount, pageNotices } from '@/api/notice'
import { usePaged } from '@/composables/usePaged'
import { useTitle } from '@/composables/useTitle'
import { dictColor, dictText, useDict } from '@/store/dict'
import { shortTime } from '@/utils/format'

/** 通知公告：发给本人、已发布且未过期的公告，置顶在前；从站内消息进入（?id=）时直接打开该公告 */
const { t } = useI18n()
useTitle('notice.title')
const dict = useDict('sys_notice_type')
const tab = ref('all')
const unread = ref(0)
const tabs = computed(() => [
  { label: t('notice.all'), value: 'all' },
  { label: t('notice.unread'), value: 'unread', badge: unread.value }
])
const paged = usePaged((p) => pageNotices({ ...p, unread: tab.value === 'unread' }))
const meta = (n) => [n.publishByName, shortTime(n.publishTime)].filter(Boolean).join(' · ')

function refresh() {
  paged.refresh()
  noticeUnreadCount()
    .then((n) => (unread.value = n || 0))
    .catch(() => {})
}

const detailUrl = (id) => `/pkg-notice/detail?id=${id}`
const open = (n) => uni.navigateTo({ url: detailUrl(n.id) })

onLoad((query) => {
  if (query?.id) uni.navigateTo({ url: detailUrl(query.id) })
})
// 从详情返回时刷新未读标记
onShow(refresh)
onPullDownRefresh(refresh)
onReachBottom(() => paged.more())
</script>

<style lang="scss">
.nt {
  &__item {
    display: flex;
    align-items: flex-start;
  }
  &__icon {
    position: relative;
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    width: 80rpx;
    height: 80rpx;
    margin-right: 24rpx;
    border-radius: 24rpx;
    background: $l-primary-soft;
    &--read {
      background: $l-fill;
    }
  }
  &__dot {
    position: absolute;
    right: -4rpx;
    top: -4rpx;
    width: 18rpx;
    height: 18rpx;
    border: 4rpx solid #fff;
    border-radius: 50%;
    background: $l-danger;
  }
  &__main {
    flex: 1;
    min-width: 0;
  }
  &__title {
    display: -webkit-box;
    font-size: 30rpx;
    font-weight: 600;
    line-height: 1.45;
    word-break: break-word;
    overflow: hidden;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    &--read {
      font-weight: 400;
      color: $l-text-2;
    }
  }
  &__tags {
    display: flex;
    gap: 12rpx;
    margin-top: 12rpx;
  }
  &__meta {
    margin-top: 10rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
}
</style>
