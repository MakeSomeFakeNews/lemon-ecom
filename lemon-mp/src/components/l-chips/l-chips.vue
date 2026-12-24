<template>
  <scroll-view class="l-chips" scroll-x :show-scrollbar="false" enhanced>
    <view class="l-chips__row">
      <view
        v-for="o in options"
        :key="o.value"
        class="l-chips__item"
        :class="{ 'l-chips__item--active': o.value === modelValue }"
        @click="select(o.value)"
      >
        <text>{{ o.label }}</text>
        <text v-if="o.count !== undefined && o.count !== null" class="l-chips__count">{{ o.count > 999 ? '999+' : o.count }}</text>
      </view>
    </view>
  </scroll-view>
</template>

<script setup>
/** 横向滚动的筛选标签：options [{ label, value, count? }]，用于状态筛选 */
const props = defineProps({ modelValue: [String, Number], options: { type: Array, default: () => [] } })
const emit = defineEmits(['update:modelValue', 'change'])

function select(v) {
  if (v === props.modelValue) return
  emit('update:modelValue', v)
  emit('change', v)
}
</script>

<style lang="scss">
.l-chips {
  width: 100%;
  white-space: nowrap;
  &__row {
    display: inline-flex;
    gap: 16rpx;
    padding: 20rpx 24rpx 4rpx;
  }
  &__item {
    flex-shrink: 0;
    display: inline-flex;
    white-space: nowrap;
    align-items: center;
    height: 60rpx;
    padding: 0 24rpx;
    border-radius: 30rpx;
    font-size: 26rpx;
    color: $l-text-2;
    background: #fff;
    &--active {
      color: #fff;
      font-weight: 600;
      background: $l-primary;
    }
  }
  &__count {
    margin-left: 8rpx;
    font-size: 24rpx;
    font-weight: 400;
    font-family: $l-num;
    opacity: 0.75;
  }
}
</style>
