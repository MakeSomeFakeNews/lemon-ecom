<template>
  <view class="l-steps">
    <view v-for="(s, i) in items" :key="i" class="l-steps__item">
      <view class="l-steps__rail">
        <view class="l-steps__dot" :class="'l-steps__dot--' + (s.tone || 'default')" />
        <view v-if="i < items.length - 1" class="l-steps__line" />
      </view>
      <view class="l-steps__main">
        <view class="l-steps__head">
          <text class="l-steps__title">{{ s.title }}</text>
          <text class="l-steps__time">{{ s.time }}</text>
        </view>
        <text v-if="s.desc" class="l-steps__desc">{{ s.desc }}</text>
      </view>
    </view>
  </view>
</template>

<script setup>
/** 时间线：items [{ title, time?, desc?, tone? }]，tone 为 primary / success / warning / danger，默认灰色 */
defineProps({ items: { type: Array, default: () => [] } })
</script>

<style lang="scss">
.l-steps {
  &__item {
    display: flex;
  }
  &__rail {
    flex-shrink: 0;
    display: flex;
    flex-direction: column;
    align-items: center;
    width: 32rpx;
    margin-right: 20rpx;
  }
  &__dot {
    flex-shrink: 0;
    width: 18rpx;
    height: 18rpx;
    margin-top: 11rpx;
    border-radius: 50%;
    background: $l-text-4;
    &--primary {
      background: $l-primary;
      box-shadow: 0 0 0 8rpx $l-primary-soft;
    }
    &--success {
      background: $l-success;
    }
    &--warning {
      background: $l-warning;
    }
    &--danger {
      background: $l-danger;
    }
  }
  &__line {
    flex: 1;
    width: 2rpx;
    margin-top: 8rpx;
    background: $l-line;
  }
  &__main {
    flex: 1;
    min-width: 0;
    padding-bottom: 32rpx;
  }
  &__head {
    display: flex;
    justify-content: space-between;
    gap: 16rpx;
    line-height: 40rpx;
  }
  &__title {
    flex: 1;
    font-size: 28rpx;
    font-weight: 600;
    color: $l-text;
  }
  &__time {
    flex-shrink: 0;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__desc {
    display: block;
    margin-top: 6rpx;
    font-size: 26rpx;
    line-height: 1.6;
    color: $l-text-2;
    white-space: pre-wrap;
    word-break: break-word;
  }
}
</style>
