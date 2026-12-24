<template>
  <view>
    <template v-if="notice">
      <view class="nd">
        <view v-if="notice.pinned || notice.type" class="nd__tags">
          <l-tag v-if="notice.pinned" :text="t('notice.pinned')" color="red" />
          <l-tag v-if="notice.type" :text="dictText(dict.sys_notice_type, notice.type)" :color="dictColor(dict.sys_notice_type, notice.type)" />
        </view>
        <view class="nd__title">{{ notice.title }}</view>
        <view class="nd__meta">
          <view v-if="notice.publishByName" class="nd__meta-item"><l-icon name="user" :size="28" color="#8893a5" /><text class="nd__meta-text">{{ notice.publishByName }}</text></view>
          <view class="nd__meta-item"><l-icon name="clock" :size="28" color="#8893a5" /><text class="nd__meta-text">{{ shortTime(notice.publishTime) }}</text></view>
          <view v-if="notice.expireDate" class="nd__meta-item"><l-icon name="calendar" :size="28" color="#8893a5" /><text class="nd__meta-text">{{ t('notice.expireUntil', { date: notice.expireDate }) }}</text></view>
        </view>
        <view class="nd__body">
          <rich-text v-if="html" :nodes="html" :user-select="true" />
          <text v-else class="l-muted">{{ t('notice.noContent') }}</text>
        </view>
      </view>
      <l-card v-if="files.length" :title="t('notice.attachmentsN', { n: files.length })">
        <view v-for="f in files" :key="f.id" class="nd__file" hover-class="nd__file--hover" @click="openFile(f)">
          <view class="nd__file-icon"><l-icon :name="isImage(f) ? 'image' : 'file-text'" :size="40" color="#1677ff" /></view>
          <view class="nd__file-main">
            <view class="nd__file-name">{{ f.fileName }}</view>
            <view v-if="f.fileSize" class="nd__file-size">{{ size(f.fileSize) }}</view>
          </view>
          <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
        </view>
      </l-card>
      <view class="nd__space" />
    </template>
    <l-empty v-else-if="failed" icon="megaphone" :text="t('notice.unavailable')" />
    <l-skeleton v-else :rows="2" />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { getNotice, noticeAttachments, readNotice } from '@/api/notice'
import { useTitle } from '@/composables/useTitle'
import { dictColor, dictText, useDict } from '@/store/dict'
import { getToken } from '@/utils/auth'
import { BASE_URL } from '@/utils/request'
import { shortTime } from '@/utils/format'
import { renderNotice } from './markdown'

/** 公告详情：打开即标记已读（对应的站内消息一并已读）；附件下载后用系统能力打开（图片预览、文档 openDocument） */
const { t } = useI18n()
useTitle('notice.detailTitle')
const dict = useDict('sys_notice_type')
const notice = ref(null)
const files = ref([])
const failed = ref(false)
const html = computed(() => renderNotice(notice.value?.content))

onLoad(async (query) => {
  const id = query?.id
  if (!id) return (failed.value = true)
  try {
    notice.value = await getNotice(id)
  } catch {
    // 不存在、已撤回或已过期：request 已提示；从链接直接打开时没有上一页，留在说明页
    failed.value = true
    if (getCurrentPages().length > 1) setTimeout(() => uni.navigateBack(), 1500)
    return
  }
  if (!notice.value.read) readNotice(id).catch(() => {})
  noticeAttachments(id).then((list) => (files.value = list || [])).catch(() => {})
})

const isImage = (f) => (f.contentType || '').startsWith('image/') || /\.(jpe?g|png|gif|webp)$/i.test(f.fileName || '')
const size = (n) => (n >= 1048576 ? `${(n / 1048576).toFixed(1)} MB` : `${Math.max(1, Math.round(n / 1024))} KB`)

function openFile(f) {
  uni.showLoading({ title: t('common.loading'), mask: true })
  uni.downloadFile({
    url: `${BASE_URL}/system/attachment/${f.id}/download`,
    header: { Authorization: `Bearer ${getToken()}` },
    success: (r) => {
      uni.hideLoading()
      if (r.statusCode !== 200) return uni.showToast({ title: t('notice.openFailed'), icon: 'none' })
      if (isImage(f)) return uni.previewImage({ urls: [r.tempFilePath] })
      uni.openDocument({ filePath: r.tempFilePath, showMenu: true, fail: () => uni.showToast({ title: t('notice.openFailed'), icon: 'none' }) })
    },
    fail: () => {
      uni.hideLoading()
      uni.showToast({ title: t('notice.openFailed'), icon: 'none' })
    }
  })
}
</script>

<style lang="scss">
.nd {
  margin: 20rpx 24rpx;
  padding: 36rpx 32rpx 28rpx;
  background: #fff;
  border-radius: $l-radius;
  box-shadow: $l-shadow;
  &__tags {
    display: flex;
    gap: 12rpx;
    margin-bottom: 16rpx;
  }
  &__title {
    font-size: 40rpx;
    font-weight: 600;
    line-height: 1.45;
    word-break: break-word;
  }
  &__meta {
    display: flex;
    flex-wrap: wrap;
    gap: 8rpx 28rpx;
    margin-top: 20rpx;
    padding-bottom: 28rpx;
    border-bottom: 1rpx solid $l-border;
  }
  &__meta-item {
    display: flex;
    align-items: center;
  }
  &__meta-text {
    margin-left: 8rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__body {
    margin-top: 28rpx;
    font-size: 30rpx;
    line-height: 1.8;
    word-break: break-word;
  }
  &__file {
    display: flex;
    align-items: center;
    padding: 16rpx 0;
    &--hover {
      opacity: 0.6;
    }
  }
  &__file-icon {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    width: 72rpx;
    height: 72rpx;
    border-radius: $l-radius-m;
    background: $l-primary-soft;
  }
  &__file-main {
    flex: 1;
    min-width: 0;
    margin: 0 20rpx;
  }
  &__file-name {
    font-size: 28rpx;
    line-height: 1.4;
    word-break: break-all;
  }
  &__file-size {
    margin-top: 2rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__space {
    height: calc(24rpx + env(safe-area-inset-bottom));
  }
}
</style>
