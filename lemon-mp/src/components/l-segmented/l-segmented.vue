<template>
  <view class="l-segmented">
    <view
      v-for="o in options"
      :key="o.value"
      class="l-segmented__item"
      :class="{ 'l-segmented__item--active': o.value === modelValue }"
      @click="select(o.value)"
    >
      <text>{{ o.label }}</text>
      <text v-if="o.badge" class="l-segmented__badge">{{ o.badge > 99 ? '99+' : o.badge }}</text>
    </view>
  </view>
</template>

<script setup>
/** 分段切换（2–4 项，等宽）：options [{ label, value, badge? }]。项目多、要横向滚动时用 l-chips */
const props = defineProps({ modelValue: [String, Number], options: { type: Array, default: () => [] } })
const emit = defineEmits(['update:modelValue', 'change'])

function select(v) {
  if (v === props.modelValue) return
  emit('update:modelValue', v)
  emit('change', v)
}
</script>

<style lang="scss">
.l-segmented {
  display: flex;
  margin: 20rpx 24rpx 0;
  padding: 6rpx;
  background: #e6eaf2;
  border-radius: $l-radius-m;
  &__item {
    flex: 1;
    display: flex;
    align-items: center;
    justify-content: center;
    height: 64rpx;
    font-size: 26rpx;
    color: $l-text-2;
    border-radius: 12rpx;
    &--active {
      color: $l-text;
      font-weight: 600;
      background: #fff;
      box-shadow: 0 2rpx 8rpx rgba(23, 41, 77, 0.1);
    }
  }
  &__badge {
    min-width: 32rpx;
    margin-left: 8rpx;
    padding: 0 8rpx;
    box-sizing: border-box;
    border-radius: 16rpx;
    font-size: 20rpx;
    font-weight: 600;
    line-height: 32rpx;
    text-align: center;
    color: #fff;
    background: $l-danger;
  }
}
</style>
