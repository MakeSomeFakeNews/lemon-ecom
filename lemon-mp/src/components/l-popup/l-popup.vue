<template>
  <view v-if="show" class="l-popup" @touchmove.stop.prevent>
    <view class="l-popup__mask" @click="close" />
    <view class="l-popup__panel" :style="height ? { height } : {}">
      <view class="l-popup__head">
        <view class="l-popup__title">{{ title }}</view>
        <view class="l-popup__close" @click="close"><l-icon name="x" :size="40" color="#8893a5" /></view>
      </view>
      <scroll-view class="l-popup__body" :class="{ 'l-popup__body--fill': height }" scroll-y @touchmove.stop>
        <slot />
      </scroll-view>
      <view v-if="$slots.footer" class="l-popup__foot"><slot name="footer" /></view>
      <view v-else class="l-popup__safe" />
    </view>
  </view>
</template>

<script setup>
/** 底部弹层：v-model:show，title；height 如 '80vh'（列表类弹层），不传按内容高度。底部按钮放 footer 插槽 */
defineProps({ show: Boolean, title: String, height: String })
const emit = defineEmits(['update:show', 'close'])

function close() {
  emit('update:show', false)
  emit('close')
}
</script>

<style lang="scss">
.l-popup {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  z-index: 1000;
  &__mask {
    position: absolute;
    left: 0;
    right: 0;
    top: 0;
    bottom: 0;
    background: rgba(15, 25, 45, 0.5);
  }
  &__panel {
    position: absolute;
    left: 0;
    right: 0;
    bottom: 0;
    display: flex;
    flex-direction: column;
    max-height: 85vh;
    background: #fff;
    border-radius: 32rpx 32rpx 0 0;
    overflow: hidden;
    animation: l-popup-in 0.22s ease-out;
  }
  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 32rpx 32rpx 20rpx;
  }
  &__title {
    font-size: 32rpx;
    font-weight: 600;
    color: $l-text;
  }
  &__close {
    padding: 8rpx;
  }
  &__body {
    max-height: 60vh;
    padding: 0 32rpx;
    box-sizing: border-box;
    &--fill {
      flex: 1;
      height: 0;
      max-height: none;
    }
  }
  &__foot {
    display: flex;
    gap: 20rpx;
    padding: 24rpx 32rpx calc(24rpx + env(safe-area-inset-bottom));
  }
  &__safe {
    height: calc(32rpx + env(safe-area-inset-bottom));
  }
}
@keyframes l-popup-in {
  from {
    transform: translateY(100%);
  }
  to {
    transform: translateY(0);
  }
}
</style>
