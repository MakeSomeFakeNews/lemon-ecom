<template>
  <view>
    <view v-for="i in rows" :key="i" class="l-skeleton">
      <view class="l-skeleton__line l-skeleton__line--title" />
      <view class="l-skeleton__line" />
      <view class="l-skeleton__line l-skeleton__line--short" />
    </view>
  </view>
</template>

<script setup>
/** 列表首次加载时的占位 */
defineProps({ rows: { type: Number, default: 4 } })
</script>

<style lang="scss">
.l-skeleton {
  margin: 20rpx 24rpx;
  padding: 28rpx;
  background: #fff;
  border-radius: $l-radius;
  &__line {
    width: 90%;
    height: 24rpx;
    margin-top: 20rpx;
    border-radius: 12rpx;
    background: $l-fill;
    animation: l-skeleton 1.2s ease-in-out infinite alternate;
    &--title {
      width: 55%;
      height: 30rpx;
      margin-top: 0;
    }
    &--short {
      width: 40%;
    }
  }
}
@keyframes l-skeleton {
  from {
    opacity: 1;
  }
  to {
    opacity: 0.45;
  }
}
</style>
