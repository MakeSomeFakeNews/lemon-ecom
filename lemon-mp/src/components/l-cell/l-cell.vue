<template>
  <view class="l-cell" :class="{ 'l-cell--icon': icon }" :hover-class="arrow ? 'l-cell--hover' : 'none'" @click="emit('click')">
    <l-icon v-if="icon" :name="icon" :size="40" :color="iconColor" class="l-cell__icon" />
    <text class="l-cell__label" :class="{ 'l-cell__label--icon': icon }">{{ label }}</text>
    <view class="l-cell__value">
      <slot>{{ value === null || value === undefined || value === '' ? (arrow ? '' : '-') : value }}</slot>
    </view>
    <l-icon v-if="arrow" name="chevron-right" :size="32" color="#b6bfcc" class="l-cell__arrow" />
  </view>
</template>

<script setup>
/** 信息行：没有值时显示「-」；带箭头的是入口，没有值时不显示。icon 为 l-icon 的图标名 */
defineProps({ label: String, value: [String, Number], arrow: Boolean, icon: String, iconColor: { type: String, default: '#566173' } })
const emit = defineEmits(['click'])
</script>

<style lang="scss">
.l-cell {
  display: flex;
  align-items: flex-start;
  padding: 18rpx 0;
  font-size: 28rpx;
  line-height: 40rpx;
  &--icon {
    align-items: center;
    padding: 28rpx 0;
    border-bottom: 1rpx solid $l-border;
    &:last-child {
      border-bottom: none;
    }
  }
  &--hover {
    opacity: 0.6;
  }
  &__icon {
    margin-right: 24rpx;
  }
  &__label {
    flex-shrink: 0;
    width: 180rpx;
    color: $l-text-3;
    &--icon {
      width: auto;
      margin-right: 24rpx;
      color: $l-text;
    }
  }
  &__value {
    flex: 1;
    min-width: 0;
    color: $l-text;
    text-align: right;
    word-break: break-all;
  }
  &--icon &__value {
    color: $l-text-3;
  }
  &__arrow {
    margin-left: 8rpx;
  }
}
</style>
